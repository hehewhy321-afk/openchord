// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import com.music.bitchord.ui.player.playerCoverRequest
import com.music.bitchord.ui.theme.stableStatusBarInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * VinylDeck direct-drive turntable:
 * - Large grooved vinyl platter rotating smoothly clockwise with real album art center label
 * - Articulated gimbal tonearm sweeping from parked rest onto the playing groove; tapping the
 *   headshell drops/lifts the needle to play/pause
 * - Tap record to open the Jewel Case view, double-tap for BitChord's word-synced lyrics
 * - Pitch/volume vertical slider, transport cluster (`REW`, `PLAY/PAUSE`, `FF`, `EJECT`), 7-seg readout
 */
@Composable
internal fun VinylDeckLayout(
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

        Column(
            modifier = Modifier
                .widthIn(max = if (isDesktop) desktopSpec.maxContentWidthDp.dp else if (isLandscape) 920.dp else OpenDeckMetrics.maxContentWidth)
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeckSourceChip(skin, fonts, sourceChipLabel, isPlaying, onOpenOutput)
                NextStatusBar(skin, fonts, nextLabel, onOpenQueue, onOpenLyrics, Modifier.weight(1f))
            }

            // Main Turntable Stage (Platter + Center Label + Articulated Tonearm)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                lerp(skin.colors.panelBg.toComposeColor(), Color.White, 0.06f),
                                skin.colors.panelBg.toComposeColor(),
                                lerp(skin.colors.panelBg.toComposeColor(), Color.Black, 0.08f),
                            ),
                        ),
                    )
                    .border(1.2.dp, Color.Black.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
            ) {
                VinylTurntableStage(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    controlsLocked = controlsLocked,
                    position = position,
                    durationMs = durationMs,
                    platterAngleRad = { -motion.reelAngleRad * 0.94f },
                    volumeLevel = volumeLevel,
                    reduceMotion = reduceMotion,
                    onPlayPause = onPlayPause,
                    onToggleCase = { showCase = !showCase },
                    onOpenLyrics = onOpenLyrics,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    modifier = Modifier.fillMaxSize(),
                )

                // Jewel Case flip overlay when toggled
                androidx.compose.animation.AnimatedVisibility(
                    visible = showCase,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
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
                        artworkUrl = remoteArtUrl,
                        durationMs = durationMs,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            DeckPositionScrubberRule(skin, position, durationMs, !controlsLocked, onSeekFraction)

            // Bottom transport + 7-seg readout row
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

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VinylTransportKey(
                        type = TransportKeyType.REW,
                        skin = skin,
                        enabled = !controlsLocked,
                        position = position,
                        durationMs = durationMs,
                        onTap = { if (hasPrevious) onPrevious() else onSeek(0L) },
                        onSeek = onSeek,
                        onScanningChanged = { isScanning = it },
                        modifier = Modifier.weight(1f).height(48.dp),
                    )
                    VinylTransportKey(
                        type = TransportKeyType.PLAY,
                        skin = skin,
                        isActive = isPlaying,
                        enabled = !controlsLocked,
                        position = position,
                        durationMs = durationMs,
                        onTap = onPlayPause,
                        onSeek = onSeek,
                        onScanningChanged = {},
                        modifier = Modifier.weight(1.25f).height(48.dp),
                    )
                    VinylTransportKey(
                        type = TransportKeyType.FF,
                        skin = skin,
                        enabled = !controlsLocked,
                        position = position,
                        durationMs = durationMs,
                        onTap = { if (hasNext) onNext() },
                        onSeek = onSeek,
                        onScanningChanged = { isScanning = it },
                        modifier = Modifier.weight(1f).height(48.dp),
                    )
                    VinylTransportKey(
                        type = TransportKeyType.EJECT,
                        skin = skin,
                        enabled = true,
                        position = position,
                        durationMs = durationMs,
                        onTap = onOpenQueue,
                        onSeek = onSeek,
                        onScanningChanged = {},
                        modifier = Modifier.weight(0.95f).height(48.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VinylTurntableStage(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    isPlaying: Boolean,
    controlsLocked: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    platterAngleRad: () -> Float,
    volumeLevel: Float,
    reduceMotion: Boolean,
    onPlayPause: () -> Unit,
    onToggleCase: () -> Unit,
    onOpenLyrics: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalPlatformContext.current
    val resolvedArt = artworkUrl?.takeIf { it.isNotBlank() } ?: song.thumbnailUrl
    val accent = skin.colors.accent.toComposeColor()
    val stripeColor = skin.colors.labelStripe.toComposeColor()
    val shellBg = skin.colors.shellBg.toComposeColor()
    val primaryInk = skin.panelLabelInk.toComposeColor()
    val density = LocalDensity.current

    // Sweep tonearm angle smoothly between parked rest & active groove
    val isDesktop = LocalIsDesktopLayout.current
    val progress = if (durationMs > 0L) {
        (position.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0.15f
    }

    BoxWithConstraints(modifier = modifier.padding(if (isDesktop) 16.dp else 10.dp)) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val desktopWideStage = isDesktop && maxWidth >= 560.dp
        val discRadius = if (desktopWideStage) {
            min(wPx * 0.34f, hPx * 0.45f).coerceAtLeast(88f)
        } else {
            (min(wPx * 0.44f, hPx * 0.45f)).coerceAtLeast(80f)
        }
        val labelRadius = discRadius * 0.36f
        val discCenter = if (desktopWideStage) {
            Offset((wPx * 0.44f).coerceAtLeast(discRadius + 16f), hPx * 0.49f)
        } else {
            Offset(wPx * 0.42f, hPx * 0.47f)
        }
        val armPivot = if (desktopWideStage) {
            Offset(
                (discCenter.x + discRadius * 1.24f).coerceAtMost(wPx - 36f),
                (discCenter.y - discRadius * 0.72f).coerceAtLeast(32f),
            )
        } else {
            Offset(wPx * 0.85f, hPx * 0.16f)
        }
        val armLength = if (desktopWideStage) {
            (hypot(discCenter.x - armPivot.x, discCenter.y - armPivot.y) * 0.90f).coerceAtLeast(discRadius * 0.86f)
        } else {
            (min(wPx, hPx) * 0.50f).coerceAtLeast(100f)
        }
        val baseAngle = if (desktopWideStage) {
            atan2(discCenter.y - armPivot.y, discCenter.x - armPivot.x)
        } else {
            0f
        }
        val targetArmAngle = if (desktopWideStage) {
            if (isPlaying) (baseAngle - 0.32f + progress * 0.30f) else (baseAngle - 0.64f)
        } else {
            if (isPlaying) 2.24f + progress * 0.24f else 1.88f
        }
        val armAngle by animateFloatAsState(
            targetValue = targetArmAngle,
            animationSpec = if (reduceMotion) snap() else tween(320, easing = FastOutSlowInEasing),
            label = "tonearmSweep",
        )
        val headPos = Offset(
            armPivot.x + cos(armAngle) * armLength,
            armPivot.y + sin(armAngle) * armLength,
        )

        // Platter & Grooved Vinyl Disc
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onToggleCase, onOpenLyrics) {
                    detectTapGestures(
                        onTap = { onToggleCase() },
                        onDoubleTap = { onOpenLyrics() },
                    )
                }
                .semantics {
                    contentDescription = "Vinyl platter spinning ${song.title}. Tap to flip to album cover, double-tap for lyrics."
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Strobe dots bezel rim around platter
                drawCircle(Color.Black.copy(alpha = 0.30f), radius = discRadius + 5.dp.toPx(), center = discCenter)
                drawCircle(Color(0xFF1A1816), radius = discRadius, center = discCenter)

                val deg = (platterAngleRad() * 180f / PI.toFloat())
                rotate(degrees = deg, pivot = discCenter) {
                    // Anisotropic specular sweep highlight across matte vinyl
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.Black.copy(alpha = 0.08f),
                                Color.White.copy(alpha = 0.05f),
                                Color.Black.copy(alpha = 0.14f),
                                Color.White.copy(alpha = 0.14f),
                            ),
                            center = discCenter,
                        ),
                        radius = discRadius,
                        center = discCenter,
                    )

                    // Concentric record grooves
                    var stepIdx = 0
                    var frac = 0.42f
                    while (frac < 0.965f) {
                        drawCircle(
                            color = if (stepIdx % 2 == 0) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                            radius = discRadius * frac,
                            center = discCenter,
                            style = Stroke(width = 0.7.dp.toPx()),
                        )
                        frac += 0.025f
                        stepIdx++
                    }

                    // Dead-wax inner lead-out band
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.35f),
                        radius = discRadius * 0.405f,
                        center = discCenter,
                        style = Stroke(width = 2.dp.toPx()),
                    )

                    // Sunset retro vinyl label base (covered cleanly when album art loads)
                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = listOf(lerp(shellBg, accent, 0.28f), Color(0xFF1A1412)),
                        ),
                        radius = labelRadius,
                        center = discCenter,
                    )
                    drawCircle(
                        brush = Brush.verticalGradient(listOf(stripeColor, accent)),
                        radius = labelRadius * 0.56f,
                        center = discCenter,
                    )
                }
            }

            // Rotating center artwork label cropped cleanly as a vinyl center circle
            val labelDiameterDp = with(density) { (labelRadius * 2f).toDp() }
            if (!resolvedArt.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (discCenter.x - labelRadius).roundToInt(),
                                (discCenter.y - labelRadius).roundToInt(),
                            )
                        }
                        .size(labelDiameterDp)
                        .graphicsLayer {
                            rotationZ = platterAngleRad() * 180f / PI.toFloat()
                        }
                        .clip(CircleShape)
                        .border(1.4.dp, Color.Black.copy(alpha = 0.45f), CircleShape),
                ) {
                    AsyncImage(
                        model = playerCoverRequest(context, resolvedArt).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Stationary center silver spindle & articulated gimbal Tonearm
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(Color(0xFFDCD8CE), radius = 5.5.dp.toPx(), center = discCenter)
                drawCircle(Color(0xFF23201D), radius = 2.2.dp.toPx(), center = discCenter)

                drawTonearmAssembly(
                    skin = skin,
                    pivot = armPivot,
                    headPos = headPos,
                    armAngle = armAngle,
                    isPlaying = isPlaying,
                )
            }

            // Interactive Tonearm Headshell button (>= 52dp accessible target)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (headPos.x - 26.dp.toPx()).roundToInt(),
                            (headPos.y - 26.dp.toPx()).roundToInt(),
                        )
                    }
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable(
                        enabled = !controlsLocked,
                        role = Role.Button,
                        onClick = onPlayPause,
                    )
                    .semantics {
                        contentDescription = if (isPlaying) {
                            "Lift tonearm to pause playback"
                        } else {
                            "Drop tonearm on vinyl to play"
                        }
                    },
            )
        }

        // Right-side vertical Pitch / Volume slider on turntable plinth
        VinylPitchVolumeSlider(
            skin = skin,
            fonts = fonts,
            volumeLevel = volumeLevel,
            onVolumeChange = onVolumeChange,
            onVolumeChangeFinished = onVolumeChangeFinished,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 48.dp, end = 4.dp),
        )

        // Track title/artist engraved plaque at bottom-left of turntable plinth
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .then(if (desktopWideStage) Modifier.widthIn(max = 280.dp) else Modifier.fillMaxWidth(0.76f))
                .padding(start = 6.dp, bottom = 4.dp),
        ) {
            Text(
                text = song.title.ifBlank { "Untitled Track" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.handwriting(size = if (desktopWideStage) 17.sp else 15.sp, color = primaryInk, weight = FontWeight.Bold),
            )
            Text(
                text = "${song.artist.ifBlank { "Unknown Artist" }} \u00B7 33\u2153 RPM",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = fonts.monoChip(
                    size = if (desktopWideStage) 9.5.sp else 8.5.sp,
                    color = primaryInk.copy(alpha = 0.72f),
                    letterSpacing = 0.6.sp,
                ),
            )
        }
    }
}

private fun DrawScope.drawTonearmAssembly(
    skin: DeckSkin,
    pivot: Offset,
    headPos: Offset,
    armAngle: Float,
    isPlaying: Boolean,
) {
    val panelBg = skin.colors.panelBg.toComposeColor()
    val accent = skin.colors.accent.toComposeColor()
    val accentDeep = skin.colors.accentDeep.toComposeColor()

    // Gimbal circular base plate
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(lerp(panelBg, Color.White, 0.35f), lerp(panelBg, Color.Black, 0.14f)),
            center = pivot,
            radius = 20.dp.toPx(),
        ),
        radius = 20.dp.toPx(),
        center = pivot,
    )
    drawCircle(Color.Black.copy(alpha = 0.25f), radius = 20.dp.toPx(), center = pivot, style = Stroke(1.dp.toPx()))

    // Counterweight behind pivot
    val back = Offset(-cos(armAngle), -sin(armAngle))
    drawLine(
        color = Color(0xFF3E3B37),
        start = pivot,
        end = pivot + back * 22.dp.toPx(),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = Color(0xFF56524C),
        radius = 7.dp.toPx(),
        center = pivot + back * 18.dp.toPx(),
    )

    // J-bent tonearm tube shaft
    val vec = headPos - pivot
    val bend = pivot + vec * 0.78f
    val path = Path().apply {
        moveTo(pivot.x, pivot.y)
        lineTo(bend.x, bend.y)
        lineTo(headPos.x, headPos.y)
    }
    drawPath(
        path,
        color = Color.Black.copy(alpha = 0.25f),
        style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path,
        color = Color(0xFF2B2D31),
        style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawCircle(Color(0xFF1F1D1B), radius = 6.dp.toPx(), center = pivot)
    drawCircle(Color(0xFF9EA4AC), radius = 2.5.dp.toPx(), center = pivot)

    // Headshell cartridge at tip
    rotate(degrees = (armAngle * 180f / PI.toFloat()) - 90f, pivot = headPos) {
        val shellW = 16.dp.toPx()
        val shellH = 30.dp.toPx()
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(
                    if (isPlaying) accent else skin.colors.keyTop.toComposeColor(),
                    if (isPlaying) accentDeep else skin.colors.keyBottom.toComposeColor(),
                ),
            ),
            topLeft = Offset(headPos.x - shellW / 2f, headPos.y - shellH / 2f),
            size = Size(shellW, shellH),
            cornerRadius = CornerRadius(7.dp.toPx()),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.35f),
            topLeft = Offset(headPos.x - shellW / 2f, headPos.y - shellH / 2f),
            size = Size(shellW, shellH),
            cornerRadius = CornerRadius(7.dp.toPx()),
            style = Stroke(1.dp.toPx()),
        )
    }
}

@Composable
private fun VinylPitchVolumeSlider(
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

    Column(
        modifier = modifier
            .width(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .border(0.9.dp, Color.Black.copy(alpha = 0.32f), RoundedCornerShape(10.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "VOL",
            style = fonts.monoChip(size = 7.5.sp, color = skin.panelLabelInk.toComposeColor()),
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(92.dp)
                .semantics { contentDescription = "Turntable pitch/volume fader, $pct percent" }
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
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(82.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(Color(0xFF191715)),
            )
            val offsetDp = ((1f - level) * 66f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = offsetDp)
                    .size(width = 24.dp, height = 14.dp)
                    .shadow(2.dp, RoundedCornerShape(3.dp))
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFE7E2D8))
                    .border(0.8.dp, Color.Black.copy(alpha = 0.5f), RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth(0.75f).height(2.dp).background(accent))
            }
        }
    }
}

@Composable
private fun VinylTransportKey(
    type: TransportKeyType,
    skin: DeckSkin,
    enabled: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    onTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onScanningChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
) {
    val top = if (isActive) skin.keyLitSurface.toComposeColor() else skin.colors.keyTop.toComposeColor()
    val bot = if (isActive) skin.colors.keyLit.toComposeColor() else skin.colors.keyBottom.toComposeColor()
    val ink = if (isActive) skin.keyLitInk.toComposeColor() else skin.keyInk.toComposeColor()

    val scope = rememberCoroutineScope()
    val latestTap by rememberUpdatedState(onTap)
    val latestSeek by rememberUpdatedState(onSeek)
    val latestPos by rememberUpdatedState(position)
    val latestDur by rememberUpdatedState(durationMs)
    val latestScan by rememberUpdatedState(onScanningChanged)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .shadow(2.dp, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(top, bot)))
            .border(1.dp, skin.colors.keyEdge.toComposeColor(), RoundedCornerShape(8.dp))
            .semantics {
                contentDescription = when (type) {
                    TransportKeyType.REW -> "Previous track, hold to rewind"
                    TransportKeyType.PLAY -> if (isActive) "Pause" else "Play"
                    TransportKeyType.FF -> "Next track, hold to fast forward"
                    TransportKeyType.PAUSE -> "Pause"
                    TransportKeyType.EJECT -> "Open queue"
                }
            }
            .pointerInput(enabled, type) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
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
                    if (scanning) {
                        latestScan(false)
                    } else if (up != null) {
                        latestTap()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = 20.dp, height = 14.dp)) {
            val w = size.width
            val h = size.height
            val cy = h / 2f
            when (type) {
                TransportKeyType.PLAY -> if (isActive) {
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
                TransportKeyType.PAUSE -> {
                    drawRect(ink, Offset(w * 0.24f, h * 0.14f), Size(w * 0.18f, h * 0.72f))
                    drawRect(ink, Offset(w * 0.58f, h * 0.14f), Size(w * 0.18f, h * 0.72f))
                }
            }
        }
    }
}
