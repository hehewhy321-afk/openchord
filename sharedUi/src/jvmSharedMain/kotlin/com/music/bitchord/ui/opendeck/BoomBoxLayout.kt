// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.min
import kotlin.math.sin

/**
 * Port of OpenDeck's BoomBox layout: '80s portable stereo ghettoblaster featuring
 * a chrome carry handle, SUPER-BASS badge, twin bass-pulsing woofer/tweeter towers,
 * center cassette bay with 3D Jewel Case flip, 10-band LED graphic EQ spectrum,
 * 5 heavy piano-key switches, DSEG7 timer, and rotary volume wheel.
 */
@Composable
internal fun BoomBoxLayout(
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
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        lerp(pageBg, Color.White, 0.06f),
                        pageBg,
                        lerp(pageBg, Color.Black, 0.14f),
                    ),
                ),
            )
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

        Column(
            modifier = Modifier
                .widthIn(max = if (isDesktop) desktopSpec.maxContentWidthDp.dp else if (isLandscape) 940.dp else OpenDeckMetrics.maxContentWidth)
                .then(if (isDesktop) Modifier.heightIn(max = desktopSpec.maxDeckHeightDp.dp) else Modifier)
                .fillMaxSize()
                .padding(
                    horizontal = if (isDesktop) desktopSpec.outerHorizontalPaddingDp.dp else OpenDeckMetrics.pageMargin,
                    vertical = if (isDesktop) desktopSpec.outerVerticalPaddingDp.dp else 6.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (isDesktop) 8.dp else 6.dp),
        ) {
            if (isDesktop && isLandscape) {
                // Wide desktop ghettoblaster stack: full-width cabinet + balanced lower fascia
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ChromeCarryHandle(height = 20.dp, modifier = Modifier.width(148.dp))
                    SuperBassHeaderBar(
                        skin = skin,
                        fonts = fonts,
                        liked = likeStatus == LikeStatus.LIKE,
                        onToggleLike = onToggleLike,
                        onAppearanceTap = onOpenAppearance,
                        onMenuTap = onOpenMenu,
                        onCollapse = onCollapse,
                        modifier = Modifier.weight(1f),
                    )
                }
                BoomBoxCabinet(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    sourceChipLabel = sourceChipLabel,
                    position = position,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    showCase = showCase,
                    reduceMotion = reduceMotion,
                    motion = motion,
                    onToggleCase = { showCase = !showCase },
                    onOpenLyrics = onOpenLyrics,
                    eqHeight = desktopSpec.eqHeightDp.dp,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DeckSourceChip(skin, fonts, sourceChipLabel, isPlaying, onOpenOutput)
                    NextStatusBar(skin, fonts, nextLabel, onOpenQueue, onOpenLyrics, Modifier.weight(1f))
                }
                DeckPositionScrubberRule(
                    skin = skin,
                    position = position,
                    durationMs = durationMs,
                    enabled = !controlsLocked,
                    onSeekFraction = onSeekFraction,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(modifier = Modifier.weight(1.35f)) {
                        BoomBoxPianoKeysRow(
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
                    }
                    SevenSegTimer(
                        skin = skin,
                        fonts = fonts,
                        position = position,
                        durationMs = durationMs,
                        initialShowRemaining = !showTotalDuration,
                    )
                    VolumeDial(
                        skin = skin,
                        fonts = fonts,
                        volumeLevel = volumeLevel,
                        onVolumeChange = onVolumeChange,
                        onVolumeChangeFinished = onVolumeChangeFinished,
                        modifier = Modifier.weight(0.85f),
                    )
                }
            } else if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChromeCarryHandle(height = 18.dp, modifier = Modifier.width(120.dp))
                    SuperBassHeaderBar(
                        skin = skin,
                        fonts = fonts,
                        liked = likeStatus == LikeStatus.LIKE,
                        onToggleLike = onToggleLike,
                        onAppearanceTap = onOpenAppearance,
                        onMenuTap = onOpenMenu,
                        onCollapse = onCollapse,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BoomBoxCabinet(
                        skin = skin,
                        fonts = fonts,
                        song = song,
                        remoteArtUrl = remoteArtUrl,
                        sourceChipLabel = sourceChipLabel,
                        position = position,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        showCase = showCase,
                        reduceMotion = reduceMotion,
                        motion = motion,
                        onToggleCase = { showCase = !showCase },
                        onOpenLyrics = onOpenLyrics,
                        eqHeight = 36.dp,
                        modifier = Modifier.weight(1.2f).fillMaxHeight(),
                    )
                    Column(
                        modifier = Modifier.weight(0.95f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DeckSourceChip(skin, fonts, sourceChipLabel, isPlaying, onOpenOutput)
                            NextStatusBar(skin, fonts, nextLabel, onOpenQueue, onOpenLyrics, Modifier.weight(1f))
                        }
                        DeckPositionScrubberRule(
                            skin = skin,
                            position = position,
                            durationMs = durationMs,
                            enabled = !controlsLocked,
                            onSeekFraction = onSeekFraction,
                        )
                        BoomBoxPianoKeysRow(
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SevenSegTimer(
                                skin = skin,
                                fonts = fonts,
                                position = position,
                                durationMs = durationMs,
                                initialShowRemaining = !showTotalDuration,
                            )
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
                }
            } else {
                ChromeCarryHandle(height = 22.dp, modifier = Modifier.fillMaxWidth())
                SuperBassHeaderBar(
                    skin = skin,
                    fonts = fonts,
                    liked = likeStatus == LikeStatus.LIKE,
                    onToggleLike = onToggleLike,
                    onAppearanceTap = onOpenAppearance,
                    onMenuTap = onOpenMenu,
                    onCollapse = onCollapse,
                    modifier = Modifier.fillMaxWidth(),
                )
                BoomBoxCabinet(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    sourceChipLabel = sourceChipLabel,
                    position = position,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    showCase = showCase,
                    reduceMotion = reduceMotion,
                    motion = motion,
                    onToggleCase = { showCase = !showCase },
                    onOpenLyrics = onOpenLyrics,
                    eqHeight = 46.dp,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                DeckPositionScrubberRule(
                    skin = skin,
                    position = position,
                    durationMs = durationMs,
                    enabled = !controlsLocked,
                    onSeekFraction = onSeekFraction,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DeckSourceChip(skin, fonts, sourceChipLabel, isPlaying, onOpenOutput)
                    NextStatusBar(skin, fonts, nextLabel, onOpenQueue, onOpenLyrics, Modifier.weight(1f))
                }
                BoomBoxPianoKeysRow(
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SevenSegTimer(
                        skin = skin,
                        fonts = fonts,
                        position = position,
                        durationMs = durationMs,
                        initialShowRemaining = !showTotalDuration,
                    )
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
        }
    }
}

@Composable
private fun SuperBassHeaderBar(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    liked: Boolean,
    onToggleLike: () -> Unit,
    onAppearanceTap: () -> Unit,
    onMenuTap: () -> Unit,
    modifier: Modifier = Modifier,
    onCollapse: (() -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DeckHeaderBar(
            skin = skin,
            fonts = fonts,
            liked = liked,
            showLike = true,
            onToggleLike = onToggleLike,
            onAppearanceTap = onAppearanceTap,
            onMenuTap = onMenuTap,
            onCollapse = onCollapse,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(skin.accentPillTop.toComposeColor(), skin.accentPillBottom.toComposeColor()),
                        ),
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "SUPER-BASS  10-BAND",
                    style = fonts.monoChip(
                        size = 7.5.sp,
                        color = skin.accentPillInk.toComposeColor(),
                        letterSpacing = 0.7.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ChromeCarryHandle(
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.height(height)) {
        val w = size.width
        val h = size.height
        val bracketBrush = Brush.verticalGradient(
            listOf(Color(0xFFE3E7EC), Color(0xFF7D858F)),
        )
        drawRoundRect(
            brush = bracketBrush,
            topLeft = Offset(w * 0.10f, h * 0.34f),
            size = Size(w * 0.06f, h * 0.66f),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        drawRoundRect(
            brush = bracketBrush,
            topLeft = Offset(w * 0.84f, h * 0.34f),
            size = Size(w * 0.06f, h * 0.66f),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        val barTop = h * 0.08f
        val barH = h * 0.42f
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.28f),
            topLeft = Offset(w * 0.12f, barTop + 2.dp.toPx()),
            size = Size(w * 0.76f, barH),
            cornerRadius = CornerRadius(barH / 2f),
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                0.0f to Color(0xFFF6F8FA),
                0.45f to Color(0xFFB5BDC5),
                0.80f to Color(0xFF6B737C),
                1.0f to Color(0xFFDCE1E6),
            ),
            topLeft = Offset(w * 0.12f, barTop),
            size = Size(w * 0.76f, barH),
            cornerRadius = CornerRadius(barH / 2f),
        )
    }
}

@Composable
private fun BoomBoxCabinet(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    remoteArtUrl: String?,
    sourceChipLabel: String,
    position: PlaybackPosition,
    durationMs: Long,
    isPlaying: Boolean,
    showCase: Boolean,
    reduceMotion: Boolean,
    motion: OpenDeckMotionState,
    onToggleCase: () -> Unit,
    onOpenLyrics: () -> Unit,
    eqHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(skin.colors.panelBg.toComposeColor())
            .border(1.1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BoomBoxSpeakerTower(
                skin = skin,
                bassPulse = { motion.bassPulse },
                isLeft = true,
                modifier = Modifier.weight(2.6f).fillMaxHeight(),
            )
            DeckBay(
                skin = skin,
                fonts = fonts,
                song = song,
                artworkUrl = remoteArtUrl,
                sourceBadge = sourceChipLabel,
                position = position,
                durationMs = durationMs,
                reelAngleRad = { motion.reelAngleRad },
                showCase = showCase,
                ejected = false,
                reduceMotion = reduceMotion,
                onToggleFlip = onToggleCase,
                onOpenLyrics = onOpenLyrics,
                modifier = Modifier.weight(4.4f).fillMaxHeight(),
            )
            BoomBoxSpeakerTower(
                skin = skin,
                bassPulse = { motion.bassPulse },
                isLeft = false,
                modifier = Modifier.weight(2.6f).fillMaxHeight(),
            )
        }

        TenBandEqBar(
            skin = skin,
            leftLevel = { motion.leftLevel },
            rightLevel = { motion.rightLevel },
            bassPulse = { motion.bassPulse },
            phase = { motion.reelAngleRad },
            isPlaying = isPlaying,
            height = eqHeight,
        )
    }
}

@Composable
private fun BoomBoxSpeakerTower(
    skin: DeckSkin,
    bassPulse: () -> Float,
    isLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    val speakerBg = skin.colors.speakerBg.toComposeColor()
    val dotColor = skin.colors.speakerDots.toComposeColor().copy(alpha = 0.35f)
    val accent = skin.colors.accent.toComposeColor()

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(speakerBg)
            .border(1.2.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
    ) {
        val w = size.width
        val h = size.height
        val pulse = bassPulse().coerceIn(0f, 1f)

        val step = 9.dp.toPx()
        var y = 8.dp.toPx()
        while (y < h - 6.dp.toPx()) {
            var x = 8.dp.toPx()
            while (x < w - 6.dp.toPx()) {
                drawCircle(dotColor, radius = 1.2.dp.toPx(), center = Offset(x, y))
                x += step
            }
            y += step
        }

        // Upper piezo tweeter horn
        val twCenter = Offset(if (isLeft) w * 0.28f else w * 0.72f, h * 0.16f)
        val twR = min(w, h) * 0.13f
        drawCircle(Color(0xFF1A1C1E), radius = twR, center = twCenter)
        drawCircle(Color(0xFFC5CCD3), radius = twR * 0.86f, center = twCenter, style = Stroke(1.5.dp.toPx()))
        drawCircle(accent.copy(alpha = 0.85f), radius = twR * 0.34f, center = twCenter)

        // Main circular bass woofer cone pulsing with audio energy
        val center = Offset(w * 0.50f, h * 0.60f)
        val baseR = min(w * 0.44f, h * 0.33f)
        val coneR = baseR * (0.94f + pulse * 0.05f)

        drawCircle(
            brush = Brush.linearGradient(listOf(Color(0xFFE4E8EC), Color(0xFF6B727A))),
            radius = baseR + 3.dp.toPx(),
            center = center,
        )
        drawCircle(Color(0xFF141518), radius = baseR, center = center)

        for (i in 4 downTo 1) {
            val r = coneR * (0.34f + i * 0.155f)
            drawCircle(
                color = if (i % 2 == 0) Color(0xFF202226) else Color(0xFF2A2D33),
                radius = r,
                center = center,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.07f + pulse * 0.06f),
                radius = r,
                center = center,
                style = Stroke(1.1.dp.toPx()),
            )
        }

        if (pulse > 0.05f) {
            drawCircle(
                color = accent.copy(alpha = pulse * 0.45f),
                radius = coneR * 0.88f,
                center = center,
                style = Stroke(1.4.dp.toPx()),
            )
        }

        val capR = coneR * (0.28f + pulse * 0.045f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lerp(Color(0xFF494D54), accent, pulse * 0.35f), Color(0xFF121316)),
                center = Offset(center.x - capR * 0.28f, center.y - capR * 0.32f),
                radius = capR.coerceAtLeast(1f),
            ),
            radius = capR,
            center = center,
        )
        drawCircle(Color.White.copy(alpha = 0.22f), radius = capR, center = center, style = Stroke(0.9.dp.toPx()))
    }
}

@Composable
private fun TenBandEqBar(
    skin: DeckSkin,
    leftLevel: () -> Float,
    rightLevel: () -> Float,
    bassPulse: () -> Float,
    phase: () -> Float,
    isPlaying: Boolean,
    height: Dp,
) {
    val segBg = skin.colors.segBg.toComposeColor()
    val segActive = skin.colors.segActive.toComposeColor()
    val vuRed = skin.colors.vuRed.toComposeColor()

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(7.dp))
            .background(segBg)
            .border(1.4.dp, skin.colors.keyEdge.toComposeColor(), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        val bands = 10
        val rows = 6
        val colW = size.width / bands
        val segW = (colW - 4.dp.toPx()).coerceAtLeast(2f)
        val gapY = 2.dp.toPx()
        val segH = ((size.height - (rows - 1) * gapY) / rows).coerceAtLeast(2f)
        val l = leftLevel()
        val r = rightLevel()
        val bp = bassPulse()
        val t = phase() * 0.45f

        for (b in 0 until bands) {
            val base = if (b < 5) l else r
            val freqFactor = 1f - (b.toFloat() / bands) * 0.25f
            val wave = if (isPlaying) 0.5f + 0.5f * sin(t * (2.5f + b * 0.9f) + b * 0.9f) else 0f
            val level = if (isPlaying) {
                ((base * 0.72f + bp * 0.22f * (1f - b * 0.06f) + wave * 0.28f) * freqFactor).coerceIn(0.08f, 1f)
            } else {
                0.08f
            }
            val litRows = (level * rows).toInt().coerceIn(0, rows)
            for (row in 0 until rows) {
                val y = size.height - (row + 1) * segH - row * gapY
                val x = b * colW + 2.dp.toPx()
                val isLit = row < litRows
                val activeColor = when {
                    row >= rows - 1 -> vuRed
                    row >= rows - 2 -> Color(0xFFF5B832)
                    else -> segActive
                }
                drawRoundRect(
                    color = if (isLit) activeColor else activeColor.copy(alpha = 0.14f),
                    topLeft = Offset(x, y),
                    size = Size(segW, segH),
                    cornerRadius = CornerRadius(1.2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun BoomBoxPianoKeysRow(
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
        modifier = Modifier.fillMaxWidth().height(54.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BoomBoxPianoKey(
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
        BoomBoxPianoKey(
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
        BoomBoxPianoKey(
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
        BoomBoxPianoKey(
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
        BoomBoxPianoKey(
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
private fun BoomBoxPianoKey(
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
    val bot = if (lit) lerp(top, Color.Black, 0.24f) else skin.colors.keyBottom.toComposeColor()
    val ink = if (lit) {
        if (litColor == Color(0xFFB36A0B)) Color.White else skin.keyLitInk.toComposeColor()
    } else {
        skin.keyInk.toComposeColor()
    }

    Box(
        modifier = modifier
            .graphicsLayer { translationY = if (pressed) 2.5.dp.toPx() else 0f }
            .clip(RoundedCornerShape(5.dp))
            .background(skin.colors.keyEdge.toComposeColor())
            .padding(bottom = if (pressed) 1.dp else 3.5.dp)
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.verticalGradient(listOf(top, bot)))
                .border(0.9.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(4.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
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
                if (lit) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2FE578)),
                    )
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                maxLines = 1,
                style = fonts.monoChip(size = 7.8.sp, color = ink, letterSpacing = 0.6.sp),
            )
        }
    }
}
