// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Download state shown by [LiquidDownloadButton] in Now Playing and Detail headers. */
sealed interface TrackDownloadUi {
    data object Idle : TrackDownloadUi
    data class Downloading(val progress: Float? = null) : TrackDownloadUi
    data object Downloaded : TrackDownloadUi
}

/**
 * Interactive liquid-glass circular download button with smooth spring press,
 * circular progress ring, and checkmark morph once saved offline.
 */
@Composable
fun LiquidDownloadButton(
    state: TrackDownloadUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    tint: Color = Color.White,
    accent: Color = Color(0xFF34D399),
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "liquidDownloadScale",
    )

    val bgBrush = when (state) {
        TrackDownloadUi.Downloaded -> Brush.linearGradient(
            listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.16f)),
        )
        is TrackDownloadUi.Downloading -> Brush.linearGradient(
            listOf(tint.copy(alpha = 0.24f), tint.copy(alpha = 0.10f)),
        )
        TrackDownloadUi.Idle -> Brush.linearGradient(
            listOf(tint.copy(alpha = 0.18f), tint.copy(alpha = 0.08f)),
        )
    }
    val borderColor = when (state) {
        TrackDownloadUi.Downloaded -> accent.copy(alpha = 0.65f)
        is TrackDownloadUi.Downloading -> tint.copy(alpha = 0.45f)
        TrackDownloadUi.Idle -> tint.copy(alpha = 0.22f)
    }
    val desc = when (state) {
        TrackDownloadUi.Idle -> "Download"
        is TrackDownloadUi.Downloading -> "Downloading"
        TrackDownloadUi.Downloaded -> "Downloaded"
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .border(0.9.dp, borderColor, CircleShape)
            .semantics { contentDescription = desc }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.72f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.72f)) },
            label = "liquidDownloadGlyph",
        ) { target ->
            when (target) {
                TrackDownloadUi.Idle -> Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(iconSize),
                )
                is TrackDownloadUi.Downloading -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        val p = target.progress
                        if (p != null && p > 0f) {
                            CircularProgressIndicator(
                                progress = { p.coerceIn(0f, 1f) },
                                color = tint,
                                trackColor = tint.copy(alpha = 0.20f),
                                strokeWidth = 2.4.dp,
                                modifier = Modifier.size(size - 6.dp),
                            )
                        } else {
                            CircularProgressIndicator(
                                color = tint,
                                trackColor = tint.copy(alpha = 0.20f),
                                strokeWidth = 2.4.dp,
                                modifier = Modifier.size(size - 8.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = tint.copy(alpha = 0.85f),
                            modifier = Modifier.size(iconSize * 0.68f),
                        )
                    }
                }
                TrackDownloadUi.Downloaded -> Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
