package com.music.openchord.desktop.platform

import com.music.bitchord.data.model.Song
import com.music.openchord.desktop.DesktopAppInfo
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
private data class DesktopDayStats(
    var ms: Long = 0L,
    var plays: Int = 0,
)

@Serializable
private data class DesktopTrackEntry(
    val id: String,
    val title: String = "",
    val artist: String = "",
    var album: String? = null,
    var albumId: String? = null,
    var artistId: String? = null,
    var art: String? = null,
    var ms: Long = 0L,
    var plays: Int = 0,
    var last: Long = 0L,
    var days: MutableMap<String, DesktopDayStats> = mutableMapOf(),
)

@Serializable
private data class DesktopNameEntry(
    val name: String = "",
    val sub: String? = null,
    var art: String? = null,
    var id: String? = null,
    var ms: Long = 0L,
    var plays: Int = 0,
    val key: String? = null,
    var days: MutableMap<String, DesktopDayStats> = mutableMapOf(),
)

@Serializable
private data class DesktopStoredBucket(
    val version: Int = 1,
    val month: String,
    val tracks: List<DesktopTrackEntry> = emptyList(),
    val artists: List<DesktopNameEntry> = emptyList(),
    val albums: List<DesktopNameEntry> = emptyList(),
    val hours: List<Long> = List(24) { 0L },
    val days: Map<Int, Long> = emptyMap(),
    val trackDays: Map<String, DesktopDayStats>? = null,
    val artistDays: Map<String, DesktopDayStats>? = null,
    val albumDays: Map<String, DesktopDayStats>? = null,
)

/**
 * File-backed monthly listening stats store compatible with Android's `ListeningStats`
 * `StoredBucket` JSON schema (`YYYY-MM.json`), supporting lossless raw JSON import/export.
 */
class DesktopListeningStats(private val dir: Path) {
    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun months(): List<YearMonth> = synchronized(lock) { monthsLocked() }

    fun recordPlay(
        song: Song,
        playedMs: Long,
        countsAsPlay: Boolean = true,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        if (playedMs <= 0L && !countsAsPlay) return
        if (song.videoId.isBlank()) return

        val at = Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault())
        val monthKey = YearMonth.from(at).toString()
        val dayKey = "%04d-%02d-%02d".format(Locale.ROOT, at.year, at.monthValue, at.dayOfMonth)

        synchronized(lock) {
            val file = dir.resolve("$monthKey.json")
            val existingRawObj = readRawObjectLocked(file)
            val existing = existingRawObj?.let { raw ->
                runCatching { json.decodeFromJsonElement(DesktopStoredBucket.serializer(), raw) }.getOrNull()
            } ?: DesktopStoredBucket(month = monthKey)

            val tracks = existing.tracks.associateByTo(LinkedHashMap()) { it.id }
            val track = tracks.getOrPut(song.videoId) {
                DesktopTrackEntry(
                    id = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    album = song.albumName,
                    albumId = song.albumId,
                    artistId = song.artistId,
                    art = song.thumbnailUrl,
                )
            }
            track.ms += playedMs
            track.last = maxOf(track.last, timestampMs)
            if (track.album == null) track.album = song.albumName
            if (track.albumId == null) track.albumId = song.albumId
            if (track.artistId == null) track.artistId = song.artistId
            if (track.art == null) track.art = song.thumbnailUrl
            if (countsAsPlay) track.plays++
            track.days.getOrPut(dayKey) { DesktopDayStats() }.also { d ->
                d.ms += playedMs
                if (countsAsPlay) d.plays++
            }

            val trackDays = (existing.trackDays ?: emptyMap()).toMutableMap()
            trackDays.getOrPut(dayKey) { DesktopDayStats() }.also { d ->
                d.ms += playedMs
                if (countsAsPlay) d.plays++
            }

            val artists = existing.artists.associateByTo(LinkedHashMap()) {
                (primaryArtist(it.name) ?: it.name).lowercase(Locale.ROOT)
            }
            val artistDays = (existing.artistDays ?: emptyMap()).toMutableMap()
            primaryArtist(song.artist)?.let { leadName ->
                val artistKey = leadName.lowercase(Locale.ROOT)
                val artist = artists.getOrPut(artistKey) {
                    DesktopNameEntry(name = leadName, art = song.thumbnailUrl, key = artistKey)
                }
                artist.ms += playedMs
                if (countsAsPlay) artist.plays++
                if (artist.id == null) artist.id = song.artistId
                artist.days.getOrPut(dayKey) { DesktopDayStats() }.also { d ->
                    d.ms += playedMs
                    if (countsAsPlay) d.plays++
                }
                artistDays.getOrPut(dayKey) { DesktopDayStats() }.also { d ->
                    d.ms += playedMs
                    if (countsAsPlay) d.plays++
                }
            }

            val albums = existing.albums.associateByTo(LinkedHashMap()) {
                albumKey(it.id, it.name, it.sub.orEmpty())
            }
            val albumDays = (existing.albumDays ?: emptyMap()).toMutableMap()
            song.albumName?.trim()?.takeIf { it.isNotEmpty() }?.let { albumTitle ->
                val aKey = albumKey(song.albumId, albumTitle, song.artist)
                val album = albums.getOrPut(aKey) {
                    DesktopNameEntry(name = albumTitle, sub = song.artist, art = song.thumbnailUrl, key = aKey)
                }
                album.ms += playedMs
                if (countsAsPlay) album.plays++
                if (album.id == null) album.id = song.albumId
                album.days.getOrPut(dayKey) { DesktopDayStats() }.also { d ->
                    d.ms += playedMs
                    if (countsAsPlay) d.plays++
                }
                albumDays.getOrPut(dayKey) { DesktopDayStats() }.also { d ->
                    d.ms += playedMs
                    if (countsAsPlay) d.plays++
                }
            }

            val hours = LongArray(24) { existing.hours.getOrElse(it) { 0L } }
            hours[at.hour] += playedMs
            val days = existing.days.toMutableMap()
            val dayOfMonth = at.dayOfMonth
            days[dayOfMonth] = (days[dayOfMonth] ?: 0L) + playedMs

            val updatedBucket = DesktopStoredBucket(
                version = existing.version,
                month = monthKey,
                tracks = tracks.values.toList(),
                artists = artists.values.toList(),
                albums = albums.values.toList(),
                hours = hours.toList(),
                days = days,
                trackDays = trackDays,
                artistDays = artistDays,
                albumDays = albumDays,
            )

            val updatedObj = json.encodeToJsonElement(DesktopStoredBucket.serializer(), updatedBucket).jsonObject
            val mergedObj = if (existingRawObj != null) {
                JsonObject(existingRawObj + updatedObj)
            } else {
                updatedObj
            }
            writeTextAtomically(file, json.encodeToString(JsonObject.serializer(), mergedObj))
        }
    }

    /** Returns every stored month bucket as raw [JsonElement]s, preserving unknown fields verbatim. */
    fun exportAllRaw(): List<JsonElement> = synchronized(lock) {
        monthsLocked().mapNotNull { month ->
            val file = dir.resolve("$month.json")
            readRawElementLocked(file)
        }
    }

    /** Replaces all stored month buckets with [buckets], writing each JSON tree verbatim. */
    fun importAllRaw(buckets: List<JsonElement>) {
        val validBuckets = buckets.mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val monthStr = obj["month"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val month = runCatching { YearMonth.parse(monthStr).toString() }.getOrNull() ?: return@mapNotNull null
            month to element
        }

        synchronized(lock) {
            if (Files.isDirectory(dir)) {
                Files.list(dir).use { stream ->
                    stream.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".json") }
                        .forEach { runCatching { Files.deleteIfExists(it) } }
                }
            }
            Files.createDirectories(dir)
            for ((monthKey, element) in validBuckets) {
                writeTextAtomically(dir.resolve("$monthKey.json"), json.encodeToString(JsonElement.serializer(), element))
            }
        }
    }

    private fun monthsLocked(): List<YearMonth> {
        if (!Files.isDirectory(dir)) return emptyList()
        return Files.list(dir).use { stream ->
            stream.filter { Files.isRegularFile(it) }
                .map { it.fileName.toString() }
                .filter { it.endsWith(".json") }
                .map { it.removeSuffix(".json") }
                .toList()
        }.mapNotNull { runCatching { YearMonth.parse(it) }.getOrNull() }
            .sorted()
    }

    private fun readRawElementLocked(file: Path): JsonElement? {
        if (!Files.isRegularFile(file)) return null
        val text = runCatching { Files.readString(file) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { json.parseToJsonElement(text) }.getOrNull()
    }

    private fun readRawObjectLocked(file: Path): JsonObject? =
        readRawElementLocked(file)?.let { runCatching { it.jsonObject }.getOrNull() }

    private fun primaryArtist(credit: String): String? =
        credit.split(CREDIT_SEPARATORS)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun albumKey(albumId: String?, name: String, artist: String): String =
        albumId?.takeIf { it.isNotBlank() }
            ?: (name.lowercase(Locale.ROOT) + ALBUM_KEY_SEPARATOR + artist.lowercase(Locale.ROOT))

    companion object {
        private val CREDIT_SEPARATORS = Regex(
            """\s*,\s*|\s+&\s+|\s+x\s+|\s+feat\.?\s+|\s+ft\.?\s+|\s+featuring\s+""",
            RegexOption.IGNORE_CASE,
        )
        private val ALBUM_KEY_SEPARATOR = Char(31).toString()
    }
}

data class DesktopBackupSummary(
    val months: Int,
    val settings: Int,
    val from: String,
    val at: String,
)

@Serializable
data class DesktopBackupFile(
    val app: String = DesktopBackup.APP_TAG,
    val version: Int = DesktopBackup.SCHEMA_VERSION,
    val versionName: String = "",
    val exportedAt: String = "",
    val settings: Map<String, StoredPrefValue> = emptyMap(),
    val listening: List<JsonElement> = emptyList(),
)

/**
 * Android-compatible OpenChord backup export/import (`app = "bitchord"`, `version = 1`).
 *
 * Preserves unrecognized Android preferences and listening bucket fields losslessly.
 */
object DesktopBackup {
    const val APP_TAG = "bitchord"
    const val SCHEMA_VERSION = 1

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun suggestedName(): String =
        "openchord-backup-${dateFormatter.format(Instant.now().atZone(ZoneId.systemDefault()))}.json"

    fun exportTo(
        file: Path,
        settings: DesktopSettingsStore,
        stats: DesktopListeningStats,
    ): Int {
        val buckets = stats.exportAllRaw()
        val payload = DesktopBackupFile(
            app = APP_TAG,
            version = SCHEMA_VERSION,
            versionName = DesktopAppInfo.versionName(),
            exportedAt = Instant.now().toString(),
            settings = settings.exportPrefs(),
            listening = buckets,
        )
        writeTextAtomically(file, json.encodeToString(DesktopBackupFile.serializer(), payload))
        return buckets.size
    }

    fun importFrom(
        file: Path,
        settings: DesktopSettingsStore,
        stats: DesktopListeningStats,
    ): DesktopBackupSummary {
        val raw = Files.readString(file)
        val backup = runCatching { json.decodeFromString(DesktopBackupFile.serializer(), raw) }
            .getOrElse { throw IllegalArgumentException("That doesn't look like an OpenChord backup", it) }

        require(backup.app == APP_TAG) { "That backup is from another app" }
        require(backup.version <= SCHEMA_VERSION) {
            "That backup was written by a newer version of OpenChord"
        }

        stats.importAllRaw(backup.listening)
        settings.importPrefs(backup.settings)
        return DesktopBackupSummary(
            months = backup.listening.size,
            settings = backup.settings.size,
            from = backup.versionName,
            at = backup.exportedAt,
        )
    }
}
