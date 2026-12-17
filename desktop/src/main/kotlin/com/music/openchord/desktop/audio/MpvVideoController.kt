package com.music.openchord.desktop.audio

import com.metrolist.innertubex.extraction.StreamResolveException
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.InnerTubeXResolver
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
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
    val mimeType: String = "",
    val codecs: String = "",
    val fps: Int = 0,
)

internal data class VideoSyncAdjustment(
    val speed: Float,
    val seekToMs: Long?,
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
        syncJob = scope.launch(controlDispatcher) {
            var lastPaused: Boolean? = null
            var lastSpeed: Float? = null
            var lastPausedCheckAudioPosMs: Long = Long.MIN_VALUE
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
                    if (shouldPause) {
                        lastPausedCheckAudioPosMs = audioSnap.positionMs
                    }
                }

                val baseSpeed = audioSnap.speed.takeIf { it.isFinite() && it > 0f } ?: 1f
                if (shouldPause) {
                    if (lastSpeed == null || abs(lastSpeed - baseSpeed) > SPEED_EPSILON) {
                        runCatching {
                            session.sendCommand(
                                JsonPrimitive("set_property"),
                                JsonPrimitive("speed"),
                                JsonPrimitive(baseSpeed.toDouble()),
                            )
                        }
                        lastSpeed = baseSpeed
                    }
                    // While paused, avoid periodic IPC polling unless the audio seek bar moved.
                    if (audioSnap.positionMs >= 0L && audioSnap.positionMs != lastPausedCheckAudioPosMs) {
                        lastPausedCheckAudioPosMs = audioSnap.positionMs
                        val videoPosSec = queryTimePosSec(session)
                        if (videoPosSec != null) {
                            val videoPosMs = (videoPosSec * 1000.0).toLong()
                            val now = System.currentTimeMillis()
                            val adj = computeVideoSyncAdjustment(
                                audioPositionMs = audioSnap.positionMs,
                                videoPositionMs = videoPosMs,
                                baseSpeed = baseSpeed,
                                isPlaying = false,
                                canSeekNow = now - lastSeekSentAtMs >= SEEK_COOLDOWN_MS,
                            )
                            if (adj.seekToMs != null) {
                                lastSeekSentAtMs = now
                                runCatching {
                                    session.sendCommand(
                                        JsonPrimitive("seek"),
                                        JsonPrimitive(adj.seekToMs / 1000.0),
                                        JsonPrimitive("absolute"),
                                    )
                                }
                            }
                        }
                    }
                    delay(SYNC_INTERVAL_MS)
                    continue
                }

                val now = System.currentTimeMillis()
                if (audioSnap.positionMs >= 0L) {
                    val videoPosSec = queryTimePosSec(session)
                    if (videoPosSec != null) {
                        val videoPosMs = (videoPosSec * 1000.0).toLong()
                        val adj = computeVideoSyncAdjustment(
                            audioPositionMs = audioSnap.positionMs,
                            videoPositionMs = videoPosMs,
                            baseSpeed = baseSpeed,
                            isPlaying = true,
                            canSeekNow = now - lastSeekSentAtMs >= SEEK_COOLDOWN_MS,
                        )
                        if (adj.seekToMs != null) {
                            lastSeekSentAtMs = now
                            runCatching {
                                session.sendCommand(
                                    JsonPrimitive("seek"),
                                    JsonPrimitive(adj.seekToMs / 1000.0),
                                    JsonPrimitive("absolute"),
                                )
                            }
                        }
                        if (lastSpeed == null || abs(lastSpeed - adj.speed) > SPEED_EPSILON) {
                            runCatching {
                                session.sendCommand(
                                    JsonPrimitive("set_property"),
                                    JsonPrimitive("speed"),
                                    JsonPrimitive(adj.speed.toDouble()),
                                )
                            }
                            lastSpeed = adj.speed
                        }
                    } else if (lastSpeed == null || abs(lastSpeed - baseSpeed) > SPEED_EPSILON) {
                        runCatching {
                            session.sendCommand(
                                JsonPrimitive("set_property"),
                                JsonPrimitive("speed"),
                                JsonPrimitive(baseSpeed.toDouble()),
                            )
                        }
                        lastSpeed = baseSpeed
                    }
                }
                delay(SYNC_INTERVAL_MS)
            }
        }
    }

    private suspend fun queryTimePosSec(session: MpvIpcSession): Double? =
        runCatching<Double?> {
            session.sendCommand(
                JsonPrimitive("get_property"),
                JsonPrimitive("time-pos"),
            ).jsonPrimitive.doubleOrNull
        }.getOrNull()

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
        internal const val SYNC_INTERVAL_MS = 500L
        internal const val DRIFT_DEADBAND_MS = 150L
        internal const val DRIFT_HARD_SEEK_MS = 1_500L
        internal const val SEEK_COOLDOWN_MS = 1_500L
        internal const val MIN_NUDGE_FACTOR = 0.96f
        internal const val MAX_NUDGE_FACTOR = 1.04f
        private const val SPEED_EPSILON = 0.002f
        private const val DEFAULT_MAX_VIDEO_HEIGHT = 1080
        private const val FALLBACK_SMOOTH_VIDEO_HEIGHT = 720
        private const val DEFAULT_MAX_VIDEO_FPS = 60
        internal const val VISIONOS_DELAY_MS = 2_000L
        private const val VIDEO_TAG = "DesktopVideo"

        private val ESCALATED_REASONS = setOf(
            StreamResolveException.Reason.AGE_RESTRICTED,
            StreamResolveException.Reason.NO_PLAYABLE_STREAM,
        )

        private val NEWPIPE_REASONS = setOf(
            StreamResolveException.Reason.UNAVAILABLE,
            StreamResolveException.Reason.NO_PLAYABLE_STREAM,
            StreamResolveException.Reason.EXPLICIT_UNSUPPORTED,
            StreamResolveException.Reason.UNKNOWN,
        )

        internal fun computeVideoSyncAdjustment(
            audioPositionMs: Long,
            videoPositionMs: Long,
            baseSpeed: Float,
            isPlaying: Boolean,
            canSeekNow: Boolean,
        ): VideoSyncAdjustment {
            val safeBase = baseSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
            val driftMs = audioPositionMs - videoPositionMs
            val absDrift = abs(driftMs)

            if (absDrift > DRIFT_HARD_SEEK_MS) {
                if (canSeekNow) {
                    return VideoSyncAdjustment(speed = safeBase, seekToMs = audioPositionMs.coerceAtLeast(0L))
                }
                if (!isPlaying) {
                    return VideoSyncAdjustment(speed = safeBase, seekToMs = null)
                }
                val edgeFactor = if (driftMs > 0L) MAX_NUDGE_FACTOR else MIN_NUDGE_FACTOR
                return VideoSyncAdjustment(speed = safeBase * edgeFactor, seekToMs = null)
            }

            if (!isPlaying || absDrift <= DRIFT_DEADBAND_MS) {
                return VideoSyncAdjustment(speed = safeBase, seekToMs = null)
            }

            val ratio = ((absDrift - DRIFT_DEADBAND_MS).toFloat() /
                (DRIFT_HARD_SEEK_MS - DRIFT_DEADBAND_MS).toFloat()).coerceIn(0f, 1f)
            val delta = 0.01f + ratio * 0.03f
            val factor = (if (driftMs > 0L) 1f + delta else 1f - delta)
                .coerceIn(MIN_NUDGE_FACTOR, MAX_NUDGE_FACTOR)
            return VideoSyncAdjustment(speed = safeBase * factor, seekToMs = null)
        }

        internal fun codecSmoothnessRank(mimeType: String, codecs: String): Int {
            val descriptor = "$mimeType $codecs".lowercase(Locale.ROOT)
            return when {
                "av01" in descriptor || "av1" in descriptor -> 0
                "avc1" in descriptor || "h264" in descriptor -> 3
                "vp9" in descriptor || "vp09" in descriptor -> 2
                descriptor.isNotBlank() -> 1
                else -> 1
            }
        }

        internal fun selectPreferredVideoStream(
            candidates: List<DesktopVideoStream>,
            maxHeight: Int = DEFAULT_MAX_VIDEO_HEIGHT,
            maxFps: Int = DEFAULT_MAX_VIDEO_FPS,
        ): DesktopVideoStream? {
            val valid = candidates.filter { it.url.isNotBlank() }
            if (valid.isEmpty()) return null
            return valid.maxWithOrNull(
                compareBy<DesktopVideoStream> { it.height <= 0 || it.height <= maxHeight }
                    .thenBy { it.fps <= 0 || it.fps <= maxFps }
                    .thenBy { codecSmoothnessRank(it.mimeType, it.codecs) > 0 }
                    .thenBy { codecSmoothnessRank(it.mimeType, it.codecs) }
                    .thenBy { if (it.height in 1..maxHeight) it.height else -it.height }
                    .thenBy { if (it.fps in 1..maxFps) it.fps else -it.fps },
            )
        }

        suspend fun defaultVideoStreamResolver(videoId: String): DesktopVideoStream? {
            if (videoId.isBlank()) return null
            val primary = resolveVideoWithFallbacks(
                videoId = videoId,
                maxHeight = DEFAULT_MAX_VIDEO_HEIGHT,
                extractUsual = { id, height, ageRestricted ->
                    InnerTubeXResolver.extractVideo(
                        videoId = id,
                        maxHeight = height,
                        ageRestricted = ageRestricted,
                    )?.toDesktopVideoStream(id)
                },
                extractVisionOs = { id, height ->
                    InnerTubeXResolver.extractVideo(
                        videoId = id,
                        maxHeight = height,
                        client = InnerTubeXResolver.VISIONOS_CLIENT,
                    )?.toDesktopVideoStream(id)
                },
                extractNewPipe = { id, height ->
                    StreamResolver.newPipeVideo(videoId = id, maxHeight = height)?.toDesktopVideoStream(id)
                },
            )

            val candidates = mutableListOf<DesktopVideoStream>()
            if (primary != null) {
                candidates += primary
                val isHeavy = codecSmoothnessRank(primary.mimeType, primary.codecs) == 0 ||
                    primary.height > DEFAULT_MAX_VIDEO_HEIGHT ||
                    primary.fps > DEFAULT_MAX_VIDEO_FPS
                if (isHeavy) {
                    runCatching {
                        InnerTubeXResolver.extractVideo(videoId = videoId, maxHeight = FALLBACK_SMOOTH_VIDEO_HEIGHT)
                    }.getOrNull()?.toDesktopVideoStream(videoId)?.let { candidates += it }
                }
            } else {
                runCatching {
                    InnerTubeXResolver.extractVideo(videoId = videoId, maxHeight = FALLBACK_SMOOTH_VIDEO_HEIGHT)
                }.getOrNull()?.toDesktopVideoStream(videoId)?.let { candidates += it }
            }

            return selectPreferredVideoStream(candidates)
        }

        /**
         * Resolves a video stream using BitChord v1.11.1's two video fallbacks:
         * 1. Hedged `VISIONOS_0_1` InnerTubeX ask (starting after [visionOsDelayMs] or on failure),
         *    plus age-restricted escalation when plain extraction hits `AGE_RESTRICTED` or `NO_PLAYABLE_STREAM`.
         * 2. Last-resort `StreamResolver.newPipeVideo` when InnerTubeX clients fail with a recoverable reason.
         */
        internal suspend fun resolveVideoWithFallbacks(
            videoId: String,
            maxHeight: Int = DEFAULT_MAX_VIDEO_HEIGHT,
            visionOsDelayMs: Long = VISIONOS_DELAY_MS,
            extractUsual: suspend (videoId: String, maxHeight: Int, ageRestricted: Boolean) -> DesktopVideoStream?,
            extractVisionOs: suspend (videoId: String, maxHeight: Int) -> DesktopVideoStream?,
            extractNewPipe: suspend (videoId: String, maxHeight: Int) -> DesktopVideoStream?,
        ): DesktopVideoStream? {
            return try {
                withVisionOsFallback(
                    videoId = videoId,
                    maxHeight = maxHeight,
                    visionOsDelayMs = visionOsDelayMs,
                    extractUsual = extractUsual,
                    extractVisionOs = extractVisionOs,
                )
            } catch (e: StreamResolveException) {
                if (e.reason !in NEWPIPE_REASONS) {
                    TrackLog.w(VIDEO_TAG, "video: no picture (${e.reason}): ${e.message}", about = videoId)
                    return null
                }
                TrackLog.w(VIDEO_TAG, "video: InnerTubeX found no picture (${e.reason}); asking NewPipe", about = videoId)
                try {
                    extractNewPipe(videoId, maxHeight)
                } catch (c: CancellationException) {
                    throw c
                } catch (n: Exception) {
                    TrackLog.w(VIDEO_TAG, "video: NewPipe found none either: ${n.javaClass.simpleName}: ${n.message}", about = videoId)
                    null
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                TrackLog.w(VIDEO_TAG, "video: failed (${e.javaClass.simpleName}: ${e.message})", about = videoId)
                null
            }
        }

        private suspend fun withVisionOsFallback(
            videoId: String,
            maxHeight: Int,
            visionOsDelayMs: Long,
            extractUsual: suspend (videoId: String, maxHeight: Int, ageRestricted: Boolean) -> DesktopVideoStream?,
            extractVisionOs: suspend (videoId: String, maxHeight: Int) -> DesktopVideoStream?,
        ): DesktopVideoStream? = coroutineScope {
            val usual = async {
                attempt { extractUsualWithAgeEscalation(videoId, maxHeight, extractUsual) }
            }
            val early = withTimeoutOrNull(visionOsDelayMs) { usual.await() }
            if (early?.isSuccess == true) {
                return@coroutineScope early.getOrThrow()
            }

            TrackLog.d(
                VIDEO_TAG,
                if (early == null) "video: nothing after ${visionOsDelayMs}ms; asking visionOS alongside"
                else "video: usual clients failed; asking visionOS",
                about = videoId,
            )
            val vision = async { attempt { extractVisionOs(videoId, maxHeight) } }
            val usualFirst = early == null && select {
                usual.onAwait { true }
                vision.onAwait { false }
            }
            if (usualFirst) {
                val result = usual.await()
                if (result.isSuccess) {
                    vision.cancel()
                    return@coroutineScope result.getOrThrow()
                }
            }
            val found = vision.await().getOrNull()
            if (found != null) {
                usual.cancel()
                TrackLog.d(VIDEO_TAG, "video: visionOS found the picture", about = videoId)
                return@coroutineScope found
            }
            usual.await().getOrThrow()
        }

        private suspend fun extractUsualWithAgeEscalation(
            videoId: String,
            maxHeight: Int,
            extractUsual: suspend (videoId: String, maxHeight: Int, ageRestricted: Boolean) -> DesktopVideoStream?,
        ): DesktopVideoStream? {
            val plain = try {
                extractUsual(videoId, maxHeight, false)
            } catch (e: StreamResolveException) {
                if (e.reason !in ESCALATED_REASONS) throw e
                null
            }
            if (plain != null) return plain
            TrackLog.d(VIDEO_TAG, "video: nothing asked plainly; asking as age-restricted", about = videoId)
            return extractUsual(videoId, maxHeight, true)
        }

        private suspend inline fun <T> attempt(block: () -> T): Result<T> =
            try {
                Result.success(block())
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Result.failure(e)
            }

        private fun InnerTubeXResolver.VideoStream.toDesktopVideoStream(videoId: String): DesktopVideoStream =
            DesktopVideoStream(
                videoId = videoId,
                url = url,
                width = width,
                height = height,
                headers = headers,
                mimeType = mimeType,
                codecs = codecs,
            )
    }
}
