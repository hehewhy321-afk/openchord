// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player.styles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.music.bitchord.data.appearance.PlayerAppearanceLayout

/**
 * Allows platform hosts (such as Android with full Canvas/AGSL/BlurEffect support)
 * to supply the full Mochy-Music player style implementations cleanly.
 */
val LocalModernPlayerRenderer = staticCompositionLocalOf<(@Composable (ModernPlayerParams, Modifier) -> Unit)?> { null }

/**
 * Dispatcher for all 7 Mochy-Music modern player styles integrated into OpenChord.
 */
@Composable
fun ModernPlayerHost(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val platformRenderer = LocalModernPlayerRenderer.current
    if (platformRenderer != null) {
        platformRenderer(params, modifier)
        return
    }
    when (params.layout) {
        PlayerAppearanceLayout.TURNTABLE -> TurntablePlayerStyle(params, modifier)
        PlayerAppearanceLayout.POSTER -> PosterPlayerStyle(params, modifier)
        PlayerAppearanceLayout.TIMELINE -> TimelinePlayerStyle(params, modifier)
        PlayerAppearanceLayout.LYRICS_STAGE -> LyricsStagePlayerStyle(params, modifier)
        PlayerAppearanceLayout.BEDSIDE_CLOCK -> BedsideClockPlayerStyle(params, modifier)
        PlayerAppearanceLayout.BEDSIDE_TILES -> BedsideTilesPlayerStyle(params, modifier)
        PlayerAppearanceLayout.IPOD_CLASSIC -> IpodClassicPlayerStyle(params, modifier)
        else -> Unit
    }
}
