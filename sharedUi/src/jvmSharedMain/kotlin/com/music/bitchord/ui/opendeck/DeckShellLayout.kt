// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import com.music.bitchord.data.appearance.DeckColorContrast
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.player.DesktopPlayerTier
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.player.playerCoverRequest
import com.music.bitchord.ui.theme.stableStatusBarInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Port of OpenDeck's DeckShell (`layout-1`) layout: three-window monospace terminal TUI deck
 * (`bitchord` player window with CRT 7-seg clock + 12-band spectrum + ASCII scrub rule,
 * `CONFIG` volume & quick utilities window, and scrollable `PLAYLIST` queue window) with sharp borders
 * and full Jewel Case flip + lyrics access.
 */
@Composable
internal fun DeckShellLayout(
    skin: DeckSkin,
    song: Song,
    remoteArtUrl: String?,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    queue: List<Song>,
    queueIndex: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    likeStatus: LikeStatus,
    controlsLocked: Boolean,
    volumeLevel: Float,
    motionVisible: Boolean,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleLike: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenOutput: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAppearance: () -> Unit,
    modifier: Modifier = Modifier,
    onCollapse: (() -> Unit)? = null,
) {
    val fonts = rememberOpenDeckFonts()
    val reduceMotion by PlayerSettings.reduceAnimation.collectAsState()
    val showTotalDuration by PlayerSettings.showTotalDuration.collectAsState()
    val outputFormat by PlayerPlatform.host.outputFormat.collectAsState()
    val audioOutputs = PlayerPlatform.host.rememberAudioOutputs()
    val activeOutputName = audioOutputs.firstOrNull { it.isActive }?.name

    var showRemaining by rememberSaveable { mutableStateOf(!showTotalDuration) }
    var showCase by rememberSaveable { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }

    val motion = rememberOpenDeckMotionState(
        title = song.title,
        artist = song.artist,
        isPlaying = isPlaying,
        isScanning = isScanning,
        visible = motionVisible,
        reduceMotion = reduceMotion,
    )

    val pageBg = skin.colors.pageBg.toComposeColor()
    val palette = remember(skin) { ShellPalette.fromSkin(skin) }
    val resolvedArt = remoteArtUrl?.takeIf { it.isNotBlank() } ?: song.thumbnailUrl
    val sourceChipLabel = remember(activeOutputName, outputFormat.bitPerfect, song.sourceQuality) {
        activeOutputName?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: (if (outputFormat.bitPerfect) "BIT-PERF" else null)
            ?: song.sourceQuality?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: "SPEAKER"
    }

    val isDesktop = LocalIsDesktopLayout.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
            .then(
                if (isDesktop) Modifier
                else Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.union(stableStatusBarInsets()))
                    .navigationBarsPadding(),
            ),
        contentAlignment = if (isDesktop) Alignment.Center else Alignment.TopCenter,
    ) {
        val rootMaxHeight = maxHeight
        val isLandscape = maxWidth > rootMaxHeight && maxWidth >= 560.dp
        val desktopSpec = remember(maxWidth, rootMaxHeight) {
            computeDesktopPlayerLayoutSpec(maxWidth.value, rootMaxHeight.value)
        }
        val desktopCoverSize = if (isDesktop) desktopSpec.compactArtSizeDp.dp else null

        Box(
            modifier = Modifier
                .widthIn(max = if (isDesktop) desktopSpec.maxContentWidthDp.dp else if (isLandscape) 940.dp else OpenDeckMetrics.maxContentWidth)
                .then(if (isDesktop) Modifier.heightIn(max = desktopSpec.maxDeckHeightDp.dp) else Modifier)
                .fillMaxSize()
                .padding(
                    horizontal = if (isDesktop) desktopSpec.outerHorizontalPaddingDp.dp else 10.dp,
                    vertical = if (isDesktop) desktopSpec.outerVerticalPaddingDp.dp else 8.dp,
                ),
        ) {
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(if (isDesktop) 12.dp else 8.dp),
                ) {
                    if (isDesktop) {
                        Column(
                            modifier = Modifier.weight(1.1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ShellPlayerWindow(
                                skin = skin,
                                fonts = fonts,
                                palette = palette,
                                song = song,
                                resolvedArt = resolvedArt,
                                sourceChipLabel = sourceChipLabel,
                                isPlaying = isPlaying,
                                controlsLocked = controlsLocked,
                                liked = likeStatus == LikeStatus.LIKE,
                                hasPrevious = hasPrevious,
                                hasNext = hasNext,
                                position = position,
                                durationMs = durationMs,
                                showRemaining = showRemaining,
                                motion = motion,
                                compact = desktopSpec.tier == DesktopPlayerTier.COMPACT,
                                coverSizeOverride = desktopCoverSize,
                                onCollapse = onCollapse,
                                onToggleRemaining = { showRemaining = !showRemaining },
                                onToggleCase = { showCase = !showCase },
                                onOpenLyrics = onOpenLyrics,
                                onOpenQueue = onOpenQueue,
                                onOpenOutput = onOpenOutput,
                                onOpenAppearance = onOpenAppearance,
                                onOpenMenu = onOpenMenu,
                                onToggleLike = onToggleLike,
                                onPlayPause = onPlayPause,
                                onPrevious = onPrevious,
                                onNext = onNext,
                                onSeek = onSeek,
                                onSeekFraction = onSeekFraction,
                                onScanningChanged = { isScanning = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ShellSystemInfoWindow(
                                fonts = fonts,
                                palette = palette,
                                song = song,
                                sourceChipLabel = sourceChipLabel,
                                isPlaying = isPlaying,
                                durationMs = durationMs,
                                onOpenLyrics = onOpenLyrics,
                                onToggleCase = { showCase = !showCase },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    } else {
                        ShellPlayerWindow(
                            skin = skin,
                            fonts = fonts,
                            palette = palette,
                            song = song,
                            resolvedArt = resolvedArt,
                            sourceChipLabel = sourceChipLabel,
                            isPlaying = isPlaying,
                            controlsLocked = controlsLocked,
                            liked = likeStatus == LikeStatus.LIKE,
                            hasPrevious = hasPrevious,
                            hasNext = hasNext,
                            position = position,
                            durationMs = durationMs,
                            showRemaining = showRemaining,
                            motion = motion,
                            compact = true,
                            coverSizeOverride = desktopCoverSize,
                            onCollapse = onCollapse,
                            onToggleRemaining = { showRemaining = !showRemaining },
                            onToggleCase = { showCase = !showCase },
                            onOpenLyrics = onOpenLyrics,
                            onOpenQueue = onOpenQueue,
                            onOpenOutput = onOpenOutput,
                            onOpenAppearance = onOpenAppearance,
                            onOpenMenu = onOpenMenu,
                            onToggleLike = onToggleLike,
                            onPlayPause = onPlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onSeek = onSeek,
                            onSeekFraction = onSeekFraction,
                            onScanningChanged = { isScanning = it },
                            modifier = Modifier.weight(1.1f).fillMaxHeight(),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShellConfigWindow(
                            fonts = fonts,
                            palette = palette,
                            volumeLevel = volumeLevel,
                            sourceChipLabel = sourceChipLabel,
                            onVolumeChange = onVolumeChange,
                            onVolumeChangeFinished = onVolumeChangeFinished,
                            onOpenLyrics = onOpenLyrics,
                            onOpenQueue = onOpenQueue,
                            onOpenAppearance = onOpenAppearance,
                            onOpenOutput = onOpenOutput,
                        )
                        ShellPlaylistWindow(
                            fonts = fonts,
                            palette = palette,
                            song = song,
                            queue = queue,
                            queueIndex = queueIndex,
                            onOpenQueue = onOpenQueue,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShellPlayerWindow(
                        skin = skin,
                        fonts = fonts,
                        palette = palette,
                        song = song,
                        resolvedArt = resolvedArt,
                        sourceChipLabel = sourceChipLabel,
                        isPlaying = isPlaying,
                        controlsLocked = controlsLocked,
                        liked = likeStatus == LikeStatus.LIKE,
                        hasPrevious = hasPrevious,
                        hasNext = hasNext,
                        position = position,
                        durationMs = durationMs,
                        showRemaining = showRemaining,
                        motion = motion,
                        compact = false,
                        coverSizeOverride = desktopCoverSize,
                        onCollapse = onCollapse,
                        onToggleRemaining = { showRemaining = !showRemaining },
                        onToggleCase = { showCase = !showCase },
                        onOpenLyrics = onOpenLyrics,
                        onOpenQueue = onOpenQueue,
                        onOpenOutput = onOpenOutput,
                        onOpenAppearance = onOpenAppearance,
                        onOpenMenu = onOpenMenu,
                        onToggleLike = onToggleLike,
                        onPlayPause = onPlayPause,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onSeek = onSeek,
                        onSeekFraction = onSeekFraction,
                        onScanningChanged = { isScanning = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShellConfigWindow(
                        fonts = fonts,
                        palette = palette,
                        volumeLevel = volumeLevel,
                        sourceChipLabel = sourceChipLabel,
                        onVolumeChange = onVolumeChange,
                        onVolumeChangeFinished = onVolumeChangeFinished,
                        onOpenLyrics = onOpenLyrics,
                        onOpenQueue = onOpenQueue,
                        onOpenAppearance = onOpenAppearance,
                        onOpenOutput = onOpenOutput,
                    )
                    ShellPlaylistWindow(
                        fonts = fonts,
                        palette = palette,
                        song = song,
                        queue = queue,
                        queueIndex = queueIndex,
                        onOpenQueue = onOpenQueue,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }

            // Sharp modal CaseView flip overlay when art tile is tapped
            androidx.compose.animation.AnimatedVisibility(
                visible = showCase,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { showCase = false },
                            onDoubleTap = { onOpenLyrics() },
                        )
                    }
                    .padding(18.dp),
            ) {
                CaseView(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = resolvedArt,
                    durationMs = durationMs,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private data class ShellPalette(
    val windowBg: Color,
    val border: Color,
    val borderDim: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val crtBg: Color,
    val crtFg: Color,
    val crtGhost: Color,
    val chipBg: Color,
) {
    companion object {
        fun fromSkin(skin: DeckSkin): ShellPalette {
            val pageBg = skin.colors.pageBg.toComposeColor()
            val panelBg = skin.colors.panelBg.toComposeColor()
            val ink = skin.statusPrimaryInk.toComposeColor()
            val muted = skin.statusMutedInk.toComposeColor()
            val accent = skin.colors.accent.toComposeColor()
            val crtBg = skin.colors.segBg.toComposeColor()
            val crtFg = skin.colors.segActive.toComposeColor()
            return ShellPalette(
                windowBg = lerp(pageBg, panelBg, 0.35f),
                border = muted.copy(alpha = 0.55f),
                borderDim = muted.copy(alpha = 0.28f),
                ink = ink,
                inkMuted = muted,
                accent = accent,
                onAccent = DeckColorContrast.contrastInkFor(skin.colors.accent).toComposeColor(),
                crtBg = crtBg,
                crtFg = crtFg,
                crtGhost = lerp(crtBg, crtFg, 0.16f),
                chipBg = lerp(pageBg, panelBg, 0.72f),
            )
        }
    }
}

@Composable
private fun TerminalWindowFrame(
    title: String,
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    showCornerGlyphs: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .background(palette.windowBg)
            .border(1.dp, palette.border)
            .padding(bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, top = 4.dp, end = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showCornerGlyphs) {
                Box(Modifier.size(9.dp).border(1.dp, palette.inkMuted))
                Spacer(Modifier.width(6.dp))
            }
            Box(Modifier.weight(1f).height(1.dp).background(palette.borderDim))
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.monoChip(size = 9.5.sp, color = palette.ink, letterSpacing = 1.1.sp),
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Box(Modifier.weight(1f).height(1.dp).background(palette.borderDim))
            if (showCornerGlyphs) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .border(1.dp, palette.inkMuted)
                        .padding(1.5.dp)
                        .background(palette.inkMuted),
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            content = content,
        )
    }
}

@Composable
private fun ShellPlayerWindow(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    song: Song,
    resolvedArt: String?,
    sourceChipLabel: String,
    isPlaying: Boolean,
    controlsLocked: Boolean,
    liked: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    showRemaining: Boolean,
    motion: OpenDeckMotionState,
    compact: Boolean,
    onToggleRemaining: () -> Unit,
    onToggleCase: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenOutput: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenMenu: () -> Unit,
    onToggleLike: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onScanningChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    coverSizeOverride: Dp? = null,
    onCollapse: (() -> Unit)? = null,
) {
    val context = LocalPlatformContext.current
    val clockText = if (showRemaining && durationMs > 0L) {
        "-${formatDeckDuration((durationMs - position.positionMs).coerceAtLeast(0L))}"
    } else {
        formatDeckDuration(position.positionMs)
    }
    val remainingTag = if (durationMs > 0L) {
        "-${formatDeckDuration((durationMs - position.positionMs).coerceAtLeast(0L))}"
    } else {
        "--:--"
    }
    val coverSize = coverSizeOverride ?: if (compact) 82.dp else 94.dp
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress = (position.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    TerminalWindowFrame(
        title = "openchord // shell",
        fonts = fonts,
        palette = palette,
        showCornerGlyphs = false,
        modifier = modifier,
    ) {
        if (onCollapse != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShellChipButton(
                    label = "⌄ BACK",
                    fonts = fonts,
                    palette = palette,
                    onClick = onCollapse,
                )
                Text(
                    text = "TTY // PLAYER",
                    style = fonts.monoChip(size = 8.5.sp, color = palette.inkMuted, letterSpacing = 0.8.sp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Sharp terminal album artwork tile
            Box(
                modifier = Modifier
                    .size(coverSize)
                    .border(1.dp, palette.border)
                    .background(palette.crtBg)
                    .pointerInput(onToggleCase, onOpenLyrics) {
                        detectTapGestures(
                            onTap = { onToggleCase() },
                            onDoubleTap = { onOpenLyrics() },
                        )
                    }
                    .semantics { contentDescription = "Cover art for ${song.title}. Tap for case view, double-tap for lyrics." },
            ) {
                if (!resolvedArt.isNullOrBlank()) {
                    AsyncImage(
                        model = playerCoverRequest(context, resolvedArt).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            Brush.verticalGradient(listOf(Color(0xFF142742), Color(0xFF1D3A5B))),
                        )
                        drawRect(skin.colors.accent.toComposeColor(), Offset(0f, size.height * 0.68f), Size(size.width, size.height * 0.10f))
                        drawRect(skin.colors.labelStripe.toComposeColor(), Offset(0f, size.height * 0.78f), Size(size.width, size.height * 0.10f))
                        drawRect(skin.colors.labelStrip.toComposeColor(), Offset(0f, size.height * 0.88f), Size(size.width, size.height * 0.12f))
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Dark CRT bezel: state indicator + 7-seg clock + 12-band terminal spectrum
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.crtBg)
                        .border(1.dp, palette.borderDim)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isPlaying) "\u25B6" else "\u275A\u275A",
                        style = fonts.monoChip(size = 10.sp, color = palette.crtFg, letterSpacing = 0.sp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(onToggleRemaining, onOpenAppearance) {
                                detectTapGestures(
                                    onTap = { onToggleRemaining() },
                                    onLongPress = { onOpenAppearance() },
                                )
                            }
                            .semantics { contentDescription = "Playback timer $clockText" },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "88:88",
                            maxLines = 1,
                            style = fonts.sevenSeg(size = 22.sp, color = palette.crtGhost),
                        )
                        Text(
                            text = clockText,
                            maxLines = 1,
                            style = fonts.sevenSeg(size = 22.sp, color = palette.crtFg),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Canvas(modifier = Modifier.size(width = 68.dp, height = 26.dp)) {
                        val bands = 12
                        val rows = 8
                        val colW = ((size.width - (bands - 1) * 1.5.dp.toPx()) / bands).coerceAtLeast(2f)
                        val gapY = 1.2.dp.toPx()
                        val cellH = ((size.height - (rows - 1) * gapY) / rows).coerceAtLeast(1.5f)
                        val t = motion.reelAngleRad * 0.45f

                        for (b in 0 until bands) {
                            val x = b * (colW + 1.5.dp.toPx())
                            val ch = if (b < 6) motion.leftLevel else motion.rightLevel
                            val bassBias = if (b < 4) motion.bassPulse * 0.32f else 0f
                            val harmonic = if (isPlaying) 0.22f * sin(t * (1.2f + b * 0.35f) + b * 0.9f) + 0.22f else 0f
                            val energy = (ch * 0.72f + bassBias + harmonic).coerceIn(0f, 1f)
                            val litCount = if (isPlaying) (energy * rows).roundToInt().coerceIn(1, rows) else 0
                            for (r in 0 until rows) {
                                val y = size.height - (r + 1) * cellH - r * gapY
                                drawRect(
                                    color = if (r < litCount) palette.crtFg else palette.crtGhost,
                                    topLeft = Offset(x, y),
                                    size = Size(colW, cellH),
                                )
                            }
                        }
                    }
                }

                // Title & artist + remaining time
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = song.title.ifBlank { "Untitled Track" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = fonts.monoChip(size = 13.sp, color = palette.ink, letterSpacing = 0.2.sp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = song.artist.ifBlank { "Unknown Artist" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.monoChip(size = 10.5.sp, color = palette.inkMuted, letterSpacing = 0.1.sp, weight = FontWeight.Normal),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = remainingTag,
                            maxLines = 1,
                            style = fonts.monoChip(size = 10.5.sp, color = palette.ink, letterSpacing = 0.3.sp),
                        )
                    }
                }

                // Terminal action chips: [SOURCE], [LIKE], [THEME], [MORE]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ShellChipButton(
                        label = sourceChipLabel,
                        dotColor = if (isPlaying) Color(0xFF2FE578) else Color(0xFFF5B832),
                        fonts = fonts,
                        palette = palette,
                        onClick = onOpenOutput,
                        modifier = Modifier.weight(1.3f, fill = false),
                    )
                    ShellChipButton(
                        label = if (liked) "LIKED" else "LIKE",
                        dotColor = if (liked) palette.accent else null,
                        fonts = fonts,
                        palette = palette,
                        onClick = onToggleLike,
                    )
                    ShellChipButton(
                        label = "THEME",
                        fonts = fonts,
                        palette = palette,
                        onClick = onOpenAppearance,
                    )
                    ShellChipButton(
                        label = "MORE",
                        fonts = fonts,
                        palette = palette,
                        onClick = onOpenMenu,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Sharp rectangular terminal scrub bar
        ShellTerminalScrubBar(
            progress = progress,
            enabled = !controlsLocked && durationMs > 0L,
            palette = palette,
            onSeekFraction = onSeekFraction,
        )

        Spacer(Modifier.height(6.dp))

        // Transport row: [QUEUE] [LYRICS]   [REW] [PLAY/PAUSE] [FF]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ShellTransportKey(
                label = "QUEUE",
                glyph = TransportKeyType.EJECT,
                lit = false,
                enabled = true,
                fonts = fonts,
                palette = palette,
                onTap = onOpenQueue,
                modifier = Modifier.weight(1f),
            )
            ShellTransportKey(
                label = "LYRICS",
                glyph = null,
                lit = false,
                enabled = true,
                fonts = fonts,
                palette = palette,
                onTap = onOpenLyrics,
                modifier = Modifier.weight(1f),
            )
            ShellTransportKey(
                label = "REW",
                glyph = TransportKeyType.REW,
                lit = false,
                enabled = !controlsLocked && (hasPrevious || position.positionMs > 0L),
                fonts = fonts,
                palette = palette,
                onTap = onPrevious,
                onHoldStep = { onSeek((position.positionMs - 5_000L).coerceAtLeast(0L)) },
                onScanningChanged = onScanningChanged,
                modifier = Modifier.weight(0.95f),
            )
            ShellTransportKey(
                label = if (isPlaying) "PAUSE" else "PLAY",
                glyph = if (isPlaying) TransportKeyType.PAUSE else TransportKeyType.PLAY,
                lit = isPlaying,
                enabled = !controlsLocked,
                fonts = fonts,
                palette = palette,
                onTap = onPlayPause,
                modifier = Modifier.weight(1.25f),
            )
            ShellTransportKey(
                label = "FF",
                glyph = TransportKeyType.FF,
                lit = false,
                enabled = !controlsLocked && hasNext,
                fonts = fonts,
                palette = palette,
                onTap = onNext,
                onHoldStep = {
                    val cap = if (durationMs > 0L) durationMs else position.positionMs + 5_000L
                    onSeek((position.positionMs + 5_000L).coerceAtMost(cap))
                },
                onScanningChanged = onScanningChanged,
                modifier = Modifier.weight(0.95f),
            )
        }
    }
}

@Composable
private fun ShellTerminalScrubBar(
    progress: Float,
    enabled: Boolean,
    palette: ShellPalette,
    onSeekFraction: (Float) -> Unit,
) {
    var widthPx by remember { mutableStateOf(0f) }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentSeek by rememberUpdatedState(onSeekFraction)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 28.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (currentEnabled && widthPx > 0f) {
                        currentSeek((offset.x / widthPx).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    if (currentEnabled && widthPx > 0f) {
                        change.consume()
                        currentSeek((change.position.x / widthPx).coerceIn(0f, 1f))
                    }
                }
            }
            .semantics { contentDescription = "Track scrub position ${(progress * 100f).toInt()} percent" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
            val midY = size.height / 2f
            drawRect(palette.borderDim, Offset(0f, midY - 1.5.dp.toPx()), Size(size.width, 3.dp.toPx()))
            val fillW = (size.width * progress.coerceIn(0f, 1f))
            drawRect(palette.ink, Offset(0f, midY - 1.5.dp.toPx()), Size(fillW, 3.dp.toPx()))
            val thumbW = 6.dp.toPx()
            val thumbH = 10.dp.toPx()
            drawRect(
                color = palette.accent,
                topLeft = Offset((fillW - thumbW / 2f).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f)), 0f),
                size = Size(thumbW, thumbH),
            )
        }
    }
}

@Composable
private fun ShellConfigWindow(
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    volumeLevel: Float,
    sourceChipLabel: String,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenOutput: () -> Unit,
) {
    val volStep = (volumeLevel * 10f).roundToInt().coerceIn(0, 10)
    var trackWidthPx by remember { mutableStateOf(0f) }
    val currentChange by rememberUpdatedState(onVolumeChange)
    val currentFinished by rememberUpdatedState(onVolumeChangeFinished)

    TerminalWindowFrame(
        title = "CONFIG",
        fonts = fonts,
        palette = palette,
        showCornerGlyphs = true,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "VOL",
                style = fonts.monoChip(size = 10.sp, color = palette.inkMuted, letterSpacing = 0.7.sp),
                modifier = Modifier.width(42.dp),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .onSizeChanged { trackWidthPx = it.width.toFloat() }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            if (trackWidthPx > 0f) {
                                val next = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                currentChange(next)
                                currentFinished()
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { currentFinished() },
                            onDragCancel = { currentFinished() },
                        ) { change, _ ->
                            change.consume()
                            if (trackWidthPx > 0f) {
                                currentChange((change.position.x / trackWidthPx).coerceIn(0f, 1f))
                            }
                        }
                    }
                    .semantics { contentDescription = "Volume slider level $volStep of 10" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                    val midY = size.height / 2f
                    drawRect(palette.borderDim, Offset(0f, midY - 1.dp.toPx()), Size(size.width, 2.dp.toPx()))
                    val fillW = size.width * volumeLevel.coerceIn(0f, 1f)
                    drawRect(palette.ink, Offset(0f, midY - 1.dp.toPx()), Size(fillW, 2.dp.toPx()))
                    val thumbW = 6.dp.toPx()
                    drawRect(
                        color = palette.ink,
                        topLeft = Offset((fillW - thumbW / 2f).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f)), 1.dp.toPx()),
                        size = Size(thumbW, size.height - 2.dp.toPx()),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = volStep.toString().padStart(2, '0'),
                style = fonts.monoChip(size = 10.5.sp, color = palette.ink, letterSpacing = 0.4.sp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "SYS",
                style = fonts.monoChip(size = 10.sp, color = palette.inkMuted, letterSpacing = 0.7.sp),
                modifier = Modifier.width(36.dp),
            )
            ShellChipButton(label = "OUT:$sourceChipLabel", fonts = fonts, palette = palette, onClick = onOpenOutput, modifier = Modifier.weight(1.2f, fill = false))
            ShellChipButton(label = "SKIN", fonts = fonts, palette = palette, onClick = onOpenAppearance)
            ShellChipButton(label = "LYRICS", fonts = fonts, palette = palette, onClick = onOpenLyrics)
            ShellChipButton(label = "QUEUE", fonts = fonts, palette = palette, onClick = onOpenQueue)
        }
    }
}

@Composable
private fun ShellPlaylistWindow(
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    song: Song,
    queue: List<Song>,
    queueIndex: Int,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = remember(queue, song) {
        if (queue.isNotEmpty()) queue else listOf(song)
    }
    val activeIdx = remember(items, queueIndex, song) {
        when {
            queue.isNotEmpty() && queueIndex in queue.indices -> queueIndex
            else -> items.indexOfFirst { it.videoId == song.videoId }.coerceAtLeast(0)
        }
    }
    val displayCounter = "${(activeIdx + 1).toString().padStart(2, '0')}/${items.size.toString().padStart(2, '0')}"

    Column(
        modifier = modifier
            .background(palette.windowBg)
            .border(1.dp, palette.border)
            .clipToBounds(),
    ) {
        // Window title rule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, top = 4.dp, end = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).border(1.dp, palette.inkMuted))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f).height(1.dp).background(palette.borderDim))
            Text(
                text = "PLAYLIST",
                style = fonts.monoChip(size = 9.5.sp, color = palette.ink, letterSpacing = 1.1.sp),
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Box(Modifier.weight(1f).height(1.dp).background(palette.borderDim))
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .border(1.dp, palette.inkMuted)
                    .padding(1.5.dp)
                    .background(palette.inkMuted),
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            itemsIndexed(items) { idx, item ->
                val isActive = idx == activeIdx
                val numStr = (idx + 1).toString().padStart(2, '0')
                val rowInk = if (isActive) palette.onAccent else palette.ink
                val rowMuted = if (isActive) palette.onAccent.copy(alpha = 0.78f) else palette.inkMuted
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isActive) palette.accent else Color.Transparent)
                        .clickable(onClick = onOpenQueue)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = numStr,
                        style = fonts.monoChip(size = 10.sp, color = rowMuted, letterSpacing = 0.4.sp),
                        modifier = Modifier.width(24.dp),
                    )
                    Text(
                        text = "${item.title} \u2014 ${item.artist}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = fonts.monoChip(size = 10.5.sp, color = rowInk, letterSpacing = 0.2.sp, weight = if (isActive) FontWeight.Bold else FontWeight.Normal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Terminal playlist footer bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, palette.borderDim)
                .clickable(onClick = onOpenQueue)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "DIR // ${song.albumName ?: "NOW PLAYING"}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.monoChip(size = 9.sp, color = palette.inkMuted, letterSpacing = 0.6.sp),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = displayCounter,
                style = fonts.monoChip(size = 9.5.sp, color = palette.ink, letterSpacing = 0.6.sp),
            )
        }
    }
}

@Composable
private fun ShellChipButton(
    label: String,
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .background(palette.chipBg)
            .border(1.dp, palette.borderDim)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(dotColor, CircleShape),
            )
        }
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = fonts.monoChip(size = 8.5.sp, color = palette.ink, letterSpacing = 0.4.sp),
        )
    }
}

@Composable
private fun ShellTransportKey(
    label: String,
    glyph: TransportKeyType?,
    lit: Boolean,
    enabled: Boolean,
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onHoldStep: (() -> Unit)? = null,
    onScanningChanged: ((Boolean) -> Unit)? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentEnabled by rememberUpdatedState(enabled)
    val currentTap by rememberUpdatedState(onTap)
    val currentHold by rememberUpdatedState(onHoldStep)
    val currentScan by rememberUpdatedState(onScanningChanged)

    val bg = when {
        lit -> palette.accent
        pressed -> lerp(palette.chipBg, palette.ink, 0.14f)
        else -> palette.chipBg
    }
    val fg = if (lit) palette.onAccent else palette.ink

    Box(
        modifier = modifier
            .height(44.dp)
            .background(bg)
            .border(1.dp, if (lit) palette.accent else palette.border)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    pressed = true
                    var didScan = false
                    val holdJob = if (currentHold != null) {
                        scope.launch {
                            delay(350L)
                            if (pressed) {
                                didScan = true
                                currentScan?.invoke(true)
                                while (pressed) {
                                    currentHold?.invoke()
                                    delay(120L)
                                }
                            }
                        }
                    } else null
                    val up = waitForUpOrCancellation()
                    holdJob?.cancel()
                    if (didScan) currentScan?.invoke(false)
                    pressed = false
                    if (up != null && !didScan) currentTap()
                }
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (glyph != null) {
            Canvas(modifier = Modifier.size(16.dp, 12.dp)) {
                val w = size.width
                val h = size.height
                when (glyph) {
                    TransportKeyType.REW -> {
                        drawPath(Path().apply { moveTo(w * 0.50f, 1f); lineTo(w * 0.50f, h - 1f); lineTo(w * 0.08f, h * 0.5f); close() }, fg)
                        drawPath(Path().apply { moveTo(w * 0.92f, 1f); lineTo(w * 0.92f, h - 1f); lineTo(w * 0.50f, h * 0.5f); close() }, fg)
                    }
                    TransportKeyType.FF -> {
                        drawPath(Path().apply { moveTo(w * 0.08f, 1f); lineTo(w * 0.08f, h - 1f); lineTo(w * 0.50f, h * 0.5f); close() }, fg)
                        drawPath(Path().apply { moveTo(w * 0.50f, 1f); lineTo(w * 0.50f, h - 1f); lineTo(w * 0.92f, h * 0.5f); close() }, fg)
                    }
                    TransportKeyType.PLAY -> {
                        drawPath(Path().apply { moveTo(w * 0.25f, 1f); lineTo(w * 0.25f, h - 1f); lineTo(w * 0.80f, h * 0.5f); close() }, fg)
                    }
                    TransportKeyType.PAUSE -> {
                        drawRect(fg, Offset(w * 0.22f, 1.5f), Size(w * 0.18f, h - 3f))
                        drawRect(fg, Offset(w * 0.60f, 1.5f), Size(w * 0.18f, h - 3f))
                    }
                    TransportKeyType.EJECT -> {
                        drawPath(Path().apply { moveTo(w * 0.15f, h * 0.58f); lineTo(w * 0.85f, h * 0.58f); lineTo(w * 0.50f, 1f); close() }, fg)
                        drawRect(fg, Offset(w * 0.15f, h * 0.72f), Size(w * 0.70f, h * 0.20f))
                    }
                }
            }
        } else {
            Text(
                text = label,
                maxLines = 1,
                style = fonts.monoChip(size = 8.5.sp, color = fg, letterSpacing = 0.6.sp),
            )
        }
    }
}

@Composable
private fun ShellSystemInfoWindow(
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    song: Song,
    sourceChipLabel: String,
    isPlaying: Boolean,
    durationMs: Long,
    onOpenLyrics: () -> Unit,
    onToggleCase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TerminalWindowFrame(
        title = "TRACK // INSPECTOR",
        fonts = fonts,
        palette = palette,
        showCornerGlyphs = true,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ShellMetaRow(fonts, palette, "TITLE", song.title.ifBlank { "Untitled Track" })
                ShellMetaRow(fonts, palette, "ARTIST", song.artist.ifBlank { "Unknown Artist" })
                ShellMetaRow(fonts, palette, "ALBUM", song.albumName?.takeIf { it.isNotBlank() } ?: "Single")
                ShellMetaRow(fonts, palette, "OUTPUT", sourceChipLabel.uppercase())
                ShellMetaRow(fonts, palette, "STATE", if (isPlaying) "STREAMING · ${formatDeckDuration(durationMs)}" else "PAUSED")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShellChipButton(
                    label = "OPEN LYRICS",
                    fonts = fonts,
                    palette = palette,
                    onClick = onOpenLyrics,
                    modifier = Modifier.weight(1f),
                )
                ShellChipButton(
                    label = "CASE VIEW",
                    fonts = fonts,
                    palette = palette,
                    onClick = onToggleCase,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ShellMetaRow(
    fonts: OpenDeckFonts,
    palette: ShellPalette,
    key: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = key.padEnd(7, ' '),
            style = fonts.monoChip(size = 9.5.sp, color = palette.inkMuted, letterSpacing = 0.6.sp),
            modifier = Modifier.width(68.dp),
        )
        Text(
            text = value,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = fonts.monoChip(size = 10.sp, color = palette.ink, letterSpacing = 0.2.sp, weight = FontWeight.Normal),
            modifier = Modifier.weight(1f),
        )
    }
}
