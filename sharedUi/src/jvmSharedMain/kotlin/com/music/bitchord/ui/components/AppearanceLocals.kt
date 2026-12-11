// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.appearance.BlurQuality
import com.music.bitchord.data.appearance.CustomizationDefaults
import com.music.bitchord.data.appearance.HomeStyle
import com.music.bitchord.data.appearance.LyricsWordAnimation
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.appearance.PlaylistStyle

/**
 * Shared appearance CompositionLocals provided at the app root so both `app` and
 * `sharedUi` components respond live to Customize changes.
 */
val LocalCoverCornerRadiusDp = compositionLocalOf { CustomizationDefaults.COVER_CORNER_RADIUS_DP }
val LocalBlurStrengthDp = compositionLocalOf { CustomizationDefaults.BLUR_STRENGTH_DP }
val LocalBlurQuality = compositionLocalOf { BlurQuality.HIGH }
val LocalElementBlurEnabled = compositionLocalOf { true }
val LocalAnimationSpeed = compositionLocalOf { CustomizationDefaults.ANIMATION_SPEED }
val LocalHomeStyle = compositionLocalOf { HomeStyle.LISTEN_NOW }
val LocalPlaylistStyle = compositionLocalOf { PlaylistStyle.CLASSIC }
val LocalPlayerSliderStyle = compositionLocalOf { PlayerSliderStyle.CLASSIC }
val LocalLyricsWordAnimation = compositionLocalOf { LyricsWordAnimation.DEFAULT }
val LocalMinimalPlayerMode = compositionLocalOf { false }

/**
 * Explicit desktop-only layout flag provided at the Desktop root (`DesktopShell`).
 * Remains `false` on Android phone and Android TV so mobile/TV rendering is unchanged.
 */
val LocalIsDesktopLayout = compositionLocalOf { false }

/** Derives a proportional cover corner radius scaled relative to the default 12dp square card corner. */
@Composable
fun coverCornerDp(baseDp: Dp = 12.dp): Dp {
    val userDp = LocalCoverCornerRadiusDp.current
    val ratio = userDp / CustomizationDefaults.COVER_CORNER_RADIUS_DP
    return (baseDp.value * ratio).coerceIn(0f, 44f).dp
}

/** Derives a proportional cover shape scaled relative to the default 12dp square card corner. */
@Composable
fun coverCornerShape(baseDp: Dp = 12.dp): RoundedCornerShape = RoundedCornerShape(coverCornerDp(baseDp))

/** Scales an animation duration in ms by the user's AnimationSpeed setting (and handles Reduced Motion). */
fun scaledMotionMs(baseMs: Int, speed: Float, reducedMotion: Boolean = false): Int {
    if (reducedMotion) return 0
    val safeSpeed = speed.coerceIn(
        CustomizationDefaults.MIN_ANIMATION_SPEED,
        CustomizationDefaults.MAX_ANIMATION_SPEED,
    )
    return (baseMs / safeSpeed).toInt().coerceAtLeast(16)
}
