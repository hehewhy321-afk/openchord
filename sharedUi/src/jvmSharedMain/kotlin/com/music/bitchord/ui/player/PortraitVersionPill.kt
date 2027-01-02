// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.version_audio
import com.music.bitchord.sharedui.resources.version_video
import org.jetbrains.compose.resources.stringResource

internal enum class VersionPillOptionState { Unselected, Selected, Pending }

internal fun versionPillOptionState(
    optionIsVideo: Boolean,
    selectedIsVideo: Boolean,
    pending: Boolean,
    pendingIsVideo: Boolean?,
): VersionPillOptionState = when {
    pending && pendingIsVideo == optionIsVideo -> VersionPillOptionState.Pending
    selectedIsVideo == optionIsVideo -> VersionPillOptionState.Selected
    else -> VersionPillOptionState.Unselected
}

internal fun versionPillVisible(
    videoMode: Boolean,
    controlsShown: Boolean,
    pending: Boolean,
): Boolean = controlsShown || pending

internal fun versionPillTapShown(
    controlsShown: Boolean,
    pending: Boolean,
    panelOpen: Boolean,
): Boolean = if (pending || panelOpen) true else !controlsShown

internal fun versionPillAutoHides(
    videoMode: Boolean,
    controlsShown: Boolean,
    pending: Boolean,
    panelOpen: Boolean,
): Boolean = controlsShown && !pending && !panelOpen

/** Frosted segmented `Audio | Video` pill overlaid at the bottom center of cover art. */
@Composable
fun VersionPill(
    audioLabel: String,
    videoLabel: String,
    selectedIsVideo: Boolean,
    pending: Boolean,
    pendingIsVideo: Boolean?,
    onSelectVersion: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    ink: Color = Color.White,
    labelStyle: TextStyle = MaterialTheme.typography.labelLarge,
) {
    val pillShape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .clip(pillShape)
            .background(Color.Black.copy(alpha = 0.34f), pillShape)
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), pillShape)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VersionPillOption(
            label = audioLabel,
            state = versionPillOptionState(false, selectedIsVideo, pending, pendingIsVideo),
            ink = ink,
            labelStyle = labelStyle,
        ) { onSelectVersion(false) }
        Text(
            text = "|",
            color = ink.copy(alpha = 0.45f),
            style = MaterialTheme.typography.labelMedium,
        )
        VersionPillOption(
            label = videoLabel,
            state = versionPillOptionState(true, selectedIsVideo, pending, pendingIsVideo),
            ink = ink,
            labelStyle = labelStyle,
        ) { onSelectVersion(true) }
    }
}

@Composable
private fun VersionPillOption(
    label: String,
    state: VersionPillOptionState,
    ink: Color,
    labelStyle: TextStyle,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "versionPillPress",
    )
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                selected = state != VersionPillOptionState.Unselected
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = ink),
                onClick = onClick,
            )
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(
                    when {
                        pressed -> ink.copy(alpha = 0.36f)
                        state == VersionPillOptionState.Pending -> ink.copy(alpha = 0.32f)
                        state == VersionPillOptionState.Selected -> ink.copy(alpha = 0.24f)
                        else -> Color.Transparent
                    },
                    shape,
                )
                .then(
                    if (state == VersionPillOptionState.Pending) {
                        Modifier.border(1.dp, ink.copy(alpha = 0.85f), shape)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 13.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state == VersionPillOptionState.Pending) {
                CircularProgressIndicator(
                    color = ink,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                color = ink.copy(
                    alpha = if (pressed || state != VersionPillOptionState.Unselected) 1f else 0.70f,
                ),
                style = labelStyle,
                fontWeight = if (state == VersionPillOptionState.Unselected) FontWeight.Medium else FontWeight.Bold,
            )
        }
    }
}

/** Direct Audio and Video choice on portrait and classic artwork. */
@Composable
internal fun PortraitVersionPill(
    videoMode: Boolean,
    pending: Boolean,
    pendingIsVideo: Boolean?,
    onSelectVersion: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    VersionPill(
        audioLabel = stringResource(Res.string.version_audio),
        videoLabel = stringResource(Res.string.version_video),
        selectedIsVideo = videoMode,
        pending = pending,
        pendingIsVideo = pendingIsVideo,
        onSelectVersion = onSelectVersion,
        modifier = modifier,
        ink = Color.White,
    )
}
