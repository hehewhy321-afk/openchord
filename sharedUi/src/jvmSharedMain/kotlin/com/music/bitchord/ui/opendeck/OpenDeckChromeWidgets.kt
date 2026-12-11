// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import com.music.bitchord.ui.icons.OpenChordLikeFilled
import com.music.bitchord.ui.icons.OpenChordLikeOutlined
import com.music.bitchord.ui.icons.rememberLikePopScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.appearance.DeckColorContrast
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.components.menuAnchor

internal object OpenDeckMetrics {
    val minTouchTarget = 48.dp
    val pageMargin = 15.dp
    val maxContentWidth = 480.dp
    val roundButtonSize = 39.dp
    val statusRowHeight = 26.dp
    val sourceChipWidth = 89.dp
    val sourceChipRadius = 10.dp
    val nextBarRadius = 13.dp
    val speakerHeight = 186.dp
    val vuMeterWidth = 145.dp
    val vuMeterHeight = 53.dp
    val vuMeterGap = 13.dp
    val deckRowHeight = 359.dp
    val deckBayRadius = 14.dp
    val keyPanelWidth = 98.dp
    val keyWidth = 82.dp
    val keyHeight = 63.dp
    val keyTravel = 4.dp
    val bottomRowHeight = 38.dp
    val timerBezelWidth = 110.dp
    val volumeRulerHeight = 30.dp
}

/** Top deck header bar with wordmark and circular Appearance, Like, and More buttons. */
@Composable
internal fun DeckHeaderBar(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    liked: Boolean,
    showLike: Boolean,
    onToggleLike: () -> Unit,
    onAppearanceTap: () -> Unit,
    onMenuTap: () -> Unit,
    modifier: Modifier = Modifier,
    onCollapse: (() -> Unit)? = null,
) {
    val isDesktop = LocalIsDesktopLayout.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isDesktop && onCollapse != null) {
            TactileRoundButton(
                skin = skin,
                icon = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Collapse player",
                onClick = onCollapse,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = "openchord",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = fonts.wordmarkStyle(color = skin.wordmarkInk.toComposeColor()),
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (showLike) {
            val likePop = rememberLikePopScale(liked)
            TactileRoundButton(
                skin = skin,
                icon = if (liked) OpenChordLikeFilled else OpenChordLikeOutlined,
                contentDescription = if (liked) "Remove from liked" else "Like song",
                onClick = onToggleLike,
                iconModifier = Modifier.graphicsLayer {
                    scaleX = likePop
                    scaleY = likePop
                },
            )
        }
        TactileRoundButton(
            skin = skin,
            icon = Icons.Rounded.Palette,
            contentDescription = "Appearance",
            onClick = onAppearanceTap,
        )
        TactileRoundButton(
            skin = skin,
            icon = Icons.Rounded.MoreHoriz,
            contentDescription = "More song options",
            onClick = onMenuTap,
            modifier = Modifier.menuAnchor(),
        )
    }
}

@Composable
internal fun TactileRoundButton(
    skin: DeckSkin,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val offsetY by animateDpAsState(
        targetValue = if (pressed) 1.5.dp else 0.dp,
        animationSpec = tween(durationMillis = 70),
        label = "roundBtnOffset",
    )

    Box(
        modifier = modifier
            .size(OpenDeckMetrics.minTouchTarget)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .offset(y = offsetY)
                .size(OpenDeckMetrics.roundButtonSize)
                .shadow(
                    elevation = if (pressed) 0.dp else 3.dp,
                    shape = CircleShape,
                    clip = false,
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            skin.colors.accent.toComposeColor(),
                            skin.colors.accentDeep.toComposeColor(),
                        ),
                    ),
                )
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = skin.accentIconInk.toComposeColor(),
                modifier = Modifier.size(20.dp).then(iconModifier),
            )
        }
    }
}

/** Followed media source chip with green/amber/off LED indicator; tap opens Audio Output. */
@Composable
internal fun DeckSourceChip(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    label: String,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledColor = if (isPlaying) Color(0xFF39E074) else Color(0xFFF2B632)
    val chipInk = skin.keyInk.toComposeColor()

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = OpenDeckMetrics.minTouchTarget, minHeight = OpenDeckMetrics.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Audio output: $label" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = OpenDeckMetrics.sourceChipWidth, max = 122.dp)
                .defaultMinSize(minHeight = OpenDeckMetrics.statusRowHeight)
                .shadow(2.dp, RoundedCornerShape(OpenDeckMetrics.sourceChipRadius))
                .clip(RoundedCornerShape(OpenDeckMetrics.sourceChipRadius))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            skin.colors.keyTop.toComposeColor(),
                            skin.colors.keyBottom.toComposeColor(),
                        ),
                    ),
                )
                .border(1.dp, skin.colors.keyEdge.toComposeColor(), RoundedCornerShape(OpenDeckMetrics.sourceChipRadius))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .shadow(4.dp, CircleShape, ambientColor = ledColor, spotColor = ledColor)
                    .clip(CircleShape)
                    .background(ledColor)
                    .border(1.1.dp, Color.Black.copy(alpha = 0.85f), CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label.uppercase(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.monoChip(
                    size = 9.5.sp,
                    letterSpacing = 0.6.sp,
                    color = chipInk,
                ),
            )
        }
    }
}

/** NEXT status pill showing up-next track (tap opens queue) + inset LYRICS button. */
@Composable
internal fun NextStatusBar(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    nextText: String,
    onQueueTap: () -> Unit,
    onLyricsTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayNext = nextText.trim().ifEmpty { "Up Next" }
    val pillInk = skin.accentPillInk.toComposeColor()

    Box(
        modifier = modifier.defaultMinSize(minHeight = OpenDeckMetrics.minTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(OpenDeckMetrics.statusRowHeight)
                .clip(RoundedCornerShape(OpenDeckMetrics.nextBarRadius))
                .background(skin.colors.pageBg.toComposeColor().copy(alpha = 0.72f))
                .border(
                    1.dp,
                    skin.colors.bayBg.toComposeColor().copy(alpha = 0.8f),
                    RoundedCornerShape(OpenDeckMetrics.nextBarRadius),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 9.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = OpenDeckMetrics.minTouchTarget)
                    .clickable(role = Role.Button, onClick = onQueueTap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "NEXT: ",
                    style = fonts.monoChip(
                        size = 9.5.sp,
                        weight = FontWeight.Normal,
                        letterSpacing = 0.4.sp,
                        color = skin.statusMutedInk.toComposeColor(),
                    ),
                )
                Text(
                    text = displayNext,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = fonts.monoChip(
                        size = 10.sp,
                        weight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                        color = skin.statusPrimaryInk.toComposeColor(),
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = OpenDeckMetrics.minTouchTarget, minHeight = OpenDeckMetrics.minTouchTarget)
                    .clickable(role = Role.Button, onClick = onLyricsTap)
                    .semantics { contentDescription = "Open lyrics" },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .shadow(1.5.dp, RoundedCornerShape(9.dp))
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    skin.accentPillTop.toComposeColor(),
                                    skin.accentPillBottom.toComposeColor(),
                                ),
                            ),
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = pillInk,
                        modifier = Modifier.size(10.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "LYRICS",
                        maxLines = 1,
                        style = fonts.monoChip(
                            size = 8.5.sp,
                            letterSpacing = 0.6.sp,
                            color = pillInk,
                        ),
                    )
                }
            }
        }
    }
}

/** Convenience wrapper reading `position.positionMs` at leaf scope to avoid screen-wide recomposition. */
@Composable
internal fun DeckPositionScrubberRule(
    skin: DeckSkin,
    position: com.music.bitchord.playback.PlaybackPosition,
    durationMs: Long,
    enabled: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (durationMs > 0L) {
        (position.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    DeckProgressRule(
        skin = skin,
        progress = progress,
        enabled = enabled,
        onSeekFraction = onSeekFraction,
        modifier = modifier,
    )
}

/** Tactile hardware fader rail with recessed channel, accent progress fill, and draggable thumb cap. */
@Composable
internal fun DeckProgressRule(
    skin: DeckSkin,
    progress: Float,
    enabled: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bayBg = skin.colors.bayBg.toComposeColor()
    val panelBg = skin.colors.panelBg.toComposeColor()
    val isLightChassis = DeckColorContrast.relativeLuminance(skin.colors.panelBg) > 0.45
    val grooveColor = if (isLightChassis) {
        lerp(bayBg, Color.Black, 0.28f).copy(alpha = 0.72f)
    } else {
        lerp(bayBg, Color.White, 0.16f).copy(alpha = 0.65f)
    }
    val grooveRim = if (isLightChassis) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)
    val activeColor = skin.colors.accent.toComposeColor()
    val thumbCore = if (isLightChassis) Color.White else Color(0xFFF6F6F8)
    val haptic = LocalHapticFeedback.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentSeek by rememberUpdatedState(onSeekFraction)
    var draggingFraction by remember { mutableFloatStateOf(-1f) }
    val dragging = draggingFraction >= 0f
    val shown = if (dragging) draggingFraction.coerceIn(0f, 1f) else progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (currentEnabled && size.width > 0) {
                        val target = (offset.x / size.width).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentSeek(target)
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (currentEnabled && size.width > 0) {
                            draggingFraction = (offset.x / size.width).coerceIn(0f, 1f)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (currentEnabled && draggingFraction >= 0f && size.width > 0) {
                            draggingFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                            change.consume()
                        }
                    },
                    onDragEnd = {
                        if (draggingFraction >= 0f) {
                            val target = draggingFraction.coerceIn(0f, 1f)
                            draggingFraction = -1f
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentSeek(target)
                        }
                    },
                    onDragCancel = { draggingFraction = -1f },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val railH = if (dragging) 5.dp.toPx() else 4.dp.toPx()
            val railTop = (size.height - railH) / 2f
            val railRadius = CornerRadius(railH / 2f)

            // Recessed groove channel + subtle top highlight rim
            drawRoundRect(
                color = grooveColor,
                topLeft = Offset(0f, railTop),
                size = Size(size.width, railH),
                cornerRadius = railRadius,
            )
            drawRoundRect(
                color = grooveRim,
                topLeft = Offset(0f, railTop + railH - 0.6.dp.toPx()),
                size = Size(size.width, 0.6.dp.toPx()),
                cornerRadius = railRadius,
            )

            // Filled accent progress bar
            val fillW = (size.width * shown).coerceIn(0f, size.width)
            if (fillW > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, railTop),
                    size = Size(fillW, railH),
                    cornerRadius = railRadius,
                )
            }

            // Hardware fader knob / thumb cap
            val thumbR = if (dragging) 7.dp.toPx() else 5.2.dp.toPx()
            val thumbX = fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
            val center = Offset(thumbX, size.height / 2f)
            if (dragging) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.28f),
                    radius = thumbR + 3.5.dp.toPx(),
                    center = center,
                )
            }
            drawCircle(
                color = activeColor,
                radius = thumbR,
                center = center,
            )
            drawCircle(
                color = thumbCore,
                radius = thumbR * 0.52f,
                center = center,
            )
        }
    }
}
