package com.music.bitchord.playback.audiolab

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlin.math.abs

sealed interface AutoEqIndexState {
    data object Loading : AutoEqIndexState
    data class Failed(val message: String) : AutoEqIndexState
    data class Ready(val models: List<AutoEqModel>) : AutoEqIndexState
}

/**
 * Shared state mutator and AutoEQ coordinator for Audio Lab across Android and Desktop.
 * Persistence is handled by [onStateChanged] provided by each platform store.
 */
@OptIn(FlowPreview::class)
class AudioLabController(
    initialState: AudioLabState,
    private val autoEqRepository: AutoEqRepository?,
    private val scope: CoroutineScope,
    private val onStateChanged: (AudioLabState) -> Unit,
) {
    private val _state = MutableStateFlow(initialState.normalized())
    val state: StateFlow<AudioLabState> = _state.asStateFlow()

    // Ephemeral per-song EQ preset (not persisted)
    private val _songPreset = MutableStateFlow<LabEqPreset?>(null)
    val songPreset: StateFlow<LabEqPreset?> = _songPreset.asStateFlow()

    // Live meters exposed from active DSP engine (Android Float32 or Desktop estimate)
    val liveLoudnessReductionDb = MutableStateFlow(0f)
    val liveStageLevels = MutableStateFlow(FloatArray(StageSource.entries.size))
    val liveMixerLevelsL = MutableStateFlow(FloatArray(8))
    val liveMixerLevelsR = MutableStateFlow(FloatArray(8))

    // AutoEQ browser state
    private val _autoEqIndex = MutableStateFlow<AutoEqIndexState>(AutoEqIndexState.Loading)
    val autoEqIndex: StateFlow<AutoEqIndexState> = _autoEqIndex.asStateFlow()

    val autoEqQuery = MutableStateFlow("")
    val autoEqResults: StateFlow<List<AutoEqModel>> = combine(_autoEqIndex, autoEqQuery.debounce(120)) { idx, q ->
        if (idx is AutoEqIndexState.Ready) AutoEqRepository.search(idx.models, q) else emptyList()
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _autoEqMeasurement = MutableStateFlow<AutoEqMeasurement?>(null)
    val autoEqMeasurement: StateFlow<AutoEqMeasurement?> = _autoEqMeasurement.asStateFlow()

    private val _autoEqBusy = MutableStateFlow<String?>(null)
    val autoEqBusy: StateFlow<String?> = _autoEqBusy.asStateFlow()

    private val _autoEqError = MutableStateFlow<String?>(null)
    val autoEqError: StateFlow<String?> = _autoEqError.asStateFlow()

    private var indexJob: Job? = null
    private var fitJob: Job? = null

    fun replaceState(next: AudioLabState, notify: Boolean = true) {
        val normalized = next.normalized()
        _state.value = normalized
        if (notify) onStateChanged(normalized)
    }

    private fun update(transform: (AudioLabState) -> AudioLabState) {
        var latest: AudioLabState? = null
        _state.update { current ->
            transform(current).normalized().also { latest = it }
        }
        latest?.let(onStateChanged)
    }

    // ---- Equalizer -------------------------------------------------------------------------

    fun setEqEnabled(enabled: Boolean) = update { it.copy(eq = it.eq.copy(enabled = enabled)) }

    fun updateEq(transform: (LabEqSettings) -> LabEqSettings) = update { s ->
        s.copy(eq = transform(s.eq))
    }

    fun editEqCurve(transform: (LabEqSettings) -> LabEqSettings) = update { s ->
        val next = transform(s.eq)
        if (next == s.eq) {
            s
        } else {
            val keptPresetId = s.eq.presetId?.takeIf { id -> s.eqPresets.any { it.id == id } }
            val updatedEq = next.copy(presetId = keptPresetId)
            val updatedPresets = if (keptPresetId != null) {
                s.eqPresets.map { p ->
                    if (p.id == keptPresetId) p.copy(nodes = updatedEq.nodes, preamp = updatedEq.preamp) else p
                }
            } else {
                s.eqPresets
            }
            s.copy(eq = updatedEq, eqPresets = updatedPresets)
        }
    }

    fun updateNode(index: Int, transform: (ParametricEqBand) -> ParametricEqBand) = editEqCurve { eq ->
        if (index !in eq.nodes.indices) eq
        else eq.copy(nodes = eq.nodes.toMutableList().also { it[index] = transform(it[index]) })
    }

    fun addNode(frequency: Double, gain: Double = 0.0): Int {
        var added = -1
        editEqCurve { eq ->
            if (eq.nodes.size >= MAX_NODES) return@editEqCurve eq
            val node = ParametricEqBand(
                frequency = frequency.coerceIn(20.0, 20_000.0),
                gain = gain.coerceIn(-Biquad.MaxGainDb, Biquad.MaxGainDb),
                q = 1.0,
                filterType = FilterType.PK,
            )
            added = eq.nodes.size
            eq.copy(nodes = eq.nodes + node)
        }
        return added
    }

    fun removeNode(index: Int) = editEqCurve { eq ->
        if (eq.nodes.size <= 1 || index !in eq.nodes.indices) eq
        else eq.copy(nodes = eq.nodes.filterIndexed { i, _ -> i != index })
    }

    fun applyEqPreset(id: String) = update { s ->
        val builtIn = LabEqPresets.BuiltIn.firstOrNull { it.id == id }
        val user = s.eqPresets.firstOrNull { it.id == id }
        val nextEq = when {
            builtIn != null -> s.eq.copy(nodes = builtIn.nodes, presetId = id)
            user != null -> s.eq.copy(nodes = user.nodes, preamp = user.preamp, presetId = id)
            else -> s.eq
        }
        s.copy(eq = nextEq)
    }

    fun resetEq() = update { s ->
        s.copy(
            eq = s.eq.copy(
                nodes = LabEqPresets.flatNodes(),
                preamp = 0.0,
                presetId = LabEqPresets.FlatId,
            ),
        )
    }

    fun setEqPreamp(db: Double) = update { s ->
        val clamped = db.coerceIn(-12.0, 6.0)
        val nextEq = s.eq.copy(preamp = clamped)
        val id = nextEq.presetId
        val nextPresets = if (id != null) {
            s.eqPresets.map { if (it.id == id) it.copy(nodes = nextEq.nodes, preamp = clamped) else it }
        } else {
            s.eqPresets
        }
        s.copy(eq = nextEq, eqPresets = nextPresets)
    }

    fun setAutoPreamp(enabled: Boolean) = updateEq { it.copy(autoPreamp = enabled) }

    fun saveEqPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        update { s ->
            val preset = LabEqPreset(
                id = "user_${System.currentTimeMillis()}",
                name = trimmed,
                nodes = s.eq.nodes,
                preamp = s.eq.preamp,
            )
            s.copy(
                eqPresets = s.eqPresets + preset,
                eq = s.eq.copy(presetId = preset.id),
            )
        }
    }

    fun renameEqPreset(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        update { s ->
            s.copy(eqPresets = s.eqPresets.map { if (it.id == id) it.copy(name = trimmed) else it })
        }
    }

    fun deleteEqPreset(id: String) = update { s ->
        val nextPresets = s.eqPresets.filterNot { it.id == id }
        val nextEq = if (s.eq.presetId == id) s.eq.copy(presetId = null) else s.eq
        s.copy(eqPresets = nextPresets, eq = nextEq)
    }

    fun useSongPreset(preset: LabEqPreset?) {
        _songPreset.value = preset
    }

    fun effectiveEqDesign(): ParametricEq? {
        val song = _songPreset.value
        val cur = _state.value.eq
        val playing = if (song == null) cur else cur.copy(
            enabled = true,
            nodes = song.nodes,
            preamp = song.preamp,
            presetId = song.id,
        )
        return LabEqDesigner.design(playing)
    }

    fun autoHeadroom(settings: LabEqSettings = _state.value.eq): Double =
        LabEqDesigner.autoHeadroom(settings)

    // ---- AutoEQ ----------------------------------------------------------------------------

    fun openAutoEq() {
        if (autoEqRepository == null) return
        if (_autoEqIndex.value !is AutoEqIndexState.Ready && indexJob?.isActive != true) {
            loadAutoEqIndex(refresh = false)
        }
        val current = _state.value.eq.correction
        if (current != null && _autoEqMeasurement.value?.entry?.path != current.path) {
            scope.launch {
                runCatching { autoEqRepository.measurement(current.toEntry()) }
                    .onSuccess { _autoEqMeasurement.value = it }
            }
        }
    }

    fun loadAutoEqIndex(refresh: Boolean) {
        val repo = autoEqRepository ?: return
        indexJob?.cancel()
        indexJob = scope.launch {
            if (_autoEqIndex.value !is AutoEqIndexState.Ready) _autoEqIndex.value = AutoEqIndexState.Loading
            _autoEqIndex.value = runCatching { AutoEqIndexState.Ready(repo.models(refresh)) }
                .getOrElse { AutoEqIndexState.Failed(it.message ?: "Couldn't reach the AutoEq database") }
        }
    }

    fun selectAutoEq(entry: AutoEqEntry) {
        val repo = autoEqRepository ?: return
        fitJob?.cancel()
        fitJob = scope.launch {
            _autoEqBusy.value = entry.path
            _autoEqError.value = null
            runCatching {
                val m = repo.measurement(entry)
                val tuning = AutoEqTuning()
                val fit = withContext(Dispatchers.Default) { repo.fitCorrection(m, tuning) }
                _autoEqMeasurement.value = m
                updateEq {
                    it.copy(
                        enabled = true,
                        correctionEnabled = true,
                        correction = AutoEqCorrection(
                            model = entry.name,
                            source = entry.source,
                            rig = entry.rig,
                            path = entry.path,
                            form = entry.form,
                            tuning = tuning,
                            filters = fit.bands,
                            preamp = fit.preamp,
                        ),
                    )
                }
            }.onFailure {
                _autoEqError.value = "Couldn't load ${entry.name}. Check your connection."
            }
            _autoEqBusy.value = null
        }
    }

    fun tuneAutoEq(transform: (AutoEqTuning) -> AutoEqTuning) {
        val repo = autoEqRepository ?: return
        val current = _state.value.eq.correction ?: return
        val m = _autoEqMeasurement.value ?: return
        val tuning = transform(current.tuning)
        updateEq { it.copy(correction = current.copy(tuning = tuning)) }
        fitJob?.cancel()
        fitJob = scope.launch {
            delay(140)
            _autoEqBusy.value = "fit"
            val fit = withContext(Dispatchers.Default) { repo.fitCorrection(m, tuning) }
            updateEq { s ->
                val c = s.correction ?: return@updateEq s
                if (c.path != current.path) s
                else s.copy(correction = c.copy(tuning = tuning, filters = fit.bands, preamp = fit.preamp))
            }
            _autoEqBusy.value = null
        }
    }

    fun setCorrectionEnabled(on: Boolean) = updateEq {
        it.copy(correctionEnabled = on, enabled = it.enabled || on)
    }

    fun clearCorrection() {
        _autoEqMeasurement.value = null
        updateEq { it.copy(correction = null) }
    }

    // ---- Audio FX --------------------------------------------------------------------------

    fun updateReverb(transform: (ReverbSettings) -> ReverbSettings) = updateFx { s ->
        s.copy(reverb = transform(s.reverb))
    }

    fun updateLoudness(transform: (LoudnessSettings) -> LoudnessSettings) = updateFx { s ->
        s.copy(loudness = transform(s.loudness))
    }

    fun updateSpatial(transform: (SpatialSettings) -> SpatialSettings) = updateFx { s ->
        s.copy(spatial = transform(s.spatial))
    }

    fun updateEightD(transform: (EightDSettings) -> EightDSettings) = updateFx { s ->
        s.copy(eightD = transform(s.eightD).normalized())
    }

    fun updatePlayback(transform: (LabPlaybackSettings) -> LabPlaybackSettings) = updateFx { s ->
        s.copy(playback = transform(s.playback).normalized())
    }

    fun updateVolume(transform: (VolumeCurveSettings) -> VolumeCurveSettings) = updateFx { s ->
        s.copy(volume = transform(s.volume))
    }

    fun updateNormalize(transform: (NormalizeSettings) -> NormalizeSettings) = update { s ->
        s.copy(normalize = transform(s.normalize))
    }

    fun updateStage(transform: (StageSettings) -> StageSettings) = updateFx { s ->
        s.copy(stage = transform(s.stage))
    }

    fun applyStagePreset(id: String) {
        val preset = StagePresets.All.firstOrNull { it.id == id } ?: return
        updateStage { StagePresets.apply(it, preset) }
    }

    fun updateStageObject(id: Int, transform: (StageObject) -> StageObject) = updateStage { s ->
        s.copy(objects = s.objects.map { if (it.id == id) transform(it) else it }, presetId = null)
    }

    fun updateStageListener(transform: (StageListener) -> StageListener) = updateStage { s ->
        s.copy(listener = transform(s.listener), presetId = null)
    }

    fun addStageObject(source: StageSource): Int? {
        var added: Int? = null
        updateStage { s ->
            val same = s.objects.filter { it.source == source }
            if (same.size >= StagePresets.MaxCopiesPerSource) return@updateStage s
            val last = same.lastOrNull()
            val id = (s.objects.maxOfOrNull { it.id } ?: -1) + 1
            val x = last?.let { if (it.x > 0.5f) it.x - 0.4f else it.x + 0.4f } ?: 0f
            added = id
            val copy = last?.copy(id = id, x = x, solo = false)
                ?: StageObject(id, source, x, if (source == StageSource.Sub) 0.05f else 0.4f, 0.5f)
            s.copy(objects = s.objects + copy, presetId = null)
        }
        return added
    }

    fun removeStageObject(id: Int) = updateStage { s ->
        val target = s.objects.firstOrNull { it.id == id } ?: return@updateStage s
        if (s.objects.count { it.source == target.source } <= 1) s
        else s.copy(objects = s.objects - target, presetId = null)
    }

    fun setOutputKind(key: String, speaker: Boolean?) = updateStage { s ->
        s.copy(outputKinds = if (speaker == null) s.outputKinds - key else s.outputKinds + (key to speaker))
    }

    // ---- Mixer -----------------------------------------------------------------------------

    fun updateMixer(transform: (MixerState) -> MixerState) = update { s ->
        s.copy(mixer = transform(s.mixer))
    }

    fun setMixerEnabled(enabled: Boolean) = updateMixer { it.copy(enabled = enabled) }

    fun addMixerBus() = updateMixer { m ->
        if (m.buses.size >= 7) return@updateMixer m
        val nextId = ((0..6).firstOrNull { id -> m.buses.none { it.id == id } }) ?: return@updateMixer m
        val bus = MixBus(id = nextId, name = "Bus ${nextId + 1}", color = nextId)
        m.copy(buses = m.buses + bus, presetId = null)
    }

    fun removeMixerBus(busId: Int) = updateMixer { m ->
        if (busId == MixerBuiltIns.MasterBusId || m.buses.size <= 1) return@updateMixer m
        val cleaned = m.buses.filterNot { it.id == busId }.map { b -> b.copy(sends = b.sends - busId) }
        m.copy(buses = cleaned, presetId = null)
    }

    fun addMixerSlot(busId: Int, kind: FxKind) = updateMixer { m ->
        val slot = MixSlot(uid = m.nextUid, kind = kind.key, values = kind.defaults)
        m.withBus(busId) { it.copy(slots = it.slots + slot) }.copy(nextUid = m.nextUid + 1, presetId = null)
    }

    fun removeMixerSlot(busId: Int, uid: Long) = updateMixer { m ->
        m.withBus(busId) { b -> b.copy(slots = b.slots.filterNot { it.uid == uid }) }.copy(presetId = null)
    }

    fun updateMixerSlotKnob(uid: Long, knobIndex: Int, value: Float) = updateMixer { m ->
        m.withSlot(uid) { slot ->
            val kind = MixerBuiltIns.find(slot.kind) ?: return@withSlot slot
            val nextValues = kind.fit(slot.values).toMutableList()
            if (knobIndex in nextValues.indices) {
                nextValues[knobIndex] = kind.knobs[knobIndex].clamp(value)
            }
            slot.copy(values = nextValues)
        }.copy(presetId = null)
    }

    fun toggleMixerSlotBypass(uid: Long) = updateMixer { m ->
        m.withSlot(uid) { it.copy(bypass = !it.bypass) }.copy(presetId = null)
    }

    // ---- FX Presets ------------------------------------------------------------------------

    fun saveFxPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        update { s ->
            val preset = currentFxSnapshot(s, "fx_${System.currentTimeMillis()}", trimmed)
            s.copy(fxPresets = s.fxPresets + preset, fxPresetId = preset.id)
        }
    }

    fun applyFxPreset(id: String) = update { s ->
        val preset = s.fxPresets.firstOrNull { it.id == id } ?: return@update s
        s.copy(
            reverb = preset.reverb,
            eightD = preset.eightD.normalized(),
            loudness = preset.loudness,
            spatial = preset.spatial,
            playback = preset.playback.normalized(),
            volume = preset.volume,
            stage = preset.stage.copy(outputKinds = s.stage.outputKinds),
            fxPresetId = id,
        )
    }

    fun releaseFxPreset() = update { s ->
        if (s.fxPresetId == null) s else s.copy(fxPresetId = null)
    }

    fun renameFxPreset(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        update { s ->
            s.copy(fxPresets = s.fxPresets.map { if (it.id == id) it.copy(name = trimmed) else it })
        }
    }

    fun deleteFxPreset(id: String) = update { s ->
        s.copy(
            fxPresets = s.fxPresets.filterNot { it.id == id },
            fxPresetId = if (s.fxPresetId == id) null else s.fxPresetId,
        )
    }

    private fun updateFx(transform: (AudioLabState) -> AudioLabState) = update { s ->
        val next = transform(s)
        val id = next.fxPresetId ?: return@update next
        next.copy(
            fxPresets = next.fxPresets.map { p ->
                if (p.id == id) currentFxSnapshot(next, p.id, p.name) else p
            },
        )
    }

    private fun currentFxSnapshot(s: AudioLabState, id: String, name: String): FxPreset = FxPreset(
        id = id,
        name = name,
        reverb = s.reverb,
        eightD = s.eightD,
        loudness = s.loudness,
        spatial = s.spatial,
        playback = s.playback,
        volume = s.volume,
        stage = s.stage.copy(outputKinds = emptyMap()),
    )

    companion object {
        const val MAX_NODES = 16
    }
}

private fun AudioLabState.normalized(): AudioLabState = copy(
    eightD = eightD.normalized(),
    playback = playback.normalized(),
    fxPresetId = fxPresetId?.takeIf { id -> fxPresets.any { it.id == id } },
)

/** Shared formatting helpers matching Mochy Audio Lab labels. */
object LabFormat {
    fun frequencyLabel(hz: Double): String = when {
        hz >= 10_000 -> "${(hz / 1000).toInt()}k"
        hz >= 1000 -> formatOneDecimal(hz / 1000.0) + "k"
        else -> "${hz.toInt()}Hz"
    }

    fun gainLabel(db: Double): String {
        val sign = when {
            db > 0.04 -> "+"
            db < -0.04 -> "−"
            else -> ""
        }
        return sign + formatOneDecimal(abs(db)) + " dB"
    }

    fun formatOneDecimal(v: Double): String {
        val tenths = kotlin.math.round(v * 10.0).toLong()
        val whole = tenths / 10
        val frac = abs(tenths % 10)
        return "$whole.$frac"
    }

    fun formatTwoDecimals(v: Double): String {
        val hundredths = kotlin.math.round(v * 100.0).toLong()
        val whole = hundredths / 100
        val frac = abs(hundredths % 100)
        return "$whole.${frac.toString().padStart(2, '0')}"
    }
}
