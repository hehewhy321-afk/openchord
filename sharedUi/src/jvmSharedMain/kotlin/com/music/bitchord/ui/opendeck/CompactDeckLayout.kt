// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.player.playerCoverRequest
import com.music.bitchord.ui.theme.stableStatusBarInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * CompactDeck top-loading portable CD player:
 * - Hinged clear acrylic CD lid housing a spinning holographic compact disc (single-tap flips to
 *   Jewel Case; double-tap opens BitChord's word-synced lyrics)
 * - Brushed deck middle fascia (`bitchord+`, Appearance/Like/More controls, 7-seg clock)
 * - Scrubber rule + status bar (`SPEAKER` output chip, `NEXT`, `LYRICS`)
 * - Bottom control deck: perforated bass-reactive speaker grille, vertical +/- volume rocker,
 *   and 4 tall vertical piano transport keys (`EJECT`, `REW`, `FF`, `PLAY/PAUSE`)
 */
@Composable
internal fun CompactDeckLayout(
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
    val nextSong = queue.getOrNull(queueIndex + 1)
    val nextLabel = nextSong?.let { "${it.title} \u2014 ${it.artist}" } ?: "End of queue"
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

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .then(
                        if (isDesktop) {
                            Modifier
                                .widthIn(max = desktopSpec.maxContentWidthDp.dp)
                                .heightIn(max = desktopSpec.maxDeckHeightDp.dp)
                                .fillMaxSize()
                                .padding(
                                    horizontal = desktopSpec.outerHorizontalPaddingDp.dp,
                                    vertical = desktopSpec.outerVerticalPaddingDp.dp,
                                )
                        } else {
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        },
                    ),
                horizontalArrangement = Arrangement.spacedBy(if (isDesktop) desktopSpec.columnGapDp.dp else 12.dp),
            ) {
                CompactCdAcrylicLidBay(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = remoteArtUrl,
                    sourceBadge = sourceChipLabel,
                    durationMs = durationMs,
                    discAngleRad = { motion.reelAngleRad },
                    showCase = showCase,
                    onToggleFlip = { showCase = !showCase },
                    onOpenLyrics = onOpenLyrics,
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight(),
                )

                Column(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight(),
                    verticalArrangement = if (isDesktop) Arrangement.spacedBy(12.dp) else Arrangement.SpaceBetween,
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DeckSourceChip(skin, fonts, sourceChipLabel, isPlaying, onOpenOutput)
                        NextStatusBar(skin, fonts, nextLabel, onOpenQueue, onOpenLyrics, Modifier.weight(1f))
                    }
                    DeckPositionScrubberRule(skin, position, durationMs, !controlsLocked, onSeekFraction)
                    if (isDesktop) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "COMPACT DISC  \u00B7  STEREO",
                                    style = fonts.monoChip(
                                        size = 9.5.sp,
                                        color = skin.statusMutedInk.toComposeColor(),
                                        letterSpacing = 0.8.sp,
                                    ),
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .width(126.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(1.5.dp))
                                        .background(skin.colors.accent.toComposeColor()),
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
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(skin.colors.bayBg.toComposeColor().copy(alpha = 0.22f))
                                .border(1.dp, Color.Black.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TwinVuMeters(
                                    skin = skin,
                                    fonts = fonts,
                                    leftLevel = { motion.leftLevel },
                                    rightLevel = { motion.rightLevel },
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = song.title.ifBlank { "Untitled Track" },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = fonts.uiBody(
                                            size = 15.sp,
                                            weight = FontWeight.Bold,
                                            color = skin.statusPrimaryInk.toComposeColor(),
                                        ),
                                    )
                                    Text(
                                        text = song.artist.ifBlank { "Unknown Artist" },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = fonts.uiBody(
                                            size = 12.sp,
                                            weight = FontWeight.Medium,
                                            color = skin.statusMutedInk.toComposeColor(),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    CompactControlDeckRow(
                        skin = skin,
                        fonts = fonts,
                        isPlaying = isPlaying,
                        controlsLocked = controlsLocked,
                        hasPrevious = hasPrevious,
                        hasNext = hasNext,
                        position = position,
                        durationMs = durationMs,
                        volumeLevel = volumeLevel,
                        bassPulse = { motion.bassPulse },
                        onVolumeChange = onVolumeChange,
                        onVolumeChangeFinished = onVolumeChangeFinished,
                        onPlayPause = onPlayPause,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onSeek = onSeek,
                        onEject = onOpenQueue,
                        onScanningChanged = { isScanning = it },
                        modifier = if (isDesktop) {
                            Modifier
                                .fillMaxWidth()
                                .height(desktopSpec.compactDeckControlHeightDp.dp)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        },
                    )
                    if (!isDesktop) {
                        SevenSegTimer(
                            skin = skin,
                            fonts = fonts,
                            position = position,
                            durationMs = durationMs,
                            initialShowRemaining = !showTotalDuration,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .widthIn(max = OpenDeckMetrics.maxContentWidth)
                    .fillMaxSize()
                    .padding(horizontal = OpenDeckMetrics.pageMargin, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeckSourceChip(skin, fonts, sourceChipLabel, isPlaying, onOpenOutput)
                    NextStatusBar(skin, fonts, nextLabel, onOpenQueue, onOpenLyrics, Modifier.weight(1f))
                }

                // Clear Acrylic CD Lid Bay (top-loading optical player)
                CompactCdAcrylicLidBay(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = remoteArtUrl,
                    sourceBadge = sourceChipLabel,
                    durationMs = durationMs,
                    discAngleRad = { motion.reelAngleRad },
                    showCase = showCase,
                    onToggleFlip = { showCase = !showCase },
                    onOpenLyrics = onOpenLyrics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                // Hairline chassis seam + scrubber
                DeckPositionScrubberRule(skin, position, durationMs, !controlsLocked, onSeekFraction)

                // Middle clock + optical laser / disc info bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "COMPACT DISC  \u00B7  STEREO",
                            style = fonts.monoChip(
                                size = 8.5.sp,
                                color = skin.statusMutedInk.toComposeColor(),
                                letterSpacing = 0.8.sp,
                            ),
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .width(110.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(skin.colors.accent.toComposeColor()),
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

                // Bottom deck: Speaker grille, vertical +/- volume fader, 4 tall beveled piano keys
                val deckH = if (rootMaxHeight < 680.dp) 112.dp else 134.dp
                CompactControlDeckRow(
                    skin = skin,
                    fonts = fonts,
                    isPlaying = isPlaying,
                    controlsLocked = controlsLocked,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    position = position,
                    durationMs = durationMs,
                    volumeLevel = volumeLevel,
                    bassPulse = { motion.bassPulse },
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onSeek = onSeek,
                    onEject = onOpenQueue,
                    onScanningChanged = { isScanning = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(deckH),
                )
            }
        }
    }
}

@Composable
private fun CompactCdAcrylicLidBay(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    sourceBadge: String,
    durationMs: Long,
    discAngleRad: () -> Float,
    showCase: Boolean,
    onToggleFlip: () -> Unit,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frameColor = lerp(skin.colors.panelBg.toComposeColor(), skin.colors.pageBg.toComposeColor(), 0.42f)
    val wellBg = lerp(skin.colors.bayBg.toComposeColor(), skin.colors.panelBg.toComposeColor(), 0.55f)

    Box(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(frameColor)
            .border(1.2.dp, Color.Black.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .pointerInput(onToggleFlip, onOpenLyrics) {
                detectTapGestures(
                    onTap = { onToggleFlip() },
                    onDoubleTap = { onOpenLyrics() },
                )
            }
            .semantics {
                contentDescription = if (showCase) {
                    "CD case view for ${song.title}. Tap to show CD disc, double-tap for lyrics."
                } else {
                    "Top-loading CD window for ${song.title}. Tap to show album cover, double-tap for lyrics."
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Static recessed well, hinges & screws
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = min(w, h) * 0.42f

            // Circular CD recess well
            drawCircle(color = wellBg, radius = r + 10.dp.toPx(), center = Offset(cx, cy))
            drawCircle(
                color = Color.Black.copy(alpha = 0.25f),
                radius = r + 10.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.4.dp.toPx()),
            )
            // Right-edge finger-lift notch
            drawCircle(
                color = Color.Black.copy(alpha = 0.16f),
                radius = 12.dp.toPx(),
                center = Offset(cx + r + 8.dp.toPx(), cy),
            )

            // Two dark hinge tabs at top edge
            val hingeW = 24.dp.toPx()
            val hingeH = 5.dp.toPx()
            drawRoundRect(
                color = Color(0xFF282522),
                topLeft = Offset(w * 0.28f - hingeW / 2f, 2.dp.toPx()),
                size = Size(hingeW, hingeH),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            drawRoundRect(
                color = Color(0xFF282522),
                topLeft = Offset(w * 0.72f - hingeW / 2f, 2.dp.toPx()),
                size = Size(hingeW, hingeH),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )

            // 4 corner bezel screws
            val inset = 10.dp.toPx()
            val screwR = 3.2.dp.toPx()
            for (pt in listOf(Offset(inset, inset), Offset(w - inset, inset), Offset(inset, h - inset), Offset(w - inset, h - inset))) {
                drawCircle(Color(0xFFC5C7CB), screwR, pt)
                drawCircle(Color.Black.copy(alpha = 0.35f), screwR, pt, style = Stroke(0.7.dp.toPx()))
            }
        }

        AnimatedContent(
            targetState = showCase,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "cdCaseSwitch",
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
        ) { showingCase ->
            if (showingCase) {
                CaseView(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = artworkUrl,
                    durationMs = durationMs,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CompactOpticalCdDisc(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = artworkUrl,
                    sourceBadge = sourceBadge,
                    durationMs = durationMs,
                    discAngleRad = discAngleRad,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Glossy diagonal acrylic cover reflection overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.06f),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            )
        }
    }
}

@Composable
private fun CompactOpticalCdDisc(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    sourceBadge: String,
    durationMs: Long,
    discAngleRad: () -> Float,
    modifier: Modifier = Modifier,
) {
    val accent = skin.colors.accent.toComposeColor()
    val context = LocalPlatformContext.current
    val resolvedArt = artworkUrl?.takeIf { it.isNotBlank() } ?: song.thumbnailUrl
    val durationText = remember(durationMs) { formatDeckDuration(durationMs) }

    val isDesktop = LocalIsDesktopLayout.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val discSize = minOf(maxWidth, maxHeight)
        val discBoxModifier = if (isDesktop) {
            Modifier.size(discSize)
        } else {
            Modifier
                .fillMaxSize()
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
        }
        BoxWithConstraints(
            modifier = discBoxModifier,
            contentAlignment = Alignment.Center,
        ) {
            // Optional circular album art label tinted subtly inside CD center-outer ring
            if (!resolvedArt.isNullOrBlank()) {
                AsyncImage(
                    model = playerCoverRequest(context, resolvedArt).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.24f,
                    modifier = Modifier
                        .fillMaxSize(0.92f)
                        .clip(CircleShape),
                )
            }

            // Rotating holographic polycarbonate CD surface + clamp hub
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = min(size.width, size.height) * 0.47f
                val c = Offset(size.width / 2f, size.height / 2f)
                val deg = (discAngleRad() * 180f / PI.toFloat())

                rotate(degrees = deg, pivot = c) {
                    // Polycarbonate silver base disc
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFE7E9ED), Color(0xFFD5D8DF), Color(0xFFC1C5CE)),
                            center = c,
                            radius = r,
                        ),
                        radius = r,
                        center = c,
                    )

                    // Rainbow diffraction bands rotating smoothly with the disc
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color(0x40FF77AA),
                                Color(0x3855D6FF),
                                Color(0x40FFF07C),
                                Color(0x3866E3A6),
                                Color(0x389D7CFF),
                                Color(0x40FF77AA),
                            ),
                            center = c,
                        ),
                        radius = r * 0.96f,
                        center = c,
                    )

                    // Printed CD label ring
                    drawCircle(
                        color = accent.copy(alpha = 0.26f),
                        radius = r * 0.78f,
                        center = c,
                        style = Stroke(width = r * 0.08f),
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.28f),
                        radius = r,
                        center = c,
                        style = Stroke(width = 1.4.dp.toPx()),
                    )

                    // Subtle data track grooves
                    for (frac in listOf(0.45f, 0.62f, 0.86f)) {
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.12f),
                            radius = r * frac,
                            center = c,
                            style = Stroke(width = 0.8.dp.toPx()),
                        )
                    }
                }

                // Stationary center spindle clamp + 3 chrome ball-detents
                drawCircle(color = Color.Black.copy(alpha = 0.18f), radius = r * 0.26f, center = c, style = Stroke(1.2.dp.toPx()))
                drawCircle(color = Color(0xFF42403D), radius = r * 0.18f, center = c)
                drawCircle(color = Color.White.copy(alpha = 0.28f), radius = r * 0.135f, center = c, style = Stroke(1.dp.toPx()))
                for (i in 0 until 3) {
                    val a = i * (2.0 * PI / 3.0) - PI / 2.0
                    drawCircle(
                        color = Color(0xFFD5D7DA),
                        radius = r * 0.020f,
                        center = Offset(
                            c.x + (cos(a) * r * 0.095f).toFloat(),
                            c.y + (sin(a) * r * 0.095f).toFloat(),
                        ),
                    )
                }
                drawCircle(color = Color(0xFF1E1D1B), radius = r * 0.048f, center = c)
            }

            // Crisp non-rotating track & source typography stamped cleanly below the spindle clamp
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.76f)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = song.title.ifBlank { "Untitled Track" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = fonts.uiBody(
                        size = 13.sp,
                        weight = FontWeight.Bold,
                        color = Color(0xFF1E1B18),
                    ),
                )
                Text(
                    text = song.artist.ifBlank { "Unknown Artist" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = fonts.uiBody(
                        size = 10.sp,
                        weight = FontWeight.Medium,
                        color = Color(0xFF3E3A35),
                    ),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${sourceBadge.uppercase()} \u00B7 $durationText",
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    style = fonts.monoChip(
                        size = 8.sp,
                        color = Color(0xFF2D2A26),
                        letterSpacing = 0.6.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CompactControlDeckRow(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    isPlaying: Boolean,
    controlsLocked: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    volumeLevel: Float,
    bassPulse: () -> Float,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onEject: () -> Unit,
    onScanningChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Square bass-reactive perforated speaker grille
        val speakerBg = skin.colors.speakerBg.toComposeColor()
        val dotColor = skin.colors.speakerDots.toComposeColor()
        val accent = skin.colors.accent.toComposeColor()
        Canvas(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(0.92f)
                .clip(RoundedCornerShape(10.dp))
                .background(speakerBg)
                .border(1.2.dp, Color.Black.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
        ) {
            val pitch = 7.5.dp.toPx()
            val dotR = 1.9.dp.toPx()
            val cols = floor(((size.width - 10.dp.toPx()) / pitch).toDouble()).toInt().coerceAtLeast(1)
            val rows = floor(((size.height - 10.dp.toPx()) / pitch).toDouble()).toInt().coerceAtLeast(1)
            val startX = (size.width - (cols - 1) * pitch) / 2f
            val startY = (size.height - (rows - 1) * pitch) / 2f
            val pulse = bassPulse().coerceIn(0f, 1f)
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxDist = min(cx, cy).coerceAtLeast(1f)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val x = startX + c * pitch
                    val y = startY + r * pitch
                    val dist = kotlin.math.hypot((x - cx).toDouble(), (y - cy).toDouble()).toFloat() / maxDist
                    val tint = lerp(dotColor, accent, (pulse * 0.45f * (1f - dist).coerceIn(0f, 1f)))
                    drawCircle(color = tint, radius = dotR, center = Offset(x, y))
                }
            }
        }

        // Vertical +/- rocker volume slider
        CompactVerticalVolumeSlider(
            skin = skin,
            fonts = fonts,
            volumeLevel = volumeLevel,
            onVolumeChange = onVolumeChange,
            onVolumeChangeFinished = onVolumeChangeFinished,
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight(),
        )

        // 4 tall vertical beveled piano keys (EJECT, REW, FF, PLAY/PAUSE)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val keys = listOf(
                Triple(TransportKeyType.EJECT, "EJECT", false),
                Triple(TransportKeyType.REW, "REW", false),
                Triple(TransportKeyType.FF, "FF", false),
                Triple(TransportKeyType.PLAY, if (isPlaying) "PAUSE" else "PLAY", true),
            )
            for ((type, label, isPlay) in keys) {
                CompactPianoKey(
                    type = type,
                    label = label,
                    isAccent = isPlay,
                    isPlaying = isPlaying,
                    enabled = type == TransportKeyType.EJECT || !controlsLocked,
                    skin = skin,
                    fonts = fonts,
                    position = position,
                    durationMs = durationMs,
                    onTap = {
                        when (type) {
                            TransportKeyType.EJECT -> onEject()
                            TransportKeyType.REW -> if (hasPrevious) onPrevious() else onSeek(0L)
                            TransportKeyType.FF -> if (hasNext) onNext()
                            TransportKeyType.PLAY, TransportKeyType.PAUSE -> onPlayPause()
                        }
                    },
                    onSeek = onSeek,
                    onScanningChanged = onScanningChanged,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun CompactVerticalVolumeSlider(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    volumeLevel: Float,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = skin.colors.accent.toComposeColor()
    var dragLevel by remember { mutableStateOf<Float?>(null) }
    val level = (dragLevel ?: volumeLevel).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onVolumeChange)
    val latestOnFinish by rememberUpdatedState(onVolumeChangeFinished)
    val pct = (level * 100f).roundToInt()

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .border(0.9.dp, Color.Black.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .semantics { contentDescription = "Volume slider, $pct percent" }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { p ->
                        val next = (1f - p.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragLevel = next
                        latestOnChange(next)
                    },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val next = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragLevel = next
                        latestOnChange(next)
                    },
                    onDragEnd = {
                        dragLevel = null
                        latestOnFinish()
                    },
                    onDragCancel = {
                        dragLevel = null
                        latestOnFinish()
                    },
                )
            }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val trackH = (maxHeight - 36.dp).coerceAtLeast(24.dp)
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("+", style = fonts.monoChip(size = 9.sp, color = skin.statusPrimaryInk.toComposeColor()))
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .height(trackH)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF181615)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((trackH.value * level).dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent),
                )
            }
            Text("-", style = fonts.monoChip(size = 9.sp, color = skin.statusPrimaryInk.toComposeColor()))
        }
    }
}

@Composable
private fun CompactPianoKey(
    type: TransportKeyType,
    label: String,
    isAccent: Boolean,
    isPlaying: Boolean,
    enabled: Boolean,
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    position: PlaybackPosition,
    durationMs: Long,
    onTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onScanningChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var fingerDown by remember { mutableStateOf(false) }
    val travel by animateDpAsState(
        targetValue = if (fingerDown) 3.dp else 0.dp,
        animationSpec = tween(55),
        label = "cdKeyTravel",
    )
    val lit = isAccent && isPlaying
    val top = when {
        lit -> skin.keyLitSurface.toComposeColor()
        isAccent -> lerp(skin.colors.accent.toComposeColor(), Color.White, 0.14f)
        else -> skin.colors.keyTop.toComposeColor()
    }
    val bot = when {
        lit -> skin.colors.keyLit.toComposeColor()
        isAccent -> skin.colors.accentDeep.toComposeColor()
        else -> skin.colors.keyBottom.toComposeColor()
    }
    val ink = when {
        lit -> skin.keyLitInk.toComposeColor()
        isAccent -> skin.accentIconInk.toComposeColor()
        else -> skin.keyInk.toComposeColor()
    }

    val scope = rememberCoroutineScope()
    val latestTap by rememberUpdatedState(onTap)
    val latestSeek by rememberUpdatedState(onSeek)
    val latestPos by rememberUpdatedState(position)
    val latestDur by rememberUpdatedState(durationMs)
    val latestScan by rememberUpdatedState(onScanningChanged)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = label }
            .pointerInput(enabled, type) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    fingerDown = true
                    var scanning = false
                    val holdJob = if (type == TransportKeyType.REW || type == TransportKeyType.FF) {
                        scope.launch {
                            delay(350L)
                            scanning = true
                            latestScan(true)
                            val delta = if (type == TransportKeyType.REW) -5_000L else 5_000L
                            while (true) {
                                val maxDur = latestDur.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val nextMs = (latestPos.positionMs + delta).coerceIn(0L, maxDur)
                                latestSeek(nextMs)
                                delay(100L)
                            }
                        }
                    } else {
                        null
                    }
                    val up = waitForUpOrCancellation()
                    holdJob?.cancel()
                    fingerDown = false
                    if (scanning) {
                        latestScan(false)
                    } else if (up != null) {
                        latestTap()
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.28f)),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.dp)
                .offset(y = travel)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(top, bot)))
                .border(1.dp, skin.colors.keyEdge.toComposeColor(), RoundedCornerShape(8.dp))
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 16.dp, height = 3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (lit) Color(0xFF39E074) else ink.copy(alpha = 0.3f)),
            )
            Canvas(modifier = Modifier.size(width = 22.dp, height = 14.dp)) {
                val w = size.width
                val h = size.height
                val cy = h / 2f
                when (type) {
                    TransportKeyType.PLAY, TransportKeyType.PAUSE -> if (isPlaying) {
                        drawRect(ink, Offset(w * 0.24f, h * 0.14f), Size(w * 0.18f, h * 0.72f))
                        drawRect(ink, Offset(w * 0.58f, h * 0.14f), Size(w * 0.18f, h * 0.72f))
                    } else {
                        val tri = Path().apply {
                            moveTo(w * 0.28f, h * 0.10f)
                            lineTo(w * 0.80f, cy)
                            lineTo(w * 0.28f, h * 0.90f)
                            close()
                        }
                        drawPath(tri, ink)
                    }
                    TransportKeyType.REW -> for (off in listOf(0.50f, 0.88f)) {
                        val tri = Path().apply {
                            moveTo(w * off, h * 0.14f)
                            lineTo(w * (off - 0.38f), cy)
                            lineTo(w * off, h * 0.86f)
                            close()
                        }
                        drawPath(tri, ink)
                    }
                    TransportKeyType.FF -> for (off in listOf(0.12f, 0.50f)) {
                        val tri = Path().apply {
                            moveTo(w * off, h * 0.14f)
                            lineTo(w * (off + 0.38f), cy)
                            lineTo(w * off, h * 0.86f)
                            close()
                        }
                        drawPath(tri, ink)
                    }
                    TransportKeyType.EJECT -> {
                        val tri = Path().apply {
                            moveTo(w * 0.20f, h * 0.58f)
                            lineTo(w * 0.50f, h * 0.12f)
                            lineTo(w * 0.80f, h * 0.58f)
                            close()
                        }
                        drawPath(tri, ink)
                        drawRect(ink, Offset(w * 0.20f, h * 0.72f), Size(w * 0.60f, h * 0.16f))
                    }
                }
            }
            Text(
                text = label,
                maxLines = 1,
                style = fonts.monoChip(size = 7.5.sp, color = ink, letterSpacing = 0.4.sp),
            )
        }
    }
}
