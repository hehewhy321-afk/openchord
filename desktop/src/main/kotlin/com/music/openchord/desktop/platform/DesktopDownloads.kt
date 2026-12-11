package com.music.openchord.desktop.platform

import com.music.bitchord.data.Http
import com.music.bitchord.data.innertube.PlayerClient
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import java.io.IOException
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

@Serializable
data class DownloadedTrackEntry(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val albumName: String? = null,
    val filePath: String,
    val addedAtMs: Long,
) {
    fun toSong(): Song {
        val path = Path.of(filePath)
        return Song(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbnailUrl,
            durationText = durationText,
            albumName = albumName,
            localUri = path.toAbsolutePath().toUri().toString(),
            localPath = path.toAbsolutePath().toString(),
        )
    }
}

data class ResolvedDownload(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val extension: String = "webm",
)

/**
 * Manages offline audio downloads in [downloadsDir] with a persistent JSON index at [indexFile].
 *
 * Each download writes to `<videoId>.<ext>.part`, atomically renames to `<videoId>.<ext>` upon
 * completion, deletes `.part` on HTTP error or cancellation, and respects [maxConcurrent].
 */
class DesktopDownloadsManager(
    private val downloadsDir: Path,
    private val indexFile: Path,
    private val resolver: suspend (Song) -> ResolvedDownload? = ::defaultDownloadResolver,
    private val client: OkHttpClient = Http.transportClient,
    private val maxConcurrent: Int = DEFAULT_MAX_CONCURRENT,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
    deferLoad: Boolean = false,
) {
    private val indexLock = Any()
    private val perTrackLocks = ConcurrentHashMap<String, Mutex>()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val concurrencySemaphore = Semaphore(maxConcurrent.coerceAtLeast(1))
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }
    private val indexSerializer = ListSerializer(DownloadedTrackEntry.serializer())

    private val entriesMap = LinkedHashMap<String, DownloadedTrackEntry>()
    private var loaded: Boolean = !deferLoad

    private val _entries = MutableStateFlow<Map<String, DownloadedTrackEntry>>(emptyMap())
    val entries: StateFlow<Map<String, DownloadedTrackEntry>> = _entries.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIds: StateFlow<Set<String>> = _downloadedIds.asStateFlow()

    private val _activeProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val activeProgress: StateFlow<Map<String, Float>> = _activeProgress.asStateFlow()

    init {
        if (!deferLoad) {
            loadIndex()
        }
    }

    /** Hydrates the downloads index and prunes missing files on a background IO thread. */
    fun hydrate() {
        synchronized(indexLock) {
            ensureIndexLoadedLocked()
        }
    }

    internal val isHydrated: Boolean
        get() = synchronized(indexLock) { loaded }

    fun downloadedSongs(): List<Song> {
        hydrate()
        return _entries.value.values
            .sortedByDescending { it.addedAtMs }
            .map(DownloadedTrackEntry::toSong)
    }

    fun localFileUriFor(videoId: String): String? {
        val entry = synchronized(indexLock) {
            ensureIndexLoadedLocked()
            entriesMap[videoId]
        } ?: return null
        val path = runCatching { Path.of(entry.filePath) }.getOrNull() ?: return null
        if (!Files.isRegularFile(path)) {
            synchronized(indexLock) {
                if (entriesMap.remove(videoId) != null) {
                    publishAndPersistIndexLocked()
                }
            }
            return null
        }
        return path.toAbsolutePath().toUri().toString()
    }

    suspend fun downloadSong(song: Song): Result<DownloadedTrackEntry> {
        if (song.videoId.isBlank() || song.isDeviceOnly()) {
            return Result.failure(IllegalArgumentException("Cannot download local or blank videoId"))
        }

        val job = currentCoroutineContext()[Job]
        if (job != null) {
            activeJobs[song.videoId] = job
        }
        try {
            val trackMutex = perTrackLocks.computeIfAbsent(song.videoId) { Mutex() }
            return trackMutex.withLock {
                existingValidEntry(song.videoId)?.let { return@withLock Result.success(it) }

                concurrencySemaphore.withPermit {
                    existingValidEntry(song.videoId)?.let { return@withPermit Result.success(it) }
                    executeDownload(song)
                }
            }
        } finally {
            if (job != null) {
                activeJobs.remove(song.videoId, job)
            }
        }
    }

    fun cancelDownload(videoId: String) {
        activeJobs[videoId]?.cancel()
    }

    fun removeDownload(videoId: String) = deleteDownload(videoId)

    suspend fun syncLikedSongs(likedSongs: List<Song>) {
        val toDownload = likedSongs
            .distinctBy { it.videoId }
            .filter { song ->
                song.videoId.isNotBlank() &&
                    !song.isDeviceOnly() &&
                    localFileUriFor(song.videoId) == null
            }
        if (toDownload.isEmpty()) return

        coroutineScope {
            for (song in toDownload) {
                launch {
                    downloadSong(song)
                }
            }
        }
    }

    fun deleteDownload(videoId: String) {
        val removed = synchronized(indexLock) {
            ensureIndexLoadedLocked()
            entriesMap.remove(videoId)?.also {
                publishAndPersistIndexLocked()
            }
        }
        if (removed != null) {
            runCatching {
                val path = Path.of(removed.filePath)
                Files.deleteIfExists(path)
                Files.deleteIfExists(path.resolveSibling("${path.fileName}.part"))
            }
        }
    }

    private fun existingValidEntry(videoId: String): DownloadedTrackEntry? {
        val entry = synchronized(indexLock) {
            ensureIndexLoadedLocked()
            entriesMap[videoId]
        } ?: return null
        val path = runCatching { Path.of(entry.filePath) }.getOrNull()
        if (path != null && Files.isRegularFile(path)) {
            return entry
        }
        synchronized(indexLock) {
            if (entriesMap.remove(videoId) != null) {
                publishAndPersistIndexLocked()
            }
        }
        return null
    }

    private suspend fun executeDownload(song: Song): Result<DownloadedTrackEntry> = withContext(ioDispatcher) {
        var partFile: Path? = null
        var committed = false
        try {
            val resolved = resolver(song)
                ?: return@withContext Result.failure(IllegalStateException("Could not resolve stream for ${song.videoId}"))

            Files.createDirectories(downloadsDir)
            val safeId = sanitizeComponent(song.videoId, fallback = "track")
            val safeExt = sanitizeExtension(resolved.extension)
            val targetFile = downloadsDir.resolve("$safeId.$safeExt").toAbsolutePath()
            val tempFile = downloadsDir.resolve("$safeId.$safeExt.part").toAbsolutePath()
            partFile = tempFile
            Files.deleteIfExists(tempFile)

            _activeProgress.update { it + (song.videoId to 0f) }

            Files.newOutputStream(tempFile).use { output ->
                if (isGooglevideoUrl(resolved.url)) {
                    downloadChunked(song = song, initial = resolved, output = output)
                } else {
                    downloadDirect(song = song, resolved = resolved, output = output)
                }
                output.flush()
            }

            currentCoroutineContext().ensureActive()
            moveAtomically(tempFile, targetFile)
            committed = true

            val entry = DownloadedTrackEntry(
                videoId = song.videoId,
                title = song.title,
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl?.takeIf { it.isNotBlank() },
                durationText = song.durationText,
                albumName = song.albumName,
                filePath = targetFile.toString(),
                addedAtMs = clockMs(),
            )
            synchronized(indexLock) {
                entriesMap[song.videoId] = entry
                publishAndPersistIndexLocked()
            }
            Result.success(entry)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            _activeProgress.update { it - song.videoId }
            if (!committed) {
                partFile?.let { runCatching { Files.deleteIfExists(it) } }
            }
        }
    }

    private suspend fun downloadChunked(
        song: Song,
        initial: ResolvedDownload,
        output: OutputStream,
    ) {
        var activeUrl = initial.url
        var activeHeaders = initial.headers
        val totalBytes = resolveContentLength(activeUrl, activeHeaders)
            ?: throw IOException("Track unavailable: missing content length for ${song.videoId}")

        var bytesRead = 0L
        var reresolved = false
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

        while (bytesRead < totalBytes) {
            currentCoroutineContext().ensureActive()
            val maxChunk = minOf(MAX_RANGE_CHUNK_BYTES, PlayerClient.rangeBytesFor(activeUrl))
            val chunkLen = minOf(maxChunk, totalBytes - bytesRead)
            val rangeHeader = "bytes=$bytesRead-${bytesRead + chunkLen - 1}"

            val requestBuilder = Request.Builder()
                .url(activeUrl)
                .header("Range", rangeHeader)
            val headersToSend = activeHeaders.ifEmpty { StreamResolver.mediaHeadersFor(activeUrl) }
            headersToSend.forEach { (name, value) ->
                requestBuilder.header(name, value)
            }

            executeCancellable(requestBuilder.build()).use { response ->
                if (response.code in REFUSAL_CODES) {
                    StreamResolver.onPlaybackRefused(activeUrl, response.code)
                    if (reresolved) {
                        throw IOException("HTTP ${response.code} downloading ${song.videoId} at ${bytesRead}B")
                    }
                    reresolved = true
                    val next = resolver(song)
                        ?: throw IOException("Could not re-resolve stream for ${song.videoId}")
                    val nextTotal = resolveContentLength(next.url, next.headers)
                    if (nextTotal != totalBytes) {
                        throw IOException("Stream changed mid-download for ${song.videoId}")
                    }
                    activeUrl = next.url
                    activeHeaders = next.headers
                    return@use
                }

                if (response.code !in 200..299) {
                    throw IOException("HTTP ${response.code} downloading ${song.videoId}")
                }

                val body = response.body
                var readForChunk = 0L
                body.byteStream().use { input ->
                    while (readForChunk < chunkLen) {
                        currentCoroutineContext().ensureActive()
                        val wanted = minOf(buffer.size.toLong(), chunkLen - readForChunk).toInt()
                        val read = input.read(buffer, 0, wanted)
                        if (read < 0) break
                        if (read > 0) {
                            output.write(buffer, 0, read)
                            readForChunk += read
                            bytesRead += read
                            val progress = (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            _activeProgress.update { it + (song.videoId to progress) }
                        }
                    }
                }
                if (readForChunk == 0L) {
                    throw IOException("Download stalled at ${bytesRead}B for ${song.videoId}")
                }
            }
        }

        if (bytesRead != totalBytes) {
            throw IOException("Incomplete download for ${song.videoId}: $bytesRead/$totalBytes bytes")
        }
    }

    private suspend fun downloadDirect(
        song: Song,
        resolved: ResolvedDownload,
        output: OutputStream,
    ) {
        val requestBuilder = Request.Builder().url(resolved.url).get()
        resolved.headers.forEach { (name, value) ->
            requestBuilder.header(name, value)
        }
        executeCancellable(requestBuilder.build()).use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} downloading ${song.videoId}")
            }
            val body = response.body
            val totalBytes = body.contentLength()
            var bytesRead = 0L
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

            body.byteStream().use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) {
                        output.write(buffer, 0, read)
                        bytesRead += read
                        if (totalBytes > 0L) {
                            val progress = (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            _activeProgress.update { it + (song.videoId to progress) }
                        }
                    }
                }
            }

            if (totalBytes > 0L && bytesRead != totalBytes) {
                throw IOException("Incomplete download for ${song.videoId}: $bytesRead/$totalBytes bytes")
            }
            if (bytesRead <= 0L) {
                throw IOException("Empty response downloading ${song.videoId}")
            }
        }
    }

    private suspend fun executeCancellable(request: Request): Response {
        val call = client.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        return try {
            call.execute()
        } finally {
            cancelHandle?.dispose()
        }
    }

    private suspend fun resolveContentLength(url: String, headers: Map<String, String>): Long? {
        url.toHttpUrlOrNull()?.queryParameter("clen")?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { return it }

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-0")
        val headersToSend = headers.ifEmpty { StreamResolver.mediaHeadersFor(url) }
        headersToSend.forEach { (name, value) ->
            requestBuilder.header(name, value)
        }
        return runCatching {
            executeCancellable(requestBuilder.build()).use { response ->
                if (response.code == 206) {
                    response.header("Content-Range")
                        ?.substringAfter('/', "")
                        ?.toLongOrNull()
                        ?.takeIf { it > 0L }
                } else if (response.isSuccessful) {
                    response.header("Content-Length")
                        ?.toLongOrNull()
                        ?.takeIf { it > 0L }
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun isGooglevideoUrl(url: String): Boolean =
        url.toHttpUrlOrNull()?.host?.endsWith("googlevideo.com", ignoreCase = true) == true

    private fun ensureIndexLoadedLocked() {
        if (!loaded) {
            loadIndexLocked()
        }
    }

    private fun loadIndex() {
        synchronized(indexLock) {
            loadIndexLocked()
        }
    }

    private fun loadIndexLocked() {
        loaded = true
        if (!Files.isRegularFile(indexFile)) return
        val raw = runCatching { Files.readString(indexFile) }.getOrNull() ?: return
        if (raw.isBlank()) return
        val loadedEntries = runCatching { json.decodeFromString(indexSerializer, raw) }.getOrNull() ?: return

        entriesMap.clear()
        var pruned = false
        for (entry in loadedEntries) {
            val path = runCatching { Path.of(entry.filePath) }.getOrNull()
            if (path != null && Files.isRegularFile(path)) {
                entriesMap[entry.videoId] = entry
            } else {
                pruned = true
            }
        }
        if (pruned) {
            publishAndPersistIndexLocked()
        } else {
            publishLocked()
        }
    }

    private fun publishLocked() {
        _entries.value = entriesMap.toMap()
        _downloadedIds.value = entriesMap.keys.toSet()
    }

    private fun publishAndPersistIndexLocked() {
        publishLocked()
        val encoded = json.encodeToString(indexSerializer, entriesMap.values.toList())
        writeTextAtomically(indexFile, encoded)
    }

    private fun moveAtomically(source: Path, target: Path) {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun Song.isDeviceOnly(): Boolean =
        localUri != null && (videoId == localUri || "://" in videoId || videoId.startsWith("local:"))

    private fun sanitizeComponent(value: String, fallback: String): String =
        value.replace(SAFE_NAME_REGEX, "_").trim('_').ifEmpty { fallback }

    private fun sanitizeExtension(extension: String): String =
        extension.lowercase().replace(SAFE_EXT_REGEX, "").ifEmpty { "webm" }

    companion object {
        private const val DEFAULT_MAX_CONCURRENT = 3
        private const val DEFAULT_BUFFER_SIZE = 16 * 1024
        private const val MAX_RANGE_CHUNK_BYTES = 512L * 1024L
        private val REFUSAL_CODES = setOf(403, 404, 410)
        private val SAFE_NAME_REGEX = Regex("[^A-Za-z0-9_-]")
        private val SAFE_EXT_REGEX = Regex("[^a-z0-9]")

        suspend fun defaultDownloadResolver(song: Song): ResolvedDownload? {
            if (song.videoId.isBlank()) return null
            if (song.localUri != null && (song.videoId == song.localUri || "://" in song.videoId || song.videoId.startsWith("local:"))) {
                return null
            }
            val stream = StreamResolver.resolveForDownload(
                videoId = song.videoId,
                maxKbps = Int.MAX_VALUE,
                requireM4a = false,
            )
            return ResolvedDownload(
                url = stream.url,
                headers = StreamResolver.mediaHeadersFor(stream.url),
                extension = stream.downloadExtension,
            )
        }
    }
}
