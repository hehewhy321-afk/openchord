// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player.styles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.LocalCoverCornerRadiusDp
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.player.DesktopPlayerTier
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.player.rememberArtworkColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Mochy-Music Turntable player style: spinning direct-drive vinyl platter with
 * brushed grooves, specular sheen, spinning center label art, and an
 * interactive articulated tonearm that tracks & scrubs playback progress.
 */
@Composable
fun TurntablePlayerStyle(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkColors(params.remoteArtUrl)
    val reduceMotion by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    var spinDegrees by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(params.isPlaying, reduceMotion) {
        if (!params.isPlaying || reduceMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = (now - lastNanos) / 1_000_000_000f
                    // 33.3 RPM ~ 200 deg/sec, toned smoothly for visual clarity
                    spinDegrees = (spinDegrees + dt * 52f) % 360f
                }
                lastNanos = now
            }
        }
    }

    val duration = params.durationMs.coerceAtLeast(1L)
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    val liveFraction = (draggingFraction ?: (params.positionMs.toFloat() / duration)).coerceIn(0f, 1f)
    val currentOnSeekFraction by rememberUpdatedState(params.onSeekFraction)

    // Smoothly track playback fraction on tonearm
    val armFraction = remember { Animatable(0f) }
    LaunchedEffect(liveFraction) {
        if (draggingFraction != null) armFraction.snapTo(liveFraction)
        else armFraction.animateTo(liveFraction, tween(220))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF101013)),
    ) {
        val isDesktop = LocalIsDesktopLayout.current
        val userCornerDp = LocalCoverCornerRadiusDp.current
        val desktopSpec = remember(maxWidth, maxHeight, userCornerDp) {
            computeDesktopPlayerLayoutSpec(maxWidth.value, maxHeight.value, userCornerDp)
        }
        val compactHeight = maxHeight < 640.dp
        MeshGradientBackground(
            palette = palette,
            trackKey = params.song.videoId,
            modifier = Modifier.fillMaxSize(),
            continuous = false,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f)),
        )

        if (isDesktop && desktopSpec.useSplitLayout) {
            DesktopTurntableContent(
                params = params,
                spec = desktopSpec,
                spinDegrees = spinDegrees,
                liveFraction = liveFraction,
                armFraction = armFraction.value,
                duration = duration,
                onScrubDrag = { draggingFraction = it },
                onScrubCommit = {
                    draggingFraction?.let { currentOnSeekFraction(it) }
                    draggingFraction = null
                },
                onScrubCancel = { draggingFraction = null },
                onSeekFraction = { currentOnSeekFraction(it) },
            )
            return@BoxWithConstraints
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(bottom = if (compactHeight) 10.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ModernStyleHeader(params = params)

            // Turntable platter + tonearm area
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                val platterSize = minOf(maxWidth, maxHeight) * 0.88f
                Box(
                    modifier = Modifier
                        .size(platterSize)
                        .pointerInput(duration) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    draggingFraction = angleFractionForOffset(
                                        offset = offset,
                                        center = Offset(size.width / 2f, size.height / 2f),
                                    )
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    draggingFraction = angleFractionForOffset(
                                        offset = change.position,
                                        center = Offset(size.width / 2f, size.height / 2f),
                                    )
                                },
                                onDragEnd = {
                                    draggingFraction?.let { currentOnSeekFraction(it) }
                                    draggingFraction = null
                                },
                                onDragCancel = { draggingFraction = null },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // Static vinyl base, grooves, sheen + articulated tonearm
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val r = minOf(size.width, size.height) * 0.46f

                        // Drop shadow
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.8f to Color.Black.copy(alpha = 0.55f),
                                1f to Color.Transparent,
                                center = center + Offset(0f, 8.dp.toPx()),
                                radius = r * 1.07f,
                            ),
                            radius = r * 1.07f,
                            center = center + Offset(0f, 8.dp.toPx()),
                        )

                        // Vinyl body
                        drawCircle(Color(0xFF0A0A0C), radius = r, center = center)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.14f),
                            radius = r,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx()),
                        )

                        // Sweeping light sheen
                        val stops = Array(65) { idx ->
                            val f = idx / 64f
                            val c = abs(cos(f * 2.0 * PI)).pow(4.0).toFloat()
                            f to Color.White.copy(alpha = 0.015f + 0.17f * c)
                        }
                        drawCircle(
                            brush = Brush.sweepGradient(*stops, center = center),
                            radius = r * 0.72f,
                            center = center,
                            style = Stroke(width = r * 0.50f),
                        )

                        // Repeating micro-grooves
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to Color.Transparent,
                                0.5f to Color.Black.copy(alpha = 0.24f),
                                1f to Color.Transparent,
                                center = center,
                                radius = max(3f, 2.dp.toPx()),
                                tileMode = TileMode.Repeated,
                            ),
                            radius = r * 0.70f,
                            center = center,
                            style = Stroke(width = r * 0.48f),
                        )

                        // Track divider rings
                        floatArrayOf(0.56f, 0.70f, 0.83f).forEach { ring ->
                            drawCircle(
                                color = Color.White.copy(alpha = 0.08f),
                                radius = r * ring,
                                center = center,
                                style = Stroke(width = 0.9.dp.toPx()),
                            )
                        }
                    }

                    // Spinning album art label in the center
                    val labelFraction = 0.42f
                    Box(
                        modifier = Modifier
                            .fillMaxSize(labelFraction)
                            .graphicsLayer { rotationZ = spinDegrees }
                            .clip(CircleShape)
                            .background(Color(0xFF1E1E24))
                            .border(2.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                            contentDescription = params.song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Center chrome spindle
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD5D7DC))
                                .border(2.dp, Color(0xFF1A1A1E), CircleShape),
                        )
                    }

                    // Articulated Tonearm overlay anchored top-right
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pivot = Offset(size.width * 0.88f, size.height * 0.14f)
                        val sweepDeg = 18f + armFraction.value * 26f
                        val armLength = minOf(size.width, size.height) * 0.56f

                        // Tonearm base mount
                        drawCircle(
                            color = Color(0xFF2B2C32),
                            radius = 18.dp.toPx(),
                            center = pivot,
                        )
                        drawCircle(
                            color = Color(0xFF9EA2AB),
                            radius = 12.dp.toPx(),
                            center = pivot,
                        )

                        rotate(degrees = sweepDeg, pivot = pivot) {
                            val end = Offset(pivot.x - armLength * 0.34f, pivot.y + armLength)
                            // Drop shadow under arm
                            drawLine(
                                color = Color.Black.copy(alpha = 0.45f),
                                start = pivot + Offset(3.dp.toPx(), 5.dp.toPx()),
                                end = end + Offset(3.dp.toPx(), 5.dp.toPx()),
                                strokeWidth = 4.5.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            // Metallic tube
                            drawLine(
                                brush = Brush.linearGradient(listOf(Color(0xFFE7E9EE), Color(0xFF9196A1))),
                                start = pivot,
                                end = end,
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            // Headshell + glowing diamond cartridge
                            val tip = end + Offset(-6.dp.toPx(), 12.dp.toPx())
                            drawLine(
                                color = Color(0xFF202127),
                                start = end,
                                end = tip,
                                strokeWidth = 9.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            drawCircle(
                                color = Color(0xFFFFB74D),
                                radius = 2.6.dp.toPx(),
                                center = tip,
                            )
                        }
                    }
                }
            }

            // Song metadata + progress time readout + controls
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = params.song.title,
                    color = Color.White,
                    style = if (compactHeight) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(if (compactHeight) 2.dp else 4.dp))
                Text(
                    text = params.song.artist,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(if (compactHeight) 6.dp else 10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatModernTime((liveFraction * duration).toLong()),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        text = "33⅓ RPM · Drag tonearm or vinyl to scrub",
                        color = Color.White.copy(alpha = 0.45f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        text = formatModernTime(duration),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                ModernSeekSlider(
                    fraction = liveFraction,
                    durationMs = duration,
                    onSeekFraction = { f -> currentOnSeekFraction(f) },
                    accentColor = Color(0xFFFFB74D),
                    isPlaying = params.isPlaying,
                )
                Spacer(Modifier.height(if (compactHeight) 6.dp else 10.dp))
                ModernTransportStrip(params = params, compact = compactHeight)
            }
        }
    }
}

private fun angleFractionForOffset(offset: Offset, center: Offset): Float {
    val dx = offset.x - center.x
    val dy = offset.y - center.y
    val rawDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    val normalized = ((rawDeg + 90f + 360f) % 360f) / 360f
    return normalized.coerceIn(0f, 1f)
}

@Composable
private fun DesktopTurntableContent(
    params: ModernPlayerParams,
    spec: com.music.bitchord.ui.player.DesktopPlayerLayoutSpec,
    spinDegrees: Float,
    liveFraction: Float,
    armFraction: Float,
    duration: Long,
    onScrubDrag: (Float) -> Unit,
    onScrubCommit: () -> Unit,
    onScrubCancel: () -> Unit,
    onSeekFraction: (Float) -> Unit,
) {
    val isCompact = spec.tier == DesktopPlayerTier.COMPACT
    val sleeveThumbSize = when (spec.tier) {
        DesktopPlayerTier.COMPACT -> 68.dp
        DesktopPlayerTier.STANDARD -> 84.dp
        DesktopPlayerTier.WIDE -> 96.dp
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ModernStyleHeader(params = params)

        Row(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = spec.maxContentWidthDp.dp)
                .fillMaxWidth()
                .padding(
                    horizontal = spec.outerHorizontalPaddingDp.dp,
                    vertical = spec.outerVerticalPaddingDp.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(spec.columnGapDp.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Direct-drive vinyl platter + groove-tracking articulated tonearm
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                val platterBoxSize = minOf(
                    maxWidth * 0.94f,
                    maxHeight * 0.94f,
                    spec.turntablePlatterMaxDp.dp,
                )
                Box(
                    modifier = Modifier
                        .size(platterBoxSize)
                        .pointerInput(duration) {
                            val platterCenter = Offset(size.width * 0.45f, size.height * 0.50f)
                            detectDragGestures(
                                onDragStart = { offset ->
                                    onScrubDrag(angleFractionForOffset(offset, platterCenter))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    onScrubDrag(angleFractionForOffset(change.position, platterCenter))
                                },
                                onDragEnd = onScrubCommit,
                                onDragCancel = onScrubCancel,
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width * 0.45f, size.height * 0.50f)
                        val r = minOf(size.width, size.height) * 0.41f

                        drawCircle(
                            brush = Brush.radialGradient(
                                0.8f to Color.Black.copy(alpha = 0.55f),
                                1f to Color.Transparent,
                                center = center + Offset(0f, 8.dp.toPx()),
                                radius = r * 1.08f,
                            ),
                            radius = r * 1.08f,
                            center = center + Offset(0f, 8.dp.toPx()),
                        )

                        drawCircle(Color(0xFF0A0A0C), radius = r, center = center)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.16f),
                            radius = r,
                            center = center,
                            style = Stroke(width = 1.6.dp.toPx()),
                        )

                        val stops = Array(65) { idx ->
                            val f = idx / 64f
                            val c = abs(cos(f * 2.0 * PI)).pow(4.0).toFloat()
                            f to Color.White.copy(alpha = 0.015f + 0.18f * c)
                        }
                        drawCircle(
                            brush = Brush.sweepGradient(*stops, center = center),
                            radius = r * 0.72f,
                            center = center,
                            style = Stroke(width = r * 0.50f),
                        )

                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to Color.Transparent,
                                0.5f to Color.Black.copy(alpha = 0.24f),
                                1f to Color.Transparent,
                                center = center,
                                radius = max(3f, 2.dp.toPx()),
                                tileMode = TileMode.Repeated,
                            ),
                            radius = r * 0.70f,
                            center = center,
                            style = Stroke(width = r * 0.48f),
                        )

                        floatArrayOf(0.56f, 0.70f, 0.83f).forEach { ring ->
                            drawCircle(
                                color = Color.White.copy(alpha = 0.09f),
                                radius = r * ring,
                                center = center,
                                style = Stroke(width = 0.9.dp.toPx()),
                            )
                        }
                    }

                    // Spinning center label art aligned to platter center (0.45w, 0.50h)
                    val labelSize = platterBoxSize * (0.41f * 2f * 0.43f)
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = -(platterBoxSize.toPx() * 0.05f)
                                rotationZ = spinDegrees
                            }
                            .size(labelSize)
                            .clip(CircleShape)
                            .background(Color(0xFF1E1E24))
                            .border(2.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                            contentDescription = params.song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD5D7DC))
                                .border(2.dp, Color(0xFF1A1A1E), CircleShape),
                        )
                    }

                    // Groove-accurate articulated tonearm anchored on top-right plinth shoulder
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width * 0.45f, size.height * 0.50f)
                        val r = minOf(size.width, size.height) * 0.41f
                        val pivot = Offset(
                            (center.x + r * 1.12f).coerceAtMost(size.width - 22.dp.toPx()),
                            (center.y - r * 0.74f).coerceAtLeast(22.dp.toPx()),
                        )
                        val distToCenter = hypot(center.x - pivot.x, center.y - pivot.y)
                        val armLength = (distToCenter * 0.90f).coerceAtLeast(r * 0.85f)
                        val baseDeg = Math.toDegrees(
                            atan2((center.y - pivot.y).toDouble(), (center.x - pivot.x).toDouble()),
                        ).toFloat()
                        val sweepDeg = baseDeg - 19f + armFraction * 18f
                        val sweepRad = Math.toRadians(sweepDeg.toDouble()).toFloat()
                        val end = Offset(
                            pivot.x + cos(sweepRad) * armLength,
                            pivot.y + sin(sweepRad) * armLength,
                        )
                        val tipAngle = sweepRad + 0.24f
                        val tip = end + Offset(cos(tipAngle) * 14.dp.toPx(), sin(tipAngle) * 14.dp.toPx())

                        drawCircle(color = Color(0xFF2B2C32), radius = 18.dp.toPx(), center = pivot)
                        drawCircle(color = Color(0xFF9EA2AB), radius = 11.dp.toPx(), center = pivot)

                        drawLine(
                            color = Color.Black.copy(alpha = 0.45f),
                            start = pivot + Offset(3.dp.toPx(), 5.dp.toPx()),
                            end = end + Offset(3.dp.toPx(), 5.dp.toPx()),
                            strokeWidth = 4.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            brush = Brush.linearGradient(listOf(Color(0xFFE7E9EE), Color(0xFF9196A1))),
                            start = pivot,
                            end = end,
                            strokeWidth = 4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = Color(0xFF202127),
                            start = end,
                            end = tip,
                            strokeWidth = 9.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawCircle(
                            color = Color(0xFFFFB74D),
                            radius = 2.8.dp.toPx(),
                            center = tip,
                        )
                    }
                }
            }

            // Right: Track sleeve preview, typography hierarchy, aligned seekbar & transport
            Column(
                modifier = Modifier
                    .weight(0.9f)
                    .widthIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 18.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AsyncImage(
                        model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(sleeveThumbSize)
                            .shadow(10.dp, coverCornerShape(14.dp))
                            .clip(coverCornerShape(14.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), coverCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "DIRECT DRIVE · 33⅓ RPM",
                            color = Color(0xFFFFB74D),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                        params.song.albumName?.takeIf { it.isNotBlank() }?.let { album ->
                            Text(
                                text = album,
                                color = Color.White.copy(alpha = 0.65f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = params.song.title,
                        color = Color.White,
                        style = if (isCompact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = params.song.artist,
                        color = Color.White.copy(alpha = 0.76f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (!params.song.artistId.isNullOrBlank()) {
                            Modifier.clickable { params.onOpenArtist(params.song.artistId, params.song.artist) }
                        } else {
                            Modifier
                        },
                    )
                }

                DesktopSeekBarWithTimestamps(
                    positionMs = (liveFraction * duration).toLong(),
                    durationMs = duration,
                    fraction = liveFraction,
                    onSeekFraction = onSeekFraction,
                    accentColor = Color(0xFFFFB74D),
                    centerHint = "Drag tonearm or scrub bar",
                    isPlaying = params.isPlaying,
                )

                ModernTransportStrip(
                    params = params,
                    compact = isCompact,
                    accentFill = Color(0xFFFFB74D),
                    accentInk = Color(0xFF141418),
                    modifier = Modifier.align(Alignment.Start),
                )
            }
        }
    }
}
