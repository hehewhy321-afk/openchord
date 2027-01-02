// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.artwork

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Persistent user-chosen custom static images, animated GIFs, or looping videos
 * for any song, local file, album, single, or playlist.
 */
object CustomArtworkStore {

    private const val TAG = "CustomArtworkStore"
    private const val DIR_NAME = "custom_artwork"
    private const val INDEX_FILE = "index.json"

    @Serializable
    data class CustomArtworkEntry(
        val fileName: String,
        val isVideo: Boolean,
        val mimeType: String,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _entries = MutableStateFlow<Map<String, CustomArtworkEntry>>(emptyMap())
    val entries: StateFlow<Map<String, CustomArtworkEntry>> = _entries.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val file = indexFile(context.applicationContext)
            _entries.value = runCatching {
                if (file.isFile) json.decodeFromString<Map<String, CustomArtworkEntry>>(file.readText())
                else emptyMap()
            }.getOrDefault(emptyMap())
            initialized = true
        }
    }

    fun songKey(song: Song): String =
        if (song.videoId.isNotBlank()) "song:${song.videoId}"
        else "local:${song.localUri ?: song.localPath ?: "${song.title}|${song.artist}"}"

    fun collectionKey(browseId: String): String = "col:$browseId"

    private fun rootDir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }
    private fun indexFile(context: Context): File = File(rootDir(context), INDEX_FILE)

    private fun persist(context: Context, map: Map<String, CustomArtworkEntry>) {
        runCatching {
            indexFile(context).writeText(json.encodeToString(map))
        }.onFailure {
            Log.w(TAG, "Failed persisting custom artwork index: ${it.message}")
        }
    }

    private fun safeFileName(key: String, ext: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
        return "art_$digest.$ext"
    }

    /** Copies the chosen image/GIF/video from [uri] into app-private storage and registers it under [key]. */
    suspend fun importFromUri(
        context: Context,
        key: String,
        uri: Uri,
    ): Result<CustomArtworkEntry> = withContext(Dispatchers.IO) {
        runCatching {
            init(context)
            val app = context.applicationContext
            val resolver = app.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase()
            val isVideo = mime.startsWith("video/")
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?.takeIf { it.isNotBlank() }
                ?: if (isVideo) "mp4" else "jpg"

            val dir = rootDir(app)
            val fileName = safeFileName(key, ext)
            val dest = File(dir, fileName)
            val part = File(dir, ".$fileName.part")
            resolver.openInputStream(uri)?.use { input ->
                part.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Could not read selected file")
            if (dest.exists()) dest.delete()
            check(part.renameTo(dest)) { "Could not save custom artwork" }

            // Delete any older file for this key with a different extension.
            _entries.value[key]?.fileName?.takeIf { it != fileName }?.let { old ->
                File(dir, old).delete()
            }

            val entry = CustomArtworkEntry(
                fileName = fileName,
                isVideo = isVideo,
                mimeType = mime.ifBlank { if (isVideo) "video/mp4" else "image/jpeg" },
            )
            val updated = _entries.value + (key to entry)
            _entries.value = updated
            persist(app, updated)
            entry
        }
    }

    /** Removes any custom artwork override for [key]. */
    suspend fun clear(context: Context, key: String) = withContext(Dispatchers.IO) {
        init(context)
        val app = context.applicationContext
        val old = _entries.value[key] ?: return@withContext
        File(rootDir(app), old.fileName).delete()
        val updated = _entries.value - key
        _entries.value = updated
        persist(app, updated)
    }

    fun hasCustom(key: String): Boolean = _entries.value.containsKey(key)

    /** Returns a `file://` URI for a custom static or GIF image override, or `null`. */
    fun imageUriFor(key: String, context: Context? = appContext): String? {
        val ctx = context ?: return null
        val entry = _entries.value[key]?.takeIf { !it.isVideo } ?: return null
        val file = File(rootDir(ctx), entry.fileName)
        return file.takeIf { it.isFile && it.length() > 0L }?.let { Uri.fromFile(it).toString() }
    }

    /** Returns a `file://` [CanvasArtwork] for a custom looping video override, or `null`. */
    fun videoCanvasFor(key: String, title: String? = null, artist: String? = null, context: Context? = appContext): CanvasArtwork? {
        val ctx = context ?: return null
        val entry = _entries.value[key]?.takeIf { it.isVideo } ?: return null
        val file = File(rootDir(ctx), entry.fileName)
        if (!file.isFile || file.length() <= 0L) return null
        val fileUri = Uri.fromFile(file).toString()
        return CanvasArtwork(
            url = fileUri,
            portraitUrl = fileUri,
            title = title,
            artist = artist,
            source = CanvasSource.OTHER,
        )
    }

    /** Convenience: checks song-level then album-level custom static/GIF image override. */
    fun imageUriForSong(song: Song, context: Context? = appContext): String? =
        imageUriFor(songKey(song), context)
            ?: song.albumId?.let { imageUriFor(collectionKey(it), context) }

    /** Convenience: checks song-level then album-level custom video override. */
    fun videoCanvasForSong(song: Song, context: Context? = appContext): CanvasArtwork? =
        videoCanvasFor(songKey(song), song.title, song.artist, context)
            ?: song.albumId?.let { videoCanvasFor(collectionKey(it), song.title, song.artist, context) }
}
