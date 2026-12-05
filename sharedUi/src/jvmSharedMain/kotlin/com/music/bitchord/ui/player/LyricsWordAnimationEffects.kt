// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.ui.unit.Dp
import com.music.bitchord.data.appearance.LyricsWordAnimation
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure-Kotlin animation curve helpers for [LyricsWordAnimation] presets.
 * Used by both [LyricsPanel]/[SweptLyricLine] and modern lyric stage styles.
 */
internal object LyricsWordAnimationEffects {

    /**
     * Per-word scale factor driven by [wordLift] (0..1) and [positionMs].
     * Always returns `1f` when [reducedMotion] is true, [mode] is [LyricsWordAnimation.DEFAULT],
     * or [wordLift] <= 0.001f (preserving [LyricLine.animatesFromMs]..[LyricLine.animatesUntilMs] bounds).
     */
    fun wordScale(
        mode: LyricsWordAnimation,
        wordLift: Float,
        wordIndex: Int,
        positionMs: Long,
        reducedMotion: Boolean,
    ): Float {
        if (reducedMotion || mode == LyricsWordAnimation.DEFAULT || wordLift <= 0.001f) return 1f
        val lift = wordLift.coerceIn(0f, 1f)
        return when (mode) {
            LyricsWordAnimation.DEFAULT -> 1f
            // Bouncy spring-like overshoot that peaks mid-syllable and settles smoothly.
            LyricsWordAnimation.SPRING_BUMP -> 1f + 0.14f * lift + 0.06f * sin(lift * PI.toFloat())
            // Sinusoidal staggered ripple across words.
            LyricsWordAnimation.KINETIC_WAVE -> {
                val wave = 0.65f + 0.35f * sin(positionMs / 180f + wordIndex * 0.85f)
                1f + 0.08f * lift * wave
            }
            // Fast-attack ease-out pop for crisp karaoke emphasis.
            LyricsWordAnimation.KARAOKE_POP -> 1f + 0.12f * (lift * (2f - lift))
            // Gentle, airy scale swell.
            LyricsWordAnimation.GLASS_FLOAT -> 1f + 0.05f * lift
        }
    }

    /**
     * Multiplier applied to `WORD_RISE` vertical lift for each word.
     */
    fun wordLiftMultiplier(
        mode: LyricsWordAnimation,
        wordIndex: Int,
        positionMs: Long,
        reducedMotion: Boolean,
    ): Float {
        if (reducedMotion || mode == LyricsWordAnimation.DEFAULT) return 1f
        return when (mode) {
            LyricsWordAnimation.DEFAULT -> 1f
            LyricsWordAnimation.SPRING_BUMP -> 1.35f
            LyricsWordAnimation.KINETIC_WAVE -> 1.25f + 0.55f * sin(positionMs / 210f + wordIndex * 0.9f)
            LyricsWordAnimation.KARAOKE_POP -> 1.15f
            LyricsWordAnimation.GLASS_FLOAT -> 1.45f
        }
    }

    /**
     * Active/inactive line scale target for [LyricsPanel].
     */
    fun lineScale(
        mode: LyricsWordAnimation,
        isActive: Boolean,
        pressed: Boolean,
        pressedScale: Float,
        inactiveScale: Float,
        reducedMotion: Boolean,
    ): Float {
        if (pressed) return pressedScale
        if (reducedMotion) return if (isActive) 1f else inactiveScale
        return when (mode) {
            LyricsWordAnimation.DEFAULT -> if (isActive) 1f else inactiveScale
            LyricsWordAnimation.SPRING_BUMP -> if (isActive) 1.035f else inactiveScale
            LyricsWordAnimation.KINETIC_WAVE -> if (isActive) 1.015f else inactiveScale
            LyricsWordAnimation.KARAOKE_POP -> if (isActive) 1.025f else inactiveScale
            LyricsWordAnimation.GLASS_FLOAT -> if (isActive) 1.02f else inactiveScale * 0.985f
        }
    }

    /**
     * Inactive line blur radius for [LyricsPanel]. [GLASS_FLOAT] deepens the depth-of-field blur
     * so the active line emerges from frosted glass into crisp focus.
     */
    fun inactiveBlurDp(
        mode: LyricsWordAnimation,
        baseBlurDp: Dp,
        reducedMotion: Boolean,
    ): Dp {
        if (reducedMotion) return baseBlurDp
        return when (mode) {
            LyricsWordAnimation.GLASS_FLOAT -> baseBlurDp * 1.45f
            else -> baseBlurDp
        }
    }

    /**
     * Whether the sweep edge should be soft-feathered for [mode].
     */
    fun featherFor(mode: LyricsWordAnimation, baseFeather: Boolean): Boolean = when (mode) {
        LyricsWordAnimation.KARAOKE_POP -> false
        LyricsWordAnimation.GLASS_FLOAT -> true
        else -> baseFeather
    }
}
