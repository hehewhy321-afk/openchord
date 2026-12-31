package com.music.openchord.desktop.audio

import com.music.bitchord.playback.audiolab.AudioTap
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Parsed real-time stereo audio telemetry emitted by `mpv` `astats` filter metadata. */
data class ParsedMpvAudioLevels(
    val leftRms: Float,
    val rightRms: Float,
    val leftPeak: Float,
    val rightPeak: Float,
    val zcr: Float,
    val crestDb: Float,
)

/**
 * Parses `mpv` `af-metadata/ocmeter` JSON produced by
 * `@ocmeter:lavfi=[astats=metadata=1:reset=1:length=0.04]` and feeds normalized
 * real stereo levels into [AudioTap.pushExternalLevels].
 */
object DesktopAudioMeter {
    const val FILTER_LABEL = "ocmeter"
    const val FILTER_SPEC = "@ocmeter:lavfi=[astats=metadata=1:reset=1:length=0.04]"
    const val METADATA_PROPERTY = "af-metadata/$FILTER_LABEL"

    fun parse(element: JsonElement?): ParsedMpvAudioLevels? {
        val obj = element as? JsonObject ?: return null
        val lRmsDb = obj.readDouble("lavfi.astats.1.RMS_level")
            ?: obj.readDouble("lavfi.astats.Overall.RMS_level")
            ?: return null
        val rRmsDb = obj.readDouble("lavfi.astats.2.RMS_level") ?: lRmsDb
        val lPeakDb = obj.readDouble("lavfi.astats.1.Peak_level")
            ?: obj.readDouble("lavfi.astats.Overall.Peak_level")
            ?: lRmsDb
        val rPeakDb = obj.readDouble("lavfi.astats.2.Peak_level") ?: lPeakDb
        val rawZcr = obj.readDouble("lavfi.astats.Overall.Zero_crossings_rate")
            ?: obj.readDouble("lavfi.astats.1.Zero_crossings_rate")
            ?: 0.14
        val rawCrest = obj.readDouble("lavfi.astats.Overall.Crest_factor") ?: 2.0

        val zcrNorm = if (rawZcr.isFinite()) (rawZcr / 0.35).toFloat().coerceIn(0f, 1f) else 0.25f
        val crestDb = when {
            !rawCrest.isFinite() || rawCrest <= 0.0 -> 0f
            rawCrest > 1.0 -> (20.0 * kotlin.math.log10(rawCrest)).toFloat().coerceIn(0f, 36f)
            else -> abs(rawCrest).toFloat().coerceIn(0f, 36f)
        }

        return ParsedMpvAudioLevels(
            leftRms = dbToNormalized(lRmsDb),
            rightRms = dbToNormalized(rRmsDb),
            leftPeak = dbToNormalized(lPeakDb),
            rightPeak = dbToNormalized(rPeakDb),
            zcr = zcrNorm,
            crestDb = crestDb,
        )
    }

    fun ingest(element: JsonElement?): Boolean {
        val parsed = parse(element) ?: return false
        AudioTap.pushExternalLevels(
            leftRms = parsed.leftRms,
            rightRms = parsed.rightRms,
            leftPeak = parsed.leftPeak,
            rightPeak = parsed.rightPeak,
            zcr = parsed.zcr,
            crestDb = parsed.crestDb,
        )
        return true
    }

    internal fun dbToNormalized(db: Double): Float {
        if (!db.isFinite() || db <= -60.0) return 0f
        if (db >= 0.0) return 1f
        // Perceptual curve blending dB scale with gentle linear lift for expressive meters.
        val linear = 10.0.pow(db / 20.0)
        val dbNorm = (db + 54.0) / 54.0
        return (dbNorm * 0.68 + linear * 0.32).toFloat().coerceIn(0f, 1f)
    }

    private fun JsonObject.readDouble(key: String): Double? {
        val primitive = this[key]?.let { runCatching { it.jsonPrimitive }.getOrNull() } ?: return null
        primitive.doubleOrNull?.let { return if (it.isFinite()) it else null }
        val text = primitive.contentOrNull?.trim() ?: return null
        if (text.equals("-inf", ignoreCase = true) || text.equals("nan", ignoreCase = true)) {
            return Double.NEGATIVE_INFINITY
        }
        return text.toDoubleOrNull()
    }
}
