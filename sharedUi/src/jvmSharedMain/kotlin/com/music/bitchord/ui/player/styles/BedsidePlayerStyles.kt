// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player.styles

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.appearance.BedsideClockFace
import com.music.bitchord.data.appearance.BedsideNightTint
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.LocalCoverCornerRadiusDp
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.player.DesktopPlayerTier
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.player.rememberArtworkColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mochy-Music Bedside Clock style: true OLED #000000 nightstand display with
 * burn-in pixel drift, switchable clock faces (Big / Stacked / Analog / Cover),
 * night-vision amber tint option, and one swipe down/up to song controls.
 */
@Composable
fun BedsideClockPlayerStyle(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val clockFace by PlayerSettings.bedsideClockFace.collectAsStateWithLifecycle()
    val nightTint by PlayerSettings.bedsideNightTint.collectAsStateWithLifecycle()
    val palette = rememberArtworkColors(params.remoteArtUrl)
    val clock = rememberClockSnapshot()
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()

    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var rested by remember { mutableIntStateOf(0) }
    var driftStep by remember { mutableIntStateOf(0) }

    LaunchedEffect(lastInteractionMs) {
        rested = 0
        delay(8_000L)
        rested = 1
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(45_000L)
            driftStep = (driftStep + 1) % 6
        }
    }

    val controlsAlpha by animateFloatAsState(
        targetValue = if (rested == 1) 0.28f else 0.92f,
        animationSpec = tween(700),
        label = "bedsideRestAlpha",
    )
    val ink = resolveBedsideInk(nightTint, palette.colors.firstOrNull())
    val driftOffset = when (driftStep) {
        0 -> 0f to 0f
        1 -> 3f to -2f
        2 -> -3f to 2f
        3 -> 2f to 3f
        4 -> -2f to -3f
        else -> 1f to 1f
    }

    if (LocalIsDesktopLayout.current) {
        DesktopBedsideClockContent(
            params = params,
            clockFace = clockFace,
            nightTint = nightTint,
            clock = clock,
            ink = ink,
            controlsAlpha = controlsAlpha,
            driftOffset = driftOffset,
            onInteraction = { lastInteractionMs = System.currentTimeMillis() },
            modifier = modifier,
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                lastInteractionMs = System.currentTimeMillis()
            },
    ) {
        VerticalPager(
            state = pager,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = driftOffset.first
                    translationY = driftOffset.second
                },
        ) { page ->
            if (page == 0) {
                BedsideClockPage(
                    face = clockFace,
                    clock = clock,
                    ink = ink,
                    artUrl = params.remoteArtUrl,
                    songTitle = params.song.title,
                    artist = params.song.artist,
                    isPlaying = params.isPlaying,
                    onCycleFace = {
                        lastInteractionMs = System.currentTimeMillis()
                        val entries = BedsideClockFace.entries
                        val next = entries[(entries.indexOf(clockFace) + 1) % entries.size]
                        PlayerSettings.setBedsideClockFace(next)
                    },
                    onOpenMusic = { scope.launch { pager.animateScrollToPage(1) } },
                )
            } else {
                BedsideSongPage(
                    params = params,
                    ink = ink,
                    clock = clock,
                )
            }
        }

        // Top controls fading out gently when idle
        Box(modifier = Modifier.graphicsLayer { alpha = controlsAlpha }) {
            ModernStyleHeader(
                params = params,
                tint = ink,
                pillBg = ink.copy(alpha = 0.12f),
            )
        }

        // Bottom hint strip for quick face/tint cycling & swipe cue
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
                .graphicsLayer { alpha = controlsAlpha },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BedsideChip(
                label = clockFace.displayName,
                ink = ink,
                onClick = {
                    lastInteractionMs = System.currentTimeMillis()
                    val entries = BedsideClockFace.entries
                    PlayerSettings.setBedsideClockFace(entries[(entries.indexOf(clockFace) + 1) % entries.size])
                },
            )
            BedsideChip(
                label = nightTint.displayName,
                ink = ink,
                onClick = {
                    lastInteractionMs = System.currentTimeMillis()
                    val entries = BedsideNightTint.entries
                    PlayerSettings.setBedsideNightTint(entries[(entries.indexOf(nightTint) + 1) % entries.size])
                },
            )
            BedsideChip(
                label = if (pager.currentPage == 0) "Track ↑" else "Clock ↓",
                ink = ink,
                onClick = {
                    lastInteractionMs = System.currentTimeMillis()
                    scope.launch { pager.animateScrollToPage(1 - pager.currentPage) }
                },
            )
        }
    }
}

/**
 * Mochy-Music Bedside Tiles style: split two-tile OLED nightstand showing Now
 * Playing on one half and swipeable Clock / Synced Lyrics on the second half.
 */
@Composable
fun BedsideTilesPlayerStyle(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val nightTint by PlayerSettings.bedsideNightTint.collectAsStateWithLifecycle()
    val palette = rememberArtworkColors(params.remoteArtUrl)
    val ink = resolveBedsideInk(nightTint, palette.colors.firstOrNull())
    val clock = rememberClockSnapshot()
    val lines = remember(params.lyrics) {
        params.lyrics.orEmpty().filter { !it.isGap && it.text.isNotBlank() }
    }
    val activeIdx = remember(lines, params.positionMs) {
        activeSyncedLyricIndex(lines, params.positionMs)
    }
    val infoPager = rememberPagerState { 2 }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val isDesktop = LocalIsDesktopLayout.current
        val userCornerDp = LocalCoverCornerRadiusDp.current
        val desktopSpec = remember(maxWidth, maxHeight, userCornerDp) {
            computeDesktopPlayerLayoutSpec(maxWidth.value, maxHeight.value, userCornerDp)
        }
        if (isDesktop && desktopSpec.useSplitLayout) {
            DesktopBedsideTilesContent(
                params = params,
                spec = desktopSpec,
                ink = ink,
                clock = clock,
                lines = lines,
                activeIdx = activeIdx,
            )
            return@BoxWithConstraints
        }
        val wide = maxWidth > maxHeight
        Column(modifier = Modifier.fillMaxSize()) {
            ModernStyleHeader(
                params = params,
                tint = ink,
                pillBg = ink.copy(alpha = 0.12f),
            )
            if (wide) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BedsideMusicTileCard(params, ink, Modifier.weight(1.1f).fillMaxHeight())
                    BedsideInfoTileCard(infoPager, clock, lines, activeIdx, ink, Modifier.weight(0.9f).fillMaxHeight())
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BedsideMusicTileCard(params, ink, Modifier.weight(1f).fillMaxWidth())
                    BedsideInfoTileCard(infoPager, clock, lines, activeIdx, ink, Modifier.weight(0.9f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun BedsideClockPage(
    face: BedsideClockFace,
    clock: ClockSnapshot,
    ink: Color,
    artUrl: String?,
    songTitle: String,
    artist: String,
    isPlaying: Boolean,
    onCycleFace: () -> Unit,
    onOpenMusic: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compactHeight = maxHeight < 600.dp
        val minDim = minOf(maxWidth, maxHeight)
        val bigClockSp = when {
            minDim < 360.dp -> 56.sp
            minDim < 500.dp -> 74.sp
            else -> 96.sp
        }
        val stackedClockSp = when {
            maxHeight < 520.dp -> 68.sp
            maxHeight < 680.dp -> 86.sp
            else -> 112.sp
        }
        val stackedLineSp = (stackedClockSp.value * 0.93f).sp
        val analogSize = minOf(maxWidth * 0.56f, maxHeight * 0.42f).coerceIn(130.dp, 240.dp)

        if (face == BedsideClockFace.COVER) {
            AsyncImage(
                model = artUrl.artworkAt(PLAYER_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.24f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onCycleFace,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (face) {
                BedsideClockFace.BIG, BedsideClockFace.COVER -> {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${clock.hours}:${clock.minutes}",
                            color = ink,
                            fontSize = bigClockSp,
                            lineHeight = bigClockSp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-4).sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = clock.amPm,
                            color = ink.copy(alpha = 0.6f),
                            fontSize = (bigClockSp.value * 0.25f).sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = if (compactHeight) 8.dp else 14.dp),
                        )
                    }
                }
                BedsideClockFace.STACKED -> {
                    Text(
                        text = clock.hours.padStart(2, '0'),
                        color = ink,
                        fontSize = stackedClockSp,
                        lineHeight = stackedLineSp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = clock.minutes,
                        color = ink.copy(alpha = 0.72f),
                        fontSize = stackedClockSp,
                        lineHeight = stackedLineSp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                BedsideClockFace.ANALOG -> {
                    Canvas(modifier = Modifier.size(analogSize)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = minOf(size.width, size.height) * 0.45f
                        drawCircle(color = ink.copy(alpha = 0.18f), radius = r, center = c, style = Stroke(2.dp.toPx()))
                        for (tick in 0 until 12) {
                            val angle = (tick * 30f - 90f) * (PI / 180.0).toFloat()
                            drawLine(
                                color = ink.copy(alpha = 0.65f),
                                start = Offset(c.x + cos(angle) * r * 0.85f, c.y + sin(angle) * r * 0.85f),
                                end = Offset(c.x + cos(angle) * r * 0.94f, c.y + sin(angle) * r * 0.94f),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        val hourAngle = (((clock.hour24 % 12) + clock.minute / 60f) * 30f - 90f) * (PI / 180.0).toFloat()
                        val minAngle = (clock.minute * 6f - 90f) * (PI / 180.0).toFloat()
                        val secAngle = (clock.second * 6f - 90f) * (PI / 180.0).toFloat()
                        drawLine(
                            color = ink,
                            start = c,
                            end = Offset(c.x + cos(hourAngle) * r * 0.52f, c.y + sin(hourAngle) * r * 0.52f),
                            strokeWidth = 6.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = ink.copy(alpha = 0.86f),
                            start = c,
                            end = Offset(c.x + cos(minAngle) * r * 0.76f, c.y + sin(minAngle) * r * 0.76f),
                            strokeWidth = 4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = Color(0xFFFF8A3D),
                            start = c,
                            end = Offset(c.x + cos(secAngle) * r * 0.82f, c.y + sin(secAngle) * r * 0.82f),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawCircle(color = ink, radius = 4.dp.toPx(), center = c)
                    }
                }
            }

            Spacer(Modifier.height(if (compactHeight) 8.dp else 14.dp))
            Text(
                text = clock.dateLabel,
                color = ink.copy(alpha = 0.68f),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(if (compactHeight) 12.dp else 22.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(ink.copy(alpha = 0.08f))
                    .clickable(onClick = onOpenMusic)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = ink.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = (if (isPlaying) "♪ " else "") + "$songTitle · $artist",
                    color = ink.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BedsideSongPage(
    params: ModernPlayerParams,
    ink: Color,
    clock: ClockSnapshot,
) {
    val duration = params.durationMs.coerceAtLeast(1L)
    val frac = (params.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compactHeight = maxHeight < 620.dp
        val artSize = minOf(maxWidth * 0.45f, maxHeight * 0.34f).coerceIn(110.dp, 240.dp)
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "${clock.hours}:${clock.minutes}",
                color = ink.copy(alpha = 0.55f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(if (compactHeight) 10.dp else 18.dp))
            AsyncImage(
                model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                contentDescription = params.song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(artSize)
                    .clip(coverCornerShape(22.dp))
                    .background(ink.copy(alpha = 0.08f)),
            )
            Spacer(Modifier.height(if (compactHeight) 12.dp else 20.dp))
            Text(
                text = params.song.title,
                color = ink,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = params.song.artist,
                color = ink.copy(alpha = 0.65f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(if (compactHeight) 10.dp else 18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.2f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(frac)
                        .background(ink),
                )
            }
            Spacer(Modifier.height(if (compactHeight) 14.dp else 22.dp))
            ModernTransportStrip(
                params = params,
                ink = ink,
                accentFill = ink,
                accentInk = Color.Black,
                pillFill = ink.copy(alpha = 0.14f),
                compact = compactHeight,
            )
        }
    }
}

@Composable
private fun BedsideMusicTileCard(
    params: ModernPlayerParams,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF0E0E10))
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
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
                    .size(72.dp)
                    .clip(coverCornerShape(14.dp))
                    .background(ink.copy(alpha = 0.08f)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = params.song.title,
                    color = ink,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = params.song.artist,
                    color = ink.copy(alpha = 0.66f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ModernTransportStrip(
            params = params,
            ink = ink,
            accentFill = ink,
            accentInk = Color.Black,
            pillFill = ink.copy(alpha = 0.12f),
            compact = true,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun BedsideInfoTileCard(
    pager: androidx.compose.foundation.pager.PagerState,
    clock: ClockSnapshot,
    lines: List<com.music.bitchord.data.lyrics.LyricLine>,
    activeIdx: Int,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF0E0E10))
            .padding(20.dp),
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            if (page == 0) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${clock.hours}:${clock.minutes}",
                        color = ink,
                        fontSize = 62.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-2).sp,
                    )
                    Text(
                        text = "${clock.dateLabel} · Swipe for lyrics →",
                        color = ink.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = lines.getOrNull(activeIdx)?.text ?: "No synced lyrics",
                        color = ink,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    lines.getOrNull(activeIdx + 1)?.text?.let { next ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = next,
                            color = ink.copy(alpha = 0.5f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BedsideChip(label: String, ink: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = ink,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

private fun resolveBedsideInk(tint: BedsideNightTint, albumAccent: Color?): Color = when (tint) {
    BedsideNightTint.OFF -> Color.White
    BedsideNightTint.ORANGE -> Color(0xFFFF9843)
    BedsideNightTint.COVER -> albumAccent ?: Color(0xFF9AC5FF)
}

@Composable
private fun DesktopBedsideClockContent(
    params: ModernPlayerParams,
    clockFace: BedsideClockFace,
    nightTint: BedsideNightTint,
    clock: ClockSnapshot,
    ink: Color,
    controlsAlpha: Float,
    driftOffset: Pair<Float, Float>,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focusClockOnly by remember { mutableStateOf(false) }
    val userCornerDp = LocalCoverCornerRadiusDp.current
    val duration = params.durationMs.coerceAtLeast(1L)
    val frac = (params.positionMs.toFloat() / duration).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onInteraction,
            ),
    ) {
        val spec = remember(maxWidth, maxHeight, userCornerDp) {
            computeDesktopPlayerLayoutSpec(maxWidth.value, maxHeight.value, userCornerDp)
        }
        val isCompact = spec.tier == DesktopPlayerTier.COMPACT

        // Full-bleed background cover when COVER face is selected (no side margin bars)
        if (clockFace == BedsideClockFace.COVER) {
            AsyncImage(
                model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.22f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = driftOffset.first
                    translationY = driftOffset.second
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.graphicsLayer { alpha = controlsAlpha }) {
                ModernStyleHeader(
                    params = params,
                    tint = ink,
                    pillBg = ink.copy(alpha = 0.12f),
                )
            }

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
                // Clock stage (left / centered when focusClockOnly)
                val bigClockSp = when (spec.tier) {
                    DesktopPlayerTier.COMPACT -> 84.sp
                    DesktopPlayerTier.STANDARD -> 108.sp
                    DesktopPlayerTier.WIDE -> 132.sp
                }
                val stackedClockSp = when (spec.tier) {
                    DesktopPlayerTier.COMPACT -> 92.sp
                    DesktopPlayerTier.STANDARD -> 116.sp
                    DesktopPlayerTier.WIDE -> 138.sp
                }
                val analogSize = when (spec.tier) {
                    DesktopPlayerTier.COMPACT -> 210.dp
                    DesktopPlayerTier.STANDARD -> 268.dp
                    DesktopPlayerTier.WIDE -> 320.dp
                }

                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onInteraction()
                            val entries = BedsideClockFace.entries
                            PlayerSettings.setBedsideClockFace(entries[(entries.indexOf(clockFace) + 1) % entries.size])
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (clockFace) {
                        BedsideClockFace.BIG, BedsideClockFace.COVER -> {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "${clock.hours}:${clock.minutes}",
                                    color = ink,
                                    fontSize = bigClockSp,
                                    lineHeight = bigClockSp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-4).sp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = clock.amPm,
                                    color = ink.copy(alpha = 0.6f),
                                    fontSize = (bigClockSp.value * 0.24f).sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 14.dp),
                                )
                            }
                        }
                        BedsideClockFace.STACKED -> {
                            Text(
                                text = clock.hours.padStart(2, '0'),
                                color = ink,
                                fontSize = stackedClockSp,
                                lineHeight = (stackedClockSp.value * 0.92f).sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = clock.minutes,
                                color = ink.copy(alpha = 0.72f),
                                fontSize = stackedClockSp,
                                lineHeight = (stackedClockSp.value * 0.92f).sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        BedsideClockFace.ANALOG -> {
                            Canvas(modifier = Modifier.size(analogSize)) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val r = minOf(size.width, size.height) * 0.45f
                                drawCircle(color = ink.copy(alpha = 0.20f), radius = r, center = c, style = Stroke(2.2.dp.toPx()))
                                for (tick in 0 until 12) {
                                    val angle = (tick * 30f - 90f) * (PI / 180.0).toFloat()
                                    drawLine(
                                        color = ink.copy(alpha = 0.65f),
                                        start = Offset(c.x + cos(angle) * r * 0.85f, c.y + sin(angle) * r * 0.85f),
                                        end = Offset(c.x + cos(angle) * r * 0.94f, c.y + sin(angle) * r * 0.94f),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                                val hourAngle = (((clock.hour24 % 12) + clock.minute / 60f) * 30f - 90f) * (PI / 180.0).toFloat()
                                val minAngle = (clock.minute * 6f - 90f) * (PI / 180.0).toFloat()
                                val secAngle = (clock.second * 6f - 90f) * (PI / 180.0).toFloat()
                                drawLine(
                                    color = ink,
                                    start = c,
                                    end = Offset(c.x + cos(hourAngle) * r * 0.52f, c.y + sin(hourAngle) * r * 0.52f),
                                    strokeWidth = 6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = ink.copy(alpha = 0.86f),
                                    start = c,
                                    end = Offset(c.x + cos(minAngle) * r * 0.76f, c.y + sin(minAngle) * r * 0.76f),
                                    strokeWidth = 4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = Color(0xFFFF8A3D),
                                    start = c,
                                    end = Offset(c.x + cos(secAngle) * r * 0.82f, c.y + sin(secAngle) * r * 0.82f),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawCircle(color = ink, radius = 4.5.dp.toPx(), center = c)
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = clock.dateLabel,
                        color = ink.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (focusClockOnly) {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(ink.copy(alpha = 0.10f))
                                .clickable {
                                    onInteraction()
                                    focusClockOnly = false
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = ink.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = (if (params.isPlaying) "♪ " else "") + "${params.song.title} · ${params.song.artist}",
                                color = ink.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Right: OLED Now Playing card with interactive seekbar
                if (!focusClockOnly && spec.useSplitLayout) {
                    val artSize = when (spec.tier) {
                        DesktopPlayerTier.COMPACT -> 152.dp
                        DesktopPlayerTier.STANDARD -> 196.dp
                        DesktopPlayerTier.WIDE -> 236.dp
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .widthIn(max = 460.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(Color(0xFF0B0B0E).copy(alpha = 0.90f))
                            .border(1.dp, ink.copy(alpha = 0.14f), RoundedCornerShape(26.dp))
                            .padding(if (isCompact) 20.dp else 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 16.dp),
                    ) {
                        AsyncImage(
                            model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                            contentDescription = params.song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(artSize)
                                .shadow(12.dp, coverCornerShape(20.dp))
                                .clip(coverCornerShape(20.dp))
                                .background(ink.copy(alpha = 0.08f)),
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = params.song.title,
                                color = ink,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = params.song.artist,
                                color = ink.copy(alpha = 0.66f),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DesktopSeekBarWithTimestamps(
                            positionMs = params.positionMs,
                            durationMs = duration,
                            fraction = frac,
                            onSeekFraction = {
                                onInteraction()
                                params.onSeekFraction(it)
                            },
                            ink = ink,
                            accentColor = ink,
                            inactiveTrackColor = ink.copy(alpha = 0.20f),
                            isPlaying = params.isPlaying,
                        )
                        ModernTransportStrip(
                            params = params,
                            ink = ink,
                            accentFill = ink,
                            accentInk = Color.Black,
                            pillFill = ink.copy(alpha = 0.14f),
                            compact = isCompact,
                        )
                    }
                }
            }

            // Bottom quick customization chips
            Row(
                modifier = Modifier
                    .padding(bottom = if (isCompact) 12.dp else 20.dp)
                    .graphicsLayer { alpha = controlsAlpha },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BedsideChip(
                    label = clockFace.displayName,
                    ink = ink,
                    onClick = {
                        onInteraction()
                        val entries = BedsideClockFace.entries
                        PlayerSettings.setBedsideClockFace(entries[(entries.indexOf(clockFace) + 1) % entries.size])
                    },
                )
                BedsideChip(
                    label = nightTint.displayName,
                    ink = ink,
                    onClick = {
                        onInteraction()
                        val entries = BedsideNightTint.entries
                        PlayerSettings.setBedsideNightTint(entries[(entries.indexOf(nightTint) + 1) % entries.size])
                    },
                )
                BedsideChip(
                    label = if (focusClockOnly) "Show Track" else "Clock Only",
                    ink = ink,
                    onClick = {
                        onInteraction()
                        focusClockOnly = !focusClockOnly
                    },
                )
            }
        }
    }
}

@Composable
private fun DesktopBedsideTilesContent(
    params: ModernPlayerParams,
    spec: com.music.bitchord.ui.player.DesktopPlayerLayoutSpec,
    ink: Color,
    clock: ClockSnapshot,
    lines: List<com.music.bitchord.data.lyrics.LyricLine>,
    activeIdx: Int,
) {
    val isCompact = spec.tier == DesktopPlayerTier.COMPACT
    val tileRadius = 28.dp
    val duration = params.durationMs.coerceAtLeast(1L)
    val frac = (params.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val coverSize = when (spec.tier) {
        DesktopPlayerTier.COMPACT -> 148.dp
        DesktopPlayerTier.STANDARD -> 196.dp
        DesktopPlayerTier.WIDE -> 236.dp
    }
    val clockSp = when (spec.tier) {
        DesktopPlayerTier.COMPACT -> 54.sp
        DesktopPlayerTier.STANDARD -> 68.sp
        DesktopPlayerTier.WIDE -> 78.sp
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ModernStyleHeader(
            params = params,
            tint = ink,
            pillBg = ink.copy(alpha = 0.12f),
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = spec.maxContentWidthDp.dp)
                .heightIn(max = spec.maxDeckHeightDp.dp)
                .fillMaxWidth()
                .padding(
                    horizontal = spec.outerHorizontalPaddingDp.dp,
                    vertical = spec.outerVerticalPaddingDp.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 16.dp else 22.dp),
        ) {
            // Left Tile: Now Playing Artwork + Hierarchy + Seekbar + Transport
            Column(
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(tileRadius))
                    .background(Color(0xFF0E0E11))
                    .border(1.dp, ink.copy(alpha = 0.11f), RoundedCornerShape(tileRadius))
                    .padding(if (isCompact) 20.dp else 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Spacer(Modifier.height(2.dp))
                AsyncImage(
                    model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                    contentDescription = params.song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(coverSize)
                        .shadow(14.dp, coverCornerShape(20.dp))
                        .clip(coverCornerShape(20.dp))
                        .background(ink.copy(alpha = 0.08f)),
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = params.song.title,
                        color = ink,
                        style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = params.song.artist,
                        color = ink.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DesktopSeekBarWithTimestamps(
                    positionMs = params.positionMs,
                    durationMs = duration,
                    fraction = frac,
                    onSeekFraction = params.onSeekFraction,
                    ink = ink,
                    accentColor = ink,
                    inactiveTrackColor = ink.copy(alpha = 0.18f),
                    isPlaying = params.isPlaying,
                )
                ModernTransportStrip(
                    params = params,
                    ink = ink,
                    accentFill = ink,
                    accentInk = Color.Black,
                    pillFill = ink.copy(alpha = 0.12f),
                    compact = isCompact,
                )
            }

            // Right Tile: Unified OLED Clock Header + Synced Lyrics Preview
            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(tileRadius))
                    .background(Color(0xFF0E0E11))
                    .border(1.dp, ink.copy(alpha = 0.11f), RoundedCornerShape(tileRadius))
                    .padding(if (isCompact) 20.dp else 28.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${clock.hours}:${clock.minutes}",
                            color = ink,
                            fontSize = clockSp,
                            lineHeight = clockSp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-2).sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = clock.amPm,
                            color = ink.copy(alpha = 0.60f),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Text(
                        text = clock.dateLabel,
                        color = ink.copy(alpha = 0.62f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ink.copy(alpha = 0.10f)),
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (lines.isEmpty()) {
                        Text(
                            text = "No synced lyrics",
                            color = ink.copy(alpha = 0.50f),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        val prevLine = lines.getOrNull(activeIdx - 1)
                        val activeLine = lines.getOrNull(activeIdx) ?: lines.firstOrNull()
                        val nextLine = lines.getOrNull(activeIdx + 1)
                        val next2Line = lines.getOrNull(activeIdx + 2)
                        if (prevLine != null) {
                            Text(
                                text = prevLine.text,
                                color = ink.copy(alpha = 0.36f),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { params.onSeekMs(prevLine.timeMs) }
                                    .padding(vertical = 3.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        if (activeLine != null) {
                            Text(
                                text = activeLine.text,
                                color = ink,
                                style = if (isCompact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { params.onSeekMs(activeLine.timeMs) }
                                    .padding(vertical = 4.dp),
                            )
                        }
                        if (nextLine != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = nextLine.text,
                                color = ink.copy(alpha = 0.56f),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { params.onSeekMs(nextLine.timeMs) }
                                    .padding(vertical = 3.dp),
                            )
                        }
                        if (next2Line != null && !isCompact) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = next2Line.text,
                                color = ink.copy(alpha = 0.32f),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { params.onSeekMs(next2Line.timeMs) }
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    BedsideChip(
                        label = "Full Lyrics",
                        ink = ink,
                        onClick = params.onOpenLyrics,
                    )
                }
            }
        }
    }
}
