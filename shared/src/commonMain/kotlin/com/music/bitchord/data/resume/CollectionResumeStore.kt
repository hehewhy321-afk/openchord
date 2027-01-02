// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.resume

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Saved listening checkpoint inside an album or playlist for the Resume banner. */
@Serializable
data class CollectionResumeEntry(
    val browseId: String,
    val songVideoId: String,
    val songTitle: String,
    val trackNumber: Int,
    val positionMs: Long = 0L,
    val isAlbum: Boolean = false,
    val updatedAtMs: Long = 0L,
)

/**
 * Lightweight persistent store tracking where the listener left off in each
 * album or playlist so DetailScreen can surface a one-tap "Resume" card.
 */
object CollectionResumeStore {

    private const val MAX_ENTRIES = 80
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _entries = MutableStateFlow<Map<String, CollectionResumeEntry>>(emptyMap())
    val entries: StateFlow<Map<String, CollectionResumeEntry>> = _entries.asStateFlow()

    @Volatile
    private var storageFile: File? = null

    fun attachFile(file: File) {
        synchronized(this) {
            storageFile = file
            _entries.value = runCatching {
                if (file.isFile) json.decodeFromString<Map<String, CollectionResumeEntry>>(file.readText())
                else emptyMap()
            }.getOrDefault(emptyMap())
        }
    }

    fun get(browseId: String): CollectionResumeEntry? = _entries.value[browseId]

    fun record(
        browseId: String,
        songVideoId: String,
        songTitle: String,
        trackNumber: Int,
        positionMs: Long,
        isAlbum: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (browseId.isBlank() || songVideoId.isBlank()) return
        val next = CollectionResumeEntry(
            browseId = browseId,
            songVideoId = songVideoId,
            songTitle = songTitle,
            trackNumber = trackNumber.coerceAtLeast(1),
            positionMs = positionMs.coerceAtLeast(0L),
            isAlbum = isAlbum,
            updatedAtMs = nowMs,
        )
        synchronized(this) {
            val map = LinkedHashMap(_entries.value)
            map[browseId] = next
            if (map.size > MAX_ENTRIES) {
                val oldest = map.entries.sortedBy { it.value.updatedAtMs }.take(map.size - MAX_ENTRIES)
                oldest.forEach { map.remove(it.key) }
            }
            _entries.value = map
            persistLocked(map)
        }
    }

    fun clear(browseId: String) {
        if (browseId !in _entries.value) return
        synchronized(this) {
            val map = _entries.value - browseId
            _entries.value = map
            persistLocked(map)
        }
    }

    private fun persistLocked(map: Map<String, CollectionResumeEntry>) {
        val file = storageFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(map))
        }
    }
}
