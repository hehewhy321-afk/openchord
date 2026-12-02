// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.mochy.LivePosition
import com.music.bitchord.ui.mochy.LocalModernPlayerParams
import com.music.bitchord.ui.mochy.makeTimeString
import com.music.bitchord.ui.mochy.mochyFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

@Immutable
internal data class RingCircle(val center: Offset, val radius: Float)

internal enum class RingSide { Bottom, Right }

@Stable
internal class CoverRingState internal constructor(private val scope: CoroutineScope) {
    val expand = Animatable(0f)
    var scrubMs by mutableLongStateOf(-1L)
    internal var held = false
    private var job: Job? = null

    fun peek(forMs: Long) {
        job?.cancel()
        job = scope.launch {
            expand.animateTo(1f, ExpandSpring)
            delay(forMs)
            if (!held) expand.animateTo(0f, CollapseSpring)
        }
    }

    internal fun grab() {
        job?.cancel()
        held = true
        job = scope.launch { expand.animateTo(1f, ExpandSpring) }
    }

    internal fun letGo(afterMs: Long) {
        held = false
        peek(afterMs)
    }
}

@Composable
internal fun rememberCoverRingState(): CoverRingState {
    val scope = rememberCoroutineScope()
    return remember(scope) { CoverRingState(scope) }
}

private val ExpandSpring = spring<Float>(dampingRatio = 0.7f, stiffness = 340f)
private val CollapseSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 170f)
private const val StartPeekMs = 3_000L
private const val ReleasePeekMs = 1_400L

@Composable
internal fun CoverRing(
    state: CoverRingState,
    circle: RingCircle,
    visualizer: Boolean,
    live: Boolean,
    position: LivePosition,
    modifier: Modifier = Modifier,
    side: RingSide = RingSide.Bottom,
) {
    val params = LocalModernPlayerParams.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val fontFamily = mochyFontFamily()
    val labelStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color.White)
    }
    val currentCircle by rememberUpdatedState(circle)
    val currentParams by rememberUpdatedState(params)
    val playing = params?.isPlaying == true
    val songId = params?.song?.videoId

    LaunchedEffect(playing, songId, live) {
        if (!live) return@LaunchedEffect
        if (playing && !state.held) state.peek(StartPeekMs)
    }

    val bars = remember { BarLevels() }
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(visualizer, live, playing) {
        if (!visualizer || !live) {
            bars.clear()
            frame.longValue++
            return@LaunchedEffect
        }
        var last = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.1f)
            last = now
            val tSec = (now / 1_000_000_000.0).toFloat()
            val arr = bars.target(bars.count)
            if (playing) {
                for (i in arr.indices) {
                    val wave = 0.42f + 0.28f * sin(tSec * 4.4f + i * 0.55f) + 0.16f * cos(tSec * 7.1f - i * 0.37f)
                    arr[i] = wave.coerceIn(0.06f, 0.96f)
                }
            } else {
                bars.silence()
            }
            bars.ease(dt)
            frame.longValue = now
            if (!playing && bars.settled()) break
        }
    }

    Spacer(
        modifier = modifier
            .then(
                if (!live || params == null) Modifier else Modifier.pointerInput(params.song.videoId, params.controlsLocked) {
                    if (params.controlsLocked) return@pointerInput
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                        val c = currentCircle
                        val geometry = RingGeometry(c, Size(size.width.toFloat(), size.height.toFloat()), density, side)
                        if (!geometry.onBand(down.position)) return@awaitEachGesture
                        val duration = currentParams?.durationMs?.takeIf { it > 0L } ?: return@awaitEachGesture
                        state.grab()
                        var travel = Offset.Zero
                        var scrubbing = false
                        var lastTick = -1L
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (!scrubbing) {
                                travel += change.positionChange()
                                if (travel.getDistance() < slop) continue
                                if (geometry.alongness(change.position, travel) < 0.55f) {
                                    state.letGo(250L)
                                    return@awaitEachGesture
                                }
                                scrubbing = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            change.consume()
                            val ms = (duration * geometry.fractionAt(change.position)).toLong()
                            state.scrubMs = ms
                            val tick = ms / 10_000L
                            if (tick != lastTick) {
                                if (lastTick >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastTick = tick
                            }
                        }
                        if (scrubbing && state.scrubMs >= 0L) {
                            currentParams?.onSeekMs?.invoke(state.scrubMs.coerceIn(0L, duration))
                        }
                        state.letGo(ReleasePeekMs)
                        scope.launch {
                            delay(400)
                            if (!state.held) state.scrubMs = -1L
                        }
                    }
                },
            )
            .drawBehind {
                frame.longValue
                val c = currentCircle
                val geometry = RingGeometry(c, size, density, side)
                val e = state.expand.value
                if (visualizer) {
                    drawBars(geometry, bars, e, preview = !live)
                }
                val duration = currentParams?.durationMs?.takeIf { it > 0L } ?: 0L
                val at = when {
                    state.scrubMs >= 0L -> state.scrubMs
                    live -> position.positionMs()
                    else -> (duration * 0.38f).toLong()
                }
                drawSeekArc(geometry, e, if (duration > 0L) at.toFloat() / duration else 0.38f, at, duration, measurer, labelStyle)
            },
    )
}

private class RingGeometry(val circle: RingCircle, val size: Size, density: Float, val side: RingSide) {
    private val dp = density
    val center get() = circle.center
    val radius get() = circle.radius

    fun barRadius(e: Float) = radius + lerp(-15f, 22f, e) * dp

    fun angleAtX(x: Float, r: Float): Float {
        val dx = (x - center.x).coerceIn(-r * 0.999f, r * 0.999f)
        return Math.toDegrees(atan2(sqrt(r * r - dx * dx), dx).toDouble()).toFloat()
    }

    fun angleAtY(y: Float, r: Float): Float {
        val dy = (y - center.y).coerceIn(-r * 0.999f, r * 0.999f)
        return Math.toDegrees(atan2(dy, sqrt(r * r - dy * dy)).toDouble()).toFloat()
    }

    fun span(r: Float, from: Float, to: Float): Pair<Float, Float> = when (side) {
        RingSide.Bottom -> angleAtX(from, r) to angleAtX(size.width - to, r)
        RingSide.Right -> angleAtY(from, r) to angleAtY(size.height - to, r)
    }

    fun barEnds(e: Float): Pair<Float, Float> =
        span(barRadius(e), lerp(26f, 64f, e) * dp, lerp(26f, 52f, e) * dp)

    fun barsSpan(): Pair<Float, Float> = when (side) {
        RingSide.Bottom -> span(radius, 14f * dp, 10f * dp)
        RingSide.Right -> span(radius, 10f * dp, 10f * dp)
    }

    fun onBand(p: Offset): Boolean {
        val d = hypot(p.x - center.x, p.y - center.y)
        if (d < radius - 46f * dp || d > radius + 50f * dp) return false
        val a = Math.toDegrees(atan2(p.y - center.y, p.x - center.x).toDouble()).toFloat()
        val (s, e) = barEnds(0f)
        val lo = minOf(s, e) - 10f
        val hi = maxOf(s, e) + 10f
        return a in lo..hi
    }

    fun alongness(p: Offset, delta: Offset): Float {
        val dist = delta.getDistance().coerceAtLeast(1f)
        val r = p - center
        val rLen = r.getDistance().coerceAtLeast(1f)
        val tx = -r.y / rLen
        val ty = r.x / rLen
        return abs(delta.x * tx + delta.y * ty) / dist
    }

    fun fractionAt(p: Offset): Float {
        val deg = Math.toDegrees(atan2(p.y - center.y, p.x - center.x).toDouble()).toFloat()
        val (start, end) = barEnds(1f)
        return ((deg - start) / (end - start)).coerceIn(0f, 1f)
    }
}

internal class BarLevels {
    var count = 24
        private set
    private var targets = FloatArray(count)
    var shown = FloatArray(count)
        private set
    private var ceiling = 0.6f

    fun resize(n: Int) {
        if (n == count) return
        count = n
        targets = targets.copyOf(n)
        shown = shown.copyOf(n)
    }

    fun target(n: Int): FloatArray {
        resize(n)
        return targets
    }

    fun silence() = targets.fill(0f)

    fun clear() {
        silence()
        shown.fill(0f)
    }

    fun settled() = shown.all { it < 0.002f }

    fun ease(dt: Float) {
        var loudest = 0f
        for (v in targets) loudest = maxOf(loudest, v)
        ceiling = if (loudest > ceiling) loudest else maxOf(0.35f, ceiling - dt * 0.12f)
        val floor = ceiling - 0.62f
        val rise = 1f - exp(-dt / 0.045f)
        val fall = 1f - exp(-dt / 0.17f)
        for (i in 0 until count) {
            val level = ((targets[i] - floor) / 0.62f).coerceIn(0f, 1f)
            val shaped = level * level * (3f - 2f * level)
            val current = shown[i]
            shown[i] = current + (shaped - current) * (if (shaped > current) rise else fall)
        }
    }
}

private fun DrawScope.drawBars(g: RingGeometry, bars: BarLevels, e: Float, preview: Boolean) {
    val r = g.radius
    val (start, end) = g.barsSpan()
    val spanRad = Math.toRadians(abs(start - end).toDouble()).toFloat()
    val count = ((r * spanRad) / 21.dp.toPx()).toInt().coerceIn(12, 40)
    bars.resize(count)
    val thickness = 5.dp.toPx()
    val gap = (13f + 34f * e).dp.toPx()
    val minLength = 4.dp.toPx()
    val maxLength = 50.dp.toPx()
    val alpha = 0.55f * (1f - 0.5f * e)
    val color = Color.White.copy(alpha = alpha)
    for (i in 0 until count) {
        val t = if (count == 1) 0f else i / (count - 1f)
        val degrees = start + (end - start) * t
        val rad = degrees * (PI.toFloat() / 180f)
        val dir = Offset(cos(rad), sin(rad))
        val level = if (preview) 0.35f + 0.3f * sin(i * 0.9f) * sin(i * 0.37f + 1f) else bars.shown[i]
        val taper = if (g.side == RingSide.Bottom) 0.65f + 0.35f * t.coerceAtMost(0.3f) / 0.3f else 1f
        val length = minLength + (maxLength - minLength) * level * taper
        val inner = g.center + dir * (r + gap)
        drawLine(color, inner, inner + dir * length, strokeWidth = thickness, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawSeekArc(
    g: RingGeometry,
    e: Float,
    fraction: Float,
    positionMs: Long,
    durationMs: Long,
    measurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    val r = g.barRadius(e)
    val (start, end) = g.barEnds(e)
    val sweep = end - start
    val stroke = lerp(3f, 7f, e).dp.toPx()
    val topLeft = g.center - Offset(r, r)
    val arcSize = Size(r * 2f, r * 2f)
    val ink = lerp(0.3f, 1f, e)
    drawArc(
        color = Color.White.copy(alpha = 0.38f * ink),
        startAngle = start,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    val played = sweep * fraction.coerceIn(0f, 1f)
    drawArc(
        color = Color.White.copy(alpha = 0.96f * ink),
        startAngle = start,
        sweepAngle = if (abs(played) < 0.01f) 0.01f * sign(sweep) else played,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    val shown = ((e - 0.3f) / 0.7f).coerceIn(0f, 1f)
    if (shown <= 0.001f || durationMs <= 0L) return
    val toward = sign(sweep)
    ringLabel(makeTimeString(positionMs), g, start, r, outward = -toward, shown, measurer, labelStyle)
    ringLabel(makeTimeString(durationMs), g, end, r, outward = toward, shown, measurer, labelStyle)
}

private fun DrawScope.ringLabel(
    text: String,
    g: RingGeometry,
    endDegrees: Float,
    r: Float,
    outward: Float,
    shown: Float,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val layout = measurer.measure(text, style)
    val gapPx = (layout.size.width / 2f) + (8f + 10f * (1f - shown)).dp.toPx()
    val gapDegrees = Math.toDegrees((gapPx / r).toDouble()).toFloat()
    val degrees = endDegrees + outward * gapDegrees
    val rad = degrees * (PI.toFloat() / 180f)
    val at = g.center + Offset(cos(rad), sin(rad)) * r
    val s = 0.86f + 0.14f * shown
    var turn = degrees - 90f
    while (turn > 90f) turn -= 180f
    while (turn < -90f) turn += 180f
    rotate(turn, at) {
        scale(s, s, at) {
            drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f), alpha = shown)
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
