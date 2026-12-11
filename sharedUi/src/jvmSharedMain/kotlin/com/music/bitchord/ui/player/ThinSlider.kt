package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.CustomizationDefaults
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.settings.MixBlend
import com.music.bitchord.ui.components.LocalAnimationSpeed
import com.music.bitchord.ui.components.LocalPlayerSliderStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared OpenChord scrubber supporting all [PlayerSliderStyle] presets, smooth click+drag
 * seeking, Automix [mixPulse], version-switch [loading] sheen, and vibrant artwork chrome.
 */
@Composable
fun ThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    interactive: Boolean = true,
    isPlaying: Boolean = true,
    style: PlayerSliderStyle = LocalPlayerSliderStyle.current,
    /**
     * Sends the same travelling sheen across the bar while a version swap is crossfading.
     * Kept separate from [loading]: a mix is playback feedback, not a wait state. An Automix
     * blend draws [mixPulse] instead and suppresses this.
     */
    mixing: Boolean = false,
    /**
     * The Automix blend's beat pulse — see [rememberMixPulse]. While a blend runs the fill
     * covers the whole bar, through both the outgoing and the incoming song, and breathes with
     * the blend's beat. Shared with whatever else pulses alongside the bar, so they stay in step.
     */
    mixPulse: MixPulse? = null,
    /**
     * Sends a travelling sheen across the whole bar — played *and* unplayed,
     * the bar's full thickness — for as long as it is true.
     */
    loading: Boolean = false,
    /**
     * Span of the track, as fractions of its duration, that the next Automix
     * transition is planned to occupy. Drawn as a brighter stretch of the
     * unplayed bar so the mix is visible before it arrives.
     */
    transitionWindow: ClosedFloatingPointRange<Float>? = null,
    idleHeight: Dp = 7.dp,
    activeHeight: Dp = 12.dp,
    touchHeight: Dp = activeHeight + 22.dp,
    activeColor: Color = Color.White.copy(alpha = 0.92f),
    inactiveColor: Color = Color.White.copy(alpha = 0.26f),
    thumbColor: Color = activeColor,
    /** Halfway between the two track colours: visible against unplayed, invisible under played. */
    markerColor: Color = Color.White.copy(alpha = 0.5f),
    /**
     * Colour-dodges the bar into what is behind it, as the player's glyphs
     * are — see [vibrantChrome]. The colours are then the dodge's ink.
     */
    vibrant: Boolean = false,
) {
    var dragging by remember { mutableStateOf(false) }
    val reduceMotion by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val animSpeed = LocalAnimationSpeed.current.coerceIn(
        CustomizationDefaults.MIN_ANIMATION_SPEED,
        CustomizationDefaults.MAX_ANIMATION_SPEED,
    )

    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val classicHeight by animateDpAsState(
        targetValue = if (dragging) activeHeight else idleHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "sliderHeight",
    )

    val creativeTargetHeight = when (style) {
        PlayerSliderStyle.CLASSIC -> classicHeight
        PlayerSliderStyle.WAVY -> if (dragging) 19.dp else 16.dp
        PlayerSliderStyle.EQUALIZER_BARS -> if (dragging) 21.dp else 18.dp
        PlayerSliderStyle.NEON_GLOW -> if (dragging) 20.dp else 17.dp
        PlayerSliderStyle.SEGMENTED_PILLS -> if (dragging) 18.dp else 15.dp
        PlayerSliderStyle.DOT_MATRIX -> if (dragging) 18.dp else 15.dp
        PlayerSliderStyle.DUAL_RIBBON -> if (dragging) 19.dp else 16.dp
        PlayerSliderStyle.STEPPED_VU -> if (dragging) 20.dp else 17.dp
    }
    val canvasHeight by animateDpAsState(
        targetValue = creativeTargetHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "creativeSliderHeight",
    )

    // Smooth amplitude factor so WAVY flattens gracefully when paused and expands while playing.
    val waveAmplitudeFactor by animateFloatAsState(
        targetValue = sliderWaveAmplitudeFactor(
            isPlaying = isPlaying,
            reduceMotion = reduceMotion,
            enabled = enabled,
        ),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "waveAmplitudeFactor",
    )

    // Shared phase clock running ONLY for animated styles while playing (or settling wave).
    var animPhaseRad by remember { mutableFloatStateOf(0f) }
    val needsPhaseClock = style != PlayerSliderStyle.CLASSIC &&
        !reduceMotion &&
        enabled &&
        (isPlaying || (style == PlayerSliderStyle.WAVY && waveAmplitudeFactor > 0.005f))

    LaunchedEffect(needsPhaseClock, animSpeed) {
        if (!needsPhaseClock) return@LaunchedEffect
        var lastNanos = System.nanoTime()
        while (true) {
            withFrameNanos { now ->
                val dtSec = ((now - lastNanos).coerceIn(0L, MAX_FRAME_NANOS)) / 1_000_000_000f
                lastNanos = now
                animPhaseRad = (animPhaseRad + dtSec * TWO_PI * 1.15f * animSpeed) % (TWO_PI * 64f)
            }
        }
    }

    var shownLoading by remember { mutableStateOf(loading) }
    var sheenStart by remember { mutableStateOf(System.nanoTime()) }
    LaunchedEffect(loading) {
        if (loading) {
            sheenStart = System.nanoTime()
            shownLoading = true
        } else {
            val remaining = LOADING_MIN_MS - (System.nanoTime() - sheenStart) / 1_000_000L
            if (remaining > 0) delay(remaining)
            shownLoading = false
        }
    }
    val sheenVisible = shownLoading || (mixing && mixPulse?.active != true)
    var shownWindow by remember { mutableStateOf(transitionWindow) }
    LaunchedEffect(transitionWindow) {
        if (transitionWindow != null) shownWindow = transitionWindow
    }
    val windowAlpha by animateFloatAsState(
        targetValue = if (transitionWindow != null) 1f else 0f,
        animationSpec = tween(durationMillis = WINDOW_FADE_MS, easing = FastOutSlowInEasing),
        label = "transitionWindowAlpha",
    )
    val fillFactor by animateFloatAsState(
        targetValue = if (sheenVisible) 0f else 1f,
        animationSpec = tween(durationMillis = MORPH_MS, easing = FastOutSlowInEasing),
        label = "fillFactor",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
            .then(
                if (interactive) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (!currentEnabled || size.width <= 0) return@awaitEachGesture
                            dragging = true
                            currentOnValueChange((down.position.x / size.width).coerceIn(0f, 1f))
                            down.consume()

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!pointer.pressed) {
                                        pointer.consume()
                                        break
                                    }
                                    if (pointer.positionChanged()) {
                                        currentOnValueChange((pointer.position.x / size.width).coerceIn(0f, 1f))
                                        pointer.consume()
                                    }
                                }
                            } finally {
                                dragging = false
                                currentOnValueChangeFinished?.invoke()
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(canvasHeight)
                .vibrantChrome(vibrant),
        ) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val disabledAlpha = if (enabled) 1f else 0.45f
            val cover = if (dragging) 0f else mixPulse?.cover ?: 0f
            val base = value.coerceIn(0f, 1f)
            val fraction = (base + (1f - base) * cover).coerceIn(0f, 1f)
            val activeAlpha = (if (dragging) activeColor.alpha else mixPulse?.alpha(activeColor.alpha) ?: activeColor.alpha) * disabledAlpha
            val resolvedActive = activeColor.copy(alpha = activeAlpha)
            val resolvedInactive = inactiveColor.copy(alpha = inactiveColor.alpha * disabledAlpha)
            val resolvedThumb = thumbColor.copy(alpha = thumbColor.alpha * disabledAlpha)

            when (style) {
                PlayerSliderStyle.CLASSIC -> {
                    val barH = classicHeight.toPx().coerceAtMost(size.height)
                    val top = (size.height - barH) / 2f
                    val radius = CornerRadius(barH / 2f)
                    drawRoundRect(
                        color = resolvedInactive,
                        topLeft = Offset(0f, top),
                        size = Size(size.width, barH),
                        cornerRadius = radius,
                    )
                    drawTransitionWindow(
                        shownWindow = shownWindow,
                        windowAlpha = windowAlpha * disabledAlpha,
                        markerColor = markerColor,
                        top = top,
                        barHeight = barH,
                        cornerRadius = radius,
                    )
                    val filled = size.width * fraction * fillFactor
                    if (filled > 0f) {
                        val fillWidth = filled.coerceAtLeast(barH * fillFactor).coerceAtMost(size.width)
                        drawRoundRect(
                            color = resolvedActive,
                            topLeft = Offset(0f, top),
                            size = Size(fillWidth, barH),
                            cornerRadius = radius,
                        )
                        if (fillFactor > 0.25f) {
                            val thumbR = barH * if (dragging) 0.66f else 0.54f
                            val thumbX = fillWidth.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
                            if (dragging) {
                                drawCircle(
                                    color = resolvedThumb.copy(alpha = resolvedThumb.alpha * 0.24f),
                                    radius = thumbR + 3.dp.toPx(),
                                    center = Offset(thumbX, size.height / 2f),
                                )
                            }
                            drawCircle(
                                color = resolvedThumb,
                                radius = thumbR,
                                center = Offset(thumbX, size.height / 2f),
                            )
                        }
                    }
                }

                PlayerSliderStyle.WAVY -> drawWavySlider(
                    fraction = fraction,
                    fillFactor = fillFactor,
                    phaseRad = animPhaseRad,
                    amplitudeFactor = waveAmplitudeFactor,
                    dragging = dragging,
                    activeColor = resolvedActive,
                    inactiveColor = resolvedInactive,
                    thumbColor = resolvedThumb,
                    shownWindow = shownWindow,
                    windowAlpha = windowAlpha * disabledAlpha,
                    markerColor = markerColor,
                )

                PlayerSliderStyle.EQUALIZER_BARS -> drawEqualizerBarsSlider(
                    fraction = fraction,
                    fillFactor = fillFactor,
                    phaseRad = animPhaseRad,
                    isPlaying = isPlaying && !reduceMotion && enabled,
                    dragging = dragging,
                    activeColor = resolvedActive,
                    inactiveColor = resolvedInactive,
                    thumbColor = resolvedThumb,
                )

                PlayerSliderStyle.NEON_GLOW -> drawNeonGlowSlider(
                    fraction = fraction,
                    fillFactor = fillFactor,
                    phaseRad = animPhaseRad,
                    isPlaying = isPlaying && !reduceMotion && enabled,
                    dragging = dragging,
                    activeColor = resolvedActive,
                    inactiveColor = resolvedInactive,
                    thumbColor = resolvedThumb,
                    shownWindow = shownWindow,
                    windowAlpha = windowAlpha * disabledAlpha,
                    markerColor = markerColor,
                )

                PlayerSliderStyle.SEGMENTED_PILLS -> drawSegmentedPillsSlider(
                    fraction = fraction,
                    fillFactor = fillFactor,
                    dragging = dragging,
                    activeColor = resolvedActive,
                    inactiveColor = resolvedInactive,
                    thumbColor = resolvedThumb,
                )

                PlayerSliderStyle.DOT_MATRIX -> drawDotMatrixSlider(
                    fraction = fraction,
                    fillFactor = fillFactor,
                    phaseRad = animPhaseRad,
                    isPlaying = isPlaying && !reduceMotion && enabled,
                    dragging = dragging,
                    activeColor = resolvedActive,
                    inactiveColor = resolvedInactive,
                    thumbColor = resolvedThumb,
                )

                PlayerSliderStyle.DUAL_RIBBON -> drawDualRibbonSlider(
                    fraction = fraction,
                    fillFactor = fillFactor,
                    phaseRad = animPhaseRad,
                    isPlaying = isPlaying && !reduceMotion && enabled,
                    dragging = dragging,
                    activeColor = resolvedActive,
                    inactiveColor = resolvedInactive,
                    thumbColor = resolvedThumb,
                    shownWindow = shownWindow,
                    windowAlpha = windowAlpha * disabledAlpha,
                    markerColor = markerColor,
                )

                PlayerSliderStyle.STEPPED_VU -> drawSteppedVuSlider(
                    fraction = fraction,
                    fillFactor = fillFactor,
                    dragging = dragging,
                    activeColor = resolvedActive,
                    inactiveColor = resolvedInactive,
                    thumbColor = resolvedThumb,
                )
            }
        }

        AnimatedVisibility(
            visible = sheenVisible,
            enter = fadeIn(tween(durationMillis = MORPH_MS, easing = FastOutSlowInEasing)) +
                scaleIn(
                    animationSpec = tween(durationMillis = MORPH_MS, easing = FastOutSlowInEasing),
                    initialScale = 0f,
                    transformOrigin = TransformOrigin(0f, 0.5f),
                ),
            exit = fadeOut(tween(durationMillis = MORPH_MS, easing = FastOutSlowInEasing)),
        ) {
            MixSheen(height = classicHeight, color = if (vibrant) Color.White.copy(alpha = 0.92f) else activeColor)
        }
    }
}

private fun DrawScope.drawTransitionWindow(
    shownWindow: ClosedFloatingPointRange<Float>?,
    windowAlpha: Float,
    markerColor: Color,
    top: Float,
    barHeight: Float,
    cornerRadius: CornerRadius,
) {
    shownWindow?.takeIf { windowAlpha > 0f }?.let { window ->
        val from = size.width * window.start.coerceIn(0f, 1f)
        val to = size.width * window.endInclusive.coerceIn(0f, 1f)
        val span = to - from
        if (span > 0f) {
            val feather = (span * WINDOW_FEATHER_SHARE)
                .coerceIn(WINDOW_FEATHER_MIN.toPx(), WINDOW_FEATHER_MAX.toPx())
                .coerceAtMost(span / 2f)
            val f = feather / span
            val full = markerColor.alpha * windowAlpha
            val ramp = (0..WINDOW_FEATHER_STEPS).map { step ->
                val t = step / WINDOW_FEATHER_STEPS.toFloat()
                t to markerColor.copy(alpha = full * t * t * (3f - 2f * t))
            }
            val stops = ramp.map { (t, c) -> f * t to c } +
                ramp.reversed().map { (t, c) -> 1f - f * t to c }
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colorStops = stops.toTypedArray(),
                    startX = from,
                    endX = to,
                ),
                topLeft = Offset(0f, top),
                size = Size(size.width, barHeight),
                cornerRadius = cornerRadius,
            )
        }
    }
}

private fun DrawScope.drawWavySlider(
    fraction: Float,
    fillFactor: Float,
    phaseRad: Float,
    amplitudeFactor: Float,
    dragging: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    shownWindow: ClosedFloatingPointRange<Float>?,
    windowAlpha: Float,
    markerColor: Color,
) {
    val midY = size.height / 2f
    val strokeW = (if (dragging) 4.dp else 3.dp).toPx()
    val maxAmp = (size.height * 0.31f - strokeW * 0.35f).coerceAtLeast(1.5f)
    val ampPx = maxAmp * amplitudeFactor
    val playheadX = (size.width * fraction * fillFactor).coerceIn(0f, size.width)
    val railH = 3.dp.toPx()
    val railTop = midY - railH / 2f

    // Unplayed straight track from playhead to end
    val unplayedStart = playheadX.coerceAtMost(size.width)
    if (size.width - unplayedStart > 0.5f) {
        drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(unplayedStart, railTop),
            size = Size(size.width - unplayedStart, railH),
            cornerRadius = CornerRadius(railH / 2f),
        )
    }

    drawTransitionWindow(
        shownWindow = shownWindow,
        windowAlpha = windowAlpha,
        markerColor = markerColor,
        top = railTop,
        barHeight = railH,
        cornerRadius = CornerRadius(railH / 2f),
    )

    if (playheadX > 0.5f && fillFactor > 0.01f) {
        val cycles = (size.width / 46.dp.toPx()).coerceIn(2.6f, 6.5f)
        val steps = ((playheadX / 2.2.dp.toPx()).roundToInt()).coerceIn(8, 120)
        val wavePath = Path()
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = playheadX * t
            val xFrac = (x / size.width).coerceIn(0f, 1f)
            // Soft taper near 0 and near playhead so endpoints join cleanly
            val edgeFade = sin((t * PI).toFloat()).coerceIn(0.25f, 1f)
            val y = midY + sliderWaveY(xFrac, phaseRad, ampPx * edgeFade, cycles)
            if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }
        drawPath(
            path = wavePath,
            color = activeColor,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    if (fillFactor > 0.25f) {
        val thumbR = (if (dragging) 6.5.dp else 4.6.dp).toPx()
        val clampedX = playheadX.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
        val endOffset = sliderWaveY((clampedX / size.width).coerceIn(0f, 1f), phaseRad, ampPx * 0.25f)
        val center = Offset(clampedX, (midY + endOffset).coerceIn(thumbR, size.height - thumbR))
        if (dragging) {
            drawCircle(
                color = thumbColor.copy(alpha = thumbColor.alpha * 0.24f),
                radius = thumbR + 4.dp.toPx(),
                center = center,
            )
        }
        drawCircle(color = thumbColor, radius = thumbR, center = center)
    }
}

private fun DrawScope.drawEqualizerBarsSlider(
    fraction: Float,
    fillFactor: Float,
    phaseRad: Float,
    isPlaying: Boolean,
    dragging: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
) {
    val barWidthPx = 3.2.dp.toPx()
    val stepPx = 6.0.dp.toPx()
    val count = (size.width / stepPx).toInt().coerceIn(12, 56)
    val totalSpan = (count - 1) * stepPx + barWidthPx
    val startX = ((size.width - totalSpan) / 2f).coerceAtLeast(0f)
    val playheadX = size.width * fraction * fillFactor
    val activeIdx = sliderSegmentedActiveIndex(fraction * fillFactor, count)
    val midY = size.height / 2f

    for (i in 0 until count) {
        val x = startX + i * stepPx
        val centerX = x + barWidthPx / 2f
        val isPlayed = centerX <= playheadX && fillFactor > 0.05f
        val isHead = i == activeIdx && fillFactor > 0.1f
        val level = sliderEqualizerBarLevel(
            index = i,
            count = count,
            phaseRad = phaseRad,
            progressFraction = fraction,
            isPlaying = isPlaying,
        )
        val dragBoost = if (isHead && dragging) 1.18f else if (isHead) 1.08f else 1f
        val h = (size.height * (0.26f + 0.68f * level) * dragBoost).coerceIn(3.dp.toPx(), size.height)
        val top = midY - h / 2f
        val color = when {
            isHead -> thumbColor
            isPlayed -> activeColor
            else -> inactiveColor
        }
        drawRoundRect(
            color = color,
            topLeft = Offset(x, top),
            size = Size(barWidthPx, h),
            cornerRadius = CornerRadius(barWidthPx / 2f),
        )
    }
}

private fun DrawScope.drawNeonGlowSlider(
    fraction: Float,
    fillFactor: Float,
    phaseRad: Float,
    isPlaying: Boolean,
    dragging: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    shownWindow: ClosedFloatingPointRange<Float>?,
    windowAlpha: Float,
    markerColor: Color,
) {
    val midY = size.height / 2f
    val trackH = (if (dragging) 4.8.dp else 3.6.dp).toPx()
    val trackTop = midY - trackH / 2f
    val corner = CornerRadius(trackH / 2f)

    drawRoundRect(
        color = inactiveColor,
        topLeft = Offset(0f, trackTop),
        size = Size(size.width, trackH),
        cornerRadius = corner,
    )
    drawTransitionWindow(
        shownWindow = shownWindow,
        windowAlpha = windowAlpha,
        markerColor = markerColor,
        top = trackTop,
        barHeight = trackH,
        cornerRadius = corner,
    )

    val fillW = (size.width * fraction * fillFactor).coerceIn(0f, size.width)
    val pulse = if (isPlaying) 0.85f + 0.15f * sin(phaseRad * 1.4f) else 0.9f

    if (fillW > 0.5f) {
        // Outer soft neon halo
        val outerH = (trackH * 2.7f).coerceAtMost(size.height)
        drawRoundRect(
            color = activeColor.copy(alpha = activeColor.alpha * 0.16f * pulse),
            topLeft = Offset(0f, midY - outerH / 2f),
            size = Size(fillW, outerH),
            cornerRadius = CornerRadius(outerH / 2f),
        )
        // Mid glow sheath
        val midH = (trackH * 1.65f).coerceAtMost(size.height)
        drawRoundRect(
            color = activeColor.copy(alpha = activeColor.alpha * 0.36f * pulse),
            topLeft = Offset(0f, midY - midH / 2f),
            size = Size(fillW, midH),
            cornerRadius = CornerRadius(midH / 2f),
        )
        // Crisp bright beam core
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(0f, trackTop),
            size = Size(fillW, trackH),
            cornerRadius = corner,
        )
        // White-hot inner filament
        val coreH = (trackH * 0.38f).coerceAtLeast(1.dp.toPx())
        drawRoundRect(
            color = Color.White.copy(alpha = 0.55f * activeColor.alpha),
            topLeft = Offset(0f, midY - coreH / 2f),
            size = Size(fillW, coreH),
            cornerRadius = CornerRadius(coreH / 2f),
        )
    }

    if (fillFactor > 0.25f) {
        val orbR = (if (dragging) 5.8.dp else 4.2.dp).toPx()
        val orbX = fillW.coerceIn(orbR, (size.width - orbR).coerceAtLeast(orbR))
        val center = Offset(orbX, midY)
        drawCircle(
            color = resolvedGlowColor(thumbColor, 0.18f * pulse),
            radius = (orbR * 2.0f).coerceAtMost(size.height / 2f),
            center = center,
        )
        drawCircle(
            color = resolvedGlowColor(thumbColor, 0.40f * pulse),
            radius = (orbR * 1.38f).coerceAtMost(size.height / 2f),
            center = center,
        )
        drawCircle(color = thumbColor, radius = orbR, center = center)
        drawCircle(
            color = Color.White.copy(alpha = 0.78f * thumbColor.alpha),
            radius = orbR * 0.42f,
            center = center,
        )
    }
}

private fun resolvedGlowColor(base: Color, alphaMultiplier: Float): Color =
    base.copy(alpha = (base.alpha * alphaMultiplier).coerceIn(0f, 1f))

private fun DrawScope.drawSegmentedPillsSlider(
    fraction: Float,
    fillFactor: Float,
    dragging: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
) {
    val gapPx = 3.2.dp.toPx()
    val targetSegmentPx = 12.dp.toPx()
    val count = ((size.width + gapPx) / (targetSegmentPx + gapPx)).roundToInt().coerceIn(10, 28)
    val segW = ((size.width - gapPx * (count - 1)) / count).coerceAtLeast(3.dp.toPx())
    val baseH = (if (dragging) 6.2.dp else 4.8.dp).toPx()
    val activeIdx = sliderSegmentedActiveIndex(fraction * fillFactor, count)
    val midY = size.height / 2f

    for (i in 0 until count) {
        val x = i * (segW + gapPx)
        val isHead = i == activeIdx && fillFactor > 0.1f
        val isPlayed = i < activeIdx && fillFactor > 0.05f
        val h = when {
            isHead -> (baseH * (if (dragging) 2.15f else 1.75f)).coerceAtMost(size.height)
            isPlayed -> baseH * 1.12f
            else -> baseH
        }
        val color = when {
            isHead -> thumbColor
            isPlayed -> activeColor
            else -> inactiveColor
        }
        drawRoundRect(
            color = color,
            topLeft = Offset(x, midY - h / 2f),
            size = Size(segW, h),
            cornerRadius = CornerRadius(h / 2f),
        )
    }
}

private fun DrawScope.drawDotMatrixSlider(
    fraction: Float,
    fillFactor: Float,
    phaseRad: Float,
    isPlaying: Boolean,
    dragging: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
) {
    val colStep = 6.2.dp.toPx()
    val cols = (size.width / colStep).toInt().coerceIn(14, 60)
    val dotR = (if (dragging) 1.95.dp else 1.65.dp).toPx()
    val rowOffset = (size.height * 0.24f).coerceIn(dotR * 1.3f, size.height * 0.32f)
    val midY = size.height / 2f
    val totalSpan = (cols - 1) * colStep
    val startX = ((size.width - totalSpan) / 2f).coerceAtLeast(dotR)
    val playheadCol = sliderSegmentedActiveIndex(fraction * fillFactor, cols)
    val pulse = if (isPlaying) 0.85f + 0.15f * sin(phaseRad * 1.8f) else 1f

    for (col in 0 until cols) {
        val cx = startX + col * colStep
        val isHead = col == playheadCol && fillFactor > 0.1f
        val isPlayed = col <= playheadCol && fillFactor > 0.05f
        val ripple = if (isPlaying && isPlayed) {
            0.78f + 0.22f * sin(phaseRad * 2f - col * 0.55f)
        } else {
            1f
        }
        val rowYs = if (isHead) {
            listOf(midY - rowOffset, midY, midY + rowOffset)
        } else {
            val stagger = if (col % 2 == 0) -rowOffset * 0.68f else rowOffset * 0.68f
            listOf(midY + stagger, midY - stagger * 0.35f)
        }
        val r = if (isHead) dotR * (if (dragging) 1.42f else 1.24f) * pulse else dotR
        val dotColor = when {
            isHead -> thumbColor
            isPlayed -> activeColor.copy(alpha = (activeColor.alpha * ripple).coerceIn(0f, 1f))
            else -> inactiveColor
        }
        rowYs.forEach { cy ->
            drawCircle(
                color = dotColor,
                radius = r.coerceAtMost(size.height * 0.25f),
                center = Offset(cx, cy.coerceIn(r, size.height - r)),
            )
        }
    }
}

private fun DrawScope.drawDualRibbonSlider(
    fraction: Float,
    fillFactor: Float,
    phaseRad: Float,
    isPlaying: Boolean,
    dragging: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    shownWindow: ClosedFloatingPointRange<Float>?,
    windowAlpha: Float,
    markerColor: Color,
) {
    val midY = size.height / 2f
    val ribbonH = (if (dragging) 8.dp else 6.dp).toPx().coerceAtMost(size.height)
    val top = midY - ribbonH / 2f
    val corner = CornerRadius(ribbonH / 2f)

    drawRoundRect(
        color = inactiveColor,
        topLeft = Offset(0f, top),
        size = Size(size.width, ribbonH),
        cornerRadius = corner,
    )
    drawTransitionWindow(
        shownWindow = shownWindow,
        windowAlpha = windowAlpha,
        markerColor = markerColor,
        top = top,
        barHeight = ribbonH,
        cornerRadius = corner,
    )

    val fillW = (size.width * fraction * fillFactor).coerceIn(0f, size.width)
    if (fillW > 0.5f) {
        val toneA = activeColor
        val toneB = lerp(activeColor, Color.White, 0.38f)
        val shimmerT = if (isPlaying) (0.5f + 0.5f * sin(phaseRad * 0.9f)) else 0.5f
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to toneA,
                    (0.35f + 0.35f * shimmerT).coerceIn(0.15f, 0.85f) to toneB,
                    1f to toneA,
                ),
                startX = 0f,
                endX = fillW.coerceAtLeast(1f),
            ),
            topLeft = Offset(0f, top),
            size = Size(fillW, ribbonH),
            cornerRadius = corner,
        )
        // Top specular highlight edge
        val specH = (ribbonH * 0.24f).coerceAtLeast(1.dp.toPx())
        drawRoundRect(
            color = Color.White.copy(alpha = 0.42f * activeColor.alpha),
            topLeft = Offset(1.dp.toPx(), top + specH * 0.45f),
            size = Size((fillW - 2.dp.toPx()).coerceAtLeast(0f), specH),
            cornerRadius = CornerRadius(specH / 2f),
        )
    }

    if (fillFactor > 0.25f) {
        val needleW = (if (dragging) 3.2.dp else 2.4.dp).toPx()
        val needleH = (if (dragging) size.height else size.height * 0.86f).coerceAtLeast(ribbonH + 4.dp.toPx())
        val needleX = fillW.coerceIn(needleW / 2f, (size.width - needleW / 2f).coerceAtLeast(needleW / 2f))
        val needleTop = midY - needleH / 2f
        drawRoundRect(
            color = thumbColor.copy(alpha = thumbColor.alpha * 0.24f),
            topLeft = Offset(needleX - needleW * 1.15f, needleTop),
            size = Size(needleW * 2.3f, needleH),
            cornerRadius = CornerRadius(needleW),
        )
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(needleX - needleW / 2f, needleTop),
            size = Size(needleW, needleH),
            cornerRadius = CornerRadius(needleW / 2f),
        )
    }
}

private fun DrawScope.drawSteppedVuSlider(
    fraction: Float,
    fillFactor: Float,
    dragging: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
) {
    val gapPx = 2.4.dp.toPx()
    val blockTargetW = 6.5.dp.toPx()
    val count = ((size.width + gapPx) / (blockTargetW + gapPx)).roundToInt().coerceIn(14, 42)
    val blockW = ((size.width - gapPx * (count - 1)) / count).coerceAtLeast(2.5.dp.toPx())
    val blockH = (if (dragging) 7.5.dp else 6.0.dp).toPx()
    val midY = size.height / 2f
    val top = midY - blockH / 2f
    val corner = CornerRadius(1.5.dp.toPx())
    val litCount = sliderVuLitCount(fraction * fillFactor, count)

    for (i in 0 until count) {
        val x = i * (blockW + gapPx)
        val isLit = i < litCount
        val blockColor = if (isLit) {
            val ratio = (i + 1) / count.toFloat()
            if (ratio > 0.80f) lerp(activeColor, Color(0xFFFFB74D), 0.35f) else activeColor
        } else {
            inactiveColor
        }
        drawRoundRect(
            color = blockColor,
            topLeft = Offset(x, top),
            size = Size(blockW, blockH),
            cornerRadius = corner,
        )
    }

    if (fillFactor > 0.25f) {
        val diamondR = (if (dragging) 6.8.dp else 5.2.dp).toPx().coerceAtMost(size.height / 2f)
        val cx = (size.width * fraction * fillFactor).coerceIn(diamondR, (size.width - diamondR).coerceAtLeast(diamondR))
        val diamond = Path().apply {
            moveTo(cx, midY - diamondR)
            lineTo(cx + diamondR * 0.82f, midY)
            lineTo(cx, midY + diamondR)
            lineTo(cx - diamondR * 0.82f, midY)
            close()
        }
        drawPath(path = diamond, color = thumbColor)
        drawCircle(
            color = Color.White.copy(alpha = 0.65f * thumbColor.alpha),
            radius = diamondR * 0.24f,
            center = Offset(cx, midY),
        )
    }
}

/** Smooth wave amplitude factor: 1 when actively playing with motion enabled, 0 when paused/disabled. */
internal fun sliderWaveAmplitudeFactor(
    isPlaying: Boolean,
    reduceMotion: Boolean,
    enabled: Boolean,
): Float = if (isPlaying && !reduceMotion && enabled) 1f else 0f

/** Vertical displacement in pixels for a sine-wave point along [0..1] track fraction. */
internal fun sliderWaveY(
    xFraction: Float,
    phaseRad: Float,
    amplitudePx: Float,
    cycles: Float = 4.5f,
): Float = sin(xFraction * TWO_PI * cycles - phaseRad) * amplitudePx

/** Normalized [0..1] bar height for [EQUALIZER_BARS] at index [index] of [count]. */
internal fun sliderEqualizerBarLevel(
    index: Int,
    count: Int,
    phaseRad: Float,
    progressFraction: Float,
    isPlaying: Boolean,
): Float {
    if (count <= 0) return 0.3f
    val pos = index / (count - 1).coerceAtLeast(1).toFloat()
    val distanceFromHead = kotlin.math.abs(pos - progressFraction.coerceIn(0f, 1f))
    val headEmphasis = (1f - (distanceFromHead * 3.5f).coerceIn(0f, 1f)) * 0.28f
    if (!isPlaying) {
        val resting = 0.26f + 0.22f * (0.5f + 0.5f * cos(pos * TWO_PI * 2.5f))
        return (resting + headEmphasis * 0.5f).coerceIn(0.15f, 1f)
    }
    val primary = 0.5f + 0.5f * sin(phaseRad * 1.4f + index * 0.72f)
    val harmonic = 0.5f + 0.5f * cos(phaseRad * 0.9f - index * 1.15f)
    return (0.20f + 0.58f * primary * (0.55f + 0.45f * harmonic) + headEmphasis).coerceIn(0.15f, 1f)
}

/** Active segment index in `[0, segmentCount - 1]` for a normalized progress [fraction]. */
internal fun sliderSegmentedActiveIndex(fraction: Float, segmentCount: Int): Int {
    if (segmentCount <= 1) return 0
    return (fraction.coerceIn(0f, 1f) * (segmentCount - 1)).roundToInt().coerceIn(0, segmentCount - 1)
}

/** Number of lit VU blocks in `[0, segmentCount]` for a normalized progress [fraction]. */
internal fun sliderVuLitCount(fraction: Float, segmentCount: Int): Int {
    if (segmentCount <= 0) return 0
    val f = fraction.coerceIn(0f, 1f)
    if (f <= 0f) return 0
    return (f * segmentCount).roundToInt().coerceIn(1, segmentCount)
}

private const val TWO_PI = (2.0 * PI).toFloat()
private const val SHEEN_BAND_FRACTION = 0.34f
private const val WINDOW_FEATHER_SHARE = 0.4f
private val WINDOW_FEATHER_MIN = 6.dp
private val WINDOW_FEATHER_MAX = 40.dp
private const val WINDOW_FEATHER_STEPS = 6
private const val WINDOW_FADE_MS = 500
private const val COVER_MS = 700
private const val PULSE_FADE_MS = 900
private const val PULSE_REST = 0.1f
private const val PHASE_PULL = 0.06
private const val BREATH_NANOS = 1_800_000_000.0
private const val MAX_FRAME_NANOS = 100_000_000L
private const val MORPH_MS = 450
private const val LOADING_MIN_MS = 600L

@Stable
class MixPulse internal constructor(private val blend: () -> MixBlend?) {
    val active: Boolean by derivedStateOf { blend() != null }
    internal val playing: Boolean by derivedStateOf { blend()?.playing == true }
    internal val coverAnim = Animatable(0f)
    internal val depthAnim = Animatable(0f)
    internal var level by mutableFloatStateOf(0f)
    internal var phase = 0.0
    internal var locked = false
    val cover: Float get() = coverAnim.value

    fun alpha(fullAlpha: Float, restShare: Float = PULSE_REST): Float {
        val rest = fullAlpha * restShare
        val pulsed = rest + (fullAlpha - rest) * level
        return fullAlpha + (pulsed - fullAlpha) * depthAnim.value
    }

    internal fun blendNow(): MixBlend? = blend()
}

@Composable
fun rememberMixPulse(mixBlend: () -> MixBlend?, enabled: Boolean): MixPulse {
    val current by rememberUpdatedState(mixBlend)
    val pulse = remember { MixPulse { current() } }
    val active = pulse.active
    val playing = pulse.playing
    LaunchedEffect(active, playing, enabled) {
        launch {
            pulse.coverAnim.animateTo(
                if (active) 1f else 0f,
                tween(durationMillis = COVER_MS, easing = FastOutSlowInEasing),
            )
        }
        launch {
            pulse.depthAnim.animateTo(
                if (active && playing && enabled) 1f else 0f,
                tween(durationMillis = PULSE_FADE_MS, easing = FastOutSlowInEasing),
            )
        }
        if (!enabled) return@LaunchedEffect
        var last = System.nanoTime()
        while ((active && playing) || pulse.depthAnim.value > 0f) {
            withFrameNanos { now ->
                val dt = (now - last).coerceIn(0L, MAX_FRAME_NANOS)
                last = now
                val blend = pulse.blendNow()
                val beatNanos = blend?.beatMs?.takeIf { it > 0f }?.let { it * 1_000_000.0 }
                var phase = pulse.phase
                if (beatNanos != null && blend != null) {
                    phase += dt / beatNanos
                    val target = Math.floorMod(now - blend.beatAnchorNanos, beatNanos.toLong()) / beatNanos
                    val error = ((target - phase) % 1.0 + 1.5) % 1.0 - 0.5
                    phase += if (pulse.locked) error * PHASE_PULL else error
                    pulse.locked = true
                } else {
                    phase += dt / BREATH_NANOS
                    if (blend != null) pulse.locked = false
                }
                phase -= kotlin.math.floor(phase)
                pulse.phase = phase
                pulse.level = beatShape(phase.toFloat())
            }
        }
        pulse.locked = false
    }
    return pulse
}

private fun beatShape(phase: Float): Float {
    val c = 0.5f + 0.5f * cos(2f * PI.toFloat() * phase)
    return c * c
}

@Composable
private fun MixSheen(height: Dp, color: Color) {
    val transition = rememberInfiniteTransition(label = "mixSheen")
    val phase by transition.animateFloat(
        initialValue = -SHEEN_BAND_FRACTION,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mixSheenPhase",
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val band = size.width * SHEEN_BAND_FRACTION
        val x = phase * size.width
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to Color.Transparent,
                    0.5f to color,
                    1f to Color.Transparent,
                ),
                startX = x,
                endX = x + band,
            ),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(size.height / 2f),
        )
    }
}
