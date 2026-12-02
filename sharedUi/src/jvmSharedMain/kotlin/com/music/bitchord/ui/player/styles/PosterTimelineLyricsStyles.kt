// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player.styles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.rememberArtworkColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Mochy-Music Poster style: oversized circular artwork anchored top-left with
 * an optional pulsing radial visualizer rim, expressive synced display lyrics
 * (or bold title cutout when lyrics aren't loaded), and crisp corner controls.
 */
@Composable
fun PosterPlayerStyle(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkColors(params.remoteArtUrl)
    val showVisualizer by PlayerSettings.posterVisualizer.collectAsStateWithLifecycle()
    val reduceMotion by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lines = remember(params.lyrics) {
        params.lyrics.orEmpty().filter { !it.isGap && it.text.isNotBlank() }
    }
    val activeIdx = remember(lines, params.positionMs) {
        activeSyncedLyricIndex(lines, params.positionMs)
    }

    var pulsePhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(params.isPlaying, showVisualizer, reduceMotion) {
        if (!params.isPlaying || !showVisualizer || reduceMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    pulsePhase += ((now - lastNanos) / 1_000_000_000f) * 3.4f
                }
                lastNanos = now
            }
        }
    }

    val duration = params.durationMs.coerceAtLeast(1L)
    val fraction = (params.positionMs.toFloat() / duration).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF101015)),
    ) {
        MeshGradientBackground(
            palette = palette,
            trackKey = params.song.videoId,
            modifier = Modifier.fillMaxSize(),
            continuous = false,
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f)))

        // Oversized off-center circle cover anchored upper-left
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight
            val circleDiameter = minOf(w * 0.92f, h * 0.44f)
            val circleX = -circleDiameter * 0.14f
            val circleY = -circleDiameter * 0.08f

            Box(
                modifier = Modifier
                    .offset(x = circleX, y = circleY)
                    .size(circleDiameter),
                contentAlignment = Alignment.Center,
            ) {
                if (showVisualizer) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = minOf(size.width, size.height) * 0.48f
                        val bars = 48
                        for (i in 0 until bars) {
                            val theta = (i.toFloat() / bars) * 2f * PI.toFloat()
                            val wave = if (params.isPlaying) {
                                0.35f + 0.65f * absWave(sin(pulsePhase + i * 0.65f))
                            } else 0.15f
                            val inner = r * 0.96f
                            val outer = r * (1.0f + 0.085f * wave)
                            drawLine(
                                color = Color.White.copy(alpha = 0.25f + 0.55f * wave),
                                start = Offset(c.x + cos(theta) * inner, c.y + sin(theta) * inner),
                                end = Offset(c.x + cos(theta) * outer, c.y + sin(theta) * outer),
                                strokeWidth = 2.6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
                AsyncImage(
                    model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                    contentDescription = params.song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize(0.88f)
                        .clip(CircleShape)
                        .border(2.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp),
            ) {
                ModernStyleHeader(params = params)

                Spacer(Modifier.height(circleDiameter * 0.72f))

                // Editorial typography center
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    val activeText = lines.getOrNull(activeIdx)?.text
                    AnimatedContent(
                        targetState = activeText ?: params.song.title,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "posterHeroText",
                    ) { heroLine ->
                        Text(
                            text = heroLine,
                            color = Color.White,
                            fontSize = if (activeText != null) 32.sp else 38.sp,
                            lineHeight = if (activeText != null) 38.sp else 42.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(enabled = lines.isNotEmpty()) { params.onOpenLyrics() },
                        )
                    }
                    lines.getOrNull(activeIdx + 1)?.text?.let { upcoming ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = upcoming,
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Credits + thin scrub bar + transport
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = params.song.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = params.song.artist,
                        color = Color.White.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .pointerInput(duration) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        params.onSeekFraction((offset.x / size.width).coerceIn(0f, 1f))
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        params.onSeekFraction((change.position.x / size.width).coerceIn(0f, 1f))
                                    },
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    ModernTransportStrip(
                        params = params,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
}

/**
 * Mochy-Music Timeline style: split screen progress fill where elapsed and total
 * duration times ride directly along the live horizontal playhead line. Dragging
 * vertically scrubs playback continuously.
 */
@Composable
fun TimelinePlayerStyle(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkColors(params.remoteArtUrl)
    val accent = palette.colors.firstOrNull() ?: Color(0xFF3E4B72)
    val duration = params.durationMs.coerceAtLeast(1L)
    val currentOnSeek by rememberUpdatedState(params.onSeekFraction)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C0C10))
            .pointerInput(duration) {
                detectDragGestures(
                    onDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        currentOnSeek(frac)
                    },
                )
            },
    ) {
        val hPx = with(density) { maxHeight.toPx() }
        val topMinPx = with(density) { 148.dp.toPx() }
        val bottomMaxPx = (hPx - with(density) { 154.dp.toPx() }).coerceAtLeast(topMinPx + 1f)
        val frac = (params.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        val splitY = topMinPx + (bottomMaxPx - topMinPx) * frac

        // Played upper region + unplayed dark region + hairline playhead
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.85f), accent.copy(alpha = 0.45f))),
                size = androidx.compose.ui.geometry.Size(size.width, splitY),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(0f, splitY),
                end = Offset(size.width, splitY),
                strokeWidth = 2.dp.toPx(),
            )
        }

        // Riding elapsed time above playhead & total below playhead
        Text(
            text = formatModernTime(params.positionMs),
            color = Color.White,
            fontSize = 64.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-2).sp,
            modifier = Modifier
                .padding(start = 24.dp)
                .offset { IntOffset(0, (splitY - 76.dp.toPx()).roundToInt()) },
        )
        Text(
            text = formatModernTime(duration),
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 64.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-2).sp,
            modifier = Modifier
                .padding(start = 24.dp)
                .offset { IntOffset(0, (splitY + 6.dp.toPx()).roundToInt()) },
        )

        // Header track strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = params.remoteArtUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(54.dp)
                    .clip(coverCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.1f)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = params.song.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = params.song.artist,
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            HeaderPillIcon(onClick = params.onOpenAppearance, bg = Color.White.copy(alpha = 0.15f)) {
                Text("✦", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            HeaderPillIcon(onClick = params.onClose, bg = Color.White.copy(alpha = 0.15f)) {
                Text("✕", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        // Floating transport controls at foot
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp),
        ) {
            ModernTransportStrip(params = params)
        }
    }
}

/**
 * Mochy-Music Lyrics Stage style: immersive synced lyrics filling the stage
 * with auto-scrolling centered lines, tap-line-to-seek, and compact floating header/footer.
 */
@Composable
fun LyricsStagePlayerStyle(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkColors(params.remoteArtUrl)
    val lines = remember(params.lyrics) {
        params.lyrics.orEmpty().filter { !it.isGap && it.text.isNotBlank() }
    }
    val activeIdx = remember(lines, params.positionMs) {
        activeSyncedLyricIndex(lines, params.positionMs)
    }
    val listState = rememberLazyListState()
    val lyricsScale by PlayerSettings.lyricsTextScale.collectAsStateWithLifecycle()
    val spacingScale by PlayerSettings.lyricsLineSpacingScale.collectAsStateWithLifecycle()

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0 && activeIdx < lines.size) {
            listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E13)),
    ) {
        MeshGradientBackground(
            palette = palette,
            trackKey = params.song.videoId,
            modifier = Modifier.fillMaxSize(),
            continuous = false,
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            ModernStyleHeader(params = params)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = params.remoteArtUrl.artworkAt(ROW_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(coverCornerShape(9.dp))
                        .background(Color.White.copy(alpha = 0.1f)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = params.song.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = params.song.artist,
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (lines.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Column {
                        Text(
                            text = params.song.title,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 36.sp,
                            lineHeight = 42.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No synced lyrics available for this track yet",
                            color = Color.White.copy(alpha = 0.52f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.spacedBy((16f * spacingScale).dp),
                ) {
                    itemsIndexed(lines) { index, line ->
                        val isActive = index == activeIdx
                        Text(
                            text = line.text,
                            color = Color.White.copy(
                                alpha = when {
                                    isActive -> 1f
                                    index < activeIdx -> 0.56f
                                    else -> 0.34f
                                },
                            ),
                            fontSize = (if (isActive) 32f else 26f).times(lyricsScale).sp,
                            lineHeight = (if (isActive) 39f else 33f).times(lyricsScale * spacingScale).sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { params.onSeekMs(line.timeMs) }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
            }

            ModernTransportStrip(
                params = params,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 22.dp, top = 8.dp),
            )
        }
    }
}

private fun absWave(value: Float): Float = if (value < 0f) -value else value
