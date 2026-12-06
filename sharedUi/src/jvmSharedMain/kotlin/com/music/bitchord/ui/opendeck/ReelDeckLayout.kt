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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.appearance.DeckColorContrast
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.theme.stableStatusBarInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Port of OpenDeck's ReelDeck layout (`REEL-77`): studio open-reel 1/4" tape machine
 * featuring twin spinning 10.5" NAB aluminum reels, tape path through chrome tension guides,
 * moving pinch roller & 3-head bridge, brushed rack faceplate with corner hex screws,
 * tape label strip + 7-seg counter, twin analog VU bridge, 5 metallic rockers, and volume dial.
 */
@Composable
internal fun ReelDeckLayout(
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

    var isScanning by remember { mutableStateOf(false) }
    var showCase by rememberSaveable { mutableStateOf(false) }

    val motion = rememberOpenDeckMotionState(
        title = song.title,
        artist = song.artist,
        isPlaying = isPlaying,
        isScanning = isScanning,
        visible = motionVisible,
        reduceMotion = reduceMotion,
    )

    val pageBg = skin.colors.pageBg.toComposeColor()
    val panelBg = skin.colors.panelBg.toComposeColor()
    val bayBg = skin.colors.bayBg.toComposeColor()
    val resolvedArt = remoteArtUrl?.takeIf { it.isNotBlank() } ?: song.thumbnailUrl
    val nextSong = queue.getOrNull(queueIndex + 1)
    val nextLabel = nextSong?.let { "${it.title} \u2014 ${it.artist}" } ?: "End of queue"
    val sourceChipLabel = remember(activeOutputName, outputFormat.bitPerfect, song.sourceQuality) {
        activeOutputName?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: (if (outputFormat.bitPerfect) "BIT-PERF" else null)
            ?: song.sourceQuality?.trim()?.takeIf { it.isNotEmpty() }?.take(10)
            ?: "SPEAKER"
    }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress = (position.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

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
        val reelMaxRadius = if (isDesktop) desktopSpec.reelMaxRadiusDp.dp else 88.dp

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

            // Brushed Studio Rack Faceplate housing all REEL-77 hardware modules
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(panelBg)
                    .border(1.4.dp, bayBg.copy(alpha = 0.72f), RoundedCornerShape(14.dp)),
            ) {
                // Brushed horizontal grain & 4 corner hex socket screws
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val brushAlpha = if (skin.panelLabelInk == DeckAppearanceDefaults.DARK_INK_VALUE) 0.035f else 0.045f
                    val grainColor = skin.panelLabelInk.toComposeColor().copy(alpha = brushAlpha)
                    val stepY = 5.5.dp.toPx()
                    var y = 4f
                    while (y < size.height) {
                        drawLine(grainColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += stepY
                    }
                    drawRoundRect(
                        color = bayBg.copy(alpha = 0.45f),
                        topLeft = Offset(5.dp.toPx(), 5.dp.toPx()),
                        size = Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx()),
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                    val inset = 13.dp.toPx()
                    drawHexScrew(Offset(inset, inset))
                    drawHexScrew(Offset(size.width - inset, inset))
                    drawHexScrew(Offset(inset, size.height - inset))
                    drawHexScrew(Offset(size.width - inset, size.height - inset))
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1.1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OpenReelTransportBay(
                                    skin = skin,
                                    progress = progress,
                                    reelAngleRad = { motion.reelAngleRad },
                                    isPlaying = isPlaying,
                                    onToggleCase = { showCase = !showCase },
                                    onDoubleTapLyrics = onOpenLyrics,
                                    maxReelRadius = reelMaxRadius,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                )
                                ReelCenterTapeStrip(
                                    skin = skin,
                                    fonts = fonts,
                                    song = song,
                                    position = position,
                                    durationMs = durationMs,
                                    showTotalDuration = showTotalDuration,
                                    onToggleCase = { showCase = !showCase },
                                    onOpenLyrics = onOpenLyrics,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(0.95f).fillMaxHeight(),
                                verticalArrangement = if (isDesktop) Arrangement.spacedBy(14.dp, Alignment.CenterVertically) else Arrangement.SpaceBetween,
                            ) {
                                ReelVuBridge(
                                    skin = skin,
                                    fonts = fonts,
                                    leftLevel = { motion.leftLevel },
                                    rightLevel = { motion.rightLevel },
                                )
                                DeckPositionScrubberRule(
                                    skin = skin,
                                    position = position,
                                    durationMs = durationMs,
                                    enabled = !controlsLocked,
                                    onSeekFraction = onSeekFraction,
                                )
                                ReelStudioTransportRow(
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
                                    onScanningChanged = { isScanning = it },
                                )
                                ReelBottomRow(
                                    skin = skin,
                                    fonts = fonts,
                                    sourceChipLabel = sourceChipLabel,
                                    isPlaying = isPlaying,
                                    volumeLevel = volumeLevel,
                                    onOpenOutput = onOpenOutput,
                                    onOpenLyrics = onOpenLyrics,
                                    onVolumeChange = onVolumeChange,
                                    onVolumeChangeFinished = onVolumeChangeFinished,
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(lerp(panelBg, Color.Black, 0.14f))
                                        .border(1.dp, bayBg.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = "REEL-77  STEREO  7\u00BD IPS",
                                        style = fonts.monoChip(
                                            size = 8.5.sp,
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
                                        size = 9.sp,
                                        color = skin.panelLabelInk.toComposeColor().copy(alpha = 0.72f),
                                        letterSpacing = 0.3.sp,
                                    ),
                                    modifier = Modifier
                                        .padding(start = 10.dp)
                                        .weight(1f, fill = false)
                                        .clickable(onClick = onOpenQueue),
                                )
                            }

                            OpenReelTransportBay(
                                skin = skin,
                                progress = progress,
                                reelAngleRad = { motion.reelAngleRad },
                                isPlaying = isPlaying,
                                onToggleCase = { showCase = !showCase },
                                onDoubleTapLyrics = onOpenLyrics,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )

                            ReelCenterTapeStrip(
                                skin = skin,
                                fonts = fonts,
                                song = song,
                                position = position,
                                durationMs = durationMs,
                                showTotalDuration = showTotalDuration,
                                onToggleCase = { showCase = !showCase },
                                onOpenLyrics = onOpenLyrics,
                            )

                            ReelVuBridge(
                                skin = skin,
                                fonts = fonts,
                                leftLevel = { motion.leftLevel },
                                rightLevel = { motion.rightLevel },
                            )

                            DeckPositionScrubberRule(
                                skin = skin,
                                position = position,
                                durationMs = durationMs,
                                enabled = !controlsLocked,
                                onSeekFraction = onSeekFraction,
                            )

                            ReelStudioTransportRow(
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
                                onScanningChanged = { isScanning = it },
                            )

                            ReelBottomRow(
                                skin = skin,
                                fonts = fonts,
                                sourceChipLabel = sourceChipLabel,
                                isPlaying = isPlaying,
                                volumeLevel = volumeLevel,
                                onOpenOutput = onOpenOutput,
                                onOpenLyrics = onOpenLyrics,
                                onVolumeChange = onVolumeChange,
                                onVolumeChangeFinished = onVolumeChangeFinished,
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.56f))
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { showCase = false },
                                    onDoubleTap = { onOpenLyrics() },
                                )
                            }
                            .padding(14.dp),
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

private object DeckAppearanceDefaults {
    const val DARK_INK_VALUE: Int = 0xFF1E1B18.toInt()
}

@Composable
private fun OpenReelTransportBay(
    skin: DeckSkin,
    progress: Float,
    reelAngleRad: () -> Float,
    isPlaying: Boolean,
    onToggleCase: () -> Unit,
    onDoubleTapLyrics: () -> Unit,
    modifier: Modifier = Modifier,
    maxReelRadius: Dp = 88.dp,
) {
    val panelBg = skin.colors.panelBg.toComposeColor()
    val bayBg = skin.colors.bayBg.toComposeColor()
    val accent = skin.colors.accent.toComposeColor()

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(lerp(panelBg, Color.Black, 0.14f))
            .border(1.5.dp, bayBg.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
            .pointerInput(onToggleCase, onDoubleTapLyrics) {
                detectTapGestures(
                    onTap = { onToggleCase() },
                    onDoubleTap = { onDoubleTapLyrics() },
                )
            }
            .semantics { contentDescription = "Open reel 10.5 inch tape deck. Tap for album cover, double-tap for lyrics." },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Upper brushed metallic deck plate
            val deckSplitY = h * 0.72f
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        lerp(panelBg, Color.White, 0.08f),
                        panelBg,
                        lerp(panelBg, Color.Black, 0.08f),
                    ),
                ),
                size = Size(w, deckSplitY),
            )

            // Lower dark headblock apron
            drawRect(
                color = lerp(bayBg, Color.Black, 0.36f),
                topLeft = Offset(0f, deckSplitY),
                size = Size(w, h - deckSplitY),
            )
            drawLine(
                color = Color.Black.copy(alpha = 0.45f),
                start = Offset(0f, deckSplitY),
                end = Offset(w, deckSplitY),
                strokeWidth = 1.5.dp.toPx(),
            )

            // Twin 10.5" NAB reel geometry
            val reelR = min(w * 0.235f, h * 0.36f).coerceIn(32.dp.toPx(), maxReelRadius.toPx())
            val reelY = max(reelR + 10.dp.toPx(), h * 0.41f)
            val leftCenter = Offset(w * 0.26f, reelY)
            val rightCenter = Offset(w * 0.74f, reelY)

            val p = progress.coerceIn(0f, 1f)
            val minPack = reelR * 0.44f
            val maxPack = reelR * 0.88f
            val leftPackR = maxPack - (maxPack - minPack) * p
            val rightPackR = minPack + (maxPack - minPack) * p

            val leftTension = Offset(w * 0.11f, h * 0.80f)
            val leftGuide = Offset(w * 0.25f, h * 0.84f)
            val headW = min(w * 0.28f, 108.dp.toPx())
            val headH = max(22.dp.toPx(), h * 0.18f)
            val headTopLeft = Offset(w * 0.50f - headW / 2f, h * 0.84f - headH / 2f)
            val headLeft = headTopLeft.x
            val headRight = headLeft + headW
            val headBottom = headTopLeft.y + headH
            val capstan = Offset(w * 0.68f, h * 0.84f)
            val pinchRoller = Offset(w * 0.68f, h * 0.84f + (if (isPlaying) 8.dp.toPx() else 12.dp.toPx()))
            val rightGuide = Offset(w * 0.77f, h * 0.84f)
            val rightTension = Offset(w * 0.89f, h * 0.80f)

            // Draw 1/4" brown oxide tape path behind reels and guides
            val tapePath = Path().apply {
                moveTo(leftCenter.x - leftPackR * 0.96f, leftCenter.y + 4.dp.toPx())
                lineTo(leftTension.x - 4.dp.toPx(), leftTension.y)
                lineTo(leftGuide.x, leftGuide.y + 3.dp.toPx())
                lineTo(headLeft, headBottom - 2.dp.toPx())
                lineTo(headRight, headBottom - 2.dp.toPx())
                lineTo(capstan.x, capstan.y + 3.dp.toPx())
                lineTo(rightGuide.x, rightGuide.y + 3.dp.toPx())
                lineTo(rightTension.x + 4.dp.toPx(), rightTension.y)
                lineTo(rightCenter.x + rightPackR * 0.96f, rightCenter.y + 4.dp.toPx())
            }
            drawPath(
                path = tapePath,
                color = Color(0xFF3E291E),
                style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round),
            )

            // Draw twin 10.5" NAB reels
            val angleDeg = reelAngleRad() * 180f / PI.toFloat()
            drawNabReel(leftCenter, reelR, leftPackR, angleDeg, accent)
            drawNabReel(rightCenter, reelR, rightPackR, angleDeg * 1.06f, accent)

            // Chrome tension rollers & guide posts
            drawChromeRoller(leftTension, 6.dp.toPx())
            drawChromeRoller(leftGuide, 4.2.dp.toPx())
            drawChromeRoller(rightGuide, 4.2.dp.toPx())
            drawChromeRoller(rightTension, 6.dp.toPx())

            // Capstan + black rubber pinch roller
            drawCircle(Color(0xFFDDE2E6), radius = 3.dp.toPx(), center = capstan)
            drawCircle(Color(0xFF1A1A1D), radius = 6.2.dp.toPx(), center = pinchRoller)
            drawCircle(Color(0xFF9EA4AC), radius = 2.2.dp.toPx(), center = pinchRoller)

            // Central brushed-steel 3-head block
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFCFD4DA), Color(0xFF8C929B)),
                    startY = headTopLeft.y,
                    endY = headBottom,
                ),
                topLeft = headTopLeft,
                size = Size(headW, headH),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.45f),
                topLeft = headTopLeft,
                size = Size(headW, headH),
                cornerRadius = CornerRadius(5.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
            val mw = 7.dp.toPx()
            val mh = 6.dp.toPx()
            for (i in -1..1) {
                val hx = w * 0.50f + i * (headW * 0.25f) - mw / 2f
                drawRoundRect(
                    color = Color(0xFF35383E),
                    topLeft = Offset(hx, headBottom - mh - 2.dp.toPx()),
                    size = Size(mw, mh),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            }
            // Headblock pilot LED
            drawCircle(
                color = if (isPlaying) Color(0xFF2FE578) else accent,
                radius = 2.4.dp.toPx(),
                center = Offset(w * 0.50f, headTopLeft.y + 5.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawNabReel(
    center: Offset,
    outerR: Float,
    packR: Float,
    angleDeg: Float,
    accent: Color,
) {
    // Drop shadow behind flange
    drawCircle(
        color = Color.Black.copy(alpha = 0.28f),
        radius = outerR + 1.5.dp.toPx(),
        center = Offset(center.x, center.y + 2.5.dp.toPx()),
    )
    // Wound magnetic tape pack
    drawCircle(color = Color(0xFF2B1E17), radius = packR, center = center)
    drawCircle(
        color = Color(0xFF5A4032),
        radius = packR,
        center = center,
        style = Stroke(width = 1.1.dp.toPx()),
    )

    // Rotating 3-spoke brushed aluminum flange with 3 cutout sectors
    rotate(degrees = angleDeg, pivot = center) {
        val flangePath = Path().apply {
            fillType = PathFillType.EvenOdd
            addOval(Rect(center.x - outerR, center.y - outerR, center.x + outerR, center.y + outerR))
            val innerCutR = outerR * 0.42f
            val outerCutR = outerR * 0.87f
            val innerRect = Rect(center.x - innerCutR, center.y - innerCutR, center.x + innerCutR, center.y + innerCutR)
            val outerRect = Rect(center.x - outerCutR, center.y - outerCutR, center.x + outerCutR, center.y + outerCutR)
            for (i in 0..2) {
                val baseRad = i * (2f * PI.toFloat() / 3f)
                val a1 = baseRad + 0.22f
                val a2 = baseRad + (2f * PI.toFloat() / 3f) - 0.22f
                val sweepDeg = (a2 - a1) * 180f / PI.toFloat()
                val hole = Path().apply {
                    moveTo(center.x + cos(a1) * innerCutR, center.y + sin(a1) * innerCutR)
                    arcTo(innerRect, a1 * 180f / PI.toFloat(), sweepDeg, false)
                    lineTo(center.x + cos(a2) * outerCutR, center.y + sin(a2) * outerCutR)
                    arcTo(outerRect, a2 * 180f / PI.toFloat(), -sweepDeg, false)
                    close()
                }
                addPath(hole)
            }
        }
        drawPath(
            path = flangePath,
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFFC8CED4),
                    Color(0xFFF0F3F6),
                    Color(0xFFA9B1B9),
                    Color(0xFFEAEFF3),
                    Color(0xFFC8CED4),
                ),
                center = center,
            ),
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = outerR - 0.6f,
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )

        // NAB 3-prong center hub clamp
        drawCircle(color = Color(0xFF282B30), radius = outerR * 0.28f, center = center)
        drawCircle(color = accent.copy(alpha = 0.88f), radius = outerR * 0.20f, center = center)
        for (i in 0..2) {
            val a = i * (2f * PI.toFloat() / 3f)
            drawLine(
                color = Color(0xFFE5E9ED),
                start = Offset(center.x + cos(a) * outerR * 0.08f, center.y + sin(a) * outerR * 0.08f),
                end = Offset(center.x + cos(a) * outerR * 0.23f, center.y + sin(a) * outerR * 0.23f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawCircle(color = Color(0xFFE4E7EB), radius = outerR * 0.08f, center = center)
    }
}

private fun DrawScope.drawChromeRoller(center: Offset, radius: Float) {
    drawCircle(Color(0xFFD5DBE0), radius = radius, center = center)
    drawCircle(Color.Black.copy(alpha = 0.55f), radius = radius, center = center, style = Stroke(width = 1.dp.toPx()))
    drawCircle(Color(0xFF3E4247), radius = radius * 0.35f, center = center)
}

@Composable
private fun ReelCenterTapeStrip(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    position: PlaybackPosition,
    durationMs: Long,
    showTotalDuration: Boolean,
    onToggleCase: () -> Unit,
    onOpenLyrics: () -> Unit,
) {
    val labelBg = skin.colors.labelBg.toComposeColor()
    val ink = DeckColorContrast.contrastInkFor(skin.colors.labelBg).toComposeColor()
    val muted = lerp(ink, labelBg, 0.32f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(labelBg)
                .border(1.4.dp, skin.colors.caseSpine.toComposeColor(), RoundedCornerShape(8.dp))
                .pointerInput(onToggleCase, onOpenLyrics) {
                    detectTapGestures(
                        onTap = { onToggleCase() },
                        onDoubleTap = { onOpenLyrics() },
                    )
                }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .semantics { contentDescription = "${song.title} by ${song.artist}. Tap for cover, double-tap for lyrics." },
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = song.title.ifBlank { "Untitled Reel" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.handwriting(size = 14.5.sp, color = ink, weight = FontWeight.Bold),
            )
            Text(
                text = song.artist.ifBlank { "Unknown Artist" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.handwriting(size = 11.5.sp, color = muted, weight = FontWeight.Normal),
            )
        }

        SevenSegTimer(
            skin = skin,
            fonts = fonts,
            position = position,
            durationMs = durationMs,
            initialShowRemaining = !showTotalDuration,
        )
    }
}

@Composable
private fun ReelVuBridge(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    leftLevel: () -> Float,
    rightLevel: () -> Float,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(lerp(skin.colors.meterCasing.toComposeColor(), skin.colors.bayBg.toComposeColor(), 0.25f))
            .border(1.2.dp, Color.Black.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        TwinVuMeters(
            skin = skin,
            fonts = fonts,
            leftLevel = leftLevel,
            rightLevel = rightLevel,
        )
    }
}

@Composable
private fun ReelStudioTransportRow(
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
    onScanningChanged: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ReelAluKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.REW,
            label = "REW",
            lit = false,
            litColor = skin.keyLitSurface.toComposeColor(),
            enabled = !controlsLocked && (hasPrevious || position.positionMs > 0L),
            onTap = onPrevious,
            onHoldStep = {
                val target = (position.positionMs - 5_000L).coerceAtLeast(0L)
                onSeek(target)
            },
            onScanningChanged = onScanningChanged,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        ReelAluKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.PLAY,
            label = "PLAY",
            lit = isPlaying,
            litColor = skin.keyLitSurface.toComposeColor(),
            enabled = !controlsLocked,
            onTap = { if (!isPlaying) onPlayPause() },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        ReelAluKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.FF,
            label = "FF",
            lit = false,
            litColor = skin.keyLitSurface.toComposeColor(),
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
        ReelAluKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.PAUSE,
            label = "PAUSE",
            lit = !isPlaying,
            litColor = Color(0xFFB36A0B),
            enabled = !controlsLocked,
            onTap = onPlayPause,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        ReelAluKey(
            skin = skin,
            fonts = fonts,
            glyph = TransportKeyType.EJECT,
            label = "QUEUE",
            lit = false,
            litColor = skin.keyLitSurface.toComposeColor(),
            enabled = true,
            onTap = onOpenQueue,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun ReelAluKey(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    glyph: TransportKeyType,
    label: String,
    lit: Boolean,
    litColor: Color,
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

    val top = if (lit) litColor else skin.colors.keyTop.toComposeColor()
    val bot = if (lit) lerp(top, Color.Black, 0.25f) else skin.colors.keyBottom.toComposeColor()
    val ink = if (lit) {
        if (litColor == Color(0xFFB36A0B)) Color.White else skin.keyLitInk.toComposeColor()
    } else {
        skin.keyInk.toComposeColor()
    }
    val borderColor = if (lit) skin.colors.keyLitEdge.toComposeColor() else skin.colors.keyEdge.toComposeColor()

    Box(
        modifier = modifier
            .graphicsLayer { translationY = if (pressed) 2.dp.toPx() else 0f }
            .clip(RoundedCornerShape(7.dp))
            .background(Brush.verticalGradient(listOf(top, bot)))
            .border(1.2.dp, borderColor, RoundedCornerShape(7.dp))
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
            Canvas(modifier = Modifier.size(16.dp, 12.dp)) {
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
            Text(
                text = label,
                maxLines = 1,
                style = fonts.monoChip(size = 8.sp, color = ink, letterSpacing = 0.7.sp),
            )
        }
    }
}

@Composable
private fun ReelBottomRow(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    sourceChipLabel: String,
    isPlaying: Boolean,
    volumeLevel: Float,
    onOpenOutput: () -> Unit,
    onOpenLyrics: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DeckSourceChip(skin, fonts, sourceChipLabel, isPlaying, onOpenOutput)

        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(skin.accentPillTop.toComposeColor(), skin.accentPillBottom.toComposeColor()),
                    ),
                )
                .clickable(onClick = onOpenLyrics)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "LYRICS",
                style = fonts.monoChip(
                    size = 9.sp,
                    color = skin.accentPillInk.toComposeColor(),
                    letterSpacing = 0.7.sp,
                ),
            )
        }

        VolumeDial(
            skin = skin,
            fonts = fonts,
            volumeLevel = volumeLevel,
            onVolumeChange = onVolumeChange,
            onVolumeChangeFinished = onVolumeChangeFinished,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun DrawScope.drawHexScrew(center: Offset) {
    val r = 5.dp.toPx()
    drawCircle(Color(0xFF4A4E54), radius = r, center = center)
    drawCircle(Color.Black.copy(alpha = 0.55f), radius = r, center = center, style = Stroke(0.8.dp.toPx()))
    val hexR = 2.5.dp.toPx()
    val hex = Path().apply {
        for (i in 0 until 6) {
            val a = i * (PI.toFloat() / 3f)
            val px = center.x + cos(a) * hexR
            val py = center.y + sin(a) * hexR
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    drawPath(hex, Color(0xFF1A1C1E))
}
