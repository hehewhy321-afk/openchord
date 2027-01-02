// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.cancel
import com.music.bitchord.sharedui.resources.close_lyrics
import com.music.bitchord.sharedui.resources.share
import com.music.bitchord.ui.components.ExplicitBadge
import com.music.bitchord.ui.theme.rememberArtworkPalette
import com.music.bitchord.ui.theme.stableStatusBarInsets
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure, distraction-free full-stage lyrics experience shared across all
 * OpenDeck hardware decks and Mochy modern player styles.
 *
 * Keeps the bottom free of player controls, adds orbital audio-reactive
 * artwork aura motion, silk vertical edge feathering, rubber-band drag dismiss,
 * and full OpenChord word-synced / blurred / glowing lyrics + translation,
 * romanization, source switching, and quote sharing.
 */
@Composable
internal fun DeckLyricsOverlay(
    visible: Boolean,
    song: Song,
    remoteArtUrl: String?,
    isPlaying: Boolean,
    advancing: Boolean,
    shown: () -> Float,
    lyrics: List<LyricLine>?,
    lyricsUnavailable: Boolean,
    lyricsPlayhead: LyricPlayhead,
    lyricsTranslation: LyricsTranslationUi,
    lyricPicker: LyricsPicker,
    lyricsShareEnabled: Boolean,
    frostOff: Boolean,
    playerHaze: HazeState,
    queueHaze: HazeState,
    fullArtworkBlurContent: @Composable (Modifier) -> Unit,
    onSeekToLine: (Long) -> Unit,
    onOpenProviders: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 9 } + fadeIn(tween(240)),
        exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 9 } + fadeOut(tween(180)),
        modifier = modifier,
    ) {
        PlayerBackHandler(enabled = true) {
            if (lyricPicker.picking) {
                lyricPicker.cancel()
            } else {
                onClose()
            }
        }

        val artUrl = remoteArtUrl ?: song.thumbnailUrl
        val palette = rememberArtworkPalette(artUrl, dark = true, artPx = ART_PX)
        var controlsOpen by remember(song.videoId) { mutableStateOf(true) }
        val scope = rememberCoroutineScope()
        val dragOffsetPx = remember { Animatable(0f) }
        val density = LocalDensity.current
        val dismissThresholdPx = with(density) { 96.dp.toPx() }
        val direction = LocalLayoutDirection.current
        val topPadding = stableStatusBarInsets().union(WindowInsets.statusBars).asPaddingValues().calculateTopPadding()
        val sideInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
        val bottomPadding = sideInsets.calculateBottomPadding()
        val startPadding = sideInsets.calculateStartPadding(direction)
        val endPadding = sideInsets.calculateEndPadding(direction)

        // Slow living orbital motion behind lyrics while playing; rests gently on pause
        val motion = rememberInfiniteTransition(label = "lyricsAura")
        val phase by motion.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "auraOrbit",
        )
        val playGlow by animateFloatAsState(
            targetValue = if (isPlaying) 1f else 0.42f,
            animationSpec = tween(700, easing = FastOutSlowInEasing),
            label = "auraIntensity",
        )

        val dragProgress = (dragOffsetPx.value / (dismissThresholdPx * 2.2f)).coerceIn(0f, 1f)
        val sheetCorner = (dragProgress * 28f).dp
        val sheetScale = 1f - dragProgress * 0.055f

        CompositionLocalProvider(LocalPlayerChrome provides true) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = dragOffsetPx.value.coerceAtLeast(0f)
                        scaleX = sheetScale
                        scaleY = sheetScale
                        alpha = 1f - dragProgress * 0.25f
                    }
                    .clip(RoundedCornerShape(topStart = sheetCorner, topEnd = sheetCorner))
                    // Consume background taps so touches never leak to underlying decks.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                // Multi-layer blurred artwork backdrop + orbital color atmosphere
                fullArtworkBlurContent(
                    Modifier
                        .fillMaxSize()
                        .then(if (!frostOff) Modifier.hazeSource(playerHaze) else Modifier)
                        .then(if (!frostOff) Modifier.hazeSource(queueHaze, zIndex = -1f) else Modifier),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(Color(0xFF06070B).copy(alpha = 0.56f))
                            val theta = if (isPlaying) phase else 0.7f
                            val cx1 = size.width * (0.32f + 0.18f * cos(theta))
                            val cy1 = size.height * (0.24f + 0.14f * sin(theta))
                            drawRect(
                                Brush.radialGradient(
                                    colors = listOf(
                                        palette.accent.copy(alpha = 0.28f * playGlow),
                                        Color.Transparent,
                                    ),
                                    center = Offset(cx1, cy1),
                                    radius = size.maxDimension * 0.72f,
                                ),
                            )
                            val cx2 = size.width * (0.68f - 0.16f * sin(theta * 0.8f))
                            val cy2 = size.height * (0.72f - 0.14f * cos(theta * 0.8f))
                            drawRect(
                                Brush.radialGradient(
                                    colors = listOf(
                                        palette.wash.copy(alpha = 0.22f * playGlow),
                                        Color.Transparent,
                                    ),
                                    center = Offset(cx2, cy2),
                                    radius = size.maxDimension * 0.68f,
                                ),
                            )
                            drawRect(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.38f),
                                    0.22f to Color.Transparent,
                                    0.80f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.45f),
                                ),
                            )
                        },
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = startPadding,
                            end = endPadding,
                            top = topPadding,
                            bottom = bottomPadding,
                        ),
                ) {
                    val isLandscape = maxWidth > maxHeight && maxWidth >= 560.dp
                    val hasLyrics = !lyrics.isNullOrEmpty()
                    val shareGlyphVisible = lyricsShareEnabled && hasLyrics

                    if (isLandscape) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                        ) {
                            // Minimal Left Column: Aura Cover + Title/Artist + Ambient Progress Filament + Utility Pills (NO player controls)
                            Column(
                                modifier = Modifier
                                    .weight(0.34f)
                                    .widthIn(min = 210.dp, max = 310.dp)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.Start,
                            ) {
                                LyricsArtThumbnail(
                                    url = artUrl,
                                    accent = palette.accent,
                                    auraAlpha = 0.34f * playGlow,
                                    size = 112.dp,
                                    corner = 20.dp,
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onClose,
                                    ),
                                )
                                Spacer(Modifier.height(16.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .basicMarquee(),
                                    )
                                    if (song.isExplicit == true) ExplicitBadge(color = Color.White.copy(alpha = 0.72f))
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(14.dp))
                                AmbientProgressFilament(
                                    shown = shown,
                                    accent = palette.accent,
                                    modifier = Modifier.fillMaxWidth(0.82f),
                                )
                                Spacer(Modifier.height(16.dp))
                                LyricsStatusWithChange(
                                    status = lyricsTranslation.status,
                                    onStatusClick = onOpenProviders,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RomanizationToggleButton(
                                        state = lyricsTranslation.romanizationState,
                                        showingRomanization = lyricsTranslation.showingRomanization,
                                        enabled = hasLyrics,
                                        onClick = lyricsTranslation.toggleRomanization,
                                    )
                                    TranslationToggleButton(
                                        state = lyricsTranslation.translationState,
                                        showingTranslation = lyricsTranslation.showingTranslation,
                                        enabled = hasLyrics,
                                        onClick = lyricsTranslation.toggleTranslation,
                                    )
                                    LyricMotionStyleButton(
                                        enabled = hasLyrics,
                                        surface = LyricMotionStylePickerSurface.PortraitPlayer,
                                    )
                                    if (shareGlyphVisible) {
                                        OverlayIconPill(
                                            icon = if (lyricPicker.picking) Icons.Rounded.Close else Icons.Rounded.IosShare,
                                            contentDescription = stringResource(if (lyricPicker.picking) Res.string.cancel else Res.string.share),
                                            active = lyricPicker.picking,
                                            onClick = if (lyricPicker.picking) lyricPicker.cancel else lyricPicker.beginPicking,
                                        )
                                    }
                                }
                            }

                            // Right Pane: Full-height centered silk-feathered lyrics stage
                            Box(
                                modifier = Modifier
                                    .weight(0.66f)
                                    .fillMaxHeight(),
                            ) {
                                SilkFeatheredStage(modifier = Modifier.fillMaxSize()) {
                                    LyricsTranslationMotion(
                                        trigger = lyricsTranslation.transition,
                                        reduceMotion = lyricsTranslation.reduceMotion,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(if (!frostOff) Modifier.hazeSource(queueHaze, zIndex = 1f) else Modifier),
                                    ) { particleProgress ->
                                        LyricsPanel(
                                            lines = lyrics.orEmpty(),
                                            subLines = lyricsTranslation.subLines,
                                            trackKey = song.videoId,
                                            playhead = lyricsPlayhead,
                                            looking = !lyricsUnavailable,
                                            isPlaying = isPlaying && advancing,
                                            active = visible,
                                            onSeekToLine = onSeekToLine,
                                            controlsOpen = controlsOpen,
                                            onRevealControls = { controlsOpen = true },
                                            onHideControls = { controlsOpen = false },
                                            translationProgress = particleProgress,
                                            canPick = lyricsShareEnabled,
                                            picking = lyricPicker.picking,
                                            picked = lyricPicker.picks,
                                            onPickLine = lyricPicker.pick,
                                            onTogglePick = lyricPicker.toggle,
                                            centerFocus = true,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 4.dp),
                                ) {
                                    OverlayIconPill(
                                        icon = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = stringResource(Res.string.close_lyrics),
                                        onClick = onClose,
                                    )
                                }

                                if (lyricPicker.picking) {
                                    LyricsPickBar(
                                        shareEnabled = lyricPicker.picks.isNotEmpty() && !lyricPicker.overBudget,
                                        onCancel = lyricPicker.cancel,
                                        onShare = lyricPicker.share,
                                        hazeState = queueHaze,
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                    )
                                }
                            }
                        }
                    } else {
                        // Portrait Layout: Minimal rubber-band header + whisper-thin filament + 100% open silk-feathered lyrics canvas
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                        ) {
                            // Top header with rubber-band drag-to-dismiss
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(onClose) {
                                        detectVerticalDragGestures(
                                            onVerticalDrag = { change, dragAmount ->
                                                val next = (dragOffsetPx.value + dragAmount).coerceAtLeast(0f)
                                                scope.launch { dragOffsetPx.snapTo(next) }
                                                change.consume()
                                            },
                                            onDragEnd = {
                                                if (dragOffsetPx.value >= dismissThresholdPx) {
                                                    onClose()
                                                } else {
                                                    scope.launch {
                                                        dragOffsetPx.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 460f))
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch {
                                                    dragOffsetPx.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 460f))
                                                }
                                            },
                                        )
                                    }
                                    .padding(top = 6.dp, bottom = 10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.34f)),
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    LyricsArtThumbnail(
                                        url = artUrl,
                                        accent = palette.accent,
                                        auraAlpha = 0.30f * playGlow,
                                        size = 44.dp,
                                        corner = 11.dp,
                                        modifier = Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onClose,
                                        ),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = song.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .basicMarquee(),
                                            )
                                            if (song.isExplicit == true) ExplicitBadge(color = Color.White.copy(alpha = 0.72f))
                                        }
                                        Text(
                                            text = song.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (shareGlyphVisible) {
                                        OverlayIconPill(
                                            icon = if (lyricPicker.picking) Icons.Rounded.Close else Icons.Rounded.IosShare,
                                            contentDescription = stringResource(if (lyricPicker.picking) Res.string.cancel else Res.string.share),
                                            active = lyricPicker.picking,
                                            onClick = if (lyricPicker.picking) lyricPicker.cancel else lyricPicker.beginPicking,
                                        )
                                    }
                                    OverlayIconPill(
                                        icon = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = stringResource(Res.string.close_lyrics),
                                        onClick = onClose,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                AmbientProgressFilament(
                                    shown = shown,
                                    accent = palette.accent,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            // 100% Unobstructed Silk-Feathered Full-Stage Lyrics + Whisper-Subtle Floating Utility Row
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            ) {
                                SilkFeatheredStage(modifier = Modifier.fillMaxSize()) {
                                    LyricsTranslationMotion(
                                        trigger = lyricsTranslation.transition,
                                        reduceMotion = lyricsTranslation.reduceMotion,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(if (!frostOff) Modifier.hazeSource(queueHaze, zIndex = 1f) else Modifier),
                                    ) { particleProgress ->
                                        LyricsPanel(
                                            lines = lyrics.orEmpty(),
                                            subLines = lyricsTranslation.subLines,
                                            trackKey = song.videoId,
                                            playhead = lyricsPlayhead,
                                            looking = !lyricsUnavailable,
                                            isPlaying = isPlaying && advancing,
                                            active = visible,
                                            onSeekToLine = onSeekToLine,
                                            controlsOpen = controlsOpen,
                                            onRevealControls = { controlsOpen = true },
                                            onHideControls = { controlsOpen = false },
                                            translationProgress = particleProgress,
                                            canPick = lyricsShareEnabled,
                                            picking = lyricPicker.picking,
                                            picked = lyricPicker.picks,
                                            onPickLine = lyricPicker.pick,
                                            onTogglePick = lyricPicker.toggle,
                                            centerFocus = true,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }

                                // Auto-hiding minimal frosted utility pills only (zero player controls)
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !lyricPicker.picking && controlsOpen,
                                    enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(200)),
                                    exit = slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(150)),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0x660D0F15))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            LyricsStatusWithChange(
                                                status = lyricsTranslation.status,
                                                onStatusClick = onOpenProviders,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        RomanizationToggleButton(
                                            state = lyricsTranslation.romanizationState,
                                            showingRomanization = lyricsTranslation.showingRomanization,
                                            enabled = hasLyrics,
                                            onClick = lyricsTranslation.toggleRomanization,
                                        )
                                        TranslationToggleButton(
                                            state = lyricsTranslation.translationState,
                                            showingTranslation = lyricsTranslation.showingTranslation,
                                            enabled = hasLyrics,
                                            onClick = lyricsTranslation.toggleTranslation,
                                        )
                                        LyricMotionStyleButton(
                                            enabled = hasLyrics,
                                            surface = LyricMotionStylePickerSurface.PortraitPlayer,
                                        )
                                    }
                                }

                                if (lyricPicker.picking) {
                                    LyricsPickBar(
                                        shareEnabled = lyricPicker.picks.isNotEmpty() && !lyricPicker.overBudget,
                                        onCancel = lyricPicker.cancel,
                                        onShare = lyricPicker.share,
                                        hazeState = queueHaze,
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Smoothly feathers scrolling lyric lines into transparent top and bottom edges. */
@Composable
private fun SilkFeatheredStage(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val mask = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.055f to Color.Black,
                    0.87f to Color.Black,
                    1f to Color.Transparent,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = mask, blendMode = BlendMode.DstIn)
                }
            },
    ) {
        content()
    }
}

/** Silent 2dp glowing progress filament (never shows transport controls). */
@Composable
private fun AmbientProgressFilament(
    shown: () -> Float,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier
            .height(2.dp)
            .drawBehind {
                if (size.width <= 0f) return@drawBehind
                val radius = CornerRadius(size.height / 2f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    size = size,
                    cornerRadius = radius,
                )
                val frac = shown().coerceIn(0f, 1f)
                val fillW = size.width * frac
                if (fillW > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            0f to accent.copy(alpha = 0.85f),
                            1f to Color.White.copy(alpha = 0.95f),
                            startX = 0f,
                            endX = fillW.coerceAtLeast(1f),
                        ),
                        size = Size(fillW, size.height),
                        cornerRadius = radius,
                    )
                }
            },
    )
}

@Composable
private fun LyricsArtThumbnail(
    url: String?,
    accent: Color,
    auraAlpha: Float,
    size: Dp,
    corner: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .drawBehind {
                if (auraAlpha > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = auraAlpha), Color.Transparent),
                            center = center,
                            radius = this.size.maxDimension * 0.95f,
                        ),
                        radius = this.size.maxDimension * 0.95f,
                    )
                }
            }
            .size(size)
            .shadow(10.dp, shape, clip = false)
            .clip(shape)
            .background(Color(0xFF1E2028))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), shape),
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun OverlayIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f))
            .border(0.75.dp, Color.White.copy(alpha = if (active) 0.42f else 0.16f), CircleShape)
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}
