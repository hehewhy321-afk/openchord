// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.canvas

import android.content.Context
import android.net.Uri
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Optional persistent offline storage for Canvas / motion artwork clips.
 * Stored separately from the ephemeral ExoPlayer LRU cache so users who enable
 * "Download Canvas animations" keep looping artwork even with no internet.
 */
object OfflineCanvasStore {

    private const val TAG = "OfflineCanvasStore"
    private const val DIR_NAME = "offline_canvas"
    private const val INDEX_FILE = "index.json"
    private const val MAX_CLIP_BYTES = 25L * 1024L * 1024L

    @Serializable
    data class Entry(
        val fileName: String,
        val source: String = CanvasSource.OTHER.name,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val sizeBytes: Long = 0L,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var loaded: MutableMap<String, Entry>? = null

    private fun rootDir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun indexFile(context: Context): File = File(rootDir(context), INDEX_FILE)

    private fun ensureLoaded(context: Context): MutableMap<String, Entry> {
        loaded?.let { return it }
        synchronized(this) {
            loaded?.let { return it }
            val file = indexFile(context)
            val parsed = runCatching {
                if (file.isFile) json.decodeFromString<Map<String, Entry>>(file.readText()).toMutableMap()
                else mutableMapOf()
            }.getOrElse { mutableMapOf() }
            loaded = parsed
            return parsed
        }
    }

    private fun persistLocked(context: Context, map: Map<String, Entry>) {
        runCatching {
            indexFile(context).writeText(json.encodeToString(map))
        }.onFailure {
            Log.w(TAG, "Failed saving offline canvas index: ${it.message}")
        }
    }

    /** Returns an offline `file://` [CanvasArtwork] for [videoId] if saved locally. */
    fun localArtworkFor(context: Context, videoId: String): CanvasArtwork? {
        if (videoId.isBlank()) return null
        val entry = synchronized(this) { ensureLoaded(context)[videoId] } ?: return null
        val file = File(rootDir(context), entry.fileName)
        if (!file.isFile || file.length() <= 0L) return null
        val fileUri = Uri.fromFile(file).toString()
        val src = runCatching { CanvasSource.valueOf(entry.source) }.getOrDefault(CanvasSource.OTHER)
        return CanvasArtwork(
            url = fileUri,
            title = entry.title,
            artist = entry.artist,
            album = entry.album,
            source = src,
            portraitUrl = fileUri,
        )
    }

    /** Downloads and persists [artwork] for [song] so it replays offline. */
    suspend fun saveFromArtwork(
        context: Context,
        song: Song,
        artwork: CanvasArtwork,
    ): Boolean = withContext(Dispatchers.IO) {
        val id = song.videoId
        if (id.isBlank()) return@withContext false
        val remoteUrl = artwork.portraitUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: artwork.url.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: return@withContext false

        if (localArtworkFor(context, id) != null) return@withContext true

        mutex.withLock {
            if (localArtworkFor(context, id) != null) return@withLock true
            val safeName = id.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".mp4"
            val dir = rootDir(context)
            val dest = File(dir, safeName)
            val part = File(dir, ".$safeName.part")
            val ok = runCatching {
                val req = Request.Builder().url(remoteUrl).build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body
                    val len = body.contentLength()
                    if (len > MAX_CLIP_BYTES) error("Canvas clip too large ($len bytes)")
                    var written = 0L
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                written += r
                                if (written > MAX_CLIP_BYTES) error("Canvas clip exceeded limit")
                                output.write(buf, 0, r)
                            }
                        }
                    }
                    if (written <= 0L) error("Empty canvas response")
                }
                if (dest.exists()) dest.delete()
                check(part.renameTo(dest)) { "Rename failed" }
                val map = synchronized(this@OfflineCanvasStore) { ensureLoaded(context) }
                synchronized(this@OfflineCanvasStore) {
                    map[id] = Entry(
                        fileName = safeName,
                        source = artwork.source.name,
                        title = artwork.title ?: song.title,
                        artist = artwork.artist ?: song.artist,
                        album = artwork.album ?: song.albumName,
                        sizeBytes = dest.length(),
                    )
                    persistLocked(context, map)
                }
                true
            }.onFailure {
                part.delete()
                Log.w(TAG, "Offline canvas save failed for $id: ${it.message}")
            }.getOrDefault(false)
            ok
        }
    }

    /** Total bytes used by saved offline Canvas clips. */
    fun totalSizeBytes(context: Context): Long = runCatching {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.isDirectory) 0L
        else dir.listFiles()?.filter { it.isFile && it.name.endsWith(".mp4") }?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)

    /** Deletes all saved offline Canvas clips and clears the index. */
    suspend fun clearAll(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                File(context.filesDir, DIR_NAME).listFiles()?.forEach { it.delete() }
                synchronized(this@OfflineCanvasStore) {
                    loaded = mutableMapOf()
                    persistLocked(context, emptyMap())
                }
            }
        }
    }
}
