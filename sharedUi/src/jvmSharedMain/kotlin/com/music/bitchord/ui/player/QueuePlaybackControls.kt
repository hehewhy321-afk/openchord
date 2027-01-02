// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.JoinInner
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.autoplay
import com.music.bitchord.sharedui.resources.autoplay_off
import com.music.bitchord.sharedui.resources.autoplay_on
import com.music.bitchord.sharedui.resources.queue_automix
import com.music.bitchord.sharedui.resources.queue_automix_off
import com.music.bitchord.sharedui.resources.queue_automix_on
import com.music.bitchord.sharedui.resources.queue_mix
import com.music.bitchord.sharedui.resources.queue_mix_off
import com.music.bitchord.sharedui.resources.queue_mix_on
import com.music.bitchord.sharedui.resources.queue_repeat
import com.music.bitchord.sharedui.resources.queue_shuffle
import com.music.bitchord.sharedui.resources.repeat_all
import com.music.bitchord.sharedui.resources.repeat_off
import com.music.bitchord.sharedui.resources.repeat_one
import com.music.bitchord.sharedui.resources.shuffle_off
import com.music.bitchord.sharedui.resources.shuffle_on
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import org.jetbrains.compose.resources.stringResource

/**
 * The queue's 5-pill playback control row: Shuffle, Repeat, Autoplay, AutoMix, and Mix.
 * Sits directly above "Continue Playing" so the bottom dock keeps Output/Party visible.
 */
@Composable
internal fun QueuePlaybackControls(
    shuffleEnabled: Boolean,
    repeatMode: Int,
    autoplayEnabled: Boolean,
    autoMixEnabled: Boolean,
    mixEnabled: Boolean,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onToggleAutoMix: () -> Unit,
    onToggleMix: () -> Unit,
    modifier: Modifier = Modifier,
    autoMixToggleable: Boolean = true,
    mixToggleable: Boolean = true,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QueuePlaybackPill(
                icon = BitChordIcons.Shuffle,
                label = stringResource(Res.string.queue_shuffle),
                state = stringResource(if (shuffleEnabled) Res.string.shuffle_on else Res.string.shuffle_off),
                active = shuffleEnabled,
                haptic = if (shuffleEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                onClick = onToggleShuffle,
                modifier = Modifier.weight(1f),
                tapWindowMs = 350L,
            )
            QueuePlaybackPill(
                icon = if (repeatMode == RepeatModes.ONE) Icons.Rounded.RepeatOne else BitChordIcons.Repeat,
                label = stringResource(Res.string.queue_repeat),
                state = when (repeatMode) {
                    RepeatModes.ONE -> stringResource(Res.string.repeat_one)
                    RepeatModes.ALL -> stringResource(Res.string.repeat_all)
                    else -> stringResource(Res.string.repeat_off)
                },
                active = repeatMode != RepeatModes.OFF,
                haptic = when (repeatMode) {
                    RepeatModes.OFF -> Haptic.ToggleOn
                    RepeatModes.ONE -> Haptic.ToggleOff
                    else -> Haptic.Select
                },
                onClick = onCycleRepeat,
                modifier = Modifier.weight(1f),
            )
            QueuePlaybackPill(
                icon = BitChordIcons.Infinity,
                label = stringResource(Res.string.autoplay),
                state = stringResource(if (autoplayEnabled) Res.string.autoplay_on else Res.string.autoplay_off),
                active = autoplayEnabled,
                haptic = if (autoplayEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                onClick = onToggleAutoplay,
                modifier = Modifier.weight(1f),
                tapWindowMs = 600L,
            )
            QueuePlaybackPill(
                icon = Icons.Rounded.JoinInner,
                label = stringResource(Res.string.queue_automix),
                state = stringResource(if (autoMixEnabled) Res.string.queue_automix_on else Res.string.queue_automix_off),
                active = autoMixEnabled,
                haptic = if (autoMixEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                onClick = onToggleAutoMix,
                modifier = Modifier.weight(1f),
                enabled = autoMixToggleable,
            )
            QueuePlaybackPill(
                icon = Icons.Rounded.GraphicEq,
                label = stringResource(Res.string.queue_mix),
                state = stringResource(if (mixEnabled) Res.string.queue_mix_on else Res.string.queue_mix_off),
                active = mixEnabled,
                haptic = if (mixEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                onClick = onToggleMix,
                modifier = Modifier.weight(1f),
                enabled = mixToggleable,
            )
        }
    }
}

@Composable
private fun QueuePlaybackPill(
    icon: ImageVector,
    label: String,
    state: String,
    active: Boolean,
    haptic: Haptic,
    onClick: () -> Unit,
    modifier: Modifier,
    tapWindowMs: Long = 0L,
    enabled: Boolean = true,
) {
    val fill by animateColorAsState(Color.White.copy(alpha = if (active) 0.78f else 0.14f), label = "queuePillFill")
    val ink by animateColorAsState(if (active) Color.Black.copy(alpha = 0.9f) else Color.White, label = "queuePillInk")
    val haptics = rememberHaptics()
    val lastTap = remember { mutableLongStateOf(-tapWindowMs) }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
            ) {
                val now = uptimeMillis()
                if (now - lastTap.longValue >= tapWindowMs) {
                    lastTap.longValue = now
                    haptics.play(haptic)
                    onClick()
                }
            }
            .semantics {
                contentDescription = label
                stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(CircleShape)
                .background(fill)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = true, color = ink),
                    enabled = enabled,
                    onClick = {
                        val now = uptimeMillis()
                        if (now - lastTap.longValue >= tapWindowMs) {
                            lastTap.longValue = now
                            haptics.play(haptic)
                            onClick()
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
    }
}
