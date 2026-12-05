package com.music.openchord.desktop.audio

import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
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

    @Volatile
    private var activeSession: MpvIpcSession? = null

    @Volatile
    private var eventCollectorJob: Job? = null

    @Volatile
    private var desiredVolume: Float = 1f

    @Volatile
    private var desiredSpeed: Float = 1f

    @Volatile
    private var desiredAudioDevice: String? = null

    @Volatile
    private var desiredAudioFilter: String = ""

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
     * Replaces the current playback item with [url] and [headers] under [generation].
     *
     * Any `end-file` events from earlier generations are ignored until this load completes.
     */
    suspend fun loadTrack(
        generation: Long,
        url: String,
        headers: Map<String, String> = emptyMap(),
        startPlaying: Boolean = true,
    ) {
        if (isShutdown.get()) return
        requestedGeneration.set(generation)
        armedGeneration.set(0L)

        _state.update {
            it.copy(
                isPlaying = startPlaying,
                isLoading = true,
                positionMs = 0L,
                durationMs = 0L,
                error = null,
            )
        }

        commandMutex.withLock {
            if (isShutdown.get() || requestedGeneration.get() != generation) return
            val session = ensureSession() ?: return

            try {
                val headerEntries = formatHeaderEntries(headers)
                session.sendCommand(
                    JsonPrimitive("set_property"),
                    JsonPrimitive("http-header-fields"),
                    JsonArray(headerEntries.map(::JsonPrimitive)),
                )

                val loadOptions = JsonObject(
                    mapOf("pause" to JsonPrimitive(if (startPlaying) "no" else "yes")),
                )
                loadfileWithFallback(session, url, "replace", loadOptions)

                session.sendCommand(
                    JsonPrimitive("set_property"),
                    JsonPrimitive("pause"),
                    JsonPrimitive(!startPlaying),
                )

                if (requestedGeneration.get() == generation) {
                    armedGeneration.set(generation)
                    _state.update {
                        it.copy(
                            isPlaying = startPlaying,
                            isLoading = false,
                            error = null,
                        )
                    }
                }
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

    /**
     * Queues [url] for gapless playback after the current track, or clears queued items when null.
     */
    suspend fun queueNext(
        url: String?,
        headers: Map<String, String> = emptyMap(),
    ) {
        if (isShutdown.get()) return
        commandMutex.withLock {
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

    /** Scales normalized volume [fraction] (`0f..1f`) to `mpv` `0..100` range. */
    fun setVolume(fraction: Float) {
        if (isShutdown.get()) return
        val clamped = fraction.coerceIn(0f, 1f)
        desiredVolume = clamped
        _state.update { it.copy(volume = clamped) }
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("volume"),
                JsonPrimitive(clamped * 100.0),
            )
        }
    }

    /** Sets playback speed multiplier (e.g. `1.0f`). */
    fun setSpeed(speed: Float) {
        if (isShutdown.get()) return
        val clamped = speed.coerceIn(0.25f, 4f)
        desiredSpeed = clamped
        _state.update { it.copy(speed = clamped) }
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("speed"),
                JsonPrimitive(clamped.toDouble()),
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
        val filterChain = MpvEqualizer.buildFilterChain(enabled, bandsDb)
        desiredAudioFilter = filterChain
        sendControlCommand { session ->
            session.sendCommand(
                JsonPrimitive("set_property"),
                JsonPrimitive("af"),
                JsonPrimitive(filterChain),
            )
        }
    }

    /** Terminates IPC and supervised `mpv` process resources cleanly. */
    fun shutdown() {
        if (!isShutdown.compareAndSet(false, true)) return
        armedGeneration.set(0L)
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
            eventCollectorJob = scope.launch {
                session.events.collect { event -> handleEvent(event, session) }
            }

            try {
                for ((id, property) in OBSERVED_PROPERTIES) {
                    session.observeProperty(id, property)
                }
                session.sendCommand(
                    JsonPrimitive("set_property"),
                    JsonPrimitive("volume"),
                    JsonPrimitive(desiredVolume * 100.0),
                )
                if (desiredSpeed != 1f) {
                    session.sendCommand(
                        JsonPrimitive("set_property"),
                        JsonPrimitive("speed"),
                        JsonPrimitive(desiredSpeed.toDouble()),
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
                armedGeneration.set(0L)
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
                data.jsonPrimitive.doubleOrNull?.let { vol ->
                    val frac = (vol / 100.0).toFloat().coerceIn(0f, 1f)
                    _state.update { it.copy(volume = frac) }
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
                val gen = armedGeneration.getAndSet(0L)
                if (gen > 0L && gen == requestedGeneration.get()) {
                    _trackEnded.tryEmit(gen)
                }
            }
            "error" -> {
                armedGeneration.set(0L)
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
    ) {
        try {
            session.sendCommand(
                JsonPrimitive("loadfile"),
                JsonPrimitive(url),
                JsonPrimitive(mode),
                options,
            )
        } catch (_: MpvIpcException) {
            // mpv 0.38.0 requires explicit integer insert-at-index before options map.
            session.sendCommand(
                JsonPrimitive("loadfile"),
                JsonPrimitive(url),
                JsonPrimitive(mode),
                JsonPrimitive(-1),
                options,
            )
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
