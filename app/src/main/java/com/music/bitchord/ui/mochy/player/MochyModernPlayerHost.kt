// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.ui.mochy.ProvideMochyPlayerContext
import com.music.bitchord.ui.player.styles.ModernPlayerParams

/**
 * Full Android Mochy-Music renderer routing all 7 modern player styles with
 * hardware-accelerated Canvas, AGSL liquid shaders, RenderEffect optical blur,
 * and interactive tactile controls.
 */
@Composable
fun MochyModernPlayerHost(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    ProvideMochyPlayerContext(params) {
        when (params.layout) {
            PlayerAppearanceLayout.TURNTABLE -> MochyTurntablePlayer(params, modifier)
            PlayerAppearanceLayout.POSTER -> MochyPosterPlayer(params, modifier)
            PlayerAppearanceLayout.TIMELINE -> MochyTimelinePlayer(params, modifier)
            PlayerAppearanceLayout.LYRICS_STAGE -> MochyLyricsStagePlayer(params, modifier)
            PlayerAppearanceLayout.BEDSIDE_CLOCK -> MochyBedsideClockPlayer(params, modifier)
            PlayerAppearanceLayout.BEDSIDE_TILES -> MochyBedsideTilesPlayer(params, modifier)
            PlayerAppearanceLayout.IPOD_CLASSIC -> MochyIpodPlayer(params, modifier)
            else -> Unit
        }
    }
}
