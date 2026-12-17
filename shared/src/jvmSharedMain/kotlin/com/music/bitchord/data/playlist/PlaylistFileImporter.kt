package com.music.bitchord.data.playlist

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs

enum class PlaylistImportFormat(val displayName: String, val extensions: List<String>) {
    CSV("CSV", listOf("csv")),
    TSV("TSV", listOf("tsv")),
    M3U("M3U / M3U8", listOf("m3u", "m3u8")),
    PLS("PLS", listOf("pls")),
    XSPF("XSPF", listOf("xspf")),
    JSON("JSON", listOf("json")),
    TXT("Text", listOf("txt")),
}

data class ImportedTrack(
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationSec: Int? = null,
    val videoIdHint: String? = null,
)

data class ParsedPlaylist(
    val title: String,
    val format: PlaylistImportFormat,
    val tracks: List<ImportedTrack>,
)

object PlaylistFileImporter {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private const val DEFAULT_PLAYLIST_TITLE = "Imported Playlist"
    private val YOUTUBE_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")

    private val KNOWN_LANGUAGES = listOf(
        "Tamil", "Telugu", "Kannada", "Malayalam", "Hindi",
        "English", "Punjabi", "Marathi", "Bengali", "Bhojpuri", "Gujarati",
    )

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma",
        "alac", "aiff", "webm", "mp4", "mkv", "ape", "wv", "dsf",
    )

    private val KNOWN_CSV_HEADERS = setOf(
        "title", "track", "trackname", "track name", "track title", "song", "songname", "song name",
        "song title", "name", "video title",
        "artist", "artists", "artistname", "artist name", "artist names", "artist name(s)",
        "track artist", "creator", "performer", "channel", "channel title", "uploader",
        "album", "albumname", "album name", "release", "release name", "collection",
        "duration", "duration ms", "duration (ms)", "track duration (ms)", "durationms",
        "duration sec", "duration (sec)", "duration (s)", "durationsec", "length", "length (ms)",
        "length (s)", "seconds", "sec", "time", "ms",
        "isrc", "videoid", "video id", "youtube id", "url", "uri", "link",
        "video url", "track url", "youtube url", "track uri", "spotify id", "spotify - id",
    )

    // Packaging / featuring patterns stripped on Pass 2 retry and deeper search.
    private val BRACKET_NOISE_REGEX = Regex(
        """[(\[](?:feat\.?|ft\.?|featuring|with|part\.?|official\s+(?:music\s+)?video|official\s+audio|official\s+lyric(?:al|s)?\s+video|lyric(?:al|s)?\s+video|lyrics?|audio|video|visualizer|remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s+remaster(?:ed)?|hd|hq|4k|explicit|clean|bonus\s+track|deluxe(?:\s+edition)?|from\s+[^)\]]+|single\s+version|album\s+version|radio\s+edit|original\s+mix)[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_FEAT_REGEX = Regex(
        """\s+(?:feat\.?|ft\.?|featuring)\s+.*$""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_DASH_PACKAGING_REGEX = Regex(
        """\s+[-–—|]\s+(?:official\s+(?:music\s+)?(?:video|audio)|lyrics?|lyric\s+video|remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s+remaster(?:ed)?|single\s+version|album\s+version|radio\s+edit|hd|hq|4k).*$""",
        RegexOption.IGNORE_CASE,
    )
    private val EXTRA_PUNCTUATION_REGEX = Regex("""[•|]+|\s{2,}""")
    private val TRACK_NUMBER_PREFIX_REGEX = Regex("""^\s*(?:\[\d{1,3}\]|\d{1,2}(?:[.)]\s*|\s*[-–—]\s+)|[-–—*•]\s+)""")
    private val DASH_SPLIT_REGEX = Regex("""\s+[-–—]\s+""")
    private val BY_SPLIT_REGEX = Regex("""^(.+?)\s+by\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val NON_ARTIST_BY_TAILS = setOf(
        "me", "myself", "you", "now", "heart", "faith", "grace", "chance",
        "mistake", "design", "night", "day", "far", "side", "hand", "sight",
    )
    private val UNREQUESTED_TAKE_WORDS = setOf(
        "karaoke", "instrumental", "acapella", "acappella", "backing", "stems",
        "nightcore", "8d", "cover",
    )

    // ── Public API: Parsing ─────────────────────────────────────────────────

    fun parse(content: String, fileName: String? = null): ParsedPlaylist {
        val cleaned = content
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val fallbackTitle = titleFromFileName(fileName) ?: DEFAULT_PLAYLIST_TITLE
        val format = detectFormat(cleaned, fileName)

        if (cleaned.isBlank()) {
            return ParsedPlaylist(title = fallbackTitle, format = format, tracks = emptyList())
        }

        return when (format) {
            PlaylistImportFormat.CSV -> parseDelimited(cleaned, fallbackTitle, PlaylistImportFormat.CSV, preferTab = false)
            PlaylistImportFormat.TSV -> parseDelimited(cleaned, fallbackTitle, PlaylistImportFormat.TSV, preferTab = true)
            PlaylistImportFormat.M3U -> parseM3u(cleaned, fallbackTitle)
            PlaylistImportFormat.PLS -> parsePls(cleaned, fallbackTitle)
            PlaylistImportFormat.XSPF -> parseXspf(cleaned, fallbackTitle)
            PlaylistImportFormat.JSON -> parseJson(cleaned, fallbackTitle)
            PlaylistImportFormat.TXT -> parseTxt(cleaned, fallbackTitle)
        }
    }

    internal fun detectFormat(content: String, fileName: String?): PlaylistImportFormat {
        val ext = fileName
            ?.substringAfterLast('/', fileName)
            ?.substringAfterLast('\\')
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() }

        when (ext) {
            "csv" -> return PlaylistImportFormat.CSV
            "tsv" -> return PlaylistImportFormat.TSV
            "m3u", "m3u8" -> return PlaylistImportFormat.M3U
            "pls" -> return PlaylistImportFormat.PLS
            "xspf" -> return PlaylistImportFormat.XSPF
            "json" -> return PlaylistImportFormat.JSON
            "txt" -> return PlaylistImportFormat.TXT
        }

        val trimmed = content.trimStart()
        val lowerHead = trimmed.take(512).lowercase(Locale.ROOT)
        if (lowerHead.startsWith("[playlist]") ||
            Regex("""(?im)^(?:file|title)1\s*=""").containsMatchIn(trimmed.take(1024))
        ) {
            return PlaylistImportFormat.PLS
        }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return PlaylistImportFormat.JSON
        }
        if (lowerHead.startsWith("<?xml") ||
            lowerHead.startsWith("<playlist") ||
            lowerHead.contains("<tracklist")
        ) {
            return PlaylistImportFormat.XSPF
        }
        if (trimmed.startsWith("#EXTM3U", ignoreCase = true) ||
            Regex("""(?im)^#(?:EXTINF|PLAYLIST)\s*:""").containsMatchIn(trimmed.take(2048))
        ) {
            return PlaylistImportFormat.M3U
        }

        val sampleLines = content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(5)
            .toList()

        if (sampleLines.isNotEmpty()) {
            val firstLine = sampleLines.first()
            if (countUnquoted(firstLine, '\t') >= 1) {
                val tsvCols = parseCsvRowFields(firstLine, '\t')
                if (tsvCols.any { normalizeHeader(it) in KNOWN_CSV_HEADERS } ||
                    sampleLines.all { countUnquoted(it, '\t') == countUnquoted(firstLine, '\t') }
                ) {
                    return PlaylistImportFormat.TSV
                }
            }
            for (sep in listOf(',', ';')) {
                val cols = parseCsvRowFields(firstLine, sep)
                if (cols.size >= 2) {
                    val hasKnownHeader = cols.any { normalizeHeader(it) in KNOWN_CSV_HEADERS }
                    if (hasKnownHeader) return PlaylistImportFormat.CSV
                    if (sampleLines.size >= 2) {
                        val allSameCols = sampleLines.all { parseCsvRowFields(it, sep).size == cols.size }
                        val looksQuoted = firstLine.contains('"')
                        val looksLikeArtistDashTitle = sampleLines.any { DASH_SPLIT_REGEX.containsMatchIn(it) }
                        if (allSameCols && (cols.size >= 3 || looksQuoted || !looksLikeArtistDashTitle)) {
                            return PlaylistImportFormat.CSV
                        }
                    }
                }
            }
        }

        return PlaylistImportFormat.TXT
    }

    // ── CSV / TSV ───────────────────────────────────────────────────────────

    private fun parseDelimited(
        content: String,
        fallbackTitle: String,
        format: PlaylistImportFormat,
        preferTab: Boolean,
    ): ParsedPlaylist {
        val delimiter = detectDelimiter(content, preferTab)
        val rows = parseRfc4180Rows(content, delimiter)
            .filter { row -> row.any { it.isNotBlank() } }

        if (rows.isEmpty()) {
            return ParsedPlaylist(title = fallbackTitle, format = format, tracks = emptyList())
        }

        val headerRow = rows.first()
        val columnMap = mapCsvColumns(headerRow)
        val hasHeader = columnMap.hasAnyKnownColumn

        val dataRows = if (hasHeader) rows.drop(1) else rows
        val tracks = mutableListOf<ImportedTrack>()

        for (row in dataRows) {
            if (row.all { it.isBlank() }) continue
            val track = if (hasHeader) {
                extractTrackFromMappedRow(row, columnMap)
            } else {
                extractTrackFromHeaderlessRow(row)
            }
            if (track != null) tracks += track
        }

        return ParsedPlaylist(title = fallbackTitle, format = format, tracks = tracks)
    }

    private fun detectDelimiter(content: String, preferTab: Boolean): Char {
        val firstLine = content.lineSequence().firstOrNull { it.isNotBlank() } ?: return if (preferTab) '\t' else ','
        val tabCount = countUnquoted(firstLine, '\t')
        val commaCount = countUnquoted(firstLine, ',')
        val semiCount = countUnquoted(firstLine, ';')
        if (preferTab && tabCount > 0) return '\t'
        return when {
            tabCount > commaCount && tabCount > semiCount -> '\t'
            semiCount > commaCount && semiCount > tabCount -> ';'
            commaCount > 0 -> ','
            semiCount > 0 -> ';'
            tabCount > 0 -> '\t'
            else -> if (preferTab) '\t' else ','
        }
    }

    private fun countUnquoted(line: String, target: Char): Int {
        var inQuotes = false
        var count = 0
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    i += 2
                    continue
                }
                inQuotes = !inQuotes
            } else if (!inQuotes && c == target) {
                count++
            }
            i++
        }
        return count
    }

    private fun parseCsvRowFields(line: String, delimiter: Char): List<String> =
        parseRfc4180Rows(line, delimiter).firstOrNull().orEmpty()

    private fun parseRfc4180Rows(content: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < content.length) {
            val c = content[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length && content[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(field.toString().trim())
                        field.setLength(0)
                    }
                    '\n' -> {
                        currentRow.add(field.toString().trim())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString().trim())
            rows.add(currentRow)
        }
        return rows
    }

    private data class CsvColumnMap(
        val titleIdx: Int = -1,
        val artistIdx: Int = -1,
        val albumIdx: Int = -1,
        val durationMsIdx: Int = -1,
        val durationSecIdx: Int = -1,
        val durationAutoIdx: Int = -1,
        val videoIdIdx: Int = -1,
        val urlIdx: Int = -1,
        val isrcIdx: Int = -1,
    ) {
        val hasAnyKnownColumn: Boolean
            get() = titleIdx >= 0 || artistIdx >= 0 || albumIdx >= 0 ||
                durationMsIdx >= 0 || durationSecIdx >= 0 || durationAutoIdx >= 0 ||
                videoIdIdx >= 0 || urlIdx >= 0 || isrcIdx >= 0
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim()
            .removePrefix("\uFEFF")
            .lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")

    private fun mapCsvColumns(headerRow: List<String>): CsvColumnMap {
        var titleIdx = -1
        var artistIdx = -1
        var albumIdx = -1
        var durationMsIdx = -1
        var durationSecIdx = -1
        var durationAutoIdx = -1
        var videoIdIdx = -1
        var urlIdx = -1
        var isrcIdx = -1

        headerRow.forEachIndexed { idx, raw ->
            val h = normalizeHeader(raw)
            when (h) {
                "title", "track name", "trackname", "track title", "song name", "songname",
                "song title", "song", "track", "name", "video title" ->
                    if (titleIdx < 0) titleIdx = idx

                "artist name(s)", "artist names", "artist name", "artistname", "artists",
                "artist", "track artist", "creator", "performer", "channel title", "channel", "uploader" ->
                    if (artistIdx < 0) artistIdx = idx

                "album name", "albumname", "album", "release name", "release", "collection" ->
                    if (albumIdx < 0) albumIdx = idx

                "track duration (ms)", "duration (ms)", "duration ms", "durationms", "length (ms)", "ms" ->
                    if (durationMsIdx < 0) durationMsIdx = idx

                "duration (sec)", "duration sec", "durationsec", "duration (s)", "length (s)", "seconds", "sec" ->
                    if (durationSecIdx < 0) durationSecIdx = idx

                "duration", "length", "time", "track length" ->
                    if (durationAutoIdx < 0) durationAutoIdx = idx

                "video id", "videoid", "youtube id" ->
                    if (videoIdIdx < 0) videoIdIdx = idx

                "url", "link", "video url", "track url", "youtube url", "uri", "track uri" ->
                    if (urlIdx < 0) urlIdx = idx

                "isrc" ->
                    if (isrcIdx < 0) isrcIdx = idx
            }
        }
        return CsvColumnMap(
            titleIdx = titleIdx,
            artistIdx = artistIdx,
            albumIdx = albumIdx,
            durationMsIdx = durationMsIdx,
            durationSecIdx = durationSecIdx,
            durationAutoIdx = durationAutoIdx,
            videoIdIdx = videoIdIdx,
            urlIdx = urlIdx,
            isrcIdx = isrcIdx,
        )
    }

    private fun extractTrackFromMappedRow(row: List<String>, cols: CsvColumnMap): ImportedTrack? {
        fun cell(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""

        val rawTitle = cell(cols.titleIdx)
        val rawArtist = cell(cols.artistIdx)
        val album = cell(cols.albumIdx).takeIf { it.isNotBlank() }

        val durationSec = parseDurationField(cell(cols.durationMsIdx), unitHint = DurationUnit.MS)
            ?: parseDurationField(cell(cols.durationSecIdx), unitHint = DurationUnit.SEC)
            ?: parseDurationField(cell(cols.durationAutoIdx), unitHint = DurationUnit.AUTO)

        val rawVideoId = cell(cols.videoIdIdx)
        val rawUrl = cell(cols.urlIdx)
        val videoIdHint = extractYouTubeVideoId(rawVideoId)
            ?: extractYouTubeVideoId(rawUrl)
            ?: YOUTUBE_ID_REGEX.takeIf { rawVideoId.isNotBlank() && it.matches(rawVideoId) }?.let { rawVideoId }

        val title = rawTitle.ifBlank {
            if (videoIdHint != null) "YouTube Track ($videoIdHint)" else return null
        }

        return ImportedTrack(
            title = title,
            artist = rawArtist,
            album = album,
            durationSec = durationSec,
            videoIdHint = videoIdHint,
        )
    }

    private fun extractTrackFromHeaderlessRow(row: List<String>): ImportedTrack? {
        if (row.size == 1) {
            return parseTxtLine(row[0])
        }
        val first = row[0].trim()
        val second = row.getOrNull(1)?.trim().orEmpty()
        val third = row.getOrNull(2)?.trim().orEmpty()

        val videoId = row.firstNotNullOfOrNull { extractYouTubeVideoId(it) }
        val secondDur = parseDurationField(second, DurationUnit.AUTO)
        val thirdDur = parseDurationField(third, DurationUnit.AUTO)

        val title = first.ifBlank {
            if (videoId != null) "YouTube Track ($videoId)" else return null
        }
        val artist = if (secondDur == null && extractYouTubeVideoId(second) == null) second else ""
        val album = if (thirdDur == null && extractYouTubeVideoId(third) == null && third.isNotBlank()) third else null
        val durationSec = secondDur ?: thirdDur

        return ImportedTrack(
            title = title,
            artist = artist,
            album = album,
            durationSec = durationSec,
            videoIdHint = videoId,
        )
    }

    // ── M3U / M3U8 ──────────────────────────────────────────────────────────

    private fun parseM3u(content: String, fallbackTitle: String): ParsedPlaylist {
        var playlistTitle = fallbackTitle
        val tracks = mutableListOf<ImportedTrack>()

        var pendingTitle: String? = null
        var pendingArtist = ""
        var pendingAlbum: String? = null
        var pendingDurationSec: Int? = null

        fun flushPending(location: String?) {
            val videoIdHint = location?.let(::extractYouTubeVideoId)
            val fromPath = location?.takeIf { videoIdHint == null }?.let(::extractTrackFromPathOrUrl)

            val resolvedTitle: String
            val resolvedArtist: String
            if (!pendingTitle.isNullOrBlank()) {
                resolvedTitle = pendingTitle!!
                resolvedArtist = pendingArtist
            } else if (fromPath != null) {
                resolvedTitle = fromPath.first
                resolvedArtist = fromPath.second
            } else if (videoIdHint != null) {
                resolvedTitle = "YouTube Track ($videoIdHint)"
                resolvedArtist = ""
            } else {
                pendingTitle = null
                pendingArtist = ""
                pendingAlbum = null
                pendingDurationSec = null
                return
            }

            tracks += ImportedTrack(
                title = resolvedTitle,
                artist = resolvedArtist,
                album = pendingAlbum,
                durationSec = pendingDurationSec,
                videoIdHint = videoIdHint,
            )
            pendingTitle = null
            pendingArtist = ""
            pendingAlbum = null
            pendingDurationSec = null
        }

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#")) {
                when {
                    line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                        val name = line.substringAfter(':').trim()
                        if (name.isNotBlank()) playlistTitle = name
                    }
                    line.startsWith("#EXTALB:", ignoreCase = true) -> {
                        pendingAlbum = line.substringAfter(':').trim().takeIf { it.isNotBlank() }
                    }
                    line.startsWith("#EXTART:", ignoreCase = true) -> {
                        pendingArtist = line.substringAfter(':').trim()
                    }
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        // If a previous #EXTINF had no location line, flush it first
                        if (pendingTitle != null) flushPending(null)
                        val body = line.substringAfter(':')
                        val commaIdx = body.indexOf(',')
                        if (commaIdx >= 0) {
                            val durToken = body.substring(0, commaIdx).trim().substringBefore(' ')
                            pendingDurationSec = durToken.toIntOrNull()?.takeIf { it > 0 }
                            val display = body.substring(commaIdx + 1).trim()
                            val (artist, title) = splitArtistAndTitle(display)
                            pendingTitle = title
                            if (artist.isNotBlank()) pendingArtist = artist
                        } else {
                            pendingDurationSec = body.trim().toIntOrNull()?.takeIf { it > 0 }
                        }
                    }
                }
            } else {
                flushPending(line)
            }
        }

        if (pendingTitle != null) {
            flushPending(null)
        }

        return ParsedPlaylist(
            title = playlistTitle,
            format = PlaylistImportFormat.M3U,
            tracks = tracks,
        )
    }

    // ── PLS ─────────────────────────────────────────────────────────────────

    private data class PlsEntry(
        var file: String? = null,
        var title: String? = null,
        var lengthSec: Int? = null,
    )

    private fun parsePls(content: String, fallbackTitle: String): ParsedPlaylist {
        val entries = linkedMapOf<Int, PlsEntry>()
        var playlistTitle = fallbackTitle
        val keyRegex = Regex("""^(file|title|length)(\d+)\s*=\s*(.*)$""", RegexOption.IGNORE_CASE)

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("[") || line.startsWith("#") || line.startsWith(";")) continue

            val match = keyRegex.matchEntire(line)
            if (match != null) {
                val key = match.groupValues[1].lowercase(Locale.ROOT)
                val index = match.groupValues[2].toIntOrNull() ?: continue
                val value = match.groupValues[3].trim()
                val entry = entries.getOrPut(index) { PlsEntry() }
                when (key) {
                    "file" -> entry.file = value
                    "title" -> entry.title = value
                    "length" -> entry.lengthSec = value.toIntOrNull()?.takeIf { it > 0 }
                }
            } else if (line.startsWith("PlaylistName=", ignoreCase = true) ||
                line.startsWith("X-GNOME-Title=", ignoreCase = true)
            ) {
                val name = line.substringAfter('=').trim()
                if (name.isNotBlank()) playlistTitle = name
            }
        }

        val tracks = entries.entries
            .sortedBy { it.key }
            .mapNotNull { (_, entry) ->
                val file = entry.file?.takeIf { it.isNotBlank() }
                val videoIdHint = file?.let(::extractYouTubeVideoId)
                val rawTitle = entry.title?.takeIf { it.isNotBlank() }
                val (artist, title) = when {
                    rawTitle != null -> splitArtistAndTitle(rawTitle)
                    file != null && videoIdHint == null -> {
                        val fallback = extractTrackFromPathOrUrl(file) ?: return@mapNotNull null
                        fallback.second to fallback.first
                    }
                    videoIdHint != null -> "" to "YouTube Track ($videoIdHint)"
                    else -> return@mapNotNull null
                }
                if (title.isBlank()) return@mapNotNull null
                ImportedTrack(
                    title = title,
                    artist = artist,
                    durationSec = entry.lengthSec,
                    videoIdHint = videoIdHint,
                )
            }

        return ParsedPlaylist(
            title = playlistTitle,
            format = PlaylistImportFormat.PLS,
            tracks = tracks,
        )
    }

    // ── XSPF ────────────────────────────────────────────────────────────────

    private fun parseXspf(content: String, fallbackTitle: String): ParsedPlaylist {
        val doc = runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
                isXIncludeAware = false
                isExpandEntityReferences = false
            }
            factory.newDocumentBuilder().parse(InputSource(StringReader(content)))
        }.getOrNull() ?: return ParsedPlaylist(
            title = fallbackTitle,
            format = PlaylistImportFormat.XSPF,
            tracks = emptyList(),
        )

        val root = doc.documentElement ?: return ParsedPlaylist(
            title = fallbackTitle,
            format = PlaylistImportFormat.XSPF,
            tracks = emptyList(),
        )

        val playlistTitle = directChildText(root, "title") ?: fallbackTitle
        val trackListEl = directChildElements(root, "tracklist").firstOrNull()
        val trackNodes = if (trackListEl != null) {
            directChildElements(trackListEl, "track")
        } else {
            emptyList()
        }

        val tracks = mutableListOf<ImportedTrack>()
        for (trackEl in trackNodes) {
            val rawTitle = directChildText(trackEl, "title").orEmpty()
            val artist = directChildText(trackEl, "creator").orEmpty()
            val album = directChildText(trackEl, "album")?.takeIf { it.isNotBlank() }
            val durationMs = directChildText(trackEl, "duration")?.toLongOrNull()
            val durationSec = durationMs?.takeIf { it > 0 }?.let { (it / 1000L).toInt().coerceAtLeast(1) }
            val location = directChildText(trackEl, "location")
            val videoIdHint = location?.let(::extractYouTubeVideoId)

            val (resolvedTitle, resolvedArtist) = when {
                rawTitle.isNotBlank() -> rawTitle to artist
                location != null && videoIdHint == null -> {
                    val pathInfo = extractTrackFromPathOrUrl(location)
                    if (pathInfo != null) {
                        pathInfo.first to artist.ifBlank { pathInfo.second }
                    } else {
                        "" to artist
                    }
                }
                videoIdHint != null -> "YouTube Track ($videoIdHint)" to artist
                else -> "" to artist
            }

            if (resolvedTitle.isNotBlank()) {
                tracks += ImportedTrack(
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    album = album,
                    durationSec = durationSec,
                    videoIdHint = videoIdHint,
                )
            }
        }

        return ParsedPlaylist(
            title = playlistTitle,
            format = PlaylistImportFormat.XSPF,
            tracks = tracks,
        )
    }

    private fun elementLocalName(el: Element): String =
        (el.localName ?: el.tagName).substringAfter(':').lowercase(Locale.ROOT)

    private fun directChildElements(parent: Element, localNameLower: String): List<Element> {
        val result = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                val el = node as Element
                if (elementLocalName(el) == localNameLower) {
                    result += el
                }
            }
        }
        return result
    }

    private fun directChildText(parent: Element, localNameLower: String): String? =
        directChildElements(parent, localNameLower)
            .firstOrNull()
            ?.textContent
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    // ── JSON ────────────────────────────────────────────────────────────────

    private fun parseJson(content: String, fallbackTitle: String): ParsedPlaylist {
        val root = runCatching { json.parseToJsonElement(content) }.getOrNull()
            ?: return ParsedPlaylist(title = fallbackTitle, format = PlaylistImportFormat.JSON, tracks = emptyList())

        var playlistTitle = fallbackTitle
        val arrayElement: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                playlistTitle = root.stringField("name", "title", "playlistName", "playlist_name")
                    ?: fallbackTitle
                root.arrayField("tracks", "songs", "items", "trackList", "playlist", "data")
                    ?: JsonArray(emptyList())
            }
            else -> JsonArray(emptyList())
        }

        val tracks = arrayElement.mapNotNull { element -> parseJsonTrack(element) }
        return ParsedPlaylist(
            title = playlistTitle,
            format = PlaylistImportFormat.JSON,
            tracks = tracks,
        )
    }

    private fun parseJsonTrack(element: JsonElement): ImportedTrack? {
        if (element is JsonPrimitive && element.isString) {
            return parseTxtLine(element.content)
        }
        if (element !is JsonObject) return null

        // Unwrap nested Spotify/Soundiiz/TuneMyMusic wrapper objects like {"track": {...}}
        val obj = (element["track"] as? JsonObject)
            ?: (element["song"] as? JsonObject)
            ?: element

        val rawTitle = obj.stringField(
            "title", "name", "trackName", "track_name", "songName", "song_name", "track", "song",
        ).orEmpty()

        val artist = extractJsonArtist(obj)
        val album = extractJsonAlbum(obj)
        val durationSec = extractJsonDuration(obj)

        val rawVideoId = obj.stringField("videoId", "video_id", "youtubeId", "youtube_id")
        val rawUrl = obj.stringField("url", "link", "location", "youtubeUrl", "youtube_url", "uri")
        val videoIdHint = rawVideoId?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            ?: rawVideoId?.let(::extractYouTubeVideoId)
            ?: rawUrl?.let(::extractYouTubeVideoId)

        val title = rawTitle.ifBlank {
            if (videoIdHint != null) "YouTube Track ($videoIdHint)" else return null
        }

        return ImportedTrack(
            title = title,
            artist = artist,
            album = album,
            durationSec = durationSec,
            videoIdHint = videoIdHint,
        )
    }

    private fun extractJsonArtist(obj: JsonObject): String {
        obj.stringField("artist", "artistName", "artist_name", "creator", "subtitle", "uploader", "channel")
            ?.let { return it }

        val artistsEl = obj["artists"] ?: return ""
        return when (artistsEl) {
            is JsonPrimitive -> artistsEl.contentOrNull?.trim().orEmpty()
            is JsonArray -> artistsEl.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    is JsonObject -> item.stringField("name", "title")
                        ?: (item["profile"] as? JsonObject)?.stringField("name")
                    else -> null
                }
            }.joinToString(", ")
            is JsonObject -> artistsEl.stringField("name", "title").orEmpty()
        }
    }

    private fun extractJsonAlbum(obj: JsonObject): String? {
        val albumEl = obj["album"] ?: obj["albumName"] ?: obj["album_name"] ?: return null
        return when (albumEl) {
            is JsonPrimitive -> albumEl.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            is JsonObject -> albumEl.stringField("name", "title")
            else -> null
        }
    }

    private fun extractJsonDuration(obj: JsonObject): Int? {
        for (key in listOf("durationSec", "duration_sec", "durationSeconds", "duration_seconds", "lengthSec")) {
            val v = (obj[key] as? JsonPrimitive)?.let { p ->
                p.intOrNull ?: p.contentOrNull?.let { parseDurationField(it, DurationUnit.SEC) }
            }
            if (v != null && v > 0) return v
        }
        for (key in listOf("durationMs", "duration_ms", "lengthMs", "durationMillis")) {
            val v = (obj[key] as? JsonPrimitive)?.longOrNull
            if (v != null && v > 0) return (v / 1000L).toInt().coerceAtLeast(1)
        }
        for (key in listOf("duration", "length", "time")) {
            val p = obj[key] as? JsonPrimitive ?: continue
            val parsed = if (p.isString) {
                parseDurationField(p.content, DurationUnit.AUTO)
            } else {
                p.longOrNull?.let { num ->
                    when {
                        num <= 0 -> null
                        num > 3600 -> (num / 1000L).toInt().coerceAtLeast(1)
                        else -> num.toInt()
                    }
                }
            }
            if (parsed != null) return parsed
        }
        return null
    }

    private fun JsonObject.stringField(vararg keys: String): String? {
        for (key in keys) {
            val primitive = this[key] as? JsonPrimitive ?: continue
            if (primitive.isString) {
                val value = primitive.content.trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun JsonObject.arrayField(vararg keys: String): JsonArray? {
        for (key in keys) {
            val arr = this[key] as? JsonArray
            if (arr != null) return arr
        }
        return null
    }

    // ── TXT ─────────────────────────────────────────────────────────────────

    private fun parseTxt(content: String, fallbackTitle: String): ParsedPlaylist {
        val tracks = content.lineSequence()
            .mapNotNull(::parseTxtLine)
            .toList()
        return ParsedPlaylist(
            title = fallbackTitle,
            format = PlaylistImportFormat.TXT,
            tracks = tracks,
        )
    }

    private fun parseTxtLine(rawLine: String): ImportedTrack? {
        var line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return null

        val ytId = extractYouTubeVideoId(line)
        if (ytId != null && (line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true))) {
            return ImportedTrack(title = "YouTube Track ($ytId)", videoIdHint = ytId)
        }

        // Strip leading numbering / bullets ("1. ", "02) ", "1 - ", "- ", "* ", "• ")
        line = TRACK_NUMBER_PREFIX_REGEX.replaceFirst(line, "").trim()
        if (line.isEmpty()) return null

        val dashMatch = DASH_SPLIT_REGEX.find(line)
        if (dashMatch != null) {
            val artist = line.substring(0, dashMatch.range.first).trim()
            val title = line.substring(dashMatch.range.last + 1).trim()
            if (title.isNotEmpty()) {
                return ImportedTrack(title = title, artist = artist)
            }
        }

        val byMatch = BY_SPLIT_REGEX.matchEntire(line)
        if (byMatch != null) {
            val title = byMatch.groupValues[1].trim()
            val artist = byMatch.groupValues[2].trim()
            val tailWords = artist.lowercase(Locale.ROOT).split(Regex("""\s+"""))
            if (title.isNotEmpty() && artist.isNotEmpty() &&
                !(tailWords.size == 1 && tailWords[0] in NON_ARTIST_BY_TAILS)
            ) {
                return ImportedTrack(title = title, artist = artist)
            }
        }

        return ImportedTrack(title = line, artist = "")
    }

    // ── Shared Parsing Helpers ──────────────────────────────────────────────

    private fun titleFromFileName(fileName: String?): String? {
        val base = fileName
            ?.substringAfterLast('/', fileName)
            ?.substringAfterLast('\\')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val dotIdx = base.lastIndexOf('.')
        val stem = if (dotIdx > 0) base.substring(0, dotIdx) else base
        return stem.trim().takeIf { it.isNotEmpty() }
    }

    private fun splitArtistAndTitle(display: String): Pair<String, String> {
        val trimmed = display.trim()
        val dash = DASH_SPLIT_REGEX.find(trimmed) ?: return "" to trimmed
        val left = trimmed.substring(0, dash.range.first).trim()
        val right = trimmed.substring(dash.range.last + 1).trim()
        return if (left.isNotEmpty() && right.isNotEmpty()) {
            left to right
        } else {
            "" to trimmed
        }
    }

    private fun extractTrackFromPathOrUrl(rawLocation: String): Pair<String, String>? {
        val cleaned = rawLocation.trim()
            .substringBefore('?')
            .substringBefore('#')
        val lastSegment = cleaned.substringAfterLast('/').substringAfterLast('\\').trim()
        if (lastSegment.isEmpty()) return null

        val decoded = runCatching {
            URLDecoder.decode(lastSegment.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(lastSegment)
        val dotIdx = decoded.lastIndexOf('.')
        val withoutExt = if (dotIdx > 0 && decoded.substring(dotIdx + 1).lowercase(Locale.ROOT) in AUDIO_EXTENSIONS) {
            decoded.substring(0, dotIdx)
        } else {
            decoded
        }.trim()

        val withoutTrackNum = TRACK_NUMBER_PREFIX_REGEX.replaceFirst(withoutExt, "").trim()
        if (withoutTrackNum.isEmpty()) return null

        val (artist, title) = splitArtistAndTitle(withoutTrackNum)
        return title to artist
    }

    internal fun extractYouTubeVideoId(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
        val pathSegments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }

        return when (host) {
            "youtu.be" -> pathSegments.firstOrNull()?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            "youtube.com", "m.youtube.com", "music.youtube.com", "youtube-nocookie.com" -> {
                val vParam = uri.rawQuery.orEmpty().split('&')
                    .firstOrNull { it.startsWith("v=") }
                    ?.substringAfter("v=")
                    ?.substringBefore('&')
                when {
                    vParam != null && YOUTUBE_ID_REGEX.matches(vParam) -> vParam
                    pathSegments.size >= 2 && pathSegments[0] in setOf("shorts", "embed", "live", "v") ->
                        pathSegments[1].takeIf { YOUTUBE_ID_REGEX.matches(it) }
                    else -> null
                }
            }
            else -> null
        }
    }

    private enum class DurationUnit { MS, SEC, AUTO }

    private fun parseDurationField(raw: String, unitHint: DurationUnit): Int? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (':' in text) {
            return TrackMatcher.secondsOf(text)
        }
        val num = text.toDoubleOrNull()?.toLong() ?: return null
        if (num <= 0L) return null
        return when (unitHint) {
            DurationUnit.MS -> (num / 1000L).toInt().coerceAtLeast(1)
            DurationUnit.SEC -> num.toInt()
            DurationUnit.AUTO -> if (num > 3600L) (num / 1000L).toInt().coerceAtLeast(1) else num.toInt()
        }
    }

    // ── Public API: Resolution, Auto-Find & Candidate Search ────────────────

    suspend fun resolveToSongs(
        tracks: List<ImportedTrack>,
        language: String? = null,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): Pair<List<Song>, List<ImportedTrack>> = resolveBatch(tracks, language, onProgress, ::resolveSingleTrack)

    suspend fun autoFindMissingTracks(
        tracks: List<ImportedTrack>,
        language: String? = null,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): Pair<List<Song>, List<ImportedTrack>> = resolveBatch(tracks, language, onProgress, ::autoFindSingleTrack)

    private suspend fun resolveBatch(
        tracks: List<ImportedTrack>,
        language: String?,
        onProgress: (completed: Int, total: Int) -> Unit,
        resolver: suspend (ImportedTrack, String?) -> Song?,
    ): Pair<List<Song>, List<ImportedTrack>> = coroutineScope {
        if (tracks.isEmpty()) return@coroutineScope Pair(emptyList(), emptyList())
        val total = tracks.size
        val completedCount = AtomicInteger(0)
        val semaphore = Semaphore(4)
        val cleanLang = cleanLanguage(language)

        val deferredResults = tracks.map { track ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val matched = resolver(track, cleanLang)
                    onProgress(completedCount.incrementAndGet(), total)
                    if (matched != null) Pair(matched, null) else Pair(null, track)
                }
            }
        }

        val results = deferredResults.awaitAll()
        Pair(results.mapNotNull { it.first }, results.mapNotNull { it.second })
    }

    suspend fun searchCandidates(
        track: ImportedTrack,
        customQuery: String? = null,
        language: String? = null,
        limit: Int = 8,
    ): List<Song> = coroutineScope {
        val cleanLang = cleanLanguage(language)
        val effectiveLimit = limit.coerceAtLeast(1)
        val seen = LinkedHashMap<String, Song>()

        fun addAll(rows: List<Song>) {
            for (song in rows) {
                if (song.videoId.isNotBlank()) {
                    seen.putIfAbsent(song.videoId, song)
                }
            }
        }

        val trimmedCustom = customQuery?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmedCustom != null) {
            val (songsRes, allRes) = awaitTwo(
                async(Dispatchers.IO) { searchSongs(trimmedCustom, SearchFilter.SONGS) },
                async(Dispatchers.IO) { searchSongs(trimmedCustom, SearchFilter.ALL) },
            )
            addAll(songsRes)
            addAll(allRes)
        } else {
            val cleanTitle = normalizeTitleForSearch(track.title)
            val cleanArtist = normalizeArtistForSearch(track.artist)
            val primaryArtist = TrackMatcher.primaryArtist(cleanArtist).ifBlank { cleanArtist }
            val baseQuery = listOf(cleanTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" ")
                .ifBlank { listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ") }
            val langQuery = if (cleanLang != null && baseQuery.isNotBlank()) "$baseQuery $cleanLang" else baseQuery

            if (langQuery.isNotBlank()) {
                val (songsRes, allRes) = awaitTwo(
                    async(Dispatchers.IO) { searchSongs(langQuery, SearchFilter.SONGS) },
                    async(Dispatchers.IO) { searchSongs(langQuery, SearchFilter.ALL) },
                )
                addAll(songsRes)
                addAll(allRes)
            }

            if (seen.size < effectiveLimit && cleanTitle.isNotBlank() && cleanTitle != baseQuery) {
                addAll(searchSongs(cleanTitle, SearchFilter.SONGS))
            }
            if (seen.size < effectiveLimit && baseQuery.isNotBlank()) {
                addAll(searchSongs(baseQuery, SearchFilter.VIDEOS))
            }
        }

        val target = buildTarget(track, useCleaned = true)
        val candidates = seen.values.toList()
        if (trimmedCustom != null) {
            val customTarget = TrackMatcher.Target(title = trimmedCustom)
            return@coroutineScope candidates
                .sortedByDescending { candidate ->
                    TrackMatcher.score(candidate, target)?.let { 10_000 + it }
                        ?: TrackMatcher.score(candidate, customTarget)?.let { 5_000 + it }
                        ?: 0
                }
                .take(effectiveLimit)
        }
        return@coroutineScope candidates
            .sortedByDescending { candidateScoreForPicker(it, target, cleanLang) }
            .take(effectiveLimit)
    }

    // ── Internal Matching Pipelines (shared with SpotifyImporter) ───────────

    internal fun cleanLanguage(language: String?): String? =
        language?.trim()?.takeIf {
            !it.equals("No Preference", ignoreCase = true) &&
                !it.equals("Multilingual", ignoreCase = true) &&
                it.isNotBlank()
        }

    internal suspend fun resolveSingleTrack(track: ImportedTrack, cleanLang: String?): Song? {
        // 1. Direct videoIdHint resolution (verify via watch entry, or construct Song fallback)
        track.videoIdHint?.takeIf { YOUTUBE_ID_REGEX.matches(it) }?.let { vid ->
            val fetched = YtMusicRepository.trackLinks(vid).getOrNull()
            if (fetched != null) return fetched
            return Song(
                videoId = vid,
                title = track.title.ifBlank { "YouTube Track ($vid)" },
                artist = track.artist,
                thumbnailUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                durationText = formatDuration(track.durationSec),
                albumName = track.album,
            )
        }

        val rawTarget = buildTarget(track, useCleaned = false)

        // Pass 1: SONGS search + TrackMatcher.best
        val pass1Query = buildQuery(track.title, track.artist, cleanLang)
        if (pass1Query.isNotBlank()) {
            val candidates = searchSongs(pass1Query, SearchFilter.SONGS)
            pickLanguageAwareBest(candidates, rawTarget, cleanLang)?.let { return it }
        }

        // Pass 2: Normalized title/artist across SONGS -> VIDEOS -> unfiltered ALL
        val cleanTitle = normalizeTitleForSearch(track.title)
        val cleanArtist = normalizeArtistForSearch(track.artist)
        val primaryArtist = TrackMatcher.primaryArtist(cleanArtist).ifBlank { cleanArtist }
        val cleanTarget = TrackMatcher.Target(
            title = cleanTitle.ifBlank { track.title },
            artist = cleanArtist.ifBlank { track.artist },
            durationSec = track.durationSec,
            album = track.album,
        )

        val cleanedQuery = buildQuery(cleanTarget.title, primaryArtist, cleanLang)
        if (cleanedQuery.isNotBlank()) {
            if (cleanedQuery != pass1Query) {
                val songsRetry = searchSongs(cleanedQuery, SearchFilter.SONGS)
                pickLanguageAwareBest(songsRetry, cleanTarget, cleanLang)?.let { return it }
            }

            val videoRetry = searchSongs(cleanedQuery, SearchFilter.VIDEOS)
            pickLanguageAwareBest(videoRetry, cleanTarget.copy(isVideo = true), cleanLang)?.let { return it }

            val allRetry = searchSongs(cleanedQuery, SearchFilter.ALL)
            pickLanguageAwareBest(allRetry, cleanTarget, cleanLang)?.let { return it }
        }

        // If title carried "Artist - Title" with empty artist, try the split variant
        if (track.artist.isBlank() && DASH_SPLIT_REGEX.containsMatchIn(track.title)) {
            val (splitArtist, splitTitle) = splitArtistAndTitle(track.title)
            if (splitArtist.isNotBlank() && splitTitle.isNotBlank()) {
                val splitTarget = TrackMatcher.Target(
                    title = normalizeTitleForSearch(splitTitle).ifBlank { splitTitle },
                    artist = normalizeArtistForSearch(splitArtist).ifBlank { splitArtist },
                    durationSec = track.durationSec,
                    album = track.album,
                )
                val splitQuery = buildQuery(splitTarget.title, splitTarget.artist, cleanLang)
                val candidates = searchSongs(splitQuery, SearchFilter.SONGS)
                pickLanguageAwareBest(candidates, splitTarget, cleanLang)?.let { return it }
            }
        }

        return null
    }

    internal suspend fun autoFindSingleTrack(track: ImportedTrack, cleanLang: String?): Song? {
        // First retry standard resolution if it wasn't run or transient failure occurred
        resolveSingleTrack(track, cleanLang)?.let { return it }

        val cleanTitle = normalizeTitleForSearch(track.title).ifBlank { track.title }
        val cleanArtist = normalizeArtistForSearch(track.artist)
        val firstArtist = TrackMatcher.primaryArtist(cleanArtist).ifBlank { cleanArtist }
        val cleanAlbum = track.album?.let(::normalizeTitleForSearch)?.takeIf { it.isNotBlank() }

        val strictTarget = buildTarget(track, useCleaned = true)
        val relaxedTarget = strictTarget.copy(durationSec = null, album = null)

        val queries = linkedSetOf<String>()
        if (firstArtist.isNotBlank()) {
            queries += "$cleanTitle $firstArtist".trim()
        }
        if (cleanAlbum != null) {
            queries += "$cleanTitle $cleanAlbum".trim()
        }
        if (cleanTitle.isNotBlank()) {
            queries += cleanTitle
        }
        for (q in TrackMatcher.queries(strictTarget)) {
            if (q.isNotBlank()) queries += q
        }

        val collected = LinkedHashMap<String, Song>()

        for ((idx, query) in queries.withIndex()) {
            val songsHits = searchSongs(query, SearchFilter.SONGS)
            songsHits.forEach { collected.putIfAbsent(it.videoId, it) }

            pickLanguageAwareBest(songsHits, strictTarget, cleanLang)?.let { return it }
            pickLanguageAwareBest(songsHits, relaxedTarget, cleanLang)?.let { return it }

            val allHits = searchSongs(query, SearchFilter.ALL)
            allHits.forEach { collected.putIfAbsent(it.videoId, it) }

            pickLanguageAwareBest(allHits, strictTarget, cleanLang)?.let { return it }
            pickLanguageAwareBest(allHits, relaxedTarget, cleanLang)?.let { return it }

            if (idx == 0) {
                val videoHits = searchSongs(query, SearchFilter.VIDEOS)
                videoHits.forEach { collected.putIfAbsent(it.videoId, it) }
                pickLanguageAwareBest(videoHits, strictTarget.copy(isVideo = true), cleanLang)?.let { return it }
            }
        }

        // Relaxed scoring over all collected candidates (handles partial/film artist credits or slight title differences)
        val pool = filterByLanguagePreference(collected.values.toList(), cleanLang)
        return bestRelaxedMatch(pool, cleanTitle, cleanArtist, cleanAlbum)
    }

    internal fun normalizeTitleForSearch(raw: String): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""
        repeat(3) {
            text = BRACKET_NOISE_REGEX.replace(text, " ")
        }
        text = TRAILING_FEAT_REGEX.replace(text, "")
        text = TRAILING_DASH_PACKAGING_REGEX.replace(text, "")
        text = EXTRA_PUNCTUATION_REGEX.replace(text, " ").trim()
        // If TrackMatcher's searchableTitle still gives a good title while preserving version tags, use it only if non-blank
        return text.trim(' ', '-', '–', '—', '|', ',', ';')
    }

    internal fun normalizeArtistForSearch(raw: String): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""
        text = BRACKET_NOISE_REGEX.replace(text, " ")
        text = TRAILING_FEAT_REGEX.replace(text, "")
        text = EXTRA_PUNCTUATION_REGEX.replace(text, " ").trim()
        return text.trim(' ', '-', '–', '—', '|', ',', ';')
    }

    private fun buildTarget(track: ImportedTrack, useCleaned: Boolean): TrackMatcher.Target {
        val title = if (useCleaned) normalizeTitleForSearch(track.title).ifBlank { track.title } else track.title
        val artist = if (useCleaned) normalizeArtistForSearch(track.artist).ifBlank { track.artist } else track.artist
        return TrackMatcher.Target(
            title = title,
            artist = artist,
            durationSec = track.durationSec,
            album = track.album,
        )
    }

    private fun buildQuery(title: String, artist: String, cleanLang: String?): String =
        listOfNotNull(
            title.trim().takeIf { it.isNotEmpty() },
            artist.trim().takeIf { it.isNotEmpty() },
            cleanLang?.takeIf { !title.contains(it, ignoreCase = true) && !artist.contains(it, ignoreCase = true) },
        ).joinToString(" ")

    private suspend fun searchSongs(query: String, filter: SearchFilter): List<Song> {
        if (query.isBlank()) return emptyList()
        val rows = YtMusicRepository.search(query, filter).getOrNull() ?: return emptyList()
        return rows.mapNotNull { row ->
            when (row) {
                is SearchResult.TopTrack -> row.song
                is SearchResult.Track -> row.song
                is SearchResult.Browse -> null
            }
        }
    }

    internal fun pickLanguageAwareBest(
        candidates: List<Song>,
        target: TrackMatcher.Target,
        cleanLang: String?,
    ): Song? {
        if (candidates.isEmpty()) return null
        val filtered = filterByLanguagePreference(candidates, cleanLang)
        return TrackMatcher.best(filtered, target)
            ?: TrackMatcher.best(candidates, target)
    }

    private fun hasConflictingLanguage(candidate: Song, cleanLang: String): Boolean {
        val conflicting = KNOWN_LANGUAGES.filter { !it.equals(cleanLang, ignoreCase = true) }
        val meta = "${candidate.title} ${candidate.artist} ${candidate.albumName.orEmpty()}".lowercase(Locale.ROOT)
        return conflicting.any { lang ->
            val l = lang.lowercase(Locale.ROOT)
            meta.contains("($l)") || meta.contains("$l version") || meta.contains("$l song")
        }
    }

    private fun filterByLanguagePreference(candidates: List<Song>, cleanLang: String?): List<Song> {
        if (cleanLang == null || candidates.isEmpty()) return candidates
        val nonConflicting = candidates.filterNot { hasConflictingLanguage(it, cleanLang) }
        return nonConflicting.ifEmpty { candidates }
    }

    internal fun bestRelaxedMatch(
        candidates: List<Song>,
        wantedTitle: String,
        wantedArtist: String,
        wantedAlbum: String?,
    ): Song? {
        if (candidates.isEmpty()) return null
        val wantedWords = normalizedTokens(wantedTitle)
        if (wantedWords.isEmpty()) return null
        val wantedCore = wantedWords.joinToString("")
        val wantedArtistTokens = normalizedTokens(wantedArtist)
        val wantedAlbumTokens = wantedAlbum?.let(::normalizedTokens).orEmpty()
        val wantedAskedForSpecialTake = wantedWords.any { it in UNREQUESTED_TAKE_WORDS }

        var bestSong: Song? = null
        var bestScore = Int.MIN_VALUE

        for (candidate in candidates) {
            val candTitleWords = normalizedTokens(normalizeTitleForSearch(candidate.title).ifBlank { candidate.title })
            if (candTitleWords.isEmpty()) continue
            val candCore = candTitleWords.joinToString("")

            // Reject obvious karaoke/instrumental/cover unless the user explicitly asked for one
            if (!wantedAskedForSpecialTake && candTitleWords.any { it in UNREQUESTED_TAKE_WORDS }) {
                continue
            }

            val titleOverlap = tokenOverlapRatio(wantedWords, candTitleWords)
            val coreMatch = wantedCore == candCore ||
                (wantedCore.length >= 4 && candCore.length >= 4 && (wantedCore.contains(candCore) || candCore.contains(wantedCore)))

            if (!coreMatch && titleOverlap < 0.65) continue

            val artistMatch = when {
                wantedArtistTokens.isEmpty() -> 1
                TrackMatcher.sharesArtist(wantedArtist, candidate.artist) -> 3
                normalizedTokens(candidate.artist).any { it in wantedArtistTokens } -> 2
                else -> 0
            }

            val albumMatch = if (wantedAlbumTokens.isNotEmpty() && candidate.albumName != null) {
                if (tokenOverlapRatio(wantedAlbumTokens, normalizedTokens(candidate.albumName)) >= 0.6) 1 else 0
            } else {
                0
            }

            // Require some corroboration (shared artist, shared album, or strong title match when artist absent)
            if (wantedArtistTokens.isNotEmpty() && artistMatch == 0 && albumMatch == 0 && !coreMatch) {
                continue
            }

            val score = (if (coreMatch) 100 else (titleOverlap * 80).toInt()) +
                artistMatch * 40 +
                albumMatch * 25 -
                abs(wantedWords.size - candTitleWords.size) * 5

            if (score > bestScore) {
                bestScore = score
                bestSong = candidate
            }
        }
        return bestSong
    }

    internal fun candidateScoreForPicker(
        candidate: Song,
        target: TrackMatcher.Target,
        cleanLang: String?,
    ): Int {
        TrackMatcher.score(candidate, target)?.let { return 10_000 + it }

        val wantedWords = normalizedTokens(target.title)
        val candWords = normalizedTokens(normalizeTitleForSearch(candidate.title).ifBlank { candidate.title })
        val titlePoints = (tokenOverlapRatio(wantedWords, candWords) * 500).toInt()
        val artistPoints = when {
            target.artist.isBlank() -> 0
            TrackMatcher.sharesArtist(target.artist, candidate.artist) -> 300
            normalizedTokens(candidate.artist).any { it in normalizedTokens(target.artist) } -> 150
            else -> 0
        }
        val langPenalty = if (cleanLang != null && hasConflictingLanguage(candidate, cleanLang)) -200 else 0
        return titlePoints + artistPoints + langPenalty
    }

    private fun normalizedTokens(text: String): List<String> =
        TrackMatcher.foldLatin(TrackMatcher.normalize(text))
            .split(Regex("""[\s.,·~〜/\\-]+"""))
            .map { it.replace(Regex("""[^\p{L}\p{N}]"""), "") }
            .filter { it.isNotEmpty() }

    private fun tokenOverlapRatio(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val bSet = b.toSet()
        val matches = a.count { it in bSet }
        return matches.toDouble() / maxOf(a.size, b.size).toDouble()
    }

    private fun formatDuration(durationSec: Int?): String? {
        val sec = durationSec?.takeIf { it > 0 } ?: return null
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    private suspend fun <A, B> awaitTwo(
        a: kotlinx.coroutines.Deferred<A>,
        b: kotlinx.coroutines.Deferred<B>,
    ): Pair<A, B> = a.await() to b.await()
}
