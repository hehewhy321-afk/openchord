package com.music.bitchord.playback.audiolab

import kotlinx.serialization.Serializable
import kotlin.math.pow

/** Speed bounds supported by Sonic/AudioTrack and mpv. */
const val MIN_LAB_SPEED = 0.1f
const val MAX_LAB_SPEED = 8f

@Serializable
enum class FilterType {
    PK,
    LSC,
    HSC,
    LPQ,
    HPQ,
}

@Serializable
data class ParametricEqBand(
    val frequency: Double,
    val gain: Double,
    val q: Double = 1.41,
    val filterType: FilterType = FilterType.PK,
    val enabled: Boolean = true,
)

@Serializable
data class ParametricEq(
    val preamp: Double,
    val bands: List<ParametricEqBand>,
    val metadata: Map<String, String> = emptyMap(),
) {
    companion object {
        const val MAX_BANDS = 20
    }
}

@Serializable
enum class HeadphoneForm {
    OverEar,
    InEar,
    Earbud,
}

@Serializable
data class AutoEqTuning(
    val bands: Int = 10,
    val maxHz: Int = 16_000,
    val bassDb: Double = 0.0,
    val tiltDbPerOctave: Double = 0.0,
) {
    val isDefault: Boolean
        get() = bands == 10 && maxHz == 16_000 && bassDb == 0.0 && tiltDbPerOctave == 0.0

    companion object {
        val BandChoices = listOf(5, 8, 10, 15)
        val MaxHzChoices = listOf(10_000, 16_000, 20_000)
    }
}

@Serializable
data class AutoEqCorrection(
    val model: String,
    val source: String,
    val rig: String? = null,
    val path: String,
    val form: HeadphoneForm = HeadphoneForm.OverEar,
    val tuning: AutoEqTuning = AutoEqTuning(),
    val filters: List<ParametricEqBand>,
    val preamp: Double,
)

@Serializable
data class LabEqPreset(
    val id: String,
    val name: String,
    val nodes: List<ParametricEqBand>,
    val preamp: Double = 0.0,
)

@Serializable
data class LabEqSettings(
    val enabled: Boolean = false,
    val nodes: List<ParametricEqBand> = LabEqPresets.flatNodes(),
    val preamp: Double = 0.0,
    val autoPreamp: Boolean = true,
    val presetId: String? = LabEqPresets.FlatId,
    val correction: AutoEqCorrection? = null,
    val correctionEnabled: Boolean = true,
) {
    val isFlat: Boolean
        get() = nodes.none(Biquad::isAudible) && preamp == 0.0 && (!correctionEnabled || correction == null)
}

@Serializable
enum class SpatialMode {
    Crossfeed,
    Speakers,
}

@Serializable
data class SpatialSettings(
    val enabled: Boolean = false,
    val mode: SpatialMode = SpatialMode.Crossfeed,
    val cutoffHz: Float = 700f,
    val feedDb: Float = 4.5f,
    val speakerAngle: Float = 30f,
    val amount: Float = 1f,
    val surround: Boolean = false,
    val mono: Boolean = false,
)

data class CrossfeedLevelPreset(
    val key: String,
    val label: String,
    val cutoffHz: Float,
    val feedDb: Float,
)

object CrossfeedLevels {
    val All = listOf(
        CrossfeedLevelPreset("light", "Light", 700f, 4.5f),
        CrossfeedLevelPreset("natural", "Natural", 700f, 6f),
        CrossfeedLevelPreset("strong", "Strong", 650f, 9.5f),
    )
}

@Serializable
data class ReverbSettings(
    val enabled: Boolean = false,
    val mix: Float = 0.5f,
    val roomSize: Float = 0.55f,
    val damping: Float = 0.45f,
    val wet: Float = 0.6f,
    val dry: Float = 1f,
    val width: Float = 1f,
    val preDelayMs: Float = 12f,
    val lowCutHz: Float = 180f,
    val presetId: String? = ReverbPresets.Default.id,
) {
    fun withPreset(preset: ReverbPresets.Preset): ReverbSettings = copy(
        mix = preset.mix,
        roomSize = preset.roomSize,
        damping = preset.damping,
        wet = preset.wet,
        dry = 1f,
        width = preset.width,
        preDelayMs = preset.preDelayMs,
        lowCutHz = preset.lowCutHz,
        presetId = preset.id,
    )
}

object ReverbPresets {
    data class Preset(
        val id: String,
        val name: String,
        val mix: Float,
        val roomSize: Float,
        val damping: Float,
        val wet: Float,
        val width: Float,
        val preDelayMs: Float,
        val lowCutHz: Float,
    )

    val Default = Preset("room", "Room", 0.5f, 0.55f, 0.45f, 0.6f, 1f, 12f, 180f)

    val All = listOf(
        Default,
        Preset("studio", "Studio", 0.4f, 0.3f, 0.65f, 0.45f, 0.8f, 5f, 250f),
        Preset("bathroom", "Bathroom", 0.5f, 0.42f, 0.05f, 0.7f, 0.6f, 2f, 120f),
        Preset("plate", "Plate", 0.45f, 0.65f, 0.1f, 0.55f, 1f, 0f, 300f),
        Preset("hall", "Hall", 0.5f, 0.78f, 0.35f, 0.6f, 1f, 25f, 150f),
        Preset("cathedral", "Cathedral", 0.55f, 0.95f, 0.2f, 0.7f, 1f, 40f, 120f),
        Preset("stadium", "Stadium", 0.6f, 0.9f, 0.5f, 0.65f, 1f, 60f, 200f),
        Preset("dream", "Dreamy", 0.7f, 0.93f, 0.6f, 0.85f, 1f, 30f, 300f),
    )
}

@Serializable
data class EightDSettings(
    val enabled: Boolean = false,
    val rotationSpeedHz: Float = 0.15f,
    val depth: Float = 0.85f,
    val reverbLevel: Float = 0.4f,
) {
    fun normalized(): EightDSettings = copy(
        rotationSpeedHz = rotationSpeedHz.coerceIn(0.05f, 0.5f),
        depth = depth.coerceIn(0f, 1f),
        reverbLevel = reverbLevel.coerceIn(0f, 1f),
    )

    fun matchesPreset(preset: EightDSettings): Boolean =
        enabled && rotationSpeedHz == preset.rotationSpeedHz && depth == preset.depth && reverbLevel == preset.reverbLevel
}

object EightDPresets {
    val Chill = EightDSettings(enabled = true, rotationSpeedHz = 0.08f, depth = 0.45f, reverbLevel = 0.2f)
    val Balanced = EightDSettings(enabled = true, rotationSpeedHz = 0.15f, depth = 0.85f, reverbLevel = 0.4f)
    val Extreme = EightDSettings(enabled = true, rotationSpeedHz = 0.5f, depth = 1f, reverbLevel = 0.85f)
}

@Serializable
data class LoudnessSettings(
    val enabled: Boolean = false,
    val boostDb: Float = 4f,
    val compression: Float = 0.3f,
)

data class LoudnessPreset(
    val key: String,
    val label: String,
    val boostDb: Float,
    val compression: Float,
)

object LoudnessPresets {
    val All = listOf(
        LoudnessPreset("gentle", "Gentle", 2f, 0.15f),
        LoudnessPreset("punchy", "Punchy", 4f, 0.3f),
        LoudnessPreset("night", "Night", 3f, 0.85f),
        LoudnessPreset("max", "Max", 9f, 0.5f),
    )
}

@Serializable
enum class ReplayGainMode {
    Track,
    Album,
}

@Serializable
data class NormalizeSettings(
    val replayGainMode: ReplayGainMode = ReplayGainMode.Track,
    val preampDb: Float = 3f,
)

@Serializable
data class LabPlaybackSettings(
    val speed: Float = 1f,
    val preservePitch: Boolean = true,
    val pitchSemitones: Float = 0f,
) {
    val pitch: Float
        get() = if (preservePitch) 2f.pow(pitchSemitones / 12f) else speed

    val isNormal: Boolean
        get() = speed == 1f && pitch == 1f

    fun normalized(): LabPlaybackSettings = copy(
        speed = speed.coerceIn(MIN_LAB_SPEED, MAX_LAB_SPEED),
        pitchSemitones = pitchSemitones.coerceIn(-12f, 12f),
    )
}

data class SpeedPreset(
    val key: String,
    val label: String,
    val speed: Float,
    val preservePitch: Boolean,
    val withReverb: Boolean = false,
)

object SpeedPresets {
    val All = listOf(
        SpeedPreset("normal", "Normal", 1f, true),
        SpeedPreset("slowed", "Slowed", 0.85f, false),
        SpeedPreset("slowed_reverb", "Slowed + Reverb", 0.85f, false, withReverb = true),
        SpeedPreset("nightcore", "Nightcore", 1.25f, false),
        SpeedPreset("0.75", "0.75×", 0.75f, true),
        SpeedPreset("1.25", "1.25×", 1.25f, true),
        SpeedPreset("1.5", "1.5×", 1.5f, true),
        SpeedPreset("2", "2×", 2f, true),
    )
}

@Serializable
data class VolumeCurveSettings(
    val enabled: Boolean = false,
    val exponent: Float = 2f,
    val limit: Float = 1f,
) {
    fun gain(volume: Float): Float {
        val v = volume.coerceIn(0f, 1f)
        if (!enabled) return v
        return limit.coerceIn(0.05f, 1f) * v.pow(exponent.coerceIn(1f, 5f))
    }
}

data class VolumeCurveShape(
    val key: String,
    val label: String,
    val exponent: Float,
)

object VolumeCurveShapes {
    val All = listOf(
        VolumeCurveShape("gentle", "Gentle", 1.6f),
        VolumeCurveShape("exponential", "Exponential", 2.2f),
        VolumeCurveShape("steep", "Steep", 3.2f),
    )
}

@Serializable
enum class StageSource {
    Vocal,
    Center,
    Left,
    Right,
    Ambience,
    Sub,
}

@Serializable
data class StageObject(
    val id: Int,
    val source: StageSource,
    val x: Float,
    val y: Float,
    val z: Float,
    val levelDb: Float = 0f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val width: Float = 0.6f,
)

@Serializable
data class StageListener(
    val x: Float = 0f,
    val y: Float = 0.4f,
    val z: Float = 0f,
    val yaw: Float = 0f,
)

@Serializable
enum class StageWalls(val absorption: Float, val damping: Float) {
    Soft(0.45f, 0.7f),
    Wood(0.22f, 0.45f),
    Concrete(0.08f, 0.15f),
}

@Serializable
enum class StageSpeakers {
    Off,
    Stereo,
    Keep3D,
}

data class StageBox(
    val width: Float,
    val depth: Float,
    val height: Float,
)

@Serializable
data class StageSettings(
    val enabled: Boolean = false,
    val presetId: String? = StagePresets.DefaultId,
    val objects: List<StageObject> = StagePresets.Default.objects,
    val listener: StageListener = StagePresets.Default.listener,
    val roomSize: Float = StagePresets.Default.roomSize,
    val walls: StageWalls = StagePresets.Default.walls,
    val roomAmount: Float = StagePresets.Default.roomAmount,
    val levelDb: Float = 0f,
    val onSpeakers: StageSpeakers = StageSpeakers.Stereo,
    val outputKinds: Map<String, Boolean> = emptyMap(),
) {
    val box: StageBox
        get() {
            val width = 3.5f * (22f / 3.5f).pow(roomSize.coerceIn(0f, 1f))
            return StageBox(width, width * 1.3f, 2.6f + 6.4f * roomSize.coerceIn(0f, 1f).pow(1.5f))
        }

    fun playsOn(speaker: Boolean): Boolean = enabled && !(speaker && onSpeakers == StageSpeakers.Off)
}

object StagePresets {
    const val DefaultId = "studio"
    const val MaxCopiesPerSource = 4

    data class Preset(
        val id: String,
        val name: String,
        val objects: List<StageObject>,
        val listener: StageListener,
        val roomSize: Float,
        val walls: StageWalls,
        val roomAmount: Float,
    )

    private class Spot(val x: Float, val y: Float, val z: Float)

    private fun at(x: Float, y: Float, z: Float) = Spot(x, y, z)

    private fun layout(
        vocal: Spot,
        center: Spot,
        left: Spot,
        right: Spot,
        ambience: Spot,
        width: Float,
        subs: List<Spot>,
    ): List<StageObject> {
        val main = listOf(
            StageSource.Vocal to vocal,
            StageSource.Center to center,
            StageSource.Left to left,
            StageSource.Right to right,
            StageSource.Ambience to ambience,
        ).mapIndexed { id, (source, spot) ->
            StageObject(id, source, spot.x, spot.y, spot.z, width = width)
        }
        return main + subs.mapIndexed { i, spot ->
            StageObject(main.size + i, StageSource.Sub, spot.x, spot.y, spot.z)
        }
    }

    val Default = Preset(
        id = DefaultId,
        name = "Studio",
        objects = layout(
            vocal = at(0f, 0.42f, 0.45f),
            center = at(0f, 0.4f, 0.52f),
            left = at(-0.62f, 0.4f, 0.42f),
            right = at(0.62f, 0.4f, 0.42f),
            ambience = at(0f, 0.75f, -0.7f),
            width = 0.6f,
            subs = listOf(at(0f, 0.06f, 0.55f)),
        ),
        listener = StageListener(0f, 0.39f, -0.2f),
        roomSize = 0.18f,
        walls = StageWalls.Wood,
        roomAmount = 0.35f,
    )

    val All = listOf(
        Default,
        Preset(
            id = "living",
            name = "Living Room",
            objects = layout(
                vocal = at(0f, 0.38f, 0.6f),
                center = at(0f, 0.3f, 0.7f),
                left = at(-0.8f, 0.36f, 0.6f),
                right = at(0.8f, 0.36f, 0.6f),
                ambience = at(0f, 0.6f, -0.85f),
                width = 0.9f,
                subs = listOf(at(-0.85f, 0.05f, 0.85f)),
            ),
            listener = StageListener(0f, 0.35f, -0.15f),
            roomSize = 0.3f,
            walls = StageWalls.Soft,
            roomAmount = 0.45f,
        ),
        Preset(
            id = "front_row",
            name = "Front Row",
            objects = layout(
                vocal = at(0f, 0.3f, 0.55f),
                center = at(0f, 0.25f, 0.75f),
                left = at(-0.45f, 0.28f, 0.6f),
                right = at(0.45f, 0.28f, 0.6f),
                ambience = at(0f, 0.6f, -0.8f),
                width = 1f,
                subs = listOf(at(-0.6f, 0.04f, 0.7f), at(0.6f, 0.04f, 0.7f)),
            ),
            listener = StageListener(0f, 0.21f, -0.3f),
            roomSize = 0.6f,
            walls = StageWalls.Wood,
            roomAmount = 0.55f,
        ),
        Preset(
            id = "on_stage",
            name = "On Stage",
            objects = layout(
                vocal = at(0f, 0.3f, 0.25f),
                center = at(0f, 0.25f, -0.45f),
                left = at(-0.7f, 0.28f, 0.05f),
                right = at(0.7f, 0.28f, 0.05f),
                ambience = at(0f, 0.5f, 0.9f),
                width = 1f,
                subs = listOf(at(0f, 0.04f, -0.5f)),
            ),
            listener = StageListener(0f, 0.27f, 0f),
            roomSize = 0.45f,
            walls = StageWalls.Wood,
            roomAmount = 0.4f,
        ),
        Preset(
            id = "around",
            name = "Around",
            objects = layout(
                vocal = at(0f, 0.38f, 0.5f),
                center = at(0f, 0.9f, 0.1f),
                left = at(-0.75f, 0.38f, -0.35f),
                right = at(0.75f, 0.38f, -0.35f),
                ambience = at(0f, 0.85f, -0.6f),
                width = 0.8f,
                subs = listOf(at(0f, 0.05f, 0.6f)),
            ),
            listener = StageListener(0f, 0.35f, 0f),
            roomSize = 0.3f,
            walls = StageWalls.Soft,
            roomAmount = 0.4f,
        ),
        Preset(
            id = "hall",
            name = "Hall",
            objects = layout(
                vocal = at(0f, 0.2f, 0.55f),
                center = at(0f, 0.18f, 0.7f),
                left = at(-0.4f, 0.2f, 0.6f),
                right = at(0.4f, 0.2f, 0.6f),
                ambience = at(0f, 0.6f, -0.2f),
                width = 1f,
                subs = listOf(at(0f, 0.02f, 0.6f)),
            ),
            listener = StageListener(0f, 0.15f, -0.35f),
            roomSize = 0.9f,
            walls = StageWalls.Concrete,
            roomAmount = 0.7f,
        ),
    )

    fun apply(settings: StageSettings, preset: Preset): StageSettings = settings.copy(
        presetId = preset.id,
        objects = preset.objects,
        listener = preset.listener,
        roomSize = preset.roomSize,
        walls = preset.walls,
        roomAmount = preset.roomAmount,
    )
}

@Serializable
enum class BusFocus {
    All,
    Mid,
    Side,
    Left,
    Right,
    Centre,
    Lfe,
    Rear,
    Surround,
    TopFront,
    TopRear,
    ;

    val surroundOnly: Boolean get() = ordinal >= Centre.ordinal
}

enum class KnobScale {
    Linear,
    Log,
    Int,
    Choice,
    Toggle,
}

data class FxKnob(
    val id: String,
    val name: String,
    val unit: String,
    val min: Float,
    val max: Float,
    val default: Float,
    val scale: KnobScale,
    val choices: List<String> = emptyList(),
) {
    fun clamp(value: Float): Float {
        val v = if (value.isFinite()) value.coerceIn(min, max) else default
        return if (scale == KnobScale.Int || scale == KnobScale.Choice || scale == KnobScale.Toggle) {
            kotlin.math.round(v)
        } else {
            v
        }
    }

    fun toFraction(value: Float): Float = when {
        scale == KnobScale.Log && min > 0f ->
            kotlin.math.ln(value.coerceIn(min, max) / min) / kotlin.math.ln(max / min)
        else -> (value - min) / (max - min)
    }.coerceIn(0f, 1f)

    fun fromFraction(fraction: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        val raw = if (scale == KnobScale.Log && min > 0f) {
            min * kotlin.math.exp(f * kotlin.math.ln(max / min))
        } else {
            min + f * (max - min)
        }
        return clamp(raw)
    }
}

data class FxKind(
    val key: String,
    val name: String,
    val category: String,
    val description: String,
    val knobs: List<FxKnob>,
    val stereoOnly: Boolean = false,
) {
    val defaults: List<Float> get() = knobs.map { it.default }

    fun fit(values: List<Float>): List<Float> =
        knobs.mapIndexed { i, k -> values.getOrNull(i)?.let(k::clamp) ?: k.default }
}

/** All 13 built-in Mochy Mixer FX plugins with knob ranges and defaults. */
object MixerBuiltIns {
    const val MasterBusId = -1

    val Space = FxKind(
        key = "space",
        name = "Space",
        category = "Reverb",
        description = "Algorithmic stereo room reverb",
        knobs = listOf(
            FxKnob("mix", "Mix", "%", 0f, 100f, 35f, KnobScale.Linear),
            FxKnob("size", "Room Size", "%", 0f, 100f, 55f, KnobScale.Linear),
            FxKnob("damp", "Damping", "%", 0f, 100f, 45f, KnobScale.Linear),
            FxKnob("predelay", "Pre-Delay", "ms", 0f, 120f, 12f, KnobScale.Linear),
        ),
    )

    val Progenitor = FxKind(
        key = "progenitor",
        name = "Progenitor",
        category = "Reverb",
        description = "Warm plate & hall diffusion reverb",
        knobs = listOf(
            FxKnob("mix", "Mix", "%", 0f, 100f, 30f, KnobScale.Linear),
            FxKnob("decay", "Decay", "s", 0.2f, 8f, 2.2f, KnobScale.Log),
            FxKnob("tone", "Tone", "Hz", 500f, 14000f, 6500f, KnobScale.Log),
        ),
    )

    val Eq = FxKind(
        key = "eq",
        name = "Parametric EQ",
        category = "Tone",
        description = "Single-band bell or shelf equalizer",
        knobs = listOf(
            FxKnob("freq", "Frequency", "Hz", 20f, 20000f, 1000f, KnobScale.Log),
            FxKnob("gain", "Gain", "dB", -12f, 12f, 0f, KnobScale.Linear),
            FxKnob("q", "Q", "", 0.2f, 10f, 1.4f, KnobScale.Log),
            FxKnob("type", "Shape", "", 0f, 2f, 0f, KnobScale.Choice, listOf("Peak", "Low Shelf", "High Shelf")),
        ),
    )

    val Filter = FxKind(
        key = "filter",
        name = "Filter",
        category = "Tone",
        description = "Resonant high-pass or low-pass filter",
        knobs = listOf(
            FxKnob("mode", "Mode", "", 0f, 1f, 0f, KnobScale.Choice, listOf("High-pass", "Low-pass")),
            FxKnob("cutoff", "Cutoff", "Hz", 20f, 20000f, 120f, KnobScale.Log),
            FxKnob("q", "Resonance", "", 0.5f, 8f, 0.71f, KnobScale.Log),
        ),
    )

    val Compressor = FxKind(
        key = "compressor",
        name = "Compressor",
        category = "Dynamics",
        description = "Stereo-linked RMS/peak compressor",
        knobs = listOf(
            FxKnob("threshold", "Threshold", "dB", -48f, 0f, -16f, KnobScale.Linear),
            FxKnob("ratio", "Ratio", ":1", 1f, 16f, 3f, KnobScale.Linear),
            FxKnob("attack", "Attack", "ms", 1f, 120f, 10f, KnobScale.Log),
            FxKnob("release", "Release", "ms", 20f, 800f, 180f, KnobScale.Log),
            FxKnob("makeup", "Makeup", "dB", 0f, 12f, 0f, KnobScale.Linear),
        ),
    )

    val Limiter = FxKind(
        key = "limiter",
        name = "Limiter",
        category = "Dynamics",
        description = "Transparent brickwall ceiling limiter",
        knobs = listOf(
            FxKnob("ceiling", "Ceiling", "dB", -12f, 0f, -0.5f, KnobScale.Linear),
            FxKnob("release", "Release", "ms", 10f, 300f, 80f, KnobScale.Log),
        ),
    )

    val Gate = FxKind(
        key = "gate",
        name = "Noise Gate",
        category = "Dynamics",
        description = "Attenuates signal below threshold",
        knobs = listOf(
            FxKnob("threshold", "Threshold", "dB", -72f, -12f, -48f, KnobScale.Linear),
            FxKnob("range", "Reduction", "dB", 0f, 60f, 30f, KnobScale.Linear),
        ),
    )

    val Transient = FxKind(
        key = "transient",
        name = "Transient Shaper",
        category = "Dynamics",
        description = "Shapes attack punch and sustain body",
        knobs = listOf(
            FxKnob("attack", "Attack", "%", -100f, 100f, 20f, KnobScale.Linear),
            FxKnob("sustain", "Sustain", "%", -100f, 100f, 0f, KnobScale.Linear),
        ),
    )

    val Saturation = FxKind(
        key = "saturation",
        name = "Saturation",
        category = "Colour",
        description = "Soft tube/tape harmonic warmth",
        knobs = listOf(
            FxKnob("drive", "Drive", "%", 0f, 100f, 25f, KnobScale.Linear),
            FxKnob("mix", "Mix", "%", 0f, 100f, 60f, KnobScale.Linear),
        ),
    )

    val Delay = FxKind(
        key = "delay",
        name = "Delay",
        category = "Time",
        description = "Stereo feedback echo delay",
        knobs = listOf(
            FxKnob("time", "Time", "ms", 20f, 800f, 220f, KnobScale.Log),
            FxKnob("feedback", "Feedback", "%", 0f, 85f, 30f, KnobScale.Linear),
            FxKnob("mix", "Mix", "%", 0f, 100f, 25f, KnobScale.Linear),
        ),
    )

    val Chorus = FxKind(
        key = "chorus",
        name = "Chorus",
        category = "Modulation",
        description = "Detuned stereo ensemble shimmer",
        knobs = listOf(
            FxKnob("rate", "Rate", "Hz", 0.1f, 5f, 0.8f, KnobScale.Log),
            FxKnob("depth", "Depth", "%", 0f, 100f, 40f, KnobScale.Linear),
            FxKnob("mix", "Mix", "%", 0f, 100f, 35f, KnobScale.Linear),
        ),
    )

    val Stereo = FxKind(
        key = "stereo",
        name = "Stereo",
        category = "Spatial",
        description = "Mid/side width & stereo imaging",
        stereoOnly = true,
        knobs = listOf(
            FxKnob("width", "Width", "%", 0f, 200f, 125f, KnobScale.Linear),
            FxKnob("balance", "Balance", "", -1f, 1f, 0f, KnobScale.Linear),
        ),
    )

    val Utility = FxKind(
        key = "utility",
        name = "Utility",
        category = "Utility",
        description = "Gain trim, phase invert & mono check",
        knobs = listOf(
            FxKnob("gain", "Gain", "dB", -24f, 24f, 0f, KnobScale.Linear),
            FxKnob("mono", "Mono", "", 0f, 1f, 0f, KnobScale.Toggle),
            FxKnob("invert", "Invert Phase", "", 0f, 1f, 0f, KnobScale.Toggle),
        ),
    )

    val All: List<FxKind> = listOf(
        Space, Progenitor, Eq, Filter, Compressor, Limiter, Gate,
        Transient, Saturation, Delay, Chorus, Stereo, Utility,
    )

    private val byKey = All.associateBy { it.key }

    fun find(key: String): FxKind? = byKey[key]
}

@Serializable
data class MixSlot(
    val uid: Long,
    val kind: String,
    val values: List<Float>,
    val bypass: Boolean = false,
)

@Serializable
data class MixBus(
    val id: Int,
    val name: String = "",
    val color: Int = 0,
    val songIn: Boolean = false,
    val focus: BusFocus = BusFocus.All,
    val gainDb: Float = 0f,
    val pan: Float = 0f,
    val mute: Boolean = false,
    val solo: Boolean = false,
    val sends: Map<Int, Float> = mapOf(MixerBuiltIns.MasterBusId to 1f),
    val slots: List<MixSlot> = emptyList(),
) {
    val isMaster: Boolean get() = id == MixerBuiltIns.MasterBusId
}

@Serializable
data class MixerState(
    val enabled: Boolean = false,
    val buses: List<MixBus> = listOf(MixBus(id = 0, songIn = true)),
    val master: MixBus = MixBus(id = MixerBuiltIns.MasterBusId, sends = emptyMap()),
    val nextUid: Long = 1,
    val presetId: String? = null,
) {
    fun bus(id: Int): MixBus? = if (id == MixerBuiltIns.MasterBusId) master else buses.firstOrNull { it.id == id }

    fun withBus(id: Int, transform: (MixBus) -> MixBus): MixerState =
        if (id == MixerBuiltIns.MasterBusId) copy(master = transform(master))
        else copy(buses = buses.map { if (it.id == id) transform(it) else it })

    fun withSlot(uid: Long, transform: (MixSlot) -> MixSlot): MixerState {
        fun on(bus: MixBus) = bus.copy(slots = bus.slots.map { if (it.uid == uid) transform(it) else it })
        return copy(buses = buses.map(::on), master = on(master))
    }

    fun canSend(from: Int, to: Int): Boolean {
        if (from == to) return false
        if (to == MixerBuiltIns.MasterBusId) return true
        val seen = mutableSetOf<Int>()
        val stack = ArrayDeque(listOf(to))
        while (stack.isNotEmpty()) {
            val id = stack.removeLast()
            if (id == from) return false
            if (!seen.add(id)) continue
            bus(id)?.sends?.filter { it.value > 0f && it.key != MixerBuiltIns.MasterBusId }?.keys?.forEach(stack::addLast)
        }
        return true
    }
}

@Serializable
data class FxPreset(
    val id: String,
    val name: String,
    val reverb: ReverbSettings = ReverbSettings(),
    val eightD: EightDSettings = EightDSettings(),
    val loudness: LoudnessSettings = LoudnessSettings(),
    val spatial: SpatialSettings = SpatialSettings(),
    val playback: LabPlaybackSettings = LabPlaybackSettings(),
    val volume: VolumeCurveSettings = VolumeCurveSettings(),
    val stage: StageSettings = StageSettings(),
)

/**
 * Full serializable snapshot of all Audio Lab state shared across Android and Desktop.
 */
@Serializable
data class AudioLabState(
    val eq: LabEqSettings = LabEqSettings(),
    val eqPresets: List<LabEqPreset> = emptyList(),
    val fxPresets: List<FxPreset> = emptyList(),
    val fxPresetId: String? = null,
    val reverb: ReverbSettings = ReverbSettings(),
    val eightD: EightDSettings = EightDSettings(),
    val loudness: LoudnessSettings = LoudnessSettings(),
    val spatial: SpatialSettings = SpatialSettings(),
    val playback: LabPlaybackSettings = LabPlaybackSettings(),
    val volume: VolumeCurveSettings = VolumeCurveSettings(),
    val normalize: NormalizeSettings = NormalizeSettings(),
    val stage: StageSettings = StageSettings(),
    val mixer: MixerState = MixerState(),
) {
    val shapesSound: Boolean
        get() = eq.enabled || reverb.enabled || loudness.enabled || spatial.enabled ||
            spatial.mono || spatial.surround || stage.enabled || eightD.enabled || mixer.enabled
}

/** The 21 built-in 10-band Mochy EQ presets (`31 Hz .. 16 kHz`, `Q = 1.41`). */
object LabEqPresets {
    const val FlatId = "flat"
    val Frequencies = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
    private const val OctaveQ = 1.41

    data class Preset(val id: String, val name: String, val gains: DoubleArray) {
        val nodes: List<ParametricEqBand> get() = nodesFor(gains)
    }

    fun nodesFor(gains: DoubleArray): List<ParametricEqBand> = Frequencies.mapIndexed { i, f ->
        ParametricEqBand(frequency = f, gain = gains.getOrElse(i) { 0.0 }, q = OctaveQ, filterType = FilterType.PK)
    }

    fun flatNodes(): List<ParametricEqBand> = nodesFor(DoubleArray(Frequencies.size))

    val BuiltIn = listOf(
        Preset(FlatId, "Flat", doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("acoustic", "Acoustic", doubleArrayOf(4.5, 4.5, 3.5, 1.0, 1.5, 1.5, 3.0, 3.5, 3.0, 1.5)),
        Preset("bass_boost", "Bass Booster", doubleArrayOf(5.5, 4.5, 3.5, 2.5, 1.2, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("bass_cut", "Bass Reducer", doubleArrayOf(-5.5, -4.5, -3.5, -2.5, -1.2, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("classical", "Classical", doubleArrayOf(4.5, 3.5, 3.0, 2.5, -1.5, -1.5, 0.0, 2.0, 3.0, 3.5)),
        Preset("dance", "Dance", doubleArrayOf(3.5, 6.5, 5.0, 0.0, 2.0, 3.5, 5.0, 4.5, 3.5, 0.0)),
        Preset("deep", "Deep", doubleArrayOf(5.0, 3.5, 1.5, 1.0, 3.0, 2.5, 1.5, -2.0, -3.5, -4.5)),
        Preset("electronic", "Electronic", doubleArrayOf(4.5, 4.0, 1.5, 0.0, -2.0, 2.0, 1.0, 1.5, 4.5, 5.0)),
        Preset("hiphop", "Hip-Hop", doubleArrayOf(5.0, 4.0, 1.5, 3.0, -1.0, -1.0, 1.5, -0.5, 2.0, 3.0)),
        Preset("jazz", "Jazz", doubleArrayOf(4.0, 3.0, 1.5, 2.0, -1.5, -1.5, 0.0, 1.5, 3.0, 3.5)),
        Preset("loudness", "Loudness", doubleArrayOf(6.0, 4.0, 0.0, 0.0, -2.0, 0.0, -1.0, -5.0, 5.0, 1.0)),
        Preset("lounge", "Lounge", doubleArrayOf(-3.0, -1.5, -0.5, 1.5, 4.0, 2.5, 0.0, -1.5, 2.0, 1.0)),
        Preset("piano", "Piano", doubleArrayOf(3.0, 2.0, 0.0, 2.5, 3.0, 1.5, 3.5, 4.5, 3.0, 3.5)),
        Preset("pop", "Pop", doubleArrayOf(-1.5, -1.0, 0.0, 2.0, 4.0, 4.0, 2.0, 0.0, -1.0, -1.5)),
        Preset("rnb", "R&B", doubleArrayOf(2.5, 7.0, 5.5, 1.5, -2.5, -1.5, 2.5, 3.0, 3.0, 3.5)),
        Preset("rock", "Rock", doubleArrayOf(5.0, 4.0, 3.0, 1.5, -0.5, -1.0, 0.5, 2.5, 3.5, 4.5)),
        Preset("small_speakers", "Small Speakers", doubleArrayOf(5.5, 4.0, 3.5, 2.5, 1.0, 0.0, -1.0, -2.0, -3.5, -4.0)),
        Preset("spoken", "Spoken Word", doubleArrayOf(-3.5, -0.5, 0.0, 0.5, 3.5, 4.5, 5.0, 4.0, 2.5, 0.0)),
        Preset("treble_boost", "Treble Booster", doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.5, 3.5, 4.5, 5.5)),
        Preset("treble_cut", "Treble Reducer", doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, -1.0, -2.5, -3.5, -4.5, -5.5)),
        Preset("vocal", "Vocal Booster", doubleArrayOf(-1.5, -3.0, -3.0, 1.5, 3.5, 3.5, 3.0, 1.5, 0.0, -1.5)),
    )
}
