package com.music.openchord.desktop.audio

import com.music.bitchord.playback.audiolab.AudioLabState
import com.music.bitchord.playback.audiolab.VolumeCurveSettings
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Immutable UI-ready playback state snapshot emitted by [MpvAudioEngine]. */
data class PlaybackStateSnapshot(
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1f,
    val speed: Float = 1f,
    val error: String? = null,
    val mpvMissing: Boolean = false,
)

/** Audio output device reported by `mpv` (`audio-device-list`). */
data class AudioDeviceInfo(
    val name: String,
    val description: String,
)

/**
 * Coordinates desktop audio playback via an `mpv` JSON-IPC session.
 *
 * Enforces monotonic [generation] guards so stale `end-file` notifications from superseded
 * tracks never advance the queue, and resets per-track HTTP headers on every load.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MpvAudioEngine(
    private val sessionFactory: suspend () -> MpvIpcSession,
    private val onCloseTransport: () -> Unit = {},
    externalScope: CoroutineScope? = null,
    private val onPrepareVideoWid: (suspend (wid: Long?, hasActiveSession: Boolean) -> Boolean)? = null,
) {
    private constructor(
        supervisor: MpvProcessSupervisor,
        externalScope: CoroutineScope?,
    ) : this(
        sessionFactory = {
            val launched = supervisor.start()
            MpvIpcClient.connect(
                endpoint = launched.endpoint,
                isWindows = launched.isWindows,
                isProcessAlive = supervisor::isAlive,
            )
        },
        onCloseTransport = { supervisor.close() },
        externalScope = externalScope,
        onPrepareVideoWid = { wid, hasActiveSession ->
            val normalized = wid?.takeIf { it > 0L }
            if (!hasActiveSession && !supervisor.isAlive()) {
                supervisor.setVideoWid(normalized)
                false
            } else if (supervisor.currentVideoWid() == normalized && supervisor.isAlive()) {
                false
            } else {
                supervisor.restartForVideo(normalized)
                true
            }
        },
    )

    /** Production constructor launching a managed [MpvProcessSupervisor] using [dataDir]. */
    constructor(
        dataDir: Path,
        overridePath: () -> String? = { null },
        externalScope: CoroutineScope? = null,
    ) : this(
        supervisor = MpvProcessSupervisor(dataDir = dataDir, overridePath = overridePath),
        externalScope = externalScope,
    )

    private val ownedScope: CoroutineScope? =
        if (externalScope == null) CoroutineScope(SupervisorJob() + Dispatchers.IO) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!
    private val controlDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val connectionMutex = Mutex()
    private val commandMutex = Mutex()
    private val isShutdown = AtomicBoolean(false)

    private val requestedGeneration = AtomicLong(0L)
    private val armedGeneration = AtomicLong(0L)
    private val _armedTrackGeneration = MutableStateFlow(0L)
    internal val armedTrackGeneration: StateFlow<Long> = _armedTrackGeneration.asStateFlow()

    private fun setArmedGeneration(generation: Long) {
        armedGeneration.set(generation)
        _armedTrackGeneration.value = generation
    }

    private fun takeArmedGeneration(): Long {
        val gen = armedGeneration.getAndSet(0L)
        if (gen != 0L) _armedTrackGeneration.value = 0L
        return gen
    }

    @Volatile
    private var activeSession: MpvIpcSession? = null

    @Volatile
    private var eventCollectorJob: Job? = null

    @Volatile
    private var audioMeterJob: Job? = null

    @Volatile
    private var audioMeteringEnabled: Boolean = false

    @Volatile
    private var audioMeterFilterAttached: Boolean = false

    @Volatile
    private var audioMeterSupported: Boolean = true

    @Volatile
    private var desiredVolume: Float = 1f

    @Volatile
    private var desiredSpeed: Float = 1f

    @Volatile
    private var desiredAudioDevice: String? = null

    @Volatile
    private var desiredAudioFilter: String = ""

    @Volatile
    private var desiredPitchCorrection: Boolean = true

    @Volatile
    private var desiredPitch: Double = 1.0

    @Volatile
    private var desiredVolumeCurve: VolumeCurveSettings = VolumeCurveSettings()

    @Volatile
    private var lastLegacyEqEnabled: Boolean = false

    @Volatile
    private var lastLegacyEqBands: List<Float> = emptyList()

    @Volatile
    private var lastAudioLabState: AudioLabState = AudioLabState()

    @Volatile
    private var lastSoundStyle: com.music.bitchord.playback.SoundStyle = com.music.bitchord.playback.SoundStyle.ORIGINAL

    @Volatile
    private var lastSoundPitchSemitones: Int = 0

    @Volatile
    private var lastSoundOctave: com.music.bitchord.playback.SoundOctave = com.music.bitchord.playback.SoundOctave.ORIGINAL

    @Volatile
    private var lastSoundRoom: com.music.bitchord.playback.SoundRoom = com.music.bitchord.playback.SoundRoom.QUIET

    @Volatile
    private var lastBasePlaybackSpeed: Float = 1f

    @Volatile
    private var desiredVideoWid: Long? = null

    @Volatile
    private var currentTrackUrl: String? = null

    @Volatile
    private var currentTrackHeaders: Map<String, String> = emptyMap()

    @Volatile
    private var queuedNextUrl: String? = null

    @Volatile
    private var queuedNextHeaders: Map<String, String> = emptyMap()

    private val _videoAttached = MutableStateFlow(false)
    val videoAttached: StateFlow<Boolean> = _videoAttached.asStateFlow()

    private val _state = MutableStateFlow(PlaybackStateSnapshot())
    val state: StateFlow<PlaybackStateSnapshot> = _state.asStateFlow()

    private val _devices = MutableStateFlow<List<AudioDeviceInfo>>(emptyList())
    val devices: StateFlow<List<AudioDeviceInfo>> = _devices.asStateFlow()

    private val _activeSampleRateHz = MutableStateFlow<Int?>(null)
    val activeSampleRateHz: StateFlow<Int?> = _activeSampleRateHz.asStateFlow()

    private val _trackEnded = MutableSharedFlow<Long>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val trackEnded: SharedFlow<Long> = _trackEnded.asSharedFlow()

    /**
     * Attaches an OS window handle ([wid]) for `mpv --wid` video rendering.
     *
     * If a track is already loaded in a headless `--no-video` session, the `mpv` subprocess
     * restarts with `--wid` and resumes at the current playback position without resetting
     * the queue, falling back gracefully to `--no-video` if video mode fails.
     */
    fun attachVideoSurface(wid: Long) {
        if (isShutdown.get() || wid <= 0L) return
        if (desiredVideoWid == wid && _videoAttached.value) return
        desiredVideoWid = wid
        _videoAttached.value = true
        applyVideoSurfaceAsync(wid)
    }

    /**
     * Detaches the active video window handle and returns `mpv` to headless `--no-video` mode,
     * preserving the current playback position and queue.
     */
    fun detachVideoSurface() {
        if (isShutdown.get()) return
        if (desiredVideoWid == null && !_videoAttached.value) return
        desiredVideoWid = null
        _videoAttached.value = false
        applyVideoSurfaceAsync(null)
    }

    private fun applyVideoSurfaceAsync(targetWid: Long?) {
        scope.launch(controlDispatcher) {
            commandMutex.withLock {
                if (isShutdown.get() || desiredVideoWid != targetWid) return@withLock
                val prepare = onPrepareVideoWid
                if (prepare == null) {
                    val session = activeSession ?: return@withLock
                    runCatching {
                        session.sendCommand(
                            JsonPrimitive("set_property"),
                            JsonPrimitive("wid"),
                            JsonPrimitive(targetWid ?: 0L),
                        )
                    }
                    return@withLock
                }

                val hadSession = activeSession != null
                if (!hadSession) {
                    runCatching { prepare(targetWid, false) }
                        .onFailure {
                            if (targetWid != null) {
                                _videoAttached.value = false
                                desiredVideoWid = null
                                runCatching { prepare(null, false) }
                            }
                        }
                    return@withLock
                }

                val resumeUrl = currentTrackUrl
                val resumeHeaders = currentTrackHeaders
                val resumeGen = requestedGeneration.get()
                val resumePosMs = _state.value.positionMs.coerceAtLeast(0L)
                val wasPlaying = _state.value.isPlaying
                val nextUrl = queuedNextUrl
                val nextHeaders = queuedNextHeaders

                // Disarm before tearing down the old session so its EOF/Shutdown never fires trackEnded.
                setArmedGeneration(0L)
                val oldSession = activeSession
                activeSession = null
                eventCollectorJob?.cancel()
                eventCollectorJob = null
                runCatching { oldSession?.close() }

                val restarted = runCatching { prepare(targetWid, true) }.getOrElse {
                    if (targetWid != null) {
                        _videoAttached.value = false
                        desiredVideoWid = null
                        runCatching { prepare(null, true) }.getOrDefault(true)
                    } else {
                        false
                    }
                }
                if (!restarted && resumeUrl == null) return@withLock

                if (resumeUrl != null && !isShutdown.get() && requestedGeneration.get() == resumeGen) {
                    val newSession = ensureSession() ?: return@withLock
                    runCatching {
                        loadOnSession(
                            session = newSession,
                            generation = resumeGen,
                            url = resumeUrl,
                            headers = resumeHeaders,
                            startPlaying = wasPlaying,
                            startPositionMs = resumePosMs,
                        )
                        if (nextUrl != null) {
                            val headerValue = formatHeaderEntries(nextHeaders).joinToString(",")
                            val options = JsonObject(
                                mapOf("http-header-fields" to JsonPrimitive(headerValue)),
                            )
                            loadfileWithFallback(newSession, nextUrl, "append", options)
                        }
                    }
                }
            }
        }
    }

    /**
     * Replaces the current playback item with [url] and [headers] under [generation].
     *
     * Any `end-file` events from earlier generations are ignored until this load completes.
     */
    suspend fun loadTrack(
        generation: Long,
        url: String,
        headers: Map<String, String> = emptyMap(),
        startPlaying: Boolean = true,
        startPositionMs: Long = 0L,
    ) {
        if (isShutdown.get()) return
        requestedGeneration.set(generation)
        setArmedGeneration(0L)
        currentTrackUrl = url
        currentTrackHeaders = headers
        queuedNextUrl = null
        queuedNextHeaders = emptyMap()

        _state.update {
            it.copy(
                isPlaying = startPlaying,
                isLoading = true,
                positionMs = startPositionMs.coerceAtLeast(0L),
                durationMs = 0L,
                error = null,
            )
        }

        commandMutex.withLock {
            if (isShutdown.get() || requestedGeneration.get() != generation) return
            val session = ensureSession() ?: return

            try {
                loadOnSession(
                    session = session,
                    generation = generation,
                    url = url,
                    headers = headers,
                    startPlaying = startPlaying,
                    startPositionMs = startPositionMs,
                )
            } catch (t: Throwable) {
                if (requestedGeneration.get() == generation) {
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isLoading = false,
                            error = t.message ?: "Failed to load track",
                        )
                    }
                }
            }
        }
    }

    private suspend fun loadOnSession(
        session: MpvIpcSession,
        generation: Long,
        url: String,
        headers: Map<String, String>,
        startPlaying: Boolean,
        startPositionMs: Long,
    ) {
        val headerEntries = formatHeaderEntries(headers)
        session.sendCommand(
            JsonPrimitive("set_property"),
            JsonPrimitive("http-header-fields"),
            JsonArray(headerEntries.map(::JsonPrimitive)),
        )

        val loadOptions = JsonObject(
            buildMap {
                put("pause", JsonPrimitive(if (startPlaying) "no" else "yes"))
                if (startPositionMs > 0L) {
                    // mpv 0.38+ requires every value in the loadfile options map to be a string.
                    put("start", JsonPrimitive(String.format(Locale.ROOT, "%.3f", startPositionMs / 1000.0)))
                }
            },
        )
        loadfileWithFallback(session, url, "replace", loadOptions, startPositionMs)

        session.sendCommand(
            JsonPrimitive("set_property"),
            JsonPrimitive("pause"),
            JsonPrimitive(!startPlaying),
        )

        if (requestedGeneration.get() == generation) {
            setArmedGeneration(generation)
            _state.update {
                it.copy(
                    isPlaying = startPlaying,
                    isLoading = false,
                    error = null,
                )
            }
        }
    }

    /**
     * Queues [url] for gapless playback after the current track, or clears queued items when null.
     */
    suspend fun queueNext(
        url: String?,
        headers: Map<String, String> = emptyMap(),
    ) {
        if (isShutdown.get()) return
        commandMutex.withLock {
            queuedNextUrl = url
            queuedNextHeaders = if (url != null) headers else emptyMap()
            val session = activeSession ?: return
            runCatching {
                session.sendCommand(JsonPrimitive("playlist-clear"))
                if (url != null) {
                    val headerValue = formatHeaderEntries(headers).joinToString(",")
                    val options = JsonObject(
                        mapOf("http-header-fields" to JsonPrimitive(headerValue)),
                    )
                    loadfileWithFallback(session, url, "append", options)
                }
            }
        }
    }

    /** Toggles between playing and paused states. */
    fun togglePlayPause() {
        setPlaying(!_state.value.isPlaying)
    }

    /** Sets playback paused (`false`) or playing (`true`). */
    fun setPlaying(playing: Boolean) {
        if (isShutdown.get()) return
        _state.update { it.copy(isPlaying = playing) }
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("pause"),
                JsonPrimitive(!playing),
            )
        }
    }

    /** Seeks to [ms] clamped within `[0, durationMs]` when duration is known. */
    fun seekMs(ms: Long) {
        if (isShutdown.get()) return
        val duration = _state.value.durationMs
        val clampedMs = if (duration > 0L) ms.coerceIn(0L, duration) else ms.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = clampedMs) }
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("seek"),
                JsonPrimitive(clampedMs / 1000.0),
                JsonPrimitive("absolute"),
            )
        }
    }

    /** Scales normalized volume [fraction] (`0f..1f`) to `mpv` `0..100` range, applying any active [VolumeCurveSettings]. */
    fun setVolume(fraction: Float) {
        if (isShutdown.get()) return
        val clamped = fraction.coerceIn(0f, 1f)
        desiredVolume = clamped
        _state.update { it.copy(volume = clamped) }
        val mpvVol = effectiveMpvVolume(clamped)
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("volume"),
                JsonPrimitive(mpvVol),
            )
        }
    }

    /** Sets playback speed multiplier (e.g. `1.0f`). */
    fun setSpeed(speed: Float) {
        if (isShutdown.get()) return
        val clamped = speed.coerceIn(0.1f, 8f)
        lastBasePlaybackSpeed = clamped
        val effective = (clamped.toDouble() * lastAudioLabState.playback.normalized().speed.toDouble())
            .toFloat()
            .coerceIn(0.1f, 8f)
        desiredSpeed = effective
        _state.update { it.copy(speed = effective) }
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("speed"),
                JsonPrimitive(effective.toDouble()),
            )
        }
    }

    /** Selects an output audio device by `mpv` device [name]. */
    fun selectAudioDevice(name: String) {
        if (isShutdown.get()) return
        desiredAudioDevice = name
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("audio-device"),
                JsonPrimitive(name),
            )
        }
    }

    /** Applies the 7-band manual equalizer over IPC (`set_property af ...`). */
    fun setEqualizer(enabled: Boolean, bandsDb: List<Float>) {
        if (isShutdown.get()) return
        lastLegacyEqEnabled = enabled
        lastLegacyEqBands = bandsDb
        val lab = lastAudioLabState
        val hasSheetEffects = lastSoundStyle != com.music.bitchord.playback.SoundStyle.ORIGINAL ||
            lastSoundRoom != com.music.bitchord.playback.SoundRoom.QUIET
        val filterChain = if (lab.shapesSound || hasSheetEffects) {
            MpvAudioLabFilterGraph.build(
                state = lab,
                legacyEqEnabled = enabled,
                legacyEqBands = bandsDb,
                soundStyle = lastSoundStyle,
                soundPitchSemitones = lastSoundPitchSemitones,
                soundOctave = lastSoundOctave,
                soundRoom = lastSoundRoom,
                basePlaybackSpeed = lastBasePlaybackSpeed,
            ).af
        } else {
            MpvEqualizer.buildFilterChain(enabled, bandsDb)
        }
        desiredAudioFilter = filterChain
        audioMeterFilterAttached = false
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("af"),
                JsonPrimitive(filterChain),
            )
            if (audioMeteringEnabled && audioMeterSupported) {
                attachAudioMeterFilterLocked(session)
            }
        }
    }

    /**
     * Applies full Mochy [AudioLabState] over `mpv` IPC: ordered `af` filtergraph, `speed`,
     * `audio-pitch-correction`, `pitch`, and nonlinear [VolumeCurveSettings] mapping.
     */
    fun applyAudioLab(state: AudioLabState) {
        if (isShutdown.get()) return
        val prevCurve = desiredVolumeCurve
        val prevLab = lastAudioLabState
        lastAudioLabState = state
        val plan = MpvAudioLabFilterGraph.build(
            state = state,
            legacyEqEnabled = lastLegacyEqEnabled,
            legacyEqBands = lastLegacyEqBands,
            soundStyle = lastSoundStyle,
            soundPitchSemitones = lastSoundPitchSemitones,
            soundOctave = lastSoundOctave,
            soundRoom = lastSoundRoom,
            basePlaybackSpeed = lastBasePlaybackSpeed,
        )
        desiredAudioFilter = plan.af
        desiredPitchCorrection = plan.audioPitchCorrection
        desiredPitch = plan.pitch
        desiredVolumeCurve = plan.volumeCurve

        val speedChanged = !state.playback.isNormal || !prevLab.playback.isNormal || kotlin.math.abs(plan.speed - desiredSpeed) > 1e-3
        if (speedChanged) {
            desiredSpeed = plan.speed.toFloat().coerceIn(0.1f, 8f)
            _state.update { it.copy(speed = desiredSpeed) }
        }
        val curveChanged = prevCurve != plan.volumeCurve
        val mappedVolume = effectiveMpvVolume(desiredVolume)
        audioMeterFilterAttached = false

        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("af"),
                JsonPrimitive(plan.af),
            )
            if (audioMeteringEnabled && audioMeterSupported) {
                attachAudioMeterFilterLocked(session)
            }
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("audio-pitch-correction"),
                JsonPrimitive(if (plan.audioPitchCorrection) "yes" else "no"),
            )
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("pitch"),
                JsonPrimitive(plan.pitch),
            )
            if (speedChanged) {
                session.sendCommand(
                    JsonPrimitive("set_property"),
                    JsonPrimitive("speed"),
                    JsonPrimitive(plan.speed),
                )
            }
            if (curveChanged) {
                session.sendCommand(
                    JsonPrimitive("set_property"),
                    JsonPrimitive("volume"),
                    JsonPrimitive(mappedVolume),
                )
            }
        }
    }

    /**
     * Applies the Sound & Lyric Offset sheet's live effects (`style`, `pitch`, `octave`, `room`, `speed`)
     * directly over `mpv` IPC without disturbing Audio Lab or 7-band EQ settings.
     */
    fun applySoundEffects(
        style: com.music.bitchord.playback.SoundStyle,
        pitchSemitones: Int,
        octave: com.music.bitchord.playback.SoundOctave,
        room: com.music.bitchord.playback.SoundRoom,
        speed: Float,
    ) {
        if (isShutdown.get()) return
        lastSoundStyle = style
        lastSoundPitchSemitones = pitchSemitones.coerceIn(-6, 6)
        lastSoundOctave = octave
        lastSoundRoom = room
        lastBasePlaybackSpeed = com.music.bitchord.playback.clampSoundSpeed(speed)
        val plan = MpvAudioLabFilterGraph.build(
            state = lastAudioLabState,
            legacyEqEnabled = lastLegacyEqEnabled,
            legacyEqBands = lastLegacyEqBands,
            soundStyle = lastSoundStyle,
            soundPitchSemitones = lastSoundPitchSemitones,
            soundOctave = lastSoundOctave,
            soundRoom = lastSoundRoom,
            basePlaybackSpeed = lastBasePlaybackSpeed,
        )
        desiredAudioFilter = plan.af
        desiredPitchCorrection = plan.audioPitchCorrection
        desiredPitch = plan.pitch
        desiredSpeed = plan.speed.toFloat().coerceIn(0.1f, 8f)
        _state.update { it.copy(speed = desiredSpeed) }
        audioMeterFilterAttached = false

        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("af"),
                JsonPrimitive(plan.af),
            )
            if (audioMeteringEnabled && audioMeterSupported) {
                attachAudioMeterFilterLocked(session)
            }
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("audio-pitch-correction"),
                JsonPrimitive(if (plan.audioPitchCorrection) "yes" else "no"),
            )
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("pitch"),
                JsonPrimitive(plan.pitch),
            )
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("speed"),
                JsonPrimitive(plan.speed),
            )
        }
    }

    /**
     * Enables or disables lightweight `astats` audio level polling for Desktop visualizers
     * and border lights. Off by default so headless playback and mock-session tests stay clean.
     */
    fun setAudioMeteringEnabled(enabled: Boolean) {
        if (isShutdown.get() || audioMeteringEnabled == enabled) return
        audioMeteringEnabled = enabled
        if (!enabled) {
            audioMeterJob?.cancel()
            audioMeterJob = null
            return
        }
        if (audioMeterJob?.isActive == true) return
        audioMeterJob = scope.launch(Dispatchers.IO) {
            while (kotlinx.coroutines.currentCoroutineContext()[Job]?.isActive == true &&
                audioMeteringEnabled &&
                !isShutdown.get()
            ) {
                val session = activeSession
                if (session != null && _state.value.isPlaying && audioMeterSupported) {
                    if (!audioMeterFilterAttached) {
                        commandMutex.withLock {
                            if (activeSession === session && audioMeteringEnabled && audioMeterSupported) {
                                attachAudioMeterFilterLocked(session)
                            }
                        }
                    }
                    if (audioMeterFilterAttached) {
                        val response = runCatching {
                            session.sendCommand(
                                JsonPrimitive("get_property"),
                                JsonPrimitive(DesktopAudioMeter.METADATA_PROPERTY),
                            )
                        }.getOrNull()
                        if (response != null) {
                            DesktopAudioMeter.ingest(response)
                        }
                    }
                }
                kotlinx.coroutines.delay(38L)
            }
        }
    }

    private suspend fun attachAudioMeterFilterLocked(session: MpvIpcSession) {
        if (audioMeterFilterAttached || !audioMeterSupported) return
        val result = runCatching {
            session.sendCommand(
                JsonPrimitive("af"),
                JsonPrimitive("add"),
                JsonPrimitive(DesktopAudioMeter.FILTER_SPEC),
            )
        }
        if (result.isSuccess) {
            audioMeterFilterAttached = true
        } else {
            // Older/custom mpv builds without lavfi astats degrade gracefully without breaking audio.
            audioMeterSupported = false
        }
    }

    internal fun effectiveMpvVolume(logicalFraction: Float): Double =
        desiredVolumeCurve.gain(logicalFraction.coerceIn(0f, 1f)).toDouble() * 100.0

    /** Terminates IPC and supervised `mpv` process resources cleanly. */
    fun shutdown() {
        if (!isShutdown.compareAndSet(false, true)) return
        audioMeteringEnabled = false
        audioMeterJob?.cancel()
        audioMeterJob = null
        setArmedGeneration(0L)
        eventCollectorJob?.cancel()
        eventCollectorJob = null
        val session = activeSession
        activeSession = null
        runCatching { session?.close() }
        runCatching { onCloseTransport() }
        ownedScope?.cancel()
    }

    private suspend fun ensureSession(): MpvIpcSession? {
        activeSession?.let { return it }
        return connectionMutex.withLock {
            activeSession?.let { return@withLock it }
            if (isShutdown.get()) return@withLock null

            val session = try {
                sessionFactory()
            } catch (missing: MissingMpvException) {
                _state.update {
                    it.copy(
                        mpvMissing = true,
                        isPlaying = false,
                        isLoading = false,
                        error = missing.message ?: "mpv binary not found",
                    )
                }
                return@withLock null
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isLoading = false,
                        error = t.message ?: "Failed to start mpv",
                    )
                }
                return@withLock null
            }

            eventCollectorJob?.cancel()
            eventCollectorJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                session.events.collect { event -> handleEvent(event, session) }
            }

            try {
                for ((id, property) in OBSERVED_PROPERTIES) {
                    session.observeProperty(id, property)
                }
                session.sendCommand(
                    JsonPrimitive("set_property"),
                    JsonPrimitive("volume"),
                    JsonPrimitive(effectiveMpvVolume(desiredVolume)),
                )
                if (desiredSpeed != 1f) {
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("speed"),
                        JsonPrimitive(desiredSpeed.toDouble()),
                    )
                }
                if (!desiredPitchCorrection) {
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("audio-pitch-correction"),
                        JsonPrimitive("no"),
                    )
                }
                if (kotlin.math.abs(desiredPitch - 1.0) > 1e-4) {
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("pitch"),
                        JsonPrimitive(desiredPitch),
                    )
                }
                desiredAudioDevice?.let { deviceName ->
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("audio-device"),
                        JsonPrimitive(deviceName),
                    )
                }
                val initialFilter = desiredAudioFilter
                if (initialFilter.isNotEmpty()) {
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("af"),
                        JsonPrimitive(initialFilter),
                    )
                }
            } catch (t: Throwable) {
                eventCollectorJob?.cancel()
                eventCollectorJob = null
                runCatching { session.close() }
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isLoading = false,
                        error = t.message ?: "Failed to initialize mpv session",
                    )
                }
                return@withLock null
            }

            _state.update { it.copy(mpvMissing = false) }
            audioMeterFilterAttached = false
            activeSession = session
            session
        }
    }

    private fun handleEvent(event: MpvEvent, sourceSession: MpvIpcSession) {
        if (activeSession !== sourceSession && activeSession != null) return
        when (event) {
            is MpvEvent.PropertyChange -> handlePropertyChange(event)
            is MpvEvent.EndFile -> handleEndFile(event)
            MpvEvent.Shutdown -> {
                setArmedGeneration(0L)
                if (activeSession === sourceSession) {
                    activeSession = null
                    runCatching { sourceSession.close() }
                }
                _state.update { it.copy(isPlaying = false, isLoading = false) }
            }
        }
    }

    private fun handlePropertyChange(event: MpvEvent.PropertyChange) {
        val data = event.data ?: return
        when (event.name) {
            "pause" -> {
                data.jsonPrimitive.booleanOrNull?.let { paused ->
                    _state.update { it.copy(isPlaying = !paused) }
                }
            }
            "time-pos" -> {
                data.jsonPrimitive.doubleOrNull?.let { sec ->
                    val ms = (sec * 1000.0).toLong().coerceAtLeast(0L)
                    _state.update { it.copy(positionMs = ms) }
                }
            }
            "duration" -> {
                data.jsonPrimitive.doubleOrNull?.let { sec ->
                    val ms = (sec * 1000.0).toLong().coerceAtLeast(0L)
                    _state.update { it.copy(durationMs = ms) }
                }
            }
            "volume" -> {
                if (!desiredVolumeCurve.enabled) {
                    data.jsonPrimitive.doubleOrNull?.let { vol ->
                        val frac = (vol / 100.0).toFloat().coerceIn(0f, 1f)
                        _state.update { it.copy(volume = frac) }
                    }
                }
            }
            "speed" -> {
                data.jsonPrimitive.doubleOrNull?.let { spd ->
                    _state.update { it.copy(speed = spd.toFloat()) }
                }
            }
            "paused-for-cache" -> {
                data.jsonPrimitive.booleanOrNull?.let { buffering ->
                    _state.update { it.copy(isLoading = buffering) }
                }
            }
            "audio-device-list" -> {
                val parsed = runCatching {
                    data.jsonArray.mapNotNull { entry ->
                        val obj = entry.jsonObject
                        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: name
                        AudioDeviceInfo(name = name, description = desc)
                    }
                }.getOrNull()
                if (parsed != null) {
                    _devices.value = parsed
                }
            }
            "audio-params/samplerate" -> {
                val rate = data.jsonPrimitive.intOrNull
                    ?: data.jsonPrimitive.doubleOrNull?.toInt()
                _activeSampleRateHz.value = rate
            }
        }
    }

    private fun handleEndFile(event: MpvEvent.EndFile) {
        when (event.reason) {
            "eof" -> {
                val gen = takeArmedGeneration()
                if (gen > 0L && gen == requestedGeneration.get()) {
                    _trackEnded.tryEmit(gen)
                }
            }
            "error" -> {
                setArmedGeneration(0L)
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isLoading = false,
                        error = event.error ?: "Playback failed",
                    )
                }
            }
        }
    }

    private fun sendControlCommand(block: suspend (MpvIpcSession) -> Unit) {
        scope.launch(controlDispatcher) {
            commandMutex.withLock {
                val session = activeSession ?: return@withLock
                runCatching { block(session) }
            }
        }
    }

    private suspend fun loadfileWithFallback(
        session: MpvIpcSession,
        url: String,
        mode: String,
        options: JsonObject,
        startPositionMs: Long = 0L,
    ) {
        try {
            session.sendCommand(
                JsonPrimitive("loadfile"),
                JsonPrimitive(url),
                JsonPrimitive(mode),
                options,
            )
            return
        } catch (_: MpvIpcException) {
            // Fall through to mpv 0.38+ explicit insert-at-index signature.
        }
        try {
            // mpv 0.38.0 requires explicit integer insert-at-index before options map.
            session.sendCommand(
                JsonPrimitive("loadfile"),
                JsonPrimitive(url),
                JsonPrimitive(mode),
                JsonPrimitive(-1),
                options,
            )
            return
        } catch (_: MpvIpcException) {
            // Final fallback: load without per-file options and seek explicitly if needed.
        }
        session.sendCommand(
            JsonPrimitive("loadfile"),
            JsonPrimitive(url),
            JsonPrimitive(mode),
        )
        if (startPositionMs > 0L && mode == "replace") {
            runCatching {
                session.sendCommand(
                    JsonPrimitive("seek"),
                    JsonPrimitive(startPositionMs / 1000.0),
                    JsonPrimitive("absolute"),
                )
            }
        }
    }

    private fun formatHeaderEntries(headers: Map<String, String>): List<String> =
        headers.entries.mapNotNull { (rawKey, rawValue) ->
            val key = rawKey.replace("\r", "").replace("\n", "").trim()
            if (key.isEmpty()) return@mapNotNull null
            val value = rawValue.replace("\r", "").replace("\n", "").trim()
            "$key: $value"
        }

    private companion object {
        val OBSERVED_PROPERTIES = listOf(
            1 to "pause",
            2 to "time-pos",
            3 to "duration",
            4 to "volume",
            5 to "speed",
            6 to "paused-for-cache",
            7 to "audio-device-list",
            8 to "audio-params/samplerate",
        )
    }
}
