// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.mochy.CarouselPictures
import com.music.bitchord.ui.mochy.LivePosition
import com.music.bitchord.ui.mochy.MochySongCarousel
import com.music.bitchord.ui.mochy.MochyStrings
import com.music.bitchord.ui.mochy.carouselText
import com.music.bitchord.ui.mochy.makeTimeString
import com.music.bitchord.ui.mochy.mochyFontFamily
import com.music.bitchord.ui.mochy.rememberDurationMs
import com.music.bitchord.ui.mochy.rememberLivePosition
import com.music.bitchord.ui.mochy.rememberPlayedSeconds
import com.music.bitchord.ui.mochy.withLyricsOffset
import com.music.bitchord.ui.player.styles.ModernPlayerParams

import kotlin.math.roundToLong

private val VisualizerRoom = 60.dp
private val VisualizerRoomSideways = 40.dp
private val RingPush = 34.dp
private val PillsHeight = 42.dp
private val PosterChevron = 43.dp

private class StyleTrack(val title: String, val artist: String, val artwork: String?)

@Composable
private fun StyleSongs(
    carousel: MochySongCarousel?,
    params: ModernPlayerParams,
    lyrics: List<LyricLine>,
    content: @Composable (track: StyleTrack, lines: List<LyricLine>, slotModifier: Modifier) -> Unit,
) {
    if (carousel == null || carousel.slots.isEmpty()) {
        content(StyleTrack(params.song.title, params.song.artist, params.remoteArtUrl ?: params.song.thumbnailUrl), lyrics, Modifier)
        return
    }
    for (slot in carousel.slots) {
        key(slot.uid) {
            val playing = slot.step == carousel.step
            val slotLyrics = if (playing) lyrics else emptyList()
            content(
                StyleTrack(slot.title, slot.artist, slot.artworkUrl),
                slotLyrics,
                Modifier.carouselText(carousel, slot),
            )
        }
    }
}

@Composable
internal fun MochyPosterPlayer(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val tones = rememberStyleTones()
    val r = rememberResponsive()
    val position = rememberLivePosition(animated = !preview)
    val lyrics = remember(params.lyrics) {
        params.lyrics.orEmpty().filter { !it.isGap && it.text.isNotBlank() }
    }
    val actions = remember(params) { styleActionsFromParams(params) }
    val ring = rememberCoverRingState()
    val density = LocalDensity.current
    val coverRadius by AppSettings.coverCornerRadiusDp.collectAsState()
    val visualizer = !preview && coverRadius >= 0f
    val artUrl = params.remoteArtUrl ?: params.song.thumbnailUrl

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                CoverGradientBackdrop(
                    thumbnailUrl = artUrl,
                    width = maxWidth,
                    height = maxHeight,
                    animate = !preview && params.isPlaying,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        },
    ) { landscape, menuOpen, setMenuOpen, carousel ->
        val insets = styleInsets(landscape)
        val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight
            if (!landscape) {
                val posterW = if (tablet) minOf(w, h * 0.48f) else w
                CircleCover(
                    carousel = carousel,
                    url = artUrl,
                    center = Offset(0.13f, 0.06f),
                    radius = 1.14f,
                    unit = posterW,
                    modifier = Modifier.fillMaxWidth().height(posterW * 1.22f),
                )
                val bottom = insets.bottom + 36.dp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = (posterW * 1.24f).coerceAtMost(h * 0.6f) + (if (visualizer) VisualizerRoom else 0.dp),
                            start = 28.dp,
                            end = 22.dp + TurntablePillWidth + 16.dp,
                            bottom = bottom,
                        ),
                ) {
                    StyleSongs(carousel, params, lyrics) { track, songLines, slotMod ->
                        Column(Modifier.fillMaxSize().then(slotMod)) {
                            PosterText(
                                lines = songLines,
                                position = position,
                                track = track,
                                tones = tones,
                                r = r,
                                baseSize = r.sp(0.12f, 34f, 56f),
                                gap = 12.dp,
                                push = { Offset(0f, ring.expand.value * with(density) { RingPush.toPx() }) },
                            )
                        }
                    }
                }
                val wPx = with(density) { posterW.toPx() }
                CoverRing(
                    state = ring,
                    circle = RingCircle(Offset(0.13f * wPx, 0.06f * wPx), 1.14f * wPx),
                    visualizer = visualizer,
                    live = !preview,
                    position = position,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 22.dp, bottom = bottom),
                ) {
                    TurntablePills()
                }
                StyleMenu(
                    open = menuOpen,
                    onOpenChange = setMenuOpen,
                    tones = tones,
                    actions = actions,
                    atBottom = false,
                    end = 22.dp,
                    edge = insets.top + 16.dp,
                    buttonSize = PosterChevron,
                    pill = true,
                    queue = true,
                )
            } else {
                val posterH = if (tablet) minOf(h, w * 0.45f) else h
                CircleCover(
                    carousel = carousel,
                    url = artUrl,
                    center = Offset(0.04f, 0.30f),
                    radius = 0.953f,
                    unit = posterH,
                    modifier = Modifier.fillMaxHeight().width(posterH),
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(
                            start = maxOf(posterH * 1.08f, w * (if (tablet) 0.48f else 0.5f)) + (if (visualizer) VisualizerRoomSideways else 0.dp),
                            end = 24.dp + insets.end,
                            top = 18.dp + maxOf(PosterChevron, PillsHeight) + 18.dp,
                            bottom = 20.dp,
                        ),
                ) {
                    StyleSongs(carousel, params, lyrics) { track, songLines, slotMod ->
                        Column(Modifier.fillMaxHeight().then(slotMod)) {
                            PosterText(
                                lines = songLines,
                                position = position,
                                track = track,
                                tones = tones,
                                r = r,
                                baseSize = r.sp(0.095f, 28f, 46f),
                                gap = 8.dp,
                                push = { Offset(ring.expand.value * with(density) { RingPush.toPx() }, 0f) },
                            )
                        }
                    }
                }
                val hPx = with(density) { posterH.toPx() }
                CoverRing(
                    state = ring,
                    circle = RingCircle(Offset(0.04f * hPx, 0.30f * hPx), 0.953f * hPx),
                    visualizer = visualizer,
                    live = !preview,
                    position = position,
                    side = RingSide.Right,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 18.dp, end = 20.dp + insets.end + PosterChevron + 8.dp),
                ) {
                    TurntablePills(horizontal = true)
                }
                StyleMenu(
                    open = menuOpen,
                    onOpenChange = setMenuOpen,
                    tones = tones,
                    actions = actions,
                    atBottom = false,
                    end = 20.dp + insets.end,
                    edge = 18.dp,
                    buttonSize = PosterChevron,
                    pill = true,
                    queue = true,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.PosterText(
    lines: List<LyricLine>,
    position: LivePosition,
    track: StyleTrack,
    tones: StyleTones,
    r: Responsive,
    baseSize: TextUnit,
    gap: Dp,
    push: () -> Offset = { Offset.Zero },
) {
    val hasLyrics = lines.isNotEmpty()
    val fontFamily = mochyFontFamily()
    val found = remember { Animatable(if (hasLyrics) 1f else 0f) }
    LaunchedEffect(hasLyrics) {
        found.animateTo(
            if (hasLyrics) 1f else 0f,
            tween(820, easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)),
        )
    }
    val titleShown by remember { derivedStateOf { found.value < 0.999f } }
    val places = remember { arrayOfNulls<LayoutCoordinates>(3) }
    val smallTitle = r.sp(0.05f, 17f, 22f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .graphicsLayer {
                val o = push()
                translationX = o.x
                translationY = o.y
            }
            .onPlaced { places[0] = it },
    ) {
        if (hasLyrics) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val f = found.value
                        if (f < 0.999f) alpha = ((f - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    },
            ) {
                ExpressiveLyrics(
                    lines = lines,
                    position = position.withLyricsOffset(),
                    color = tones.ink,
                    baseSize = baseSize,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (titleShown) {
            Box(
                modifier = Modifier
                    .onPlaced { places[1] = it }
                    .graphicsLayer {
                        val f = found.value
                        val column = places[0]
                        val from = places[1]
                        val to = places[2]
                        if (f > 0.0005f && column != null && from != null && to != null &&
                            column.isAttached && from.isAttached && to.isAttached
                        ) {
                            val a = column.localPositionOf(from, Offset.Zero)
                            val b = column.localPositionOf(to, Offset.Zero)
                            translationX = (b.x - a.x) * f
                            translationY = (b.y - a.y) * f
                        }
                        val s = 1f + (smallTitle.value / baseSize.value - 1f) * f
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0f, 0f)
                        alpha = 1f - ((f - 0.6f) / 0.35f).coerceIn(0f, 1f)
                    },
            ) {
                ExpressiveTitle(text = track.title, baseSize = baseSize, color = tones.ink)
            }
        }
    }
    Spacer(Modifier.height(gap))
    if (track.artist.isNotBlank()) {
        CreditLine(track.artist, color = tones.inkSoft, style = posterType(r.sp(0.034f, 12f, 15f), FontWeight.SemiBold, fontFamily))
    }
    Spacer(Modifier.height(3.dp))
    CreditLine(
        track.title,
        color = tones.inkSoft,
        style = posterType(smallTitle, FontWeight.Bold, fontFamily),
        modifier = Modifier
            .onPlaced { places[2] = it }
            .graphicsLayer { alpha = ((found.value - 0.6f) / 0.4f).coerceIn(0f, 1f) },
    )
}

@Composable
private fun CreditLine(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier) {
    val rtl = remember(text) { isRtlText(text) }
    var fullWidth by remember { mutableIntStateOf(0) }
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Text(
            text = text,
            color = color,
            style = style,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { fullWidth = it.size.width },
            modifier = modifier
                .graphicsLayer {
                    compositingStrategy = if (fullWidth > size.width + 0.5f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .drawWithCache {
                    val fade = if (rtl) {
                        Brush.horizontalGradient(0f to Color.Transparent, 0.18f to Color.Black)
                    } else {
                        Brush.horizontalGradient(0.82f to Color.Black, 1f to Color.Transparent)
                    }
                    onDrawWithContent {
                        drawContent()
                        if (fullWidth > size.width + 0.5f) {
                            drawRect(brush = fade, blendMode = BlendMode.DstIn)
                        }
                    }
                }
                .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500, repeatDelayMillis = 2500, velocity = 26.dp),
        )
    }
}

@Composable
private fun CircleCover(
    carousel: MochySongCarousel?,
    url: String?,
    center: Offset,
    radius: Float,
    unit: Dp,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val unitPx = with(density) { unit.toPx() }
    val c = Offset(center.x * unitPx, center.y * unitPx)
    val r = radius * unitPx
    val shape = remember(c, r) {
        GenericShape { _, _ -> addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
    }
    Box(
        modifier = modifier.drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    0.9f to Color.Black.copy(alpha = 0.22f),
                    1f to Color.Transparent,
                    center = c + Offset(0f, 10.dp.toPx()),
                    radius = r * 1.06f,
                ),
                radius = r * 1.06f,
                center = c + Offset(0f, 10.dp.toPx()),
            )
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(Color.White.copy(alpha = 0.06f))
                .drawWithContent {
                    drawContent()
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.82f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.28f),
                            center = c,
                            radius = r,
                        ),
                        radius = r,
                        center = c,
                    )
                },
        ) {
            CarouselPictures(carousel = carousel, fallbackUrl = url, modifier = Modifier.fillMaxSize()) { pictureUrl, picMod ->
                if (pictureUrl != null) {
                    AsyncImage(model = pictureUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = picMod)
                }
            }
        }
    }
}

@Composable
internal fun MochyTimelinePlayer(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val tones = rememberStyleTones()
    val position = rememberLivePosition(animated = !preview)
    val r = rememberResponsive()
    val icon = r.dp(0.15f, 50.dp, 72.dp)
    val duration = rememberDurationMs()
    val actions = remember(params) { styleActionsFromParams(params) }
    val artUrl = params.remoteArtUrl ?: params.song.thumbnailUrl

    StyleFrame(preview, modifier, tones) { landscape, menuOpen, setMenuOpen, carousel ->
        val insets = styleInsets(landscape)
        RidingTimes(
            tones = tones,
            position = position,
            duration = duration,
            landscape = landscape,
            insets = insets,
            topReserve = if (landscape) 0.dp else 20.dp + icon + 14.dp,
            interactive = !preview && !params.controlsLocked,
            onSeekMs = params.onSeekMs,
        ) {
            Row(
                modifier = Modifier
                    .padding(start = 22.dp + insets.start, top = insets.top + 20.dp, end = 70.dp + insets.end)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = artUrl,
                    modifier = Modifier
                        .size(if (landscape) icon * 0.86f else icon)
                        .clip(RoundedCornerShape(icon * 0.26f))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) { url, picMod ->
                    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = picMod)
                }
                Spacer(Modifier.width(12.dp))
                Box {
                    StyleSongs(carousel, params, emptyList()) { track, _, slotMod ->
                        Column(slotMod) {
                            Text(track.title, color = tones.ink, fontSize = r.sp(0.04f, 14f, 18f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = tones.inkSoft, fontSize = r.sp(0.034f, 12f, 16f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            StyleControls(tones, landscape, insets, menuOpen, setMenuOpen, actions, menuTop = insets.top + 20.dp + (icon - r.dp(0.078f, 28.dp, 40.dp)) / 2)
        }
    }
}

@Composable
internal fun MochyLyricsStagePlayer(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val tones = rememberStyleTones()
    val position = rememberLivePosition(animated = !preview)
    val r = rememberResponsive()
    val duration = rememberDurationMs()
    val lyrics = remember(params.lyrics) { params.lyrics.orEmpty().filter { !it.isGap && it.text.isNotBlank() } }
    val actions = remember(params) { styleActionsFromParams(params) }

    StyleFrame(preview, modifier, tones) { landscape, menuOpen, setMenuOpen, carousel ->
        val insets = styleInsets(landscape)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val lyricHeight = if (landscape) maxHeight * 0.52f else maxHeight * 0.3f
            RidingTimes(
                tones = tones,
                position = position,
                duration = duration,
                landscape = landscape,
                insets = insets,
                topReserve = if (landscape) 0.dp else 18.dp + lyricHeight + 8.dp,
                interactive = !preview && !params.controlsLocked,
                onSeekMs = params.onSeekMs,
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 24.dp + insets.start, top = insets.top + 18.dp, end = 64.dp + insets.end)
                        .fillMaxWidth()
                        .height(lyricHeight),
                ) {
                    StyleSongs(carousel, params, lyrics) { track, songLines, slotMod ->
                        Box(Modifier.fillMaxSize().then(slotMod)) {
                            if (songLines.isEmpty()) {
                                Column {
                                    ExpressiveTitle(text = track.title, baseSize = r.sp(0.112f, 32f, 56f), color = tones.ink.copy(alpha = 0.55f))
                                    Spacer(Modifier.height(10.dp))
                                    Text(MochyStrings.NO_SYNCED_LYRICS, color = tones.inkSoft, fontSize = r.sp(0.034f, 12f, 15f), fontWeight = FontWeight.Medium)
                                }
                            } else {
                                ExpressiveLyrics(
                                    lines = songLines,
                                    position = position.withLyricsOffset(),
                                    color = tones.ink,
                                    baseSize = if (landscape) r.sp(0.092f, 28f, 46f) else r.sp(0.118f, 34f, 58f),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
                StyleControls(tones, landscape, insets, menuOpen, setMenuOpen, actions, menuTop = insets.top + 20.dp)
            }
        }
    }
}

@Composable
private fun BoxScope.StyleControls(
    tones: StyleTones,
    landscape: Boolean,
    insets: StyleInsets,
    menuOpen: Boolean,
    setMenuOpen: (Boolean) -> Unit,
    actions: StyleActions,
    menuTop: Dp,
) {
    val circle = rememberResponsive().dp(0.078f, 28.dp, 40.dp)
    if (landscape) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp + insets.end, bottom = 20.dp),
        ) {
            TransportCircles(tones = tones, vertical = true, size = circle)
        }
    } else {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = insets.bottom + 36.dp),
        ) {
            TransportCircles(tones = tones, size = circle)
        }
    }
    StyleMenu(
        open = menuOpen,
        onOpenChange = setMenuOpen,
        tones = tones,
        actions = actions,
        atBottom = false,
        end = 22.dp + insets.end,
        edge = if (landscape) 18.dp else menuTop,
        buttonSize = circle,
    )
}

@Composable
private fun RidingTimes(
    tones: StyleTones,
    position: LivePosition,
    duration: Long,
    landscape: Boolean,
    insets: StyleInsets,
    topReserve: Dp,
    interactive: Boolean,
    onSeekMs: (Long) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val fontFamily = mochyFontFamily()
    val total = makeTimeString(duration)
    val circle = rememberResponsive().dp(0.078f, 28.dp, 40.dp)
    val timeStyle = posterType(rememberResponsive().sp(0.185f, 56f, 96f), FontWeight.Bold, fontFamily)
    val timeWidthPx = remember(total, timeStyle) { measurer.measure(total, timeStyle).size.width.toFloat() }
    val timeHeightPx = remember(timeStyle) { measurer.measure("0:00", timeStyle).size.height.toFloat() }
    var scrubFraction by remember { mutableFloatStateOf(-1f) }
    val currentInteractive by rememberUpdatedState(interactive)
    val currentDuration by rememberUpdatedState(duration)
    val currentOnSeekMs by rememberUpdatedState(onSeekMs)
    val fraction = {
        if (scrubFraction >= 0f) {
            scrubFraction.coerceIn(0f, 1f)
        } else {
            (position.positionMs().toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val (lo, hi) = with(density) {
            if (!landscape) {
                val top = (insets.top + topReserve).toPx() + timeHeightPx
                val bottom = hPx - (insets.bottom + 36.dp + circle + 18.dp).toPx() - timeHeightPx
                top to bottom.coerceAtLeast(top)
            } else {
                val left = (insets.start + 22.dp).toPx() + timeWidthPx + 10.dp.toPx()
                val right = wPx - (insets.end + 20.dp + circle + 22.dp).toPx() - timeWidthPx - 10.dp.toPx()
                left to right.coerceAtLeast(left)
            }
        }
        val span = (hi - lo).coerceAtLeast(1f)
        val linePx = { lo + (hi - lo) * fraction() }
        ReportSplit(landscape) { linePx() / (if (landscape) wPx else hPx).coerceAtLeast(1f) }

        val scrubModifier = if (interactive && hi > lo) {
            Modifier
                .pointerInput(landscape, lo, hi) {
                    fun axisToFraction(pos: Offset): Float {
                        val coord = if (landscape) pos.x else pos.y
                        return ((coord - lo) / span).coerceIn(0f, 1f)
                    }
                    detectTapGestures { pos ->
                        if (!currentInteractive) return@detectTapGestures
                        val coord = if (landscape) pos.x else pos.y
                        val bandMargin = 48.dp.toPx()
                        if (coord in (lo - bandMargin)..(hi + bandMargin)) {
                            val target = (axisToFraction(pos) * currentDuration).roundToLong()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSeekMs(target)
                        }
                    }
                }
                .pointerInput(landscape, lo, hi) {
                    fun axisToFraction(pos: Offset): Float {
                        val coord = if (landscape) pos.x else pos.y
                        return ((coord - lo) / span).coerceIn(0f, 1f)
                    }
                    detectDragGestures(
                        onDragStart = { pos ->
                            if (!currentInteractive) return@detectDragGestures
                            val coord = if (landscape) pos.x else pos.y
                            val bandMargin = 48.dp.toPx()
                            if (coord in (lo - bandMargin)..(hi + bandMargin)) {
                                scrubFraction = axisToFraction(pos)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDrag = { change, _ ->
                            if (scrubFraction >= 0f) {
                                scrubFraction = axisToFraction(change.position)
                                change.consume()
                            }
                        },
                        onDragEnd = {
                            if (scrubFraction >= 0f) {
                                val target = (scrubFraction * currentDuration).roundToLong()
                                scrubFraction = -1f
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnSeekMs(target)
                            }
                        },
                        onDragCancel = { scrubFraction = -1f },
                    )
                }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(scrubModifier)
                .drawBehind {
                    val seam = linePx()
                    val active = scrubFraction >= 0f
                    val pillAlpha = if (active) 0.92f else 0.42f
                    if (!landscape) {
                        val pillW = if (active) 56.dp.toPx() else 36.dp.toPx()
                        val pillH = if (active) 5.dp.toPx() else 3.5.dp.toPx()
                        drawRoundRect(
                            color = tones.ink.copy(alpha = pillAlpha),
                            topLeft = Offset((size.width - pillW) / 2f, seam - pillH / 2f),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(pillH / 2f),
                        )
                    } else {
                        val pillW = if (active) 5.dp.toPx() else 3.5.dp.toPx()
                        val pillH = if (active) 56.dp.toPx() else 36.dp.toPx()
                        drawRoundRect(
                            color = tones.ink.copy(alpha = pillAlpha),
                            topLeft = Offset(seam - pillW / 2f, (size.height - pillH) / 2f),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(pillW / 2f),
                        )
                    }
                },
        ) {
            val gapPx = with(density) { 6.dp.toPx() }
            val startPx = with(density) { (insets.start + 24.dp).toPx() }
            val bottomPx = with(density) { 16.dp.toPx() }
            val seconds = rememberPlayedSeconds(position)
            val displayMs = if (scrubFraction >= 0f) {
                (scrubFraction * duration.coerceAtLeast(1L)).roundToLong()
            } else {
                seconds * 1_000L
            }
            Text(
                text = makeTimeString(displayMs),
                color = tones.ink,
                style = timeStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.layout { measurable, constraints ->
                    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        if (!landscape) {
                            p.place(startPx.toInt(), (linePx() - p.height - gapPx * 0.3f).toInt())
                        } else {
                            p.place((linePx() - p.width - gapPx * 1.6f).toInt(), (hPx - bottomPx - p.height).toInt())
                        }
                    }
                },
            )
            Text(
                text = total,
                color = tones.ink.copy(alpha = 0.78f),
                style = timeStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.layout { measurable, constraints ->
                    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        if (!landscape) {
                            p.place(startPx.toInt(), (linePx() + gapPx * 0.6f).toInt())
                        } else {
                            p.place((linePx() + gapPx * 1.6f).toInt(), (hPx - bottomPx - p.height).toInt())
                        }
                    }
                },
            )
            content()
        }
    }
}
