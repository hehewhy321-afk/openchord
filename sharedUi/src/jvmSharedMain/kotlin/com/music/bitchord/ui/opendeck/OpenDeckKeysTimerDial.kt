// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.appearance.DeckKeyStyle
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.playback.PlaybackPosition
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class TransportKeyType {
    REW,
    PLAY,
    FF,
    PAUSE,
    EJECT,
}

/**
 * 5-key mechanical transport bank (`REW`, `PLAY`, `FF`, `PAUSE`, `EJECT`).
 *
 * `REW` and `FF` trigger previous/next on short tap, and seek continuously (+/- 5 s every 100 ms)
 * while held for more than 350 ms, notifying [onScanningChanged] so VU & reels enter cue mode.
 */
@Composable
internal fun DeckKeyColumn(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    isPlaying: Boolean,
    controlsLocked: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    vertical: Boolean = true,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onEject: () -> Unit,
    onScanningChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPos by rememberUpdatedState(position)
    val currentDuration by rememberUpdatedState(durationMs)
    val panelColor = skin.colors.panelBg.toComposeColor()
    val keys = remember { TransportKeyType.entries }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(panelColor.copy(alpha = 0.72f))
            .border(1.dp, Color.Black.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
            .padding(5.dp),
    ) {
        if (vertical) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                keys.forEach { key ->
                    MechanicalTransportKey(
                        type = key,
                        skin = skin,
                        fonts = fonts,
                        isPlaying = isPlaying,
                        controlsLocked = controlsLocked,
                        enabled = when (key) {
                            TransportKeyType.REW -> !controlsLocked
                            TransportKeyType.FF -> !controlsLocked
                            TransportKeyType.PLAY, TransportKeyType.PAUSE -> !controlsLocked
                            TransportKeyType.EJECT -> true
                        },
                        onTap = {
                            when (key) {
                                TransportKeyType.REW -> if (hasPrevious) onPrevious() else onSeek(0L)
                                TransportKeyType.PLAY -> if (!isPlaying) onPlayPause()
                                TransportKeyType.FF -> if (hasNext) onNext()
                                TransportKeyType.PAUSE -> onPlayPause()
                                TransportKeyType.EJECT -> onEject()
                            }
                        },
                        onRepeatTick = if (key == TransportKeyType.REW || key == TransportKeyType.FF) {
                            {
                                val delta = if (key == TransportKeyType.REW) -5_000L else 5_000L
                                val maxDur = currentDuration.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val nextMs = (currentPos.positionMs + delta).coerceIn(0L, maxDur)
                                onSeek(nextMs)
                            }
                        } else {
                            null
                        },
                        onScanningChanged = onScanningChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                keys.forEach { key ->
                    MechanicalTransportKey(
                        type = key,
                        skin = skin,
                        fonts = fonts,
                        isPlaying = isPlaying,
                        controlsLocked = controlsLocked,
                        enabled = key == TransportKeyType.EJECT || !controlsLocked,
                        onTap = {
                            when (key) {
                                TransportKeyType.REW -> if (hasPrevious) onPrevious() else onSeek(0L)
                                TransportKeyType.PLAY -> if (!isPlaying) onPlayPause()
                                TransportKeyType.FF -> if (hasNext) onNext()
                                TransportKeyType.PAUSE -> onPlayPause()
                                TransportKeyType.EJECT -> onEject()
                            }
                        },
                        onRepeatTick = if (key == TransportKeyType.REW || key == TransportKeyType.FF) {
                            {
                                val delta = if (key == TransportKeyType.REW) -5_000L else 5_000L
                                val maxDur = currentDuration.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val nextMs = (currentPos.positionMs + delta).coerceIn(0L, maxDur)
                                onSeek(nextMs)
                            }
                        } else {
                            null
                        },
                        onScanningChanged = onScanningChanged,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MechanicalTransportKey(
    type: TransportKeyType,
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    isPlaying: Boolean,
    controlsLocked: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
    onRepeatTick: (() -> Unit)?,
    onScanningChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var fingerDown by remember { mutableStateOf(false) }
    val latched = when (type) {
        TransportKeyType.PLAY -> isPlaying
        TransportKeyType.PAUSE -> !isPlaying
        else -> false
    }
    val depressed = fingerDown || latched
    val pressOffsetY by animateDpAsState(
        targetValue = if (depressed) OpenDeckMetrics.keyTravel else 0.dp,
        animationSpec = tween(durationMillis = 70),
        label = "mechKeyOffset",
    )

    val topColor = if (latched) skin.keyLitSurface.toComposeColor() else skin.colors.keyTop.toComposeColor()
    val bottomColor = if (latched) skin.colors.keyLit.toComposeColor() else skin.colors.keyBottom.toComposeColor()
    val edgeColor = if (latched) skin.colors.keyLitEdge.toComposeColor() else skin.colors.keyEdge.toComposeColor()
    val glyphColor = if (latched) skin.keyLitInk.toComposeColor() else skin.keyInk.toComposeColor()
    val keyRadius = when (skin.keyStyle) {
        DeckKeyStyle.PILL_TRANSPORT -> 14.dp
        DeckKeyStyle.FLAT_RECORDER -> 5.dp
        DeckKeyStyle.RETRO_STRIPE, DeckKeyStyle.BEVELED_WALKMAN -> 8.dp
    }

    val label = when (type) {
        TransportKeyType.REW -> "REW"
        TransportKeyType.PLAY -> "PLAY"
        TransportKeyType.FF -> "FF"
        TransportKeyType.PAUSE -> "PAUSE"
        TransportKeyType.EJECT -> "EJECT"
    }
    val a11yLabel = when (type) {
        TransportKeyType.REW -> "Previous track, hold to rewind"
        TransportKeyType.PLAY -> if (isPlaying) "Playing" else "Play"
        TransportKeyType.FF -> "Next track, hold to fast forward"
        TransportKeyType.PAUSE -> if (isPlaying) "Pause" else "Resume playback"
        TransportKeyType.EJECT -> "Open queue"
    }

    val scope = rememberCoroutineScope()
    val latestOnTap by rememberUpdatedState(onTap)
    val latestRepeat by rememberUpdatedState(onRepeatTick)
    val latestScan by rememberUpdatedState(onScanningChanged)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = OpenDeckMetrics.minTouchTarget, minHeight = OpenDeckMetrics.minTouchTarget)
            .semantics { contentDescription = a11yLabel }
            .pointerInput(enabled, controlsLocked, type) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    fingerDown = true
                    var repeating = false
                    val holdJob = latestRepeat?.let { repeatTick ->
                        scope.launch {
                            delay(350L)
                            repeating = true
                            latestScan(true)
                            while (true) {
                                repeatTick()
                                delay(100L)
                            }
                        }
                    }
                    val up = waitForUpOrCancellation()
                    holdJob?.cancel()
                    fingerDown = false
                    if (repeating) {
                        latestScan(false)
                    } else if (up != null) {
                        latestOnTap()
                    }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        // Recessed mechanical key pocket shadow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 3.dp)
                .clip(RoundedCornerShape(keyRadius))
                .background(Color.Black.copy(alpha = 0.28f)),
        )

        // Moving sculpted key cap
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.dp)
                .offset(y = pressOffsetY)
                .shadow(if (depressed) 1.dp else 4.dp, RoundedCornerShape(keyRadius))
                .clip(RoundedCornerShape(keyRadius))
                .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                .border(1.1.dp, edgeColor, RoundedCornerShape(keyRadius)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.height(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(width = 24.dp, height = 14.dp)) {
                        drawTransportGlyph(type = type, color = glyphColor)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    maxLines = 1,
                    style = fonts.monoChip(
                        size = 8.sp,
                        color = glyphColor,
                        letterSpacing = 0.8.sp,
                    ),
                )
            }

            // Tiny corner LED indicator for PLAY (green) and PAUSE (amber)
            if (type == TransportKeyType.PLAY || type == TransportKeyType.PAUSE) {
                val active = (type == TransportKeyType.PLAY && isPlaying) ||
                    (type == TransportKeyType.PAUSE && !isPlaying)
                val ledColor = when {
                    type == TransportKeyType.PLAY && active -> Color(0xFF39E074)
                    type == TransportKeyType.PAUSE && active -> Color(0xFFF2B632)
                    else -> Color(0xFF282523)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(ledColor)
                        .border(0.7.dp, Color.Black.copy(alpha = 0.7f), CircleShape),
                )
            }
        }
    }
}

private fun DrawScope.drawTransportGlyph(type: TransportKeyType, color: Color) {
    val w = size.width
    val h = size.height
    val cy = h / 2f
    when (type) {
        TransportKeyType.PLAY -> {
            val tri = Path().apply {
                moveTo(w * 0.28f, h * 0.10f)
                lineTo(w * 0.80f, cy)
                lineTo(w * 0.28f, h * 0.90f)
                close()
            }
            drawPath(tri, color = color)
        }
        TransportKeyType.PAUSE -> {
            val barW = w * 0.18f
            val barH = h * 0.76f
            val top = (h - barH) / 2f
            drawRect(color = color, topLeft = Offset(w * 0.24f, top), size = Size(barW, barH))
            drawRect(color = color, topLeft = Offset(w * 0.58f, top), size = Size(barW, barH))
        }
        TransportKeyType.REW -> {
            val t1 = Path().apply {
                moveTo(w * 0.50f, h * 0.14f)
                lineTo(w * 0.12f, cy)
                lineTo(w * 0.50f, h * 0.86f)
                close()
            }
            val t2 = Path().apply {
                moveTo(w * 0.88f, h * 0.14f)
                lineTo(w * 0.50f, cy)
                lineTo(w * 0.88f, h * 0.86f)
                close()
            }
            drawPath(t1, color = color)
            drawPath(t2, color = color)
        }
        TransportKeyType.FF -> {
            val t1 = Path().apply {
                moveTo(w * 0.12f, h * 0.14f)
                lineTo(w * 0.50f, cy)
                lineTo(w * 0.12f, h * 0.86f)
                close()
            }
            val t2 = Path().apply {
                moveTo(w * 0.50f, h * 0.14f)
                lineTo(w * 0.88f, cy)
                lineTo(w * 0.50f, h * 0.86f)
                close()
            }
            drawPath(t1, color = color)
            drawPath(t2, color = color)
        }
        TransportKeyType.EJECT -> {
            val tri = Path().apply {
                moveTo(w * 0.20f, h * 0.58f)
                lineTo(w * 0.50f, h * 0.12f)
                lineTo(w * 0.80f, h * 0.58f)
                close()
            }
            drawPath(tri, color = color)
            drawRect(
                color = color,
                topLeft = Offset(w * 0.20f, h * 0.72f),
                size = Size(w * 0.60f, h * 0.16f),
            )
        }
    }
}

/** Seven-segment OLED/VFD timer using bundled DSEG7 Classic Bold Italic over ghost `88:88` segments. */
@Composable
internal fun SevenSegTimer(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    position: PlaybackPosition,
    durationMs: Long,
    initialShowRemaining: Boolean,
    modifier: Modifier = Modifier,
) {
    var showRemaining by remember(initialShowRemaining) { mutableStateOf(initialShowRemaining) }
    val bezelBg = skin.colors.segBg.toComposeColor()
    val segActive = skin.colors.segActive.toComposeColor()

    val currentPosMs = position.positionMs.coerceAtLeast(0L)
    val isRemaining = showRemaining && durationMs > 0L
    val shownMs = if (isRemaining) (durationMs - currentPosMs).coerceAtLeast(0L) else currentPosMs
    val formatted = formatSevenSegTime(shownMs, negative = isRemaining)
    val ghost = if (formatted.startsWith("-")) "-88:88" else if (formatted.length > 5) "88:88:88" else "88:88"
    val segSize = when {
        formatted.length >= 7 -> 14.5.sp
        formatted.startsWith("-") -> 17.sp
        else -> 19.sp
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = OpenDeckMetrics.timerBezelWidth, minHeight = OpenDeckMetrics.minTouchTarget)
            .clickable(role = Role.Button) { showRemaining = !showRemaining }
            .semantics {
                contentDescription = if (isRemaining) {
                    "Time remaining ${formatted.removePrefix("-")}. Tap to switch to elapsed time."
                } else {
                    "Elapsed time $formatted. Tap to switch to remaining time."
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(OpenDeckMetrics.timerBezelWidth)
                .height(OpenDeckMetrics.bottomRowHeight)
                .clip(RoundedCornerShape(8.dp))
                .background(bezelBg)
                .border(1.2.dp, Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = ghost,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End,
                style = fonts.sevenSeg(
                    size = segSize,
                    color = segActive.copy(alpha = 0.14f),
                ),
            )
            Text(
                text = formatted,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End,
                style = fonts.sevenSeg(
                    size = segSize,
                    color = segActive,
                ),
            )
        }
    }
}

private fun formatSevenSegTime(ms: Long, negative: Boolean): String {
    val totalSecs = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSecs / 3600L
    val mins = (totalSecs % 3600L) / 60L
    val secs = totalSecs % 60L
    val prefix = if (negative) "-" else ""
    return if (hrs > 0L) {
        "$prefix${hrs}:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    } else {
        "$prefix${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    }
}

/**
 * Perspective cylindrical edge-wheel volume drum (`x = R * sin(theta)`), synced bidirectionally
 * with BitChord's system [volumeLevel] (0f..1f mapped onto OpenDeck's 0..10 scale).
 */
@Composable
internal fun VolumeDial(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    volumeLevel: Float,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rulerBg = skin.colors.rulerBg.toComposeColor()
    val markerColor = skin.colors.markerColor.toComposeColor()
    val targetValue = (volumeLevel.coerceIn(0f, 1f) * 10f)

    val dialValue = remember { Animatable(targetValue) }
    var dragging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val latestOnChange by rememberUpdatedState(onVolumeChange)
    val latestOnFinished by rememberUpdatedState(onVolumeChangeFinished)

    LaunchedEffect(targetValue, dragging) {
        if (!dragging && abs(dialValue.value - targetValue) > 0.05f) {
            dialValue.snapTo(targetValue)
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val tickLayouts = remember(fonts) {
        (0..10).map { n ->
            textMeasurer.measure(
                text = n.toString(),
                style = fonts.monoChip(
                    size = 9.sp,
                    color = Color(0xFFE7E2D8),
                    letterSpacing = 0.sp,
                    weight = FontWeight.Bold,
                ),
            )
        }
    }
    val pct = (volumeLevel.coerceIn(0f, 1f) * 100f).roundToInt()

    Row(
        modifier = modifier
            .height(OpenDeckMetrics.bottomRowHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(skin.colors.panelBg.toComposeColor().copy(alpha = 0.72f))
            .border(1.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .semantics {
                contentDescription = "Volume dial, $pct percent. Drag left or right to adjust."
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "VOL",
            maxLines = 1,
            style = fonts.monoChip(
                size = 9.5.sp,
                color = skin.panelLabelInk.toComposeColor(),
                letterSpacing = 0.7.sp,
            ),
        )
        Spacer(Modifier.width(7.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = OpenDeckMetrics.minTouchTarget)
                .pointerInput(Unit) {
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragging = true
                            velocityTracker.resetTracking()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val deltaValue = (-dragAmount / size.width.coerceAtLeast(1) * 5.5f)
                            val next = (dialValue.value + deltaValue).coerceIn(0f, 10f)
                            scope.launch { dialValue.snapTo(next) }
                            latestOnChange((next / 10f).coerceIn(0f, 1f))
                        },
                        onDragEnd = {
                            val vx = velocityTracker.calculateVelocity().x
                            val vValue = (-vx / size.width.coerceAtLeast(1) * 5.5f)
                            scope.launch {
                                if (abs(vValue) > 1.2f) {
                                    dialValue.animateDecay(
                                        initialVelocity = vValue,
                                        animationSpec = exponentialDecay(frictionMultiplier = 2.8f),
                                    ) {
                                        val clamped = value.coerceIn(0f, 10f)
                                        latestOnChange((clamped / 10f).coerceIn(0f, 1f))
                                    }
                                    dialValue.snapTo(dialValue.value.coerceIn(0f, 10f))
                                }
                                dragging = false
                                latestOnChange((dialValue.value / 10f).coerceIn(0f, 1f))
                                latestOnFinished()
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            latestOnFinished()
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(OpenDeckMetrics.volumeRulerHeight)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Black,
                                rulerBg,
                                rulerBg,
                                Color.Black,
                            ),
                        ),
                    )
                    .border(1.dp, Color.Black.copy(alpha = 0.7f), RoundedCornerShape(6.dp)),
            ) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val rPx = w * 0.48f
                val radPerUnit = 0.42

                val ribCount = 34
                val phase = (dialValue.value * 3.0) % 1.0
                for (i in -ribCount..ribCount) {
                    val theta = (i - phase) * (PI / ribCount)
                    if (abs(theta) > PI / 2.0) continue
                    val x = cx + rPx * sin(theta).toFloat()
                    val foreshorten = cos(theta).toFloat().coerceIn(0f, 1f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.06f * foreshorten),
                        start = Offset(x, 2.dp.toPx()),
                        end = Offset(x, h - 2.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx(),
                    )
                }

                val current = dialValue.value
                for (n in 0..10) {
                    val theta = (n - current) * radPerUnit
                    if (abs(theta) >= 1.42) continue
                    val x = cx + rPx * sin(theta).toFloat()
                    val alpha = cos(theta).toFloat().coerceIn(0.1f, 1f)
                    val layout = tickLayouts[n]
                    drawText(
                        textLayoutResult = layout,
                        alpha = alpha,
                        topLeft = Offset(
                            x - layout.size.width / 2f,
                            h * 0.48f - layout.size.height / 2f,
                        ),
                    )
                }

                for (half in 0..20) {
                    if (half % 2 == 0) continue
                    val theta = (half / 2.0 - current) * radPerUnit
                    if (abs(theta) >= 1.45) continue
                    val x = cx + rPx * sin(theta).toFloat()
                    val alpha = cos(theta).toFloat().coerceIn(0.08f, 0.55f)
                    drawLine(
                        color = Color(0xFFE7E2D8).copy(alpha = alpha),
                        start = Offset(x, h - 5.dp.toPx()),
                        end = Offset(x, h - 1.5.dp.toPx()),
                        strokeWidth = 0.9.dp.toPx(),
                    )
                }

                val markerW = 7.dp.toPx()
                val markerH = 5.5.dp.toPx()
                val markerPath = Path().apply {
                    moveTo(cx - markerW / 2f, 0f)
                    lineTo(cx + markerW / 2f, 0f)
                    lineTo(cx, markerH)
                    close()
                }
                drawPath(markerPath, color = markerColor)

                drawLine(
                    color = markerColor.copy(alpha = 0.75f),
                    start = Offset(cx, h - 4.dp.toPx()),
                    end = Offset(cx, h),
                    strokeWidth = 1.6.dp.toPx(),
                )
            }
        }
    }
}
