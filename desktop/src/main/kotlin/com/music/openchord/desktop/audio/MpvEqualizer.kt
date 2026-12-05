package com.music.openchord.desktop.audio

import com.music.bitchord.playback.EqLayout
import java.util.Locale
import kotlin.math.abs

/**
 * Translates `:shared` 7-band manual EQ state ([EqLayout.MANUAL_BANDS_HZ]) into an
 * `mpv` `af=lavfi=[...]` filter graph string.
 */
object MpvEqualizer {

    private const val MIN_ACTIVE_GAIN_DB = 0.01f

    /**
     * Builds an `mpv` audio filter string for [enabled] and [bandsDb].
     *
     * Returns an empty string `""` when disabled or when all bands are flat (`0 dB`),
     * clearing any active audio filter in `mpv`. Gains are clamped within `[-12f, 12f]` dB.
     */
    fun buildFilterChain(enabled: Boolean, bandsDb: List<Float>): String {
        if (!enabled) return ""
        val qFormatted = "%.1f".format(Locale.ROOT, EqLayout.MANUAL_Q)
        val filters = EqLayout.MANUAL_BANDS_HZ.indices.mapNotNull { index ->
            val freqHz = EqLayout.MANUAL_BANDS_HZ[index]
            val raw = bandsDb.getOrElse(index) { 0f }
            val gain = if (raw.isFinite()) {
                raw.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
            } else {
                0f
            }
            if (abs(gain) < MIN_ACTIVE_GAIN_DB) {
                null
            } else {
                val gainFormatted = "%.2f".format(Locale.ROOT, gain)
                "equalizer=f=${freqHz.toInt()}:width_type=q:width=$qFormatted:g=$gainFormatted"
            }
        }
        return if (filters.isEmpty()) "" else "lavfi=[${filters.joinToString(",")}]"
    }
}
