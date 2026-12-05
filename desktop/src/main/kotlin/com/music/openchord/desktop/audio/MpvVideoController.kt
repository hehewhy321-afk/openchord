package com.music.openchord.desktop.audio

import com.music.bitchord.data.innertube.InnerTubeXResolver
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/** Resolved video-only or muxed stream for desktop video display. */
data class DesktopVideoStream(
    val videoId: String,
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
    val headers: Map<String, String> = emptyMap(),
)

enum class DesktopVideoStatus {
    IDLE,
    RESOLVING,
    PLAYING,
    UNAVAILABLE,
    ERROR,
}

data class DesktopVideoState(
    val status: DesktopVideoStatus = DesktopVideoStatus.IDLE,
    val resolutionLabel: String? = null,
    val message: String? = null,
)

/**
 * Silent `mpv --no-audio --wid=<handle>` controller kept locked to [MpvAudioEngine]'s clock.
 *
 * Keeping the video decoder in a separate silent subprocess guarantees audio playback,
 * gapless queueing, equalizer bands, and Listen Together clock sync remain uninterrupted
 * when users toggle Video Mode or Video + Lyrics live.
 */
class MpvVideoController(
    dataDir: Path,
    overridePath: () -> String? = { null },
    private val audioEngine: MpvAudioEngine,
    private val resolveVideoVersion: suspend (Song) -> Song? = { null },
    private val resolveVideoStream: suspend (String) -> DesktopVideoStream? = ::defaultVideoStreamResolver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    externalScope: CoroutineScope? = null,
    private val sessionFactoryOverride: (suspend (Long) -> MpvIpcSession)? = null,
) {
    private val ownedScope = if (externalScope == null) CoroutineScope(SupervisorJob() + ioDispatcher) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!
    private val controlDispatcher = ioDispatcher.limitedParallelism(1)
    private val supervisor = MpvProcessSupervisor(
        dataDir = dataDir,
        overridePath = overridePath,
        noAudio = true,
    )
    private val sessionMutex = Mutex()
    private val isShutdown = AtomicBoolean(false)

    private var activeSession: MpvIpcSession? = null
    private var resolveJob: Job? = null
    private var syncJob: Job? = null
    private var lastLoadedKey: String? = null
    private var lastSeekSentAtMs: Long = 0L

    private val _state = MutableStateFlow(DesktopVideoState())
    val state: StateFlow<DesktopVideoState> = _state.asStateFlow()

    private val _attachedWid = MutableStateFlow<Long?>(null)
    val attachedWid: StateFlow<Long?> = _attachedWid.asStateFlow()

    private var targetSong: Song? = null
    private var enabled: Boolean = false

    fun setTargetSong(song: Song?, enabled: Boolean) {
        if (isShutdown.get()) return
        val changed = targetSong?.videoId != song?.videoId || this.enabled != enabled
        targetSong = song
        this.enabled = enabled
        if (!enabled || song == null) {
            stopPlaybackAsync()
            return
        }
        if (changed) {
            lastLoadedKey = null
        }
        val wid = _attachedWid.value
        if (wid != null && wid > 0L) {
            ensureVideoLoadedAsync(song, wid)
        }
    }

    fun attachVideoSurface(wid: Long) {
        if (isShutdown.get() || wid <= 0L) return
        val widChanged = _attachedWid.value != wid
        _attachedWid.value = wid
        if (widChanged) {
            lastLoadedKey = null
        }
        val song = targetSong
        if (enabled && song != null) {
            ensureVideoLoadedAsync(song, wid)
        }
    }

    fun detachVideoSurface() {
        _attachedWid.value = null
        lastLoadedKey = null
        stopPlaybackAsync()
    }

    /** Forces a fresh stream resolution and reload for the active video track. */
    fun retryCurrentVideo() {
        if (isShutdown.get() || !enabled) return
        val song = targetSong ?: return
        val wid = _attachedWid.value?.takeIf { it > 0L } ?: return
        lastLoadedKey = null
        ensureVideoLoadedAsync(song, wid)
    }

    fun shutdown() {
        if (!isShutdown.compareAndSet(false, true)) return
        resolveJob?.cancel()
        syncJob?.cancel()
        runCatching { activeSession?.close() }
        activeSession = null
        runCatching { supervisor.close() }
        ownedScope?.let { runCatching { it.coroutineContext[Job]?.cancel() } }
    }

    private fun stopPlaybackAsync() {
        resolveJob?.cancel()
        resolveJob = null
        syncJob?.cancel()
        syncJob = null
        lastLoadedKey = null
        _state.value = DesktopVideoState(status = DesktopVideoStatus.IDLE)
        scope.launch(controlDispatcher) {
            sessionMutex.withLock {
                runCatching { activeSession?.close() }
                activeSession = null
                runCatching { supervisor.close() }
            }
        }
    }

    private fun ensureVideoLoadedAsync(song: Song, wid: Long) {
        val key = "${song.videoId}@$wid"
        if (lastLoadedKey == key && _state.value.status == DesktopVideoStatus.PLAYING) {
            return
        }
        resolveJob?.cancel()
        resolveJob = scope.launch(ioDispatcher) {
            _state.value = DesktopVideoState(
                status = DesktopVideoStatus.RESOLVING,
                message = "Loading video stream...",
            )
            try {
                val resolved = resolveBestVideoStream(song)
                if (!isActive || !enabled || targetSong?.videoId != song.videoId || _attachedWid.value != wid) {
                    return@launch
                }
                if (resolved == null) {
                    _state.value = DesktopVideoState(
                        status = DesktopVideoStatus.UNAVAILABLE,
                        message = "No video stream available for \"${song.title}\"",
                    )
                    return@launch
                }

                sessionMutex.withLock {
                    if (isShutdown.get() || !enabled || _attachedWid.value != wid) return@withLock
                    val session = ensureSessionLocked(wid)
                    val audioSnap = audioEngine.state.value
                    val headers = resolved.headers.ifEmpty { StreamResolver.mediaHeadersFor(resolved.url) }
                    val headerEntries = formatHeaders(headers)
                    runCatching {
                        session.sendCommand(
                            JsonPrimitive("set_property"),
                            JsonPrimitive("http-header-fields"),
                            JsonArray(headersJson(headerEntries)),
                        )
                    }
                    // mpv 0.38+ requires every value in the loadfile options map to be a string.
                    val startPositionMs = audioSnap.positionMs.coerceAtLeast(0L)
                    val options = JsonObject(
                        buildMap {
                            put("pause", JsonPrimitive(if (audioSnap.isPlaying) "no" else "yes"))
                            if (startPositionMs > 0L) {
                                put(
                                    "start",
                                    JsonPrimitive(String.format(Locale.ROOT, "%.3f", startPositionMs / 1000.0)),
                                )
                            }
                        },
                    )
                    loadVideoFile(
                        session = session,
                        url = resolved.url,
                        options = options,
                        startPositionMs = startPositionMs,
                    )
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("speed"),
                        JsonPrimitive(audioSnap.speed.toDouble()),
                    )
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("pause"),
                        JsonPrimitive(!audioSnap.isPlaying),
                    )
                    lastLoadedKey = key
                    val resLabel = if (resolved.height > 0) "${resolved.height}p" else "Video"
                    _state.value = DesktopVideoState(
                        status = DesktopVideoStatus.PLAYING,
                        resolutionLabel = resLabel,
                    )
                    startSyncLoopLocked(song.videoId, wid)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                if (isActive && enabled && targetSong?.videoId == song.videoId) {
                    _state.value = DesktopVideoState(
                        status = DesktopVideoStatus.ERROR,
                        message = t.message ?: "Video playback failed",
                    )
                }
            }
        }
    }

    private suspend fun resolveBestVideoStream(song: Song): DesktopVideoStream? {
        val local = song.localPath ?: song.localUri
        if (!local.isNullOrBlank()) {
            return DesktopVideoStream(videoId = song.videoId, url = local)
        }
        resolveVideoStream(song.videoId)?.let { return it }
        if (!song.isVideo) {
            val mvSong = runCatching { resolveVideoVersion(song) }.getOrNull()
            if (mvSong != null && mvSong.videoId != song.videoId) {
                resolveVideoStream(mvSong.videoId)?.let { return it }
            }
        }
        return null
    }

    private suspend fun ensureSessionLocked(wid: Long): MpvIpcSession {
        val existing = activeSession
        val overrideFactory = sessionFactoryOverride
        if (overrideFactory != null) {
            if (existing != null) return existing
            val connected = overrideFactory(wid)
            activeSession = connected
            return connected
        }
        if (existing != null && supervisor.isAlive() && supervisor.currentVideoWid() == wid) {
            return existing
        }
        runCatching { existing?.close() }
        activeSession = null
        val launched = supervisor.start(wid)
        val connected = MpvIpcClient.connect(
            endpoint = launched.endpoint,
            isWindows = launched.isWindows,
            isProcessAlive = supervisor::isAlive,
        )
        activeSession = connected
        return connected
    }

    private fun startSyncLoopLocked(videoId: String, wid: Long) {
        syncJob?.cancel()
        syncJob = scope.launch(ioDispatcher) {
            var lastPaused: Boolean? = null
            var lastSpeed: Float? = null
            while (isActive && !isShutdown.get() && enabled && targetSong?.videoId == videoId && _attachedWid.value == wid) {
                val session = activeSession ?: break
                val audioSnap = audioEngine.state.value
                val shouldPause = !audioSnap.isPlaying
                if (lastPaused != shouldPause) {
                    runCatching {
                        session.sendCommand(
                            JsonPrimitive("set_property"),
                            JsonPrimitive("pause"),
                            JsonPrimitive(shouldPause),
                        )
                    }
                    lastPaused = shouldPause
                }
                if (lastSpeed != audioSnap.speed) {
                    runCatching {
                        session.sendCommand(
                            JsonPrimitive("set_property"),
                            JsonPrimitive("speed"),
                            JsonPrimitive(audioSnap.speed.toDouble()),
                        )
                    }
                    lastSpeed = audioSnap.speed
                }
                val now = System.currentTimeMillis()
                if (now - lastSeekSentAtMs >= SEEK_COOLDOWN_MS && audioSnap.positionMs >= 0L) {
                    val videoPosSec = runCatching<Double?> {
                        session.sendCommand(
                            JsonPrimitive("get_property"),
                            JsonPrimitive("time-pos"),
                        ).jsonPrimitive.doubleOrNull
                    }.getOrNull()
                    if (videoPosSec != null) {
                        val videoPosMs = (videoPosSec * 1000.0).toLong()
                        if (abs(videoPosMs - audioSnap.positionMs) > SEEK_DRIFT_MS) {
                            lastSeekSentAtMs = now
                            runCatching {
                                session.sendCommand(
                                    JsonPrimitive("seek"),
                                    JsonPrimitive(audioSnap.positionMs / 1000.0),
                                    JsonPrimitive("absolute"),
                                )
                            }
                        }
                    }
                }
                delay(SYNC_INTERVAL_MS)
            }
        }
    }

    private suspend fun loadVideoFile(
        session: MpvIpcSession,
        url: String,
        options: JsonObject,
        startPositionMs: Long,
    ) {
        val loadedWithIndex = runCatching {
            session.sendCommand(
                JsonPrimitive("loadfile"),
                JsonPrimitive(url),
                JsonPrimitive("replace"),
                JsonPrimitive(-1),
                options,
            )
        }.isSuccess
        if (loadedWithIndex) return

        val loadedLegacy = runCatching {
            session.sendCommand(
                JsonPrimitive("loadfile"),
                JsonPrimitive(url),
                JsonPrimitive("replace"),
                options,
            )
        }.isSuccess
        if (loadedLegacy) return

        session.sendCommand(
            JsonPrimitive("loadfile"),
            JsonPrimitive(url),
            JsonPrimitive("replace"),
        )
        if (startPositionMs > 0L) {
            runCatching {
                session.sendCommand(
                    JsonPrimitive("seek"),
                    JsonPrimitive(startPositionMs / 1000.0),
                    JsonPrimitive("absolute"),
                )
            }
        }
    }

    private fun formatHeaders(headers: Map<String, String>): List<String> =
        headers.entries
            .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            .map { (k, v) -> "${k.trim()}: ${v.trim()}" }

    private fun headersJson(entries: List<String>) = entries.map(::JsonPrimitive)

    companion object {
        private const val SYNC_INTERVAL_MS = 300L
        private const val SEEK_DRIFT_MS = 500L
        private const val SEEK_COOLDOWN_MS = 1_200L
        private const val DEFAULT_MAX_VIDEO_HEIGHT = 1080

        suspend fun defaultVideoStreamResolver(videoId: String): DesktopVideoStream? {
            if (videoId.isBlank()) return null
            val stream = runCatching {
                InnerTubeXResolver.extractVideo(videoId = videoId, maxHeight = DEFAULT_MAX_VIDEO_HEIGHT)
            }.getOrNull() ?: return null
            return DesktopVideoStream(
                videoId = videoId,
                url = stream.url,
                width = stream.width,
                height = stream.height,
                headers = stream.headers,
            )
        }
    }
}
