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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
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

/**
 * Port of OpenDeck's FloppyDeck layout: desktop beige/graphite CRT phosphor monitor
 * (`A:\>` DOS readout, pixel-meshed artwork, segmented block seek bar, mini queue)
 * above a 3.5" 1.44MB diskette drive bay, retro striped badge, F1-F6 function keys,
 * and sculpted mechanical transport keys.
 */
@Composable
internal fun FloppyDeckLayout(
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
    val outputFormat by PlayerPlatform.host.outputFormat.collectAsState()
    val audioOutputs = PlayerPlatform.host.rememberAudioOutputs()
    val activeOutputName = audioOutputs.firstOrNull { it.isActive }?.name

    var showRemaining by rememberSaveable { mutableStateOf(false) }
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
    val resolvedArt = remoteArtUrl?.takeIf { it.isNotBlank() } ?: song.thumbnailUrl
    val nextSong = queue.getOrNull(queueIndex + 1)
    val nextLabel = nextSong?.let { "${it.title} \u2014 ${it.artist}" } ?: "End of queue"
    val sourceChipLabel = remember(activeOutputName, outputFormat.bitPerfect, song.sourceQuality) {
        activeOutputName?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: (if (outputFormat.bitPerfect) "BIT-PERF" else null)
            ?: song.sourceQuality?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: "SPEAKER"
    }

    val phosphor = remember(skin) {
        val seg = skin.colors.segActive.toComposeColor()
        val lum = seg.red * 0.299f + seg.green * 0.587f + seg.blue * 0.114f
        if (lum < 0.28f) lerp(seg, Color.White, 0.52f) else seg
    }
    val crtBg = remember(skin) {
        lerp(skin.colors.segBg.toComposeColor(), Color.Black, 0.28f)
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
        val crtArtSize = if (isDesktop) desktopSpec.compactArtSizeDp.dp else 66.dp

        Column(
            modifier = Modifier
                .widthIn(max = if (isDesktop) desktopSpec.maxContentWidthDp.dp else if (isLandscape) 940.dp else OpenDeckMetrics.maxContentWidth)
                .then(if (isDesktop) Modifier.heightIn(max = desktopSpec.maxDeckHeightDp.dp) else Modifier)
                .fillMaxSize()
                .padding(
                    horizontal = if (isDesktop) desktopSpec.outerHorizontalPaddingDp.dp else OpenDeckMetrics.pageMargin,
                    vertical = if (isDesktop) desktopSpec.outerVerticalPaddingDp.dp else 6.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (isDesktop) 10.dp else 8.dp),
        ) {
            DeckHeaderBar(
                skin = skin,
                fonts = fonts,
                liked = likeStatus == LikeStatus.LIKE,
                showLike = true,
                onToggleLike = onToggleLike,
                onAppearanceTap = onOpenAppearance,
                onMenuTap = onOpenMenu,
                onCollapse = onCollapse,
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(if (isDesktop) desktopSpec.columnGapDp.dp else 12.dp),
                    ) {
                        FloppyCrtMonitor(
                            skin = skin,
                            fonts = fonts,
                            song = song,
                            resolvedArt = resolvedArt,
                            isPlaying = isPlaying,
                            controlsLocked = controlsLocked,
                            position = position,
                            durationMs = durationMs,
                            queue = queue,
                            queueIndex = queueIndex,
                            sourceChipLabel = sourceChipLabel,
                            nextLabel = nextLabel,
                            phosphor = phosphor,
                            crtBg = crtBg,
                            showRemaining = showRemaining,
                            onToggleRemaining = { showRemaining = !showRemaining },
                            onToggleCase = { showCase = !showCase },
                            onOpenLyrics = onOpenLyrics,
                            onOpenOutput = onOpenOutput,
                            onOpenQueue = onOpenQueue,
                            onOpenAppearance = onOpenAppearance,
                            onSeekFraction = onSeekFraction,
                            artSize = crtArtSize,
                            isDesktopWide = isDesktop && desktopSpec.tier != DesktopPlayerTier.COMPACT,
                            modifier = Modifier.weight(1.1f).fillMaxHeight(),
                        )
                        Column(
                            modifier = Modifier.weight(0.95f).fillMaxHeight(),
                            verticalArrangement = if (isDesktop) Arrangement.spacedBy(14.dp, Alignment.CenterVertically) else Arrangement.spacedBy(8.dp),
                        ) {
                            FloppyDriveAndBadgeRow(
                                skin = skin,
                                fonts = fonts,
                                song = song,
                                isPlaying = isPlaying,
                                bassPulse = motion.bassPulse,
                                phosphor = phosphor,
                                onToggleCase = { showCase = !showCase },
                                onOpenQueue = onOpenQueue,
                                modifier = if (isDesktop) {
                                    Modifier.heightIn(min = 132.dp, max = 168.dp).fillMaxWidth()
                                } else {
                                    Modifier.weight(1f).fillMaxWidth()
                                },
                            )
                            FloppyKeyboardTray(
                                skin = skin,
                                fonts = fonts,
                                isPlaying = isPlaying,
                                hasPrevious = hasPrevious,
                                hasNext = hasNext,
                                controlsLocked = controlsLocked,
                                position = position,
                                durationMs = durationMs,
                                volumeLevel = volumeLevel,
                                onPlayPause = onPlayPause,
                                onNext = onNext,
                                onPrevious = onPrevious,
                                onSeek = onSeek,
                                onVolumeChange = onVolumeChange,
                                onVolumeChangeFinished = onVolumeChangeFinished,
                                onOpenLyrics = onOpenLyrics,
                                onOpenAppearance = onOpenAppearance,
                                onOpenMenu = onOpenMenu,
                                onOpenQueue = onOpenQueue,
                                onScanningChanged = { isScanning = it },
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FloppyCrtMonitor(
                            skin = skin,
                            fonts = fonts,
                            song = song,
                            resolvedArt = resolvedArt,
                            isPlaying = isPlaying,
                            controlsLocked = controlsLocked,
                            position = position,
                            durationMs = durationMs,
                            queue = queue,
                            queueIndex = queueIndex,
                            sourceChipLabel = sourceChipLabel,
                            nextLabel = nextLabel,
                            phosphor = phosphor,
                            crtBg = crtBg,
                            showRemaining = showRemaining,
                            onToggleRemaining = { showRemaining = !showRemaining },
                            onToggleCase = { showCase = !showCase },
                            onOpenLyrics = onOpenLyrics,
                            onOpenOutput = onOpenOutput,
                            onOpenQueue = onOpenQueue,
                            onOpenAppearance = onOpenAppearance,
                            onSeekFraction = onSeekFraction,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                        FloppyDriveAndBadgeRow(
                            skin = skin,
                            fonts = fonts,
                            song = song,
                            isPlaying = isPlaying,
                            bassPulse = motion.bassPulse,
                            phosphor = phosphor,
                            onToggleCase = { showCase = !showCase },
                            onOpenQueue = onOpenQueue,
                            modifier = Modifier.height(106.dp).fillMaxWidth(),
                        )
                        FloppyKeyboardTray(
                            skin = skin,
                            fonts = fonts,
                            isPlaying = isPlaying,
                            hasPrevious = hasPrevious,
                            hasNext = hasNext,
                            controlsLocked = controlsLocked,
                            position = position,
                            durationMs = durationMs,
                            volumeLevel = volumeLevel,
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            onSeek = onSeek,
                            onVolumeChange = onVolumeChange,
                            onVolumeChangeFinished = onVolumeChangeFinished,
                            onOpenLyrics = onOpenLyrics,
                            onOpenAppearance = onOpenAppearance,
                            onOpenMenu = onOpenMenu,
                            onOpenQueue = onOpenQueue,
                            onScanningChanged = { isScanning = it },
                        )
                    }
                }

                // Jewel Case flip overlay when toggled
                androidx.compose.animation.AnimatedVisibility(
                    visible = showCase,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(skin.colors.bayBg.toComposeColor())
                        .padding(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { showCase = false },
                                    onDoubleTap = { onOpenLyrics() },
                                )
                            },
                    ) {
                        CaseView(
                            skin = skin,
                            fonts = fonts,
                            song = song,
                            artworkUrl = resolvedArt,
                            durationMs = durationMs,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Text(
                            text = "DISK VIEW",
                            style = fonts.monoChip(size = 8.5.sp, color = Color.White, letterSpacing = 0.8.sp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .clickable(onClick = { showCase = false })
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloppyCrtMonitor(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    resolvedArt: String?,
    isPlaying: Boolean,
    controlsLocked: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    queue: List<Song>,
    queueIndex: Int,
    sourceChipLabel: String,
    nextLabel: String,
    phosphor: Color,
    crtBg: Color,
    showRemaining: Boolean,
    onToggleRemaining: () -> Unit,
    onToggleCase: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenOutput: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenAppearance: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    artSize: Dp = 66.dp,
    isDesktopWide: Boolean = false,
) {
    val context = LocalPlatformContext.current
    val panelBg = skin.colors.panelBg.toComposeColor()
    val bezelOuter = lerp(panelBg, Color.Black, 0.24f)
    val bezelInner = lerp(crtBg, Color.Black, 0.45f)

    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress = (position.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val leftTime = if (showRemaining && durationMs > 0L) {
        "-${formatDeckDuration((durationMs - position.positionMs).coerceAtLeast(0L))}"
    } else {
        formatDeckDuration(position.positionMs)
    }
    val rightTime = formatDeckDuration(durationMs)
    val trackCounter = if (queue.isNotEmpty() && queueIndex >= 0) {
        val idxStr = (queueIndex + 1).toString().padStart(2, '0')
        val totalStr = queue.size.toString().padStart(2, '0')
        "$idxStr/$totalStr"
    } else {
        "01/01"
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(lerp(bezelOuter, Color.White, 0.08f), bezelOuter)))
            .border(1.3.dp, Color.Black.copy(alpha = 0.26f), RoundedCornerShape(16.dp))
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(bezelInner)
                .border(1.4.dp, phosphor.copy(alpha = 0.32f), RoundedCornerShape(10.dp)),
        ) {
            // CRT phosphor background + crisp horizontal scanlines
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(lerp(crtBg, phosphor, 0.09f), crtBg),
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        radius = size.maxDimension * 0.72f,
                    ),
                )
                val step = 3.2.dp.toPx()
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.20f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                    y += step
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                // Top DOS Prompt Row: [A:\>] + [OUTPUT] + [TRACK COUNTER]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "A:\\>",
                            style = fonts.monoChip(size = 11.sp, color = phosphor, letterSpacing = 0.5.sp),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(phosphor.copy(alpha = 0.14f))
                                .border(0.9.dp, phosphor.copy(alpha = 0.48f), RoundedCornerShape(4.dp))
                                .clickable(onClick = onOpenOutput)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .semantics { contentDescription = "Audio output $sourceChipLabel" },
                        ) {
                            Text(
                                text = sourceChipLabel,
                                maxLines = 1,
                                style = fonts.monoChip(size = 9.sp, color = phosphor, letterSpacing = 0.7.sp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(phosphor.copy(alpha = 0.14f))
                                .border(0.9.dp, phosphor.copy(alpha = 0.48f), RoundedCornerShape(4.dp))
                                .clickable(onClick = onOpenLyrics)
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "LYRICS",
                                style = fonts.monoChip(size = 9.sp, color = phosphor, letterSpacing = 0.7.sp),
                            )
                        }
                        Text(
                            text = trackCounter,
                            style = fonts.monoChip(size = 10.5.sp, color = phosphor.copy(alpha = 0.9f), letterSpacing = 0.5.sp),
                        )
                    }
                }

                // Cover + Title / Artist / Status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(onToggleCase, onOpenLyrics) {
                            detectTapGestures(
                                onTap = { onToggleCase() },
                                onDoubleTap = { onOpenLyrics() },
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(artSize)
                            .border(1.3.dp, phosphor.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
                            .clip(RoundedCornerShape(3.dp))
                            .background(crtBg)
                            .semantics { contentDescription = "Album art. Tap for case view, double-tap for lyrics." },
                    ) {
                        if (!resolvedArt.isNullOrBlank()) {
                            AsyncImage(
                                model = playerCoverRequest(context, resolvedArt).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(color = phosphor.copy(alpha = 0.14f))
                            val step = 4.dp.toPx()
                            var x = step
                            while (x < size.width) {
                                drawLine(Color.Black.copy(alpha = 0.24f), Offset(x, 0f), Offset(x, size.height), 0.7.dp.toPx())
                                x += step
                            }
                            var y = step
                            while (y < size.height) {
                                drawLine(Color.Black.copy(alpha = 0.24f), Offset(0f, y), Offset(size.width, y), 0.7.dp.toPx())
                                y += step
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (isDesktopWide) 4.dp else 2.dp)) {
                        Text(
                            text = song.title.ifBlank { "Untitled Track" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.monoChip(size = if (isDesktopWide) 18.sp else 15.5.sp, color = phosphor, letterSpacing = 0.2.sp),
                        )
                        Text(
                            text = song.artist.ifBlank { "Unknown Artist" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.monoChip(size = if (isDesktopWide) 12.5.sp else 11.sp, color = phosphor.copy(alpha = 0.85f), letterSpacing = 0.3.sp),
                        )
                        Text(
                            text = if (isPlaying) "\u25B6 READING SECTOR  320KBPS" else "\u275A\u275A DRIVE IDLE",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.monoChip(size = if (isDesktopWide) 10.sp else 9.5.sp, color = phosphor.copy(alpha = 0.92f), letterSpacing = 0.7.sp),
                        )
                    }
                }

                // Segmented CRT block seek bar
                CrtSegmentedProgressBar(
                    progress = progress,
                    phosphor = phosphor,
                    enabled = !controlsLocked && durationMs > 0L,
                    onSeekFraction = onSeekFraction,
                )

                // Elapsed & Duration row (tap toggles remaining, long press opens Appearance)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(onToggleRemaining, onOpenAppearance) {
                            detectTapGestures(
                                onTap = { onToggleRemaining() },
                                onLongPress = { onOpenAppearance() },
                            )
                        }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = leftTime,
                        style = fonts.monoChip(size = 11.sp, color = phosphor, letterSpacing = 0.5.sp),
                    )
                    Text(
                        text = rightTime,
                        style = fonts.monoChip(size = 11.sp, color = phosphor.copy(alpha = 0.85f), letterSpacing = 0.5.sp),
                    )
                }

                // Compact DOS track queue list inside remaining CRT space
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.22f))
                        .border(0.8.dp, phosphor.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                        .clickable(onClick = onOpenQueue)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    val maxRows = if (isDesktopWide) 6 else 4
                    val visibleQueue = remember(queue, queueIndex, song, maxRows) {
                        if (queue.isEmpty()) {
                            listOf(song)
                        } else {
                            val start = (queueIndex.coerceAtLeast(0) - 1).coerceAtLeast(0)
                            val end = (start + maxRows).coerceAtMost(queue.size)
                            queue.subList(start, end)
                        }
                    }
                    val startOffset = remember(queue, queueIndex) {
                        if (queue.isEmpty()) 0 else (queueIndex.coerceAtLeast(0) - 1).coerceAtLeast(0)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(if (isDesktopWide) 6.dp else 4.dp)) {
                        visibleQueue.forEachIndexed { relIdx, item ->
                            val absIdx = startOffset + relIdx
                            val isActive = if (queue.isEmpty()) true else absIdx == queueIndex
                            val prefix = if (isActive) ">" else " "
                            val trackNum = (absIdx + 1).toString().padStart(2, '0')
                            Text(
                                text = "$prefix $trackNum. ${item.title} \u2014 ${item.artist}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = fonts.monoChip(
                                    size = if (isDesktopWide) 11.sp else 10.sp,
                                    color = if (isActive) phosphor else phosphor.copy(alpha = 0.65f),
                                    letterSpacing = 0.3.sp,
                                ),
                            )
                        }
                    }
                }

                // Footer NEXT► bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenQueue),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "NEXT\u25BA ",
                        style = fonts.monoChip(size = 9.5.sp, color = phosphor.copy(alpha = 0.8f), letterSpacing = 0.4.sp),
                    )
                    Text(
                        text = nextLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = fonts.monoChip(size = 9.5.sp, color = phosphor.copy(alpha = 0.92f), letterSpacing = 0.2.sp),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CrtSegmentedProgressBar(
    progress: Float,
    phosphor: Color,
    enabled: Boolean,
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
            .semantics { contentDescription = "CRT segmented seek bar, ${(progress * 100f).toInt()} percent" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
            drawRoundRect(
                color = phosphor.copy(alpha = 0.52f),
                cornerRadius = CornerRadius(2.dp.toPx()),
                style = Stroke(width = 1.1.dp.toPx()),
            )
            val blocks = 28
            val gap = 2.dp.toPx()
            val innerW = size.width - 4.dp.toPx()
            val blockW = ((innerW - gap * (blocks - 1)) / blocks).coerceAtLeast(2f)
            val activeCount = (progress.coerceIn(0f, 1f) * blocks).toInt()
            for (i in 0 until blocks) {
                val x = 2.dp.toPx() + i * (blockW + gap)
                if (x + blockW > size.width - 1.5.dp.toPx()) break
                drawRect(
                    color = if (i < activeCount) phosphor else phosphor.copy(alpha = 0.22f),
                    topLeft = Offset(x, 2.5.dp.toPx()),
                    size = Size(blockW, size.height - 5.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun FloppyDriveAndBadgeRow(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    isPlaying: Boolean,
    bassPulse: Float,
    phosphor: Color,
    onToggleCase: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val panelBg = skin.colors.panelBg.toComposeColor()
    val accent = skin.colors.accent.toComposeColor()
    val stripeColor = skin.colors.labelStripe.toComposeColor()
    val stripColor = skin.colors.labelStrip.toComposeColor()
    val primaryInk = skin.statusPrimaryInk.toComposeColor()
    val wordmarkInk = skin.wordmarkInk.toComposeColor()

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(lerp(panelBg, skin.colors.bayBg.toComposeColor(), 0.35f))
            .border(1.1.dp, Color.Black.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 3.5" Diskette Drive Slot
        Box(
            modifier = Modifier
                .weight(1.45f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(lerp(panelBg, Color.Black, 0.14f))
                .border(1.dp, Color.Black.copy(alpha = 0.26f), RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleCase)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .semantics { contentDescription = "3.5 inch floppy drive bay. Tap to inspect album case." },
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "3.5\" FD 1.44MB",
                        style = fonts.monoChip(size = 8.5.sp, color = primaryInk.copy(alpha = 0.72f), letterSpacing = 0.7.sp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Drive activity LED
                        val ledColor = if (isPlaying) {
                            lerp(phosphor.copy(alpha = 0.55f), phosphor, bassPulse.coerceIn(0f, 1f))
                        } else {
                            Color.Black.copy(alpha = 0.4f)
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ledColor)
                                .border(0.8.dp, Color.Black.copy(alpha = 0.4f), CircleShape),
                        )
                        // EJECT button -> Queue
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(lerp(panelBg, Color.Black, 0.22f))
                                .border(0.9.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                                .clickable(onClick = onOpenQueue)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .semantics { contentDescription = "Eject floppy to open queue" },
                        ) {
                            Text(
                                text = "EJECT",
                                style = fonts.monoChip(size = 8.sp, color = primaryInk, letterSpacing = 0.6.sp),
                            )
                        }
                    }
                }

                // Inserted diskette bezel & silver sliding shutter bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF191B1E))
                        .border(1.dp, Color.Black.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Magnetic slit + protruding label card
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Mini stainless disk shutter preview
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFB8BDC4), Color(0xFFE6E9EE), Color(0xFF9EA4AC)),
                                    ),
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 4.dp)
                                    .width(7.dp)
                                    .height(14.dp)
                                    .background(Color(0xFF232528)),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(skin.colors.labelBg.toComposeColor())
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = "${song.title}.MOD",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = fonts.monoChip(
                                    size = 8.5.sp,
                                    color = DeckColorContrast.contrastInkFor(skin.colors.labelBg).toComposeColor(),
                                    letterSpacing = 0.4.sp,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Right side: Retro wordmark + 3 horizontal color stripes
        Column(
            modifier = Modifier.weight(0.75f).fillMaxHeight(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "openchord",
                    maxLines = 1,
                    style = fonts.wordmarkStyle(color = primaryInk, fontSize = 18.sp, letterSpacing = (-0.7).sp),
                )
                Text(
                    text = "+",
                    style = fonts.wordmarkStyle(color = wordmarkInk, fontSize = 12.sp, letterSpacing = 0.sp),
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(1.dp)).background(accent))
            Spacer(modifier = Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(1.dp)).background(stripeColor))
            Spacer(modifier = Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(1.dp)).background(stripColor))
        }
    }
}

@Composable
private fun FloppyKeyboardTray(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    controlsLocked: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    volumeLevel: Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenQueue: () -> Unit,
    onScanningChanged: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(lerp(skin.colors.panelBg.toComposeColor(), skin.colors.bayBg.toComposeColor(), 0.32f))
            .border(1.1.dp, Color.Black.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Row 1: 6 tactile F-keys (>= 48dp touch height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FloppyFunctionKey(skin, fonts, "F1", "LYRICS", onClick = onOpenLyrics, modifier = Modifier.weight(1f))
            FloppyFunctionKey(skin, fonts, "F2", "THEME", onClick = onOpenAppearance, modifier = Modifier.weight(1f))
            FloppyFunctionKey(skin, fonts, "F3", "MENU", onClick = onOpenMenu, modifier = Modifier.weight(1f))
            FloppyFunctionKey(
                skin = skin,
                fonts = fonts,
                fCode = "F4",
                label = "VOL-",
                onClick = {
                    onVolumeChange((volumeLevel - 0.1f).coerceIn(0f, 1f))
                    onVolumeChangeFinished()
                },
                modifier = Modifier.weight(1f),
            )
            FloppyFunctionKey(
                skin = skin,
                fonts = fonts,
                fCode = "F5",
                label = "VOL+",
                onClick = {
                    onVolumeChange((volumeLevel + 0.1f).coerceIn(0f, 1f))
                    onVolumeChangeFinished()
                },
                modifier = Modifier.weight(1f),
            )
            FloppyFunctionKey(
                skin = skin,
                fonts = fonts,
                fCode = "F6",
                label = "QUEUE",
                isDarkCap = true,
                onClick = onOpenQueue,
                modifier = Modifier.weight(1f),
            )
        }

        // Row 2: 3 sculpted mechanical transport keys
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            FloppyTransportKey(
                skin = skin,
                glyph = TransportKeyType.REW,
                label = "Previous track, hold to rewind",
                isAccent = false,
                enabled = !controlsLocked && (hasPrevious || position.positionMs > 0L),
                onTap = onPrevious,
                onHoldStep = {
                    val target = (position.positionMs - 5_000L).coerceAtLeast(0L)
                    onSeek(target)
                },
                onScanningChanged = onScanningChanged,
                modifier = Modifier.weight(2f).fillMaxHeight(),
            )
            FloppyTransportKey(
                skin = skin,
                glyph = if (isPlaying) TransportKeyType.PAUSE else TransportKeyType.PLAY,
                label = if (isPlaying) "Pause" else "Play",
                isAccent = true,
                enabled = !controlsLocked,
                onTap = onPlayPause,
                modifier = Modifier.weight(4f).fillMaxHeight(),
            )
            FloppyTransportKey(
                skin = skin,
                glyph = TransportKeyType.FF,
                label = "Next track, hold to fast forward",
                isAccent = false,
                enabled = !controlsLocked && hasNext,
                onTap = onNext,
                onHoldStep = {
                    val cap = if (durationMs > 0L) durationMs else position.positionMs + 5_000L
                    val target = (position.positionMs + 5_000L).coerceAtMost(cap)
                    onSeek(target)
                },
                onScanningChanged = onScanningChanged,
                modifier = Modifier.weight(2f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun FloppyFunctionKey(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    fCode: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDarkCap: Boolean = false,
) {
    var pressed by remember { mutableStateOf(false) }
    val topColor = if (isDarkCap) skin.colors.shellBg.toComposeColor() else skin.colors.keyTop.toComposeColor()
    val botColor = if (isDarkCap) lerp(skin.colors.shellBg.toComposeColor(), Color.Black, 0.35f) else skin.colors.keyBottom.toComposeColor()
    val edgeColor = if (isDarkCap) lerp(skin.colors.shellBg.toComposeColor(), Color.Black, 0.65f) else skin.colors.keyEdge.toComposeColor()
    val fg = DeckColorContrast.contrastInkFor(topColor.toArgbHexColor().toInt()).toComposeColor()
    val currentClick by rememberUpdatedState(onClick)

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(edgeColor)
            .padding(bottom = if (pressed) 1.dp else 3.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    val up = waitForUpOrCancellation()
                    pressed = false
                    if (up != null) currentClick()
                }
            }
            .semantics(mergeDescendants = true) { contentDescription = "$fCode $label" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = if (pressed) 1.5.dp.toPx() else 0f }
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(listOf(topColor, botColor)))
                .border(0.8.dp, fg.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = fCode,
                maxLines = 1,
                style = fonts.monoChip(size = 7.5.sp, color = fg.copy(alpha = 0.72f), letterSpacing = 0.2.sp),
            )
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                style = fonts.monoChip(size = 8.5.sp, color = fg, letterSpacing = 0.2.sp),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun FloppyTransportKey(
    skin: DeckSkin,
    glyph: TransportKeyType,
    label: String,
    isAccent: Boolean,
    enabled: Boolean,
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

    val topColor = if (isAccent) skin.accentPillTop.toComposeColor() else skin.colors.keyTop.toComposeColor()
    val botColor = if (isAccent) skin.accentPillBottom.toComposeColor() else skin.colors.keyBottom.toComposeColor()
    val edgeColor = if (isAccent) lerp(skin.colors.accentDeep.toComposeColor(), Color.Black, 0.45f) else skin.colors.keyEdge.toComposeColor()
    val ink = (if (isAccent) skin.accentPillInk else skin.keyInk).toComposeColor()

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(edgeColor)
            .padding(bottom = if (pressed) 1.dp else 4.dp)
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = if (pressed) 2.dp.toPx() else 0f }
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.verticalGradient(listOf(topColor, botColor)))
                .border(0.9.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(22.dp, 14.dp)) {
                val w = size.width
                val h = size.height
                when (glyph) {
                    TransportKeyType.REW -> {
                        drawPath(Path().apply { moveTo(w * 0.50f, 1f); lineTo(w * 0.50f, h - 1f); lineTo(w * 0.08f, h * 0.5f); close() }, ink)
                        drawPath(Path().apply { moveTo(w * 0.92f, 1f); lineTo(w * 0.92f, h - 1f); lineTo(w * 0.50f, h * 0.5f); close() }, ink)
                    }
                    TransportKeyType.FF -> {
                        drawPath(Path().apply { moveTo(w * 0.08f, 1f); lineTo(w * 0.08f, h - 1f); lineTo(w * 0.50f, h * 0.5f); close() }, ink)
                        drawPath(Path().apply { moveTo(w * 0.50f, 1f); lineTo(w * 0.50f, h - 1f); lineTo(w * 0.92f, h * 0.5f); close() }, ink)
                    }
                    TransportKeyType.PLAY -> {
                        drawPath(Path().apply { moveTo(w * 0.25f, 1f); lineTo(w * 0.25f, h - 1f); lineTo(w * 0.78f, h * 0.5f); close() }, ink)
                    }
                    TransportKeyType.PAUSE -> {
                        drawRoundRect(ink, Offset(w * 0.22f, 1.5f), Size(w * 0.18f, h - 3f), CornerRadius(2f))
                        drawRoundRect(ink, Offset(w * 0.60f, 1.5f), Size(w * 0.18f, h - 3f), CornerRadius(2f))
                    }
                    else -> Unit
                }
            }
        }
    }
}

private fun Color.toArgbHexColor(): Long {
    val a = ((alpha * 255f).toInt().coerceIn(0, 255)).toLong()
    val r = ((red * 255f).toInt().coerceIn(0, 255)).toLong()
    val g = ((green * 255f).toInt().coerceIn(0, 255)).toLong()
    val b = ((blue * 255f).toInt().coerceIn(0, 255)).toLong()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
