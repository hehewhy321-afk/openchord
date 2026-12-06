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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.player.fitAspectBox
import com.music.bitchord.ui.player.playerCoverRequest
import com.music.bitchord.ui.theme.stableStatusBarInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Port of OpenDeck's HiFi Rack (`MD-900`) layout: brushed champagne/titanium modular stereo stack
 * with vacuum fluorescent display (16-band spectrum + dual 18-segment L/R peak meters + 7-seg clock),
 * illuminated slot-loading MiniDisc cartridge bay (with 3D CaseView overlay), 6 flush brushed keys,
 * linear position scrubber, and machined 11-step volume fader.
 */
@Composable
internal fun HiFiRackLayout(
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
    val resolvedArt = remoteArtUrl?.takeIf { it.isNotBlank() } ?: song.thumbnailUrl
    val nextSong = queue.getOrNull(queueIndex + 1)
    val nextLabel = nextSong?.let { "${it.title} \u2014 ${it.artist}" } ?: "End of queue"
    val sourceChipLabel = remember(activeOutputName, outputFormat.bitPerfect, song.sourceQuality) {
        activeOutputName?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: (if (outputFormat.bitPerfect) "BIT-PERF" else null)
            ?: song.sourceQuality?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: "SPEAKER"
    }

    val isDesktop = LocalIsDesktopLayout.current
    Box(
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
        // Horizontal brushed metallic chassis hairline grain across entire rack
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grainColor = skin.statusPrimaryInk.toComposeColor().copy(alpha = 0.025f)
            val step = 5.dp.toPx()
            var y = 3.dp.toPx()
            while (y < size.height) {
                drawLine(grainColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = if (isDesktop) Alignment.Center else Alignment.TopCenter) {
            val rootMaxHeight = maxHeight
            val isLandscape = maxWidth > rootMaxHeight && maxWidth >= 560.dp
            val desktopSpec = remember(maxWidth, rootMaxHeight) {
                computeDesktopPlayerLayoutSpec(maxWidth.value, rootMaxHeight.value)
            }

            Column(
                modifier = Modifier
                    .widthIn(max = if (isDesktop) desktopSpec.maxContentWidthDp.dp else if (isLandscape) 940.dp else OpenDeckMetrics.maxContentWidth)
                    .then(if (isDesktop) Modifier.heightIn(max = desktopSpec.maxDeckHeightDp.dp) else Modifier)
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isDesktop) desktopSpec.outerHorizontalPaddingDp.dp else OpenDeckMetrics.pageMargin,
                        vertical = if (isDesktop) desktopSpec.outerVerticalPaddingDp.dp else 6.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isDesktop) 10.dp else 6.dp),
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

                RackChassisHairline()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(lerp(skin.colors.panelBg.toComposeColor(), Color.Black, 0.14f))
                            .border(0.9.dp, skin.colors.accent.toComposeColor().copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "MD-900  COMPONENT RACK",
                            style = fonts.monoChip(
                                size = 8.2.sp,
                                color = skin.panelLabelInk.toComposeColor(),
                                letterSpacing = 0.9.sp,
                            ),
                        )
                    }
                    Text(
                        text = nextLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = fonts.monoChip(
                            size = 8.8.sp,
                            color = skin.statusMutedInk.toComposeColor(),
                            letterSpacing = 0.2.sp,
                        ),
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .weight(1f, fill = false)
                            .clickable(onClick = onOpenQueue),
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1.25f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                VfdDisplayModule(
                                    skin = skin,
                                    fonts = fonts,
                                    song = song,
                                    sourceChipLabel = sourceChipLabel,
                                    isPlaying = isPlaying,
                                    position = position,
                                    durationMs = durationMs,
                                    showRemaining = showRemaining,
                                    motion = motion,
                                    onToggleRemaining = { showRemaining = !showRemaining },
                                    onOpenOutput = onOpenOutput,
                                    onOpenAppearance = onOpenAppearance,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                )
                                DeckPositionScrubberRule(
                                    skin = skin,
                                    position = position,
                                    durationMs = durationMs,
                                    enabled = !controlsLocked,
                                    onSeekFraction = onSeekFraction,
                                )
                                HiFiFlushTransportRow(
                                    skin = skin,
                                    fonts = fonts,
                                    isPlaying = isPlaying,
                                    hasPrevious = hasPrevious,
                                    hasNext = hasNext,
                                    controlsLocked = controlsLocked,
                                    position = position,
                                    durationMs = durationMs,
                                    onPlayPause = onPlayPause,
                                    onNext = onNext,
                                    onPrevious = onPrevious,
                                    onSeek = onSeek,
                                    onOpenQueue = onOpenQueue,
                                    onOpenLyrics = onOpenLyrics,
                                    onScanningChanged = { isScanning = it },
                                )
                                HiFiSteppedVolumeFader(
                                    skin = skin,
                                    fonts = fonts,
                                    volumeLevel = volumeLevel,
                                    onVolumeChange = onVolumeChange,
                                    onVolumeChangeFinished = onVolumeChangeFinished,
                                )
                            }
                            MiniDiscSlotBay(
                                skin = skin,
                                fonts = fonts,
                                song = song,
                                resolvedArt = resolvedArt,
                                reelAngleRad = { motion.reelAngleRad },
                                onToggleCase = { showCase = !showCase },
                                onOpenLyrics = onOpenLyrics,
                                modifier = Modifier.weight(0.85f).fillMaxHeight(),
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            VfdDisplayModule(
                                skin = skin,
                                fonts = fonts,
                                song = song,
                                sourceChipLabel = sourceChipLabel,
                                isPlaying = isPlaying,
                                position = position,
                                durationMs = durationMs,
                                showRemaining = showRemaining,
                                motion = motion,
                                onToggleRemaining = { showRemaining = !showRemaining },
                                onOpenOutput = onOpenOutput,
                                onOpenAppearance = onOpenAppearance,
                                modifier = Modifier.weight(0.95f).fillMaxWidth(),
                            )
                            RackChassisHairline()
                            MiniDiscSlotBay(
                                skin = skin,
                                fonts = fonts,
                                song = song,
                                resolvedArt = resolvedArt,
                                reelAngleRad = { motion.reelAngleRad },
                                onToggleCase = { showCase = !showCase },
                                onOpenLyrics = onOpenLyrics,
                                modifier = Modifier.weight(1.1f).fillMaxWidth(),
                            )
                            RackChassisHairline()
                            DeckPositionScrubberRule(
                                skin = skin,
                                position = position,
                                durationMs = durationMs,
                                enabled = !controlsLocked,
                                onSeekFraction = onSeekFraction,
                            )
                            HiFiFlushTransportRow(
                                skin = skin,
                                fonts = fonts,
                                isPlaying = isPlaying,
                                hasPrevious = hasPrevious,
                                hasNext = hasNext,
                                controlsLocked = controlsLocked,
                                position = position,
                                durationMs = durationMs,
                                onPlayPause = onPlayPause,
                                onNext = onNext,
                                onPrevious = onPrevious,
                                onSeek = onSeek,
                                onOpenQueue = onOpenQueue,
                                onOpenLyrics = onOpenLyrics,
                                onScanningChanged = { isScanning = it },
                            )
                            HiFiSteppedVolumeFader(
                                skin = skin,
                                fonts = fonts,
                                volumeLevel = volumeLevel,
                                onVolumeChange = onVolumeChange,
                                onVolumeChangeFinished = onVolumeChangeFinished,
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showCase,
                        enter = fadeIn(tween(220)),
                        exit = fadeOut(tween(180)),
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.56f))
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { showCase = false },
                                    onDoubleTap = { onOpenLyrics() },
                                )
                            }
                            .padding(16.dp),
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
    }
}

@Composable
private fun RackChassisHairline() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.Black.copy(alpha = 0.32f)))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
    }
}

@Composable
private fun VfdDisplayModule(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    sourceChipLabel: String,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    showRemaining: Boolean,
    motion: OpenDeckMotionState,
    onToggleRemaining: () -> Unit,
    onOpenOutput: () -> Unit,
    onOpenAppearance: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vfdBg = skin.colors.segBg.toComposeColor()
    val vfdFg = skin.colors.segActive.toComposeColor()
    val vuRed = skin.colors.vuRed.toComposeColor()
    val timeText = if (showRemaining && durationMs > 0L) {
        "-${formatDeckDuration((durationMs - position.positionMs).coerceAtLeast(0L))}"
    } else {
        formatDeckDuration(position.positionMs)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(vfdBg)
            .border(2.dp, skin.colors.keyEdge.toComposeColor(), RoundedCornerShape(8.dp)),
    ) {
        // Subtle front VFD glass reflection sheen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.06f), Color.Transparent),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Top VFD strip: Output indicator chip + Spinning MD disc icon + Big 7-seg clock
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .border(0.9.dp, vfdFg.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                        .clickable(onClick = onOpenOutput)
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .semantics { contentDescription = "Audio output $sourceChipLabel" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) Color(0xFF2FE578) else Color(0xFFF5B832)),
                    )
                    Text(
                        text = sourceChipLabel,
                        maxLines = 1,
                        style = fonts.monoChip(size = 8.sp, color = vfdFg, letterSpacing = 0.6.sp),
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Spinning MiniDisc optical VFD indicator
                Canvas(modifier = Modifier.size(22.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val r = size.width * 0.44f
                    drawCircle(vfdFg.copy(alpha = 0.85f), radius = r, center = center, style = Stroke(1.3.dp.toPx()))
                    drawCircle(vfdFg, radius = r * 0.28f, center = center, style = Stroke(1.2.dp.toPx()))
                    val deg = motion.reelAngleRad * 180f / PI.toFloat()
                    rotate(degrees = deg, pivot = center) {
                        val arcColor = if (isPlaying) vfdFg else vfdFg.copy(alpha = 0.35f)
                        val arcRect = Rect(center.x - r * 0.64f, center.y - r * 0.64f, center.x + r * 0.64f, center.y + r * 0.64f)
                        for (i in 0 until 4) {
                            drawArc(
                                color = arcColor,
                                startAngle = i * 90f,
                                sweepAngle = 45f,
                                useCenter = false,
                                topLeft = arcRect.topLeft,
                                size = arcRect.size,
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Glowing VFD 7-segment clock with ghosted "88:88" segments behind
                Box(
                    modifier = Modifier
                        .pointerInput(onToggleRemaining, onOpenAppearance) {
                            detectTapGestures(
                                onTap = { onToggleRemaining() },
                                onLongPress = { onOpenAppearance() },
                            )
                        }
                        .semantics { contentDescription = "Time $timeText. Tap to toggle elapsed or remaining." },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = "88:88",
                        maxLines = 1,
                        style = fonts.sevenSeg(size = 22.sp, color = vfdFg.copy(alpha = 0.14f)),
                    )
                    Text(
                        text = timeText,
                        maxLines = 1,
                        style = fonts.sevenSeg(size = 22.sp, color = vfdFg),
                    )
                }
            }

            // Track title & artist
            Text(
                text = song.title.ifBlank { "Untitled Track" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.monoChip(size = 12.5.sp, color = vfdFg, letterSpacing = 0.3.sp),
            )
            Text(
                text = song.artist.ifBlank { "Unknown Artist" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.monoChip(size = 10.sp, color = vfdFg.copy(alpha = 0.78f), letterSpacing = 0.2.sp),
            )

            // Glowing 16-column VFD spectrum + Dual L/R 18-segment horizontal peak meters
            Canvas(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val specH = size.height * 0.58f
                val meterTop = specH + 5.dp.toPx()
                val meterH = (size.height - meterTop).coerceAtLeast(8.dp.toPx())

                val cols = 16
                val rows = 5
                val colW = size.width / cols
                val barW = (colW - 2.5.dp.toPx()).coerceAtLeast(2f)
                val gapY = 1.5.dp.toPx()
                val segH = ((specH - (rows - 1) * gapY) / rows).coerceIn(1.5.dp.toPx(), 10.dp.toPx())
                val l = motion.leftLevel
                val r = motion.rightLevel
                val bp = motion.bassPulse
                val t = motion.reelAngleRad * 0.45f

                for (c in 0 until cols) {
                    val base = if (c < 8) l else r
                    val wave = if (isPlaying) 0.5f + 0.5f * sin(t * (2.2f + c * 0.7f) + c * 0.7f) else 0f
                    val valNorm = if (isPlaying) {
                        (base * 0.68f + bp * 0.20f + wave * 0.32f).coerceIn(0.08f, 1f)
                    } else {
                        0.06f
                    }
                    val lit = (valNorm * rows).toInt().coerceIn(0, rows)
                    for (row in 0 until rows) {
                        val y = specH - (row + 1) * segH - row * gapY
                        val active = row < lit
                        val colColor = if (row == rows - 1) vuRed else vfdFg
                        drawRect(
                            color = if (active) colColor else vfdFg.copy(alpha = 0.12f),
                            topLeft = Offset(c * colW + 1.25.dp.toPx(), y),
                            size = Size(barW, segH),
                        )
                    }
                }

                // Dual L / R horizontal dB peak meters
                val barGap = 3.dp.toPx()
                val rowH = ((meterH - barGap) / 2f).coerceAtLeast(3.dp.toPx())
                val segs = 18
                val barStart = 12.dp.toPx()
                val segGap = 1.5.dp.toPx()
                val segW = ((size.width - barStart - (segs - 1) * segGap) / segs).coerceAtLeast(2f)

                listOf(l to meterTop, r to (meterTop + rowH + barGap)).forEachIndexed { idx, (lvl, yPos) ->
                    // Tiny L/R block tag
                    drawRect(
                        color = vfdFg.copy(alpha = 0.85f),
                        topLeft = Offset(0f, yPos + 1f),
                        size = Size(6.dp.toPx(), (rowH - 2f).coerceAtLeast(2f)),
                    )
                    drawRect(
                        color = if (idx == 0) vfdFg else vuRed.copy(alpha = 0.8f),
                        topLeft = Offset(1.5.dp.toPx(), yPos + 2f),
                        size = Size(3.dp.toPx(), (rowH - 4f).coerceAtLeast(1f)),
                    )
                    val lit = (lvl.coerceIn(0f, 1f) * segs).toInt().coerceIn(0, segs)
                    for (s in 0 until segs) {
                        val cColor = if (s >= segs - 3) vuRed else vfdFg
                        drawRect(
                            color = if (s < lit) cColor else vfdFg.copy(alpha = 0.13f),
                            topLeft = Offset(barStart + s * (segW + segGap), yPos + 1f),
                            size = Size(segW, (rowH - 2f).coerceAtLeast(2f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniDiscSlotBay(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    resolvedArt: String?,
    reelAngleRad: () -> Float,
    onToggleCase: () -> Unit,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalPlatformContext.current
    val panelBg = skin.colors.panelBg.toComposeColor()
    val accent = skin.colors.accent.toComposeColor()

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(panelBg)
            .border(1.2.dp, Color.Black.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Illuminated slot-loading MiniDisc mouth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF0A0C0E))
                .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(5.dp)),
        )

        // Recessed bay housing the 74-min MiniDisc caddy
        val isDesktop = LocalIsDesktopLayout.current
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(skin.colors.bayBg.toComposeColor())
                .border(1.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .pointerInput(onToggleCase, onOpenLyrics) {
                    detectTapGestures(
                        onTap = { onToggleCase() },
                        onDoubleTap = { onOpenLyrics() },
                    )
                }
                .padding(8.dp)
                .semantics { contentDescription = "MiniDisc caddy for ${song.title}. Tap for case view, double-tap for lyrics." },
            contentAlignment = Alignment.Center,
        ) {
            val caddyModifier = if (isDesktop) {
                val (fittedW, fittedH) = fitAspectBox(maxWidth.value, maxHeight.value, 1.08f)
                Modifier.size(fittedW.dp, fittedH.dp)
            } else {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(1.08f, matchHeightConstraintsFirst = true)
            }
            Row(
                modifier = caddyModifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(skin.colors.shellBg.toComposeColor())
                    .border(1.1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp)),
            ) {
                // Left 3/4: Artwork / holographic MiniDisc surface
                Box(modifier = Modifier.weight(3f).fillMaxHeight()) {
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
                                brush = Brush.linearGradient(
                                    listOf(skin.colors.labelStrip.toComposeColor(), skin.colors.accentDeep.toComposeColor()),
                                ),
                            )
                            val discR = min(size.width, size.height) * 0.38f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            rotate(degrees = reelAngleRad() * 180f / PI.toFloat(), pivot = center) {
                                drawCircle(
                                    brush = Brush.sweepGradient(
                                        listOf(
                                            Color(0xFFDCE4EB),
                                            Color(0xFF8BECE0),
                                            Color(0xFFF0D49E),
                                            Color(0xFFBBD7F2),
                                            Color(0xFFDCE4EB),
                                        ),
                                        center = center,
                                    ),
                                    radius = discR,
                                    center = center,
                                )
                            }
                            drawCircle(skin.colors.shellBg.toComposeColor(), radius = discR * 0.30f, center = center)
                        }
                    }
                }

                // Right 1/4: Brushed metal sliding MD shutter
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFFD5DCE2), Color(0xFF9BA3AC), Color(0xFFC4CCD4)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "MD\n74",
                        style = fonts.monoChip(size = 8.sp, color = Color(0xFF23272D), letterSpacing = 0.8.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HiFiFlushTransportRow(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    controlsLocked: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onScanningChanged: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HiFiFlushKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.EJECT,
            label = "QUEUE",
            lit = false,
            litColor = skin.keyLitSurface.toComposeColor(),
            accentBadge = false,
            enabled = true,
            onTap = onOpenQueue,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        HiFiFlushKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.REW,
            label = "REW",
            lit = false,
            litColor = skin.keyLitSurface.toComposeColor(),
            accentBadge = false,
            enabled = !controlsLocked && (hasPrevious || position.positionMs > 0L),
            onTap = onPrevious,
            onHoldStep = {
                val target = (position.positionMs - 5_000L).coerceAtLeast(0L)
                onSeek(target)
            },
            onScanningChanged = onScanningChanged,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        HiFiFlushKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.PLAY,
            label = "PLAY",
            lit = isPlaying,
            litColor = skin.keyLitSurface.toComposeColor(),
            accentBadge = false,
            enabled = !controlsLocked,
            onTap = { if (!isPlaying) onPlayPause() },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        HiFiFlushKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.FF,
            label = "FF",
            lit = false,
            litColor = skin.keyLitSurface.toComposeColor(),
            accentBadge = false,
            enabled = !controlsLocked && hasNext,
            onTap = onNext,
            onHoldStep = {
                val cap = if (durationMs > 0L) durationMs else position.positionMs + 5_000L
                val target = (position.positionMs + 5_000L).coerceAtMost(cap)
                onSeek(target)
            },
            onScanningChanged = onScanningChanged,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        HiFiFlushKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.PAUSE,
            label = "PAUSE",
            lit = !isPlaying,
            litColor = Color(0xFFB36A0B),
            accentBadge = false,
            enabled = !controlsLocked,
            onTap = onPlayPause,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        HiFiFlushKey(
            skin = skin,
            fonts = fonts,
            glyph = null,
            label = "LYRICS",
            lit = false,
            litColor = skin.keyLitSurface.toComposeColor(),
            accentBadge = true,
            enabled = true,
            onTap = onOpenLyrics,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun HiFiFlushKey(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    glyph: TransportKeyType?,
    label: String,
    lit: Boolean,
    litColor: Color,
    accentBadge: Boolean,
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

    val top = when {
        accentBadge -> skin.accentPillTop.toComposeColor()
        lit -> litColor
        else -> skin.colors.keyTop.toComposeColor()
    }
    val bot = when {
        accentBadge -> skin.accentPillBottom.toComposeColor()
        lit -> lerp(top, Color.Black, 0.25f)
        else -> skin.colors.keyBottom.toComposeColor()
    }
    val ink = when {
        accentBadge -> skin.accentPillInk.toComposeColor()
        lit && litColor == Color(0xFFB36A0B) -> Color.White
        lit -> skin.keyLitInk.toComposeColor()
        else -> skin.keyInk.toComposeColor()
    }
    val borderColor = if (lit) skin.colors.keyLitEdge.toComposeColor() else skin.colors.keyEdge.toComposeColor()

    Box(
        modifier = modifier
            .graphicsLayer { translationY = if (pressed) 1.5.dp.toPx() else 0f }
            .clip(RoundedCornerShape(4.dp))
            .background(Brush.verticalGradient(listOf(top, bot)))
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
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
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (glyph != null) {
                Canvas(modifier = Modifier.size(14.dp, 11.dp)) {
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
                            drawPath(Path().apply { moveTo(w * 0.25f, 1f); lineTo(w * 0.25f, h - 1f); lineTo(w * 0.80f, h * 0.5f); close() }, ink)
                        }
                        TransportKeyType.PAUSE -> {
                            drawRoundRect(ink, Offset(w * 0.22f, 1.5f), Size(w * 0.18f, h - 3f), CornerRadius(1.5f))
                            drawRoundRect(ink, Offset(w * 0.60f, 1.5f), Size(w * 0.18f, h - 3f), CornerRadius(1.5f))
                        }
                        TransportKeyType.EJECT -> {
                            drawPath(Path().apply { moveTo(w * 0.15f, h * 0.58f); lineTo(w * 0.85f, h * 0.58f); lineTo(w * 0.50f, 1f); close() }, ink)
                            drawRoundRect(ink, Offset(w * 0.15f, h * 0.72f), Size(w * 0.70f, h * 0.20f), CornerRadius(1f))
                        }
                    }
                }
            }
            Text(
                text = label,
                maxLines = 1,
                style = fonts.monoChip(size = if (glyph == null) 8.sp else 7.4.sp, color = ink, letterSpacing = 0.5.sp),
            )
        }
    }
}

@Composable
private fun HiFiSteppedVolumeFader(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    volumeLevel: Float,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
) {
    val step = (volumeLevel * 10f).roundToInt().coerceIn(0, 10)
    var trackWidthPx by remember { mutableStateOf(0f) }
    val currentChange by rememberUpdatedState(onVolumeChange)
    val currentFinished by rememberUpdatedState(onVolumeChangeFinished)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(OpenDeckMetrics.minTouchTarget)
            .clip(RoundedCornerShape(8.dp))
            .background(skin.colors.panelBg.toComposeColor())
            .border(1.dp, Color.Black.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "VOL $step",
            maxLines = 1,
            style = fonts.monoChip(size = 9.2.sp, color = skin.panelLabelInk.toComposeColor(), letterSpacing = 0.6.sp),
            modifier = Modifier.width(46.dp),
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val pad = 10f
                        val usable = (trackWidthPx - pad * 2f).coerceAtLeast(20f)
                        val rel = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                        val snapped = (rel * 10f).roundToInt().coerceIn(0, 10) / 10f
                        currentChange(snapped)
                        currentFinished()
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { currentFinished() },
                        onDragCancel = { currentFinished() },
                    ) { change, _ ->
                        change.consume()
                        val pad = 10f
                        val usable = (trackWidthPx - pad * 2f).coerceAtLeast(20f)
                        val rel = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        val snapped = (rel * 10f).roundToInt().coerceIn(0, 10) / 10f
                        currentChange(snapped)
                    }
                }
                .semantics { contentDescription = "Stepped volume fader level $step of 10" },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height / 2f
                val pad = 10.dp.toPx()
                val usableW = (size.width - pad * 2f).coerceAtLeast(20f)
                val segActive = skin.colors.segActive.toComposeColor()
                val tickInk = skin.panelLabelInk.toComposeColor()

                drawRoundRect(
                    color = skin.colors.segBg.toComposeColor(),
                    topLeft = Offset(pad, cy - 3.dp.toPx()),
                    size = Size(usableW, 6.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )

                for (i in 0..10) {
                    val tx = pad + (i / 10f) * usableW
                    drawLine(
                        color = if (i <= step) segActive else tickInk.copy(alpha = 0.35f),
                        start = Offset(tx, cy - 9.dp.toPx()),
                        end = Offset(tx, cy - 5.dp.toPx()),
                        strokeWidth = 1.4.dp.toPx(),
                    )
                }

                val fillW = (step / 10f) * usableW
                if (fillW > 1f) {
                    drawRoundRect(
                        color = segActive,
                        topLeft = Offset(pad, cy - 2.dp.toPx()),
                        size = Size(fillW, 4.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }

                val capX = pad + fillW
                val capW = 16.dp.toPx()
                val capH = 22.dp.toPx()
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.32f),
                    topLeft = Offset(capX - capW / 2f, cy - capH / 2f + 1.5.dp.toPx()),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(lerp(skin.colors.keyTop.toComposeColor(), Color.White, 0.25f), skin.colors.keyBottom.toComposeColor()),
                    ),
                    topLeft = Offset(capX - capW / 2f, cy - capH / 2f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawLine(
                    color = segActive,
                    start = Offset(capX, cy - 6.dp.toPx()),
                    end = Offset(capX, cy + 6.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx(),
                )
            }
        }
    }
}
