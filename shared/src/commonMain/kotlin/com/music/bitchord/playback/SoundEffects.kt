// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.playback

import kotlin.math.abs
import kotlin.math.pow

/**
 * The player sheet's sound effects ("Sound & lyric offset"), as pure shared values.
 */

/** A named tonal curve, added on top of the equaliser's own curve. */
enum class SoundStyle(val bandsDb: List<Float>, val displayName: String) {
    /** No curve of its own; the equaliser alone shapes the sound. */
    ORIGINAL(List(EqLayout.MANUAL_COUNT) { 0f }, "Original"),
    WARM(listOf(3f, 2f, 0.5f, 0f, -0.5f, -1.5f, -2.5f), "Warm"),
    BRIGHT(EqualizerPreset.TREBLE_BOOST.bands, "Bright"),
    VOCAL(EqualizerPreset.VOCAL.bands, "Vocal"),
    BASS(EqualizerPreset.BASS_BOOST.bands, "Bass"),
    ACOUSTIC(EqualizerPreset.ACOUSTIC.bands, "Acoustic"),
    ;

    companion object {
        fun fromName(name: String?): SoundStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ORIGINAL
    }
}

/** A whole-octave shift under the semitone pitch control. */
enum class SoundOctave(val semitones: Int, val displayName: String) {
    LOWER(-12, "Lower"),
    ORIGINAL(0, "Original"),
    HIGHER(12, "Higher"),
    ;

    companion object {
        fun fromName(name: String?): SoundOctave =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ORIGINAL
    }
}

/** How much room the reverb stage adds, smallest first. */
enum class SoundRoom(
    val wet: Float,
    val feedback: Float,
    val damping: Float,
    val displayName: String,
) {
    QUIET(0f, 0f, 0f, "Quiet"),
    BOOTH(0.10f, 0.68f, 0.55f, "Booth"),
    ROOM(0.16f, 0.78f, 0.45f, "Room"),
    HALL(0.24f, 0.84f, 0.35f, "Hall"),
    ARENA(0.32f, 0.90f, 0.25f, "Arena"),
    ;

    companion object {
        fun fromName(name: String?): SoundRoom =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: QUIET
    }
}

/** The speed slider's travel, and the tick it snaps to. */
const val SOUND_SPEED_MIN = 0.5f
const val SOUND_SPEED_MAX = 2.0f
const val SOUND_SPEED_STEP = 0.05f

/** The pitch slider's travel, in semitones either way. */
const val SOUND_PITCH_SEMITONES = 6

/** [speed] held inside the sheet's range; a stored value outside it reads as its edge. */
fun clampSoundSpeed(speed: Float): Float =
    if (speed.isFinite()) speed.coerceIn(SOUND_SPEED_MIN, SOUND_SPEED_MAX) else 1f

/** The pitch factor [semitones] plus [octave] ask the player for; 1 when both are original. */
fun soundPitchFactor(semitones: Int, octave: SoundOctave): Float {
    val total = semitones.coerceIn(-SOUND_PITCH_SEMITONES, SOUND_PITCH_SEMITONES) + octave.semitones
    return 2.0.pow(total / 12.0).toFloat()
}

/** Whether any sheet effect is away from its original value. */
fun soundEffectsActive(
    speed: Float,
    style: SoundStyle,
    semitones: Int,
    octave: SoundOctave,
    room: SoundRoom,
): Boolean =
    abs(clampSoundSpeed(speed) - 1f) > 0.001f ||
        style != SoundStyle.ORIGINAL ||
        semitones.coerceIn(-SOUND_PITCH_SEMITONES, SOUND_PITCH_SEMITONES) != 0 ||
        octave != SoundOctave.ORIGINAL ||
        room != SoundRoom.QUIET

/** The equaliser curve and the style curve combined as one tuning. */
fun combinedEqCurve(equalizer: EqCurve, style: SoundStyle): EqCurve {
    if (style == SoundStyle.ORIGINAL) return equalizer
    val gains = equalizer.gainsDb.copyOf()
    for (band in 0 until EqLayout.MANUAL_COUNT) {
        val slot = EqLayout.MANUAL_FIRST + band
        gains[slot] = (gains[slot] + style.bandsDb.getOrElse(band) { 0f })
            .coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
    }
    return EqCurve.of(gains, equalizer.qs.copyOf())
}
