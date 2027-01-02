// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.playback.smart

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.min

/** High-level transition presets shown along the bottom bar of Manual Mix Studio (Image 4). */
@Serializable
enum class ManualMixPreset(val label: String) {
    AUTO("Auto"),
    FADE("Fade"),
    RISE("Rise"),
    BLEND("Blend"),
    DROP("Drop"),
    OVERLAP("Overlap"),
}

@Serializable
enum class ManualVolumeCurve(val label: String) {
    OVERLAP("Overlap"),
    SMOOTH("Smooth"),
    SHARP("Sharp"),
    CUT("Cut"),
}

@Serializable
enum class ManualEqMode(val label: String) {
    END_BASS_SWAP("End bass swap"),
    MID_BASS_SWAP("Mid bass swap"),
    EARLY_BASS_SWAP("Early bass swap"),
    NONE("None"),
}

@Serializable
enum class ManualEffectMode(val label: String) {
    LOW_PASS("Low pass"),
    HIGH_PASS("High pass"),
    FILTER_SWEEP("Filter sweep"),
    ECHO_OUT("Echo out"),
    NONE("None"),
}

/** User-authored transition override for an `(outVideoId -> inVideoId)` song pair. */
@Serializable
data class ManualMixRecipe(
    val outVideoId: String,
    val inVideoId: String,
    val preset: ManualMixPreset = ManualMixPreset.BLEND,
    val bars: Int = 4,
    val volumeCurve: ManualVolumeCurve = ManualVolumeCurve.OVERLAP,
    val eqMode: ManualEqMode = ManualEqMode.END_BASS_SWAP,
    val effectMode: ManualEffectMode = ManualEffectMode.LOW_PASS,
) {
    val pairKey: String get() = "$outVideoId->$inVideoId"
}

/** Computes a balanced starting recipe when the user picks a preset pill. */
fun recipeForPreset(
    outVideoId: String,
    inVideoId: String,
    preset: ManualMixPreset,
    bars: Int = 4,
): ManualMixRecipe = when (preset) {
    ManualMixPreset.AUTO -> ManualMixRecipe(outVideoId, inVideoId, preset, bars, ManualVolumeCurve.OVERLAP, ManualEqMode.MID_BASS_SWAP, ManualEffectMode.NONE)
    ManualMixPreset.FADE -> ManualMixRecipe(outVideoId, inVideoId, preset, bars.coerceAtLeast(4), ManualVolumeCurve.SMOOTH, ManualEqMode.NONE, ManualEffectMode.NONE)
    ManualMixPreset.RISE -> ManualMixRecipe(outVideoId, inVideoId, preset, bars, ManualVolumeCurve.OVERLAP, ManualEqMode.END_BASS_SWAP, ManualEffectMode.LOW_PASS)
    ManualMixPreset.BLEND -> ManualMixRecipe(outVideoId, inVideoId, preset, maxOf(bars, 8), ManualVolumeCurve.OVERLAP, ManualEqMode.MID_BASS_SWAP, ManualEffectMode.FILTER_SWEEP)
    ManualMixPreset.DROP -> ManualMixRecipe(outVideoId, inVideoId, preset, minOf(bars, 2), ManualVolumeCurve.CUT, ManualEqMode.EARLY_BASS_SWAP, ManualEffectMode.ECHO_OUT)
    ManualMixPreset.OVERLAP -> ManualMixRecipe(outVideoId, inVideoId, preset, maxOf(bars, 4), ManualVolumeCurve.OVERLAP, ManualEqMode.NONE, ManualEffectMode.NONE)
}

/**
 * Applies [recipe] on top of [base] to yield a concrete [TransitionPlan] that
 * `CrossfadeController` executes directly without falling back to gapless.
 */
fun applyManualRecipe(
    base: TransitionPlan,
    recipe: ManualMixRecipe,
    outDurationSec: Double,
    outBpm: Double,
): TransitionPlan {
    val safeBpm = outBpm.takeIf { it.isFinite() && it in 55.0..210.0 } ?: 120.0
    val beatSec = 60.0 / safeBpm
    val barSec = beatSec * MixGrid.BEATS_PER_BAR
    val safeBars = recipe.bars.coerceIn(1, 16)
    val rawFadeSec = when (recipe.volumeCurve) {
        ManualVolumeCurve.CUT -> min(barSec * safeBars, 2.5)
        ManualVolumeCurve.SHARP -> barSec * safeBars * 0.75
        ManualVolumeCurve.SMOOTH -> barSec * safeBars * 1.15
        ManualVolumeCurve.OVERLAP -> barSec * safeBars
    }
    val maxAllowed = if (outDurationSec > 4.0) (outDurationSec * 0.45).coerceAtLeast(3.0) else 24.0
    val fadeSec = rawFadeSec.coerceIn(1.5, min(24.0, maxAllowed))
    val endSec = if (outDurationSec > 0.5) (outDurationSec - 0.3).coerceAtLeast(fadeSec) else base.transitionEnd.coerceAtLeast(fadeSec)
    val startSec = (endSec - fadeSec).coerceAtLeast(0.0)
    val hasBassSwap = recipe.eqMode != ManualEqMode.NONE
    val echoSec = if (recipe.effectMode == ManualEffectMode.ECHO_OUT) {
        var e = beatSec
        while (e > MAX_ECHO_SECONDS) e /= 2.0
        e.coerceIn(0.25, MAX_ECHO_SECONDS)
    } else {
        0.0
    }
    val style = when (recipe.effectMode) {
        ManualEffectMode.LOW_PASS,
        ManualEffectMode.HIGH_PASS,
        ManualEffectMode.FILTER_SWEEP,
        ManualEffectMode.ECHO_OUT,
        -> TransitionStyle.DJ_FILTER
        ManualEffectMode.NONE -> if (hasBassSwap) TransitionStyle.DJ_BLEND else TransitionStyle.EQUAL_POWER
    }
    return base.copy(
        markerVisible = true,
        reason = "manual ${recipe.preset.label.lowercase()} (${safeBars} bars, ${recipe.volumeCurve.label}, ${recipe.eqMode.label}, ${recipe.effectMode.label})",
        transitionStart = startSec,
        transitionEnd = endSec,
        fadeSeconds = fadeSec,
        transitionStyle = style,
        transitionBeats = safeBars * MixGrid.BEATS_PER_BAR,
        bassSwap = hasBassSwap,
        beatSeconds = beatSec,
        echoSeconds = echoSec,
        policyReasons = listOf("manual:${recipe.preset.name}"),
        mixStyle = "manual_${recipe.preset.name.lowercase()}",
        mixStyleName = "Manual ${recipe.preset.label}",
        inStartFraction = if (recipe.volumeCurve == ManualVolumeCurve.CUT) 0.5 else 0.0,
    )
}

/** Persistent JSON-backed store of user-authored [ManualMixRecipe] overrides. */
object ManualMixStore {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _recipes = MutableStateFlow<Map<String, ManualMixRecipe>>(emptyMap())
    val recipes: StateFlow<Map<String, ManualMixRecipe>> = _recipes.asStateFlow()

    @Volatile
    private var storageFile: File? = null

    fun attachFile(file: File) {
        synchronized(this) {
            storageFile = file
            _recipes.value = runCatching {
                if (file.isFile) json.decodeFromString<Map<String, ManualMixRecipe>>(file.readText())
                else emptyMap()
            }.getOrDefault(emptyMap())
        }
    }

    fun recipeFor(outVideoId: String, inVideoId: String): ManualMixRecipe? =
        _recipes.value["$outVideoId->$inVideoId"]

    fun save(recipe: ManualMixRecipe) {
        synchronized(this) {
            val next = _recipes.value + (recipe.pairKey to recipe)
            _recipes.value = next
            persistLocked(next)
        }
    }

    fun remove(outVideoId: String, inVideoId: String) {
        val key = "$outVideoId->$inVideoId"
        if (key !in _recipes.value) return
        synchronized(this) {
            val next = _recipes.value - key
            _recipes.value = next
            persistLocked(next)
        }
    }

    private fun persistLocked(map: Map<String, ManualMixRecipe>) {
        val file = storageFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(map))
        }
    }
}
