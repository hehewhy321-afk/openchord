// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size as CoilSize
import com.music.bitchord.R
import com.music.bitchord.ui.icons.OpenChordLikeIcon
import com.music.bitchord.ui.mochy.AnimatedPlayGlyph
import com.music.bitchord.ui.mochy.AnimatedSkipGlyph
import com.music.bitchord.ui.mochy.LocalModernPlayerParams
import com.music.bitchord.ui.mochy.MochySongCarousel
import com.music.bitchord.ui.mochy.SkipCycleState
import com.music.bitchord.ui.mochy.carouselText
import com.music.bitchord.ui.mochy.makeTimeString
import com.music.bitchord.ui.mochy.mochyFontFamily
import com.music.bitchord.ui.mochy.rememberLivePosition
import com.music.bitchord.ui.mochy.resizeArtworkUrl
import com.music.bitchord.ui.player.styles.ModernPlayerParams
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

internal val TurntablePillWidth = 59.dp
private val PillHeight = 42.dp
private val PillGap = 11.dp
private val ChevronSize = 43.dp
private val SideMargin = 30.dp
private val PillFill = Color.White.copy(alpha = 0.08f)

private const val RecordDiameter = 1.682f
private const val RecordCenterX = 0.140f
private const val RecordCenterYByWidth = 0.703f
private const val RecordArtRatio = 0.42f
private const val PivotX = 0.895f
private const val PivotY = 0.125f
private const val ArcRadius = 1.03f
private const val PeekMs = 3_000L
private const val LabelGapDegrees = 3.5f

private fun rad(degrees: Float) = Math.toRadians(degrees.toDouble()).toFloat()
private fun deg(radians: Float) = Math.toDegrees(radians.toDouble()).toFloat()

private val StylusReach = hypot(ArmLength + ArmStylusAlong * cos(rad(ArmHeadBend)), ArmStylusAlong * sin(rad(ArmHeadBend)))
private val StylusDegrees = deg(atan2(ArmStylusAlong * sin(rad(ArmHeadBend)), ArmLength + ArmStylusAlong * cos(rad(ArmHeadBend))))

private fun tubeDegreesFor(fraction: Float): Float {
    val vx = RecordCenterX - PivotX
    val vy = RecordCenterYByWidth - PivotY
    val v = hypot(vx, vy)
    val r = fraction * (RecordDiameter / 2f)
    val turn = acos(((StylusReach * StylusReach + v * v - r * r) / (2f * StylusReach * v)).coerceIn(-1f, 1f))
    return deg(atan2(vy, vx)) - deg(turn) - StylusDegrees
}

private val StartDegrees = tubeDegreesFor(0.94f)
private val EndDegrees = tubeDegreesFor(RecordArtRatio + 0.075f)

@Composable
internal fun MochyTurntablePlayer(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val tones = rememberStyleTones()
    val actions = remember(params) { styleActionsFromParams(params) }
    val carousel = rememberStyleCarousel(params)
    var menuOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0E)),
    ) {
        CoverGradientBackdrop(
            thumbnailUrl = params.remoteArtUrl ?: params.song.thumbnailUrl,
            width = maxWidth,
            height = maxHeight,
            animate = params.isPlaying,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(params.song.videoId, params.controlsLocked) {
                    detectTapGestures(onDoubleTap = { if (!params.controlsLocked) params.onPlayPause() })
                }
                .styleSongSwipe(carousel, params),
        ) {
            val outerW = this@BoxWithConstraints.maxWidth
            val outerH = this@BoxWithConstraints.maxHeight
            val isWide = outerW >= 500.dp
            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val stageWidth = if (isWide) minOf(outerW.value * 0.58f, outerH.value * 0.70f).dp else minOf(outerW.value, outerH.value * 0.75f).dp
            val leftOffset = if (isWide) ((outerW.value / 2f) - 0.162f * stageWidth.value).dp else ((outerW.value - stageWidth.value) / 2f).dp
            val topPad = if (isWide) maxOf(statusBarTop.value + 16f, 36f).dp else maxOf(statusBarTop.value, 16f).dp

            val angle = remember { mutableFloatStateOf(0f) }
            val lastFrameNanos = remember { mutableLongStateOf(0L) }
            LaunchedEffect(params.isPlaying) {
                if (!params.isPlaying) {
                    lastFrameNanos.longValue = 0L
                    return@LaunchedEffect
                }
                while (isActive) {
                    withInfiniteAnimationFrameNanos { frameTimeNanos ->
                        val previous = lastFrameNanos.longValue
                        lastFrameNanos.longValue = frameTimeNanos
                        if (previous != 0L) {
                            val deltaSeconds = (frameTimeNanos - previous) / 1_000_000_000f
                            angle.floatValue = (angle.floatValue + 26f * deltaSeconds).mod(360f)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .offset(x = leftOffset)
                    .padding(top = topPad)
                    .width(stageWidth)
                    .fillMaxHeight(),
            ) {
                Spacer(Modifier.fillMaxSize().drawBehind { drawArmBase(size.width) })

                val saturation by animateFloatAsState(if (params.isPlaying) 1f else 0.72f, tween(360), label = "vinylSat")
                for (slot in carousel.slots) {
                    key(slot.uid) {
                        TurntableDisc(
                            artworkUrl = slot.artworkUrl ?: params.remoteArtUrl ?: params.song.thumbnailUrl,
                            rotationProvider = { angle.floatValue },
                            saturationProvider = { saturation },
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isWide) Modifier else Modifier.graphicsLayer {
                                        val centerX = size.width * RecordCenterX
                                        val radius = size.width * RecordDiameter / 2f
                                        val spacing = maxOf(size.width - centerX + radius, centerX + radius) + size.width * 0.08f
                                        translationX = carousel.offsetOf(slot) * spacing
                                    },
                                ),
                        )
                    }
                }

                TurntableArmView(
                    params = params,
                    awayProvider = { carousel.away },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Drag handle pill along the top
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusBarTop + 8.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.36f))
                    .clickable { params.onClose() },
            )

            TurntableControls(
                params = params,
                carousel = carousel,
                isExpandMenuOpen = { menuOpen },
                onToggleExpandMenu = { menuOpen = !menuOpen },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .widthIn(max = 600.dp)
                    .padding(bottom = 26.dp),
            )

            StyleMenu(
                open = menuOpen,
                onOpenChange = { menuOpen = it },
                tones = tones,
                actions = actions,
                atBottom = true,
                atStart = true,
                end = SideMargin,
                edge = 26.dp,
                buttonSize = ChevronSize,
                showButton = false,
                pill = true,
                queue = true,
            )
        }
    }
}

@Composable
private fun TurntableDisc(
    artworkUrl: String?,
    rotationProvider: () -> Float,
    saturationProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val discSide = maxWidth.value * RecordDiameter
        val discLeftPx = with(density) { (maxWidth.value * RecordCenterX - discSide / 2f).dp.toPx() }
        val discTopPx = with(density) { (maxWidth.value * RecordCenterYByWidth - discSide / 2f).dp.toPx() }

        val platterModifier = Modifier
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .requiredSize(discSide.dp)
            .offset { IntOffset(discLeftPx.toInt(), discTopPx.toInt()) }

        Canvas(modifier = platterModifier) {
            val r = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    0.86f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                    center = center + Offset(0f, r * 0.035f),
                    radius = r * 1.09f,
                ),
                radius = r * 1.09f,
                center = center + Offset(0f, r * 0.035f),
            )
        }

        Canvas(
            modifier = platterModifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            val r = size.minDimension / 2f
            drawVinyl(Offset(size.width / 2f, size.height / 2f), r, RecordArtRatio)
        }

        val labelSide = (discSide * RecordArtRatio).dp
        Box(
            modifier = platterModifier.graphicsLayer { rotationZ = rotationProvider() },
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(labelSide)
                    .clip(CircleShape)
                    .background(Color(0xFF27303B)),
            ) {
                if (artworkUrl != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artworkUrl.resizeArtworkUrl(1200, 1200))
                            .allowHardware(true)
                            .crossfade(300)
                            .size(CoilSize(1200, 1200))
                            .precision(Precision.INEXACT)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val sat = saturationProvider()
                                colorFilter = if (sat < 0.999f) {
                                    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(sat) })
                                } else null
                            },
                    )
                }
            }
        }

        Canvas(modifier = platterModifier) {
            val r = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val labelR = r * RecordArtRatio
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.10f),
                    1f to Color.Transparent,
                    center = center + Offset(-labelR * 0.35f, -labelR * 0.45f),
                    radius = labelR * 1.1f,
                ),
                radius = labelR,
                center = center,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0.82f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.45f),
                    center = center,
                    radius = labelR,
                ),
                radius = labelR,
                center = center,
            )
        }
    }
}

@Composable
private fun TurntableArmView(
    params: ModernPlayerParams,
    awayProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val position = rememberLivePosition(animated = true)
    val angle = remember { Animatable(StartDegrees) }
    val held = remember { Animatable(0f) }
    val dragging = remember { booleanArrayOf(false) }
    val scrubMs = remember { mutableLongStateOf(-1L) }
    val peek = remember { Animatable(0f) }
    val peekGrow = remember { Animatable(0f) }
    val currentParams by rememberUpdatedState(params)

    LaunchedEffect(params.isPlaying, params.song.videoId) {
        if (!params.isPlaying) return@LaunchedEffect
        if (peek.value < 0.05f) peekGrow.snapTo(0f)
        launch { peek.animateTo(1f, tween(240)) }
        peekGrow.animateTo(1f, tween(760, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
        delay(PeekMs - 760L)
        peek.animateTo(0f, tween(420))
    }

    LaunchedEffect(params.song.videoId, params.isPlaying, params.durationMs) {
        while (isActive) {
            if (!dragging[0]) {
                val posMs = position.positionMs()
                val durMs = currentParams.durationMs.coerceAtLeast(1L)
                val target = angleFor(posMs, durMs)
                if (abs(target - angle.value) > 1.5f) {
                    launch { angle.animateTo(target, spring(dampingRatio = 0.9f, stiffness = 120f)) }
                } else if (!angle.isRunning) {
                    angle.snapTo(target)
                }
            }
            delay(100)
        }
    }

    val measurer = rememberTextMeasurer(cacheSize = 16)
    val fontFamily = mochyFontFamily()
    val labelStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = Color.White)
    }
    val softShadow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val density = LocalDensity.current
    val shadowBlur = remember(density, softShadow) {
        if (softShadow) with(density) { BlurEffect(5.dp.toPx(), 5.dp.toPx(), TileMode.Clamp) } else null
    }

    Box(
        modifier = modifier.pointerInput(params.song.videoId, params.controlsLocked) {
            if (params.controlsLocked) return@pointerInput
            val grabPx = 26.dp.toPx()
            awaitEachGesture {
                val w = size.width.toFloat()
                val pivot = Offset(w * PivotX, w * PivotY)
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!onArm(down.position, pivot, angle.value, w, grabPx)) return@awaitEachGesture
                val duration = currentParams.durationMs.takeIf { it > 0L } ?: return@awaitEachGesture
                down.consume()
                dragging[0] = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch { angle.stop() }
                scope.launch { held.animateTo(1f, tween(180)) }
                val grabbed = angle.value - degreesOf(down.position, pivot)
                var lastTick = -1L
                scrubMs.longValue = msFor(angle.value, duration)

                drag(down.id) { change ->
                    change.consume()
                    val next = (degreesOf(change.position, pivot) + grabbed).coerceIn(StartDegrees, EndDegrees)
                    scope.launch { angle.snapTo(next) }
                    val ms = msFor(next, duration)
                    scrubMs.longValue = ms
                    val tick = ms / 10_000L
                    if (tick != lastTick) {
                        if (lastTick >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastTick = tick
                    }
                }

                currentParams.onSeekMs(scrubMs.longValue.coerceIn(0L, duration))
                dragging[0] = false
                scope.launch {
                    delay(450)
                    held.animateTo(0f, tween(320))
                    if (!dragging[0]) scrubMs.longValue = -1L
                }
            }
        },
    ) {
        Spacer(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    turnAboutPivot(angle.value)
                    val lift = maxOf(held.value, (awayProvider() * 2.5f).coerceAtMost(0.6f))
                    val shift = size.width * (0.012f + 0.024f * lift)
                    translationX = shift * 0.55f
                    translationY = shift * 1.1f
                    alpha = (if (softShadow) 0.8f else 0.42f) - 0.2f * lift
                    renderEffect = shadowBlur
                }
                .drawBehind { drawTonearm(pivotIn(size), StartDegrees, size.width, silhouette = true) },
        )

        Spacer(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    turnAboutPivot(angle.value)
                    val s = 1f + 0.012f * maxOf(held.value, (awayProvider() * 2.5f).coerceAtMost(0.6f))
                    scaleX = s
                    scaleY = s
                }
                .drawBehind { drawTonearm(pivotIn(size), StartDegrees, size.width, silhouette = false) },
        )

        Spacer(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val lift = maxOf(held.value, peek.value)
                    if (lift > 0.001f) {
                        drawTimeArc(
                            pivot = pivotIn(size),
                            degrees = angle.value,
                            w = size.width,
                            alpha = lift,
                            grow = if (held.value >= peek.value) 1f else peekGrow.value,
                            positionMs = scrubMs.longValue,
                            durationMs = currentParams.durationMs,
                            measurer = measurer,
                            labelStyle = labelStyle,
                        )
                    }
                },
        )
    }
}

private fun pivotIn(size: Size) = Offset(size.width * PivotX, size.width * PivotY)

private fun GraphicsLayerScope.turnAboutPivot(degrees: Float) {
    transformOrigin = TransformOrigin(PivotX, if (size.height > 0f) PivotY * size.width / size.height else 0f)
    rotationZ = degrees - StartDegrees
}

private fun angleFor(position: Long, duration: Long): Float {
    if (duration <= 0L) return StartDegrees
    val f = (position.toFloat() / duration).coerceIn(0f, 1f)
    return StartDegrees + (EndDegrees - StartDegrees) * f
}

private fun msFor(degrees: Float, duration: Long): Long {
    val f = ((degrees - StartDegrees) / (EndDegrees - StartDegrees)).coerceIn(0f, 1f)
    return (duration * f).toLong()
}

private fun unitVec(degrees: Float): Offset {
    val r = rad(degrees)
    return Offset(cos(r), sin(r))
}

private fun degreesOf(p: Offset, pivot: Offset) = deg(atan2(p.y - pivot.y, p.x - pivot.x))

private fun onArm(p: Offset, pivot: Offset, degrees: Float, w: Float, slop: Float): Boolean {
    val u = unitVec(degrees)
    val joint = pivot + u * (w * ArmLength)
    val head = joint + unitVec(degrees + ArmHeadBend) * (w * ArmHeadLength * 0.5f)
    if (hypot(p.x - head.x, p.y - head.y) < w * ArmHeadLength * 0.5f + slop * 0.5f) return true
    val rel = p - pivot
    val along = rel.x * u.x + rel.y * u.y
    if (along < w * 0.12f || along > w * ArmLength) return false
    return abs(rel.y * u.x - rel.x * u.y) < slop
}

private fun DrawScope.drawTimeArc(
    pivot: Offset,
    degrees: Float,
    w: Float,
    alpha: Float,
    grow: Float = 1f,
    positionMs: Long,
    durationMs: Long,
    measurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    val radius = w * ArcRadius
    val stroke = 5.dp.toPx()
    val topLeft = pivot - Offset(radius, radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    val start = StartDegrees + StylusDegrees
    val reach = (EndDegrees - StartDegrees) * grow.coerceIn(0f, 1f)
    drawArc(
        color = Color.White.copy(alpha = 0.32f * alpha),
        startAngle = start,
        sweepAngle = reach.coerceAtLeast(0.01f),
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    drawArc(
        color = Color.White.copy(alpha = alpha),
        startAngle = start,
        sweepAngle = (degrees - StartDegrees).coerceIn(0.01f, reach.coerceAtLeast(0.01f)),
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    if (durationMs <= 0L) return
    val shown = if (positionMs >= 0L) positionMs else msFor(degrees, durationMs)
    timeLabel(makeTimeString(shown), pivot, start - LabelGapDegrees, radius, alpha, measurer, labelStyle)
    val endAlpha = alpha * ((grow - 0.7f) / 0.3f).coerceIn(0f, 1f)
    if (endAlpha > 0.001f) {
        timeLabel(makeTimeString(durationMs), pivot, EndDegrees + StylusDegrees + LabelGapDegrees, radius, endAlpha, measurer, labelStyle)
    }
}

private fun DrawScope.timeLabel(
    text: String,
    pivot: Offset,
    degrees: Float,
    radius: Float,
    alpha: Float,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val layout = measurer.measure(text, style.copy(color = style.color.copy(alpha = alpha)))
    val at = pivot + unitVec(degrees) * radius
    rotate(degrees - 90f, at) {
        drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f))
    }
}

@Composable
internal fun TurntableControls(
    params: ModernPlayerParams,
    carousel: MochySongCarousel,
    isExpandMenuOpen: () -> Boolean,
    onToggleExpandMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isWide = LocalConfiguration.current.screenWidthDp >= 500
    val chevron = @Composable {
        ChevronButton(open = isExpandMenuOpen, onClick = onToggleExpandMenu)
    }
    val title = @Composable { weightModifier: Modifier ->
        TitleBlock(carousel = carousel, params = params, modifier = weightModifier)
    }

    if (isWide) {
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = modifier.fillMaxWidth().padding(horizontal = SideMargin),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                chevron()
                Spacer(Modifier.width(14.dp))
                title(Modifier.weight(1f))
            }
            Spacer(Modifier.width(14.dp))
            TurntablePills()
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(PillGap),
            modifier = modifier.fillMaxWidth().padding(horizontal = SideMargin),
        ) {
            TurntablePills(modifier = Modifier.align(Alignment.End))
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                chevron()
                Spacer(Modifier.width(14.dp))
                title(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun TurntablePills(modifier: Modifier = Modifier, horizontal: Boolean = false) {
    val params = LocalModernPlayerParams.current ?: return
    val scope = rememberCoroutineScope()
    val prevCycle = remember { SkipCycleState() }
    val nextCycle = remember { SkipCycleState() }
    val liked = params.likeStatus?.name == "LIKE"

    val pills: @Composable () -> Unit = {
        Pill {
            PressScaleGlyph(enabled = true, onClick = params.onToggleLike) {
                OpenChordLikeIcon(
                    isLiked = liked,
                    contentDescription = if (liked) "Remove from liked" else "Like song",
                    tint = if (liked) Color.White else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Pill {
            PressScaleGlyph(enabled = params.hasPrevious && !params.controlsLocked, onClick = {
                scope.launch { prevCycle.step() }
                params.onPrevious()
            }) {
                AnimatedSkipGlyph(cycle = prevCycle, backwards = true, color = Color.White, width = 20.dp)
            }
        }
        Pill {
            PressScaleGlyph(enabled = !params.controlsLocked, onClick = params.onPlayPause) {
                AnimatedPlayGlyph(playing = params.isPlaying, color = Color.White, height = 22.dp)
            }
        }
        Pill {
            PressScaleGlyph(enabled = params.hasNext && !params.controlsLocked, onClick = {
                scope.launch { nextCycle.step() }
                params.onNext()
            }) {
                AnimatedSkipGlyph(cycle = nextCycle, backwards = false, color = Color.White, width = 20.dp)
            }
        }
    }
    if (horizontal) {
        Row(horizontalArrangement = Arrangement.spacedBy(PillGap), modifier = modifier) { pills() }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(PillGap), modifier = modifier) { pills() }
    }
}

@Composable
private fun Pill(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(TurntablePillWidth, PillHeight)
            .clip(RoundedCornerShape(50))
            .background(PillFill),
    ) { content() }
}

@Composable
private fun PressScaleIcon(@DrawableRes icon: Int, tint: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.84f else 1f, spring(dampingRatio = 0.54f, stiffness = 720f), label = "pillPress")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale },
        )
    }
}

@Composable
private fun PressScaleGlyph(enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.84f else 1f, spring(dampingRatio = 0.54f, stiffness = 720f), label = "pillGlyph")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            },
        ) {
            content()
        }
    }
}

@Composable
private fun ChevronButton(open: () -> Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isOpen = open()
    val rotation by animateFloatAsState(if (isOpen) 180f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f), label = "ttChevron")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.54f, stiffness = 720f), label = "ttChevronPress")
    Box(
        modifier = modifier
            .size(ChevronSize)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (isOpen) 0f else 1f
                }
                .clip(CircleShape)
                .background(PillFill),
        ) {
            Image(
                painter = painterResource(R.drawable.mochy_expand_less),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White.copy(alpha = 0.9f)),
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = rotation },
            )
        }
    }
}

@Composable
private fun TitleBlock(
    carousel: MochySongCarousel,
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val fontFamily = mochyFontFamily()
    Box(modifier = modifier) {
        for (slot in carousel.slots) {
            key(slot.uid) {
                Column(modifier = Modifier.carouselText(carousel, slot)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = slot.title,
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 27.sp,
                                lineHeight = 31.sp,
                                letterSpacing = (-0.035).em,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "HQ",
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                    if (slot.artist.isNotBlank()) {
                        Text(
                            text = slot.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp,
                                lineHeight = 20.sp,
                                letterSpacing = (-0.02).em,
                                color = Color.White.copy(alpha = 0.55f),
                            ),
                        )
                    }
                }
            }
        }
    }
}
