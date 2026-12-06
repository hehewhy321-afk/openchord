// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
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
import com.music.bitchord.ui.player.DesktopPlayerTier
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.theme.stableStatusBarInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private data class SoundManQuickSwatch(
    val themeId: String,
    val label: String,
    val dotColor: Color,
)

private val SOUNDMAN_QUICK_SWATCHES = listOf(
    SoundManQuickSwatch("soundman_iii", "Cobalt", Color(0xFFD82E7A)),
    SoundManQuickSwatch("soundman_mustard", "Mustard", Color(0xFFE0B422)),
    SoundManQuickSwatch("soundman_mint", "Mint", Color(0xFF4AD0A7)),
    SoundManQuickSwatch("soundman_crimson", "Crimson", Color(0xFFD43A3A)),
    SoundManQuickSwatch("soundman_obsidian", "Obsidian", Color(0xFF31343D)),
    SoundManQuickSwatch("soundman_cream", "Cream", Color(0xFFE7DEC8)),
)

/**
 * SoundMan III pocket sports cassette player:
 * - Smoked glass asymmetric cassette door (top-left accent triangle + bottom-right dot matrix)
 * - Frosted translucent waffle-grid cassette shell rotating vertically, flipping to Jewel Case
 * - Luminous PLAY/PAUSE key, silver mechanical keys, vertical chrome slider fader
 * - Quick theme swatch bar + tape/case flip + SoundMan wordmark & BitChord action bar
 */
@Composable
internal fun SoundManLayout(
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
    val deckThemeId by PlayerSettings.deckThemeId.collectAsState()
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
            .background(
                Brush.verticalGradient(
                    listOf(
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
        val keyPlayH = if (isDesktop && desktopSpec.tier != DesktopPlayerTier.COMPACT) 64.dp else 52.dp
        val keySecH = if (isDesktop && desktopSpec.tier != DesktopPlayerTier.COMPACT) 58.dp else 48.dp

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
                SoundManSmokedDoor(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = remoteArtUrl,
                    sourceBadge = sourceChipLabel,
                    position = position,
                    durationMs = durationMs,
                    reelAngleRad = { motion.reelAngleRad },
                    showCase = showCase,
                    reduceMotion = reduceMotion,
                    onToggleFlip = { showCase = !showCase },
                    onOpenLyrics = onOpenLyrics,
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight(),
                )

                Column(
                    modifier = Modifier
                        .weight(0.54f)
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
                        DeckSourceChip(
                            skin = skin,
                            fonts = fonts,
                            label = sourceChipLabel,
                            isPlaying = isPlaying,
                            onClick = onOpenOutput,
                        )
                        NextStatusBar(
                            skin = skin,
                            fonts = fonts,
                            nextText = nextLabel,
                            onQueueTap = onOpenQueue,
                            onLyricsTap = onOpenLyrics,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    DeckPositionScrubberRule(
                        skin = skin,
                        position = position,
                        durationMs = durationMs,
                        enabled = !controlsLocked,
                        onSeekFraction = onSeekFraction,
                    )

                    if (isDesktop) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SingleVuMeter(
                                skin = skin,
                                fonts = fonts,
                                level = { motion.leftLevel },
                                caption = "LEFT",
                                modifier = Modifier.weight(1f),
                            )
                            SingleVuMeter(
                                skin = skin,
                                fonts = fonts,
                                level = { motion.rightLevel },
                                caption = "RIGHT",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoundManMechanicalKey(
                                    skin = skin,
                                    isLuminousPlay = true,
                                    isPlaying = isPlaying,
                                    type = TransportKeyType.PLAY,
                                    enabled = !controlsLocked,
                                    position = position,
                                    durationMs = durationMs,
                                    onTap = onPlayPause,
                                    onSeek = onSeek,
                                    onScanningChanged = { isScanning = it },
                                    modifier = Modifier.weight(1.3f).height(keyPlayH),
                                )
                                SoundManMechanicalKey(
                                    skin = skin,
                                    isLuminousPlay = false,
                                    isPlaying = isPlaying,
                                    type = TransportKeyType.FF,
                                    enabled = !controlsLocked,
                                    position = position,
                                    durationMs = durationMs,
                                    onTap = { if (hasNext) onNext() },
                                    onSeek = onSeek,
                                    onScanningChanged = { isScanning = it },
                                    modifier = Modifier.weight(1f).height(keyPlayH),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoundManMechanicalKey(
                                    skin = skin,
                                    isLuminousPlay = false,
                                    isPlaying = isPlaying,
                                    type = TransportKeyType.REW,
                                    enabled = !controlsLocked,
                                    position = position,
                                    durationMs = durationMs,
                                    onTap = { if (hasPrevious) onPrevious() else onSeek(0L) },
                                    onSeek = onSeek,
                                    onScanningChanged = { isScanning = it },
                                    modifier = Modifier.weight(1f).height(keySecH),
                                )
                                SoundManMechanicalKey(
                                    skin = skin,
                                    isLuminousPlay = false,
                                    isPlaying = isPlaying,
                                    type = TransportKeyType.EJECT,
                                    enabled = true,
                                    position = position,
                                    durationMs = durationMs,
                                    onTap = onOpenQueue,
                                    onSeek = onSeek,
                                    onScanningChanged = {},
                                    modifier = Modifier.weight(1f).height(keySecH),
                                )
                            }
                        }

                        SoundManVerticalVolumeFader(
                            skin = skin,
                            volumeLevel = volumeLevel,
                            onVolumeChange = onVolumeChange,
                            onVolumeChangeFinished = onVolumeChangeFinished,
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }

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
                        SoundManQuickSwatchBar(
                            skin = skin,
                            fonts = fonts,
                            activeThemeId = deckThemeId,
                            showCase = showCase,
                            onSelectThemeId = { PlayerSettings.setDeckThemeId(it) },
                            onToggleCase = { showCase = !showCase },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
            // Portrait SoundMan III sports walkman
            Column(
                modifier = Modifier
                    .widthIn(max = OpenDeckMetrics.maxContentWidth)
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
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
                    DeckSourceChip(
                        skin = skin,
                        fonts = fonts,
                        label = sourceChipLabel,
                        isPlaying = isPlaying,
                        onClick = onOpenOutput,
                    )
                    NextStatusBar(
                        skin = skin,
                        fonts = fonts,
                        nextText = nextLabel,
                        onQueueTap = onOpenQueue,
                        onLyricsTap = onOpenLyrics,
                        modifier = Modifier.weight(1f),
                    )
                }

                DeckPositionScrubberRule(
                    skin = skin,
                    position = position,
                    durationMs = durationMs,
                    enabled = !controlsLocked,
                    onSeekFraction = onSeekFraction,
                )

                // Twin micro-VU meters right above the main cassette door + key bay
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SingleVuMeter(
                        skin = skin,
                        fonts = fonts,
                        level = { motion.leftLevel },
                        caption = "LEFT",
                        modifier = Modifier.weight(1f),
                    )
                    SingleVuMeter(
                        skin = skin,
                        fonts = fonts,
                        level = { motion.rightLevel },
                        caption = "RIGHT",
                        modifier = Modifier.weight(1f),
                    )
                }

                // Main pocket body: Smoked-Glass Door (left) + Metallic Keys & Volume Fader (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SoundManSmokedDoor(
                        skin = skin,
                        fonts = fonts,
                        song = song,
                        artworkUrl = remoteArtUrl,
                        sourceBadge = sourceChipLabel,
                        position = position,
                        durationMs = durationMs,
                        reelAngleRad = { motion.reelAngleRad },
                        showCase = showCase,
                        reduceMotion = reduceMotion,
                        onToggleFlip = { showCase = !showCase },
                        onOpenLyrics = onOpenLyrics,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )

                    Column(
                        modifier = Modifier
                            .width(74.dp)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        SoundManMechanicalKey(
                            skin = skin,
                            isLuminousPlay = true,
                            isPlaying = isPlaying,
                            type = TransportKeyType.PLAY,
                            enabled = !controlsLocked,
                            position = position,
                            durationMs = durationMs,
                            onTap = onPlayPause,
                            onSeek = onSeek,
                            onScanningChanged = { isScanning = it },
                            modifier = Modifier.fillMaxWidth().height(68.dp),
                        )
                        SoundManMechanicalKey(
                            skin = skin,
                            isLuminousPlay = false,
                            isPlaying = isPlaying,
                            type = TransportKeyType.FF,
                            enabled = !controlsLocked,
                            position = position,
                            durationMs = durationMs,
                            onTap = { if (hasNext) onNext() },
                            onSeek = onSeek,
                            onScanningChanged = { isScanning = it },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                        )
                        SoundManMechanicalKey(
                            skin = skin,
                            isLuminousPlay = false,
                            isPlaying = isPlaying,
                            type = TransportKeyType.REW,
                            enabled = !controlsLocked,
                            position = position,
                            durationMs = durationMs,
                            onTap = { if (hasPrevious) onPrevious() else onSeek(0L) },
                            onSeek = onSeek,
                            onScanningChanged = { isScanning = it },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                        )
                        SoundManMechanicalKey(
                            skin = skin,
                            isLuminousPlay = false,
                            isPlaying = isPlaying,
                            type = TransportKeyType.EJECT,
                            enabled = true,
                            position = position,
                            durationMs = durationMs,
                            onTap = onOpenQueue,
                            onSeek = onSeek,
                            onScanningChanged = {},
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        )
                        SoundManVerticalVolumeFader(
                            skin = skin,
                            volumeLevel = volumeLevel,
                            onVolumeChange = onVolumeChange,
                            onVolumeChangeFinished = onVolumeChangeFinished,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                }

                // Bottom timer + SoundMan quick-swatch / view toggle pill bar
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
                    SoundManQuickSwatchBar(
                        skin = skin,
                        fonts = fonts,
                        activeThemeId = deckThemeId,
                        showCase = showCase,
                        onSelectThemeId = { PlayerSettings.setDeckThemeId(it) },
                        onToggleCase = { showCase = !showCase },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundManSmokedDoor(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    sourceBadge: String,
    position: PlaybackPosition,
    durationMs: Long,
    reelAngleRad: () -> Float,
    showCase: Boolean,
    reduceMotion: Boolean,
    onToggleFlip: () -> Unit,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = skin.colors.accent.toComposeColor()
    val doorShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp)
    val flipDeg by animateFloatAsState(
        targetValue = if (showCase) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(480, easing = FastOutSlowInEasing),
        label = "soundManDoorFlip",
    )
    val camDist = with(LocalDensity.current) { 14.dp.toPx() * 8f }

    Box(
        modifier = modifier
            .shadow(6.dp, doorShape)
            .clip(doorShape)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF0C0B0E), Color(0xFF1D1C21), Color(0xFF111014)),
                ),
            )
            .border(2.dp, Color.Black.copy(alpha = 0.72f), doorShape)
            .pointerInput(onToggleFlip, onOpenLyrics) {
                detectTapGestures(
                    onTap = { onToggleFlip() },
                    onDoubleTap = { onOpenLyrics() },
                )
            }
            .semantics {
                contentDescription = if (showCase) {
                    "SoundMan jewel case for ${song.title}. Tap to show translucent cassette, double-tap for lyrics."
                } else {
                    "SoundMan smoked glass door for ${song.title}. Tap to show album cover, double-tap for lyrics."
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(11.dp)
                .graphicsLayer {
                    rotationY = flipDeg
                    cameraDistance = camDist
                },
            contentAlignment = Alignment.Center,
        ) {
            if (flipDeg <= 90f) {
                SoundManFrostedCassette(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    sourceBadge = sourceBadge,
                    position = position,
                    durationMs = durationMs,
                    reelAngleRad = reelAngleRad,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationY = 180f },
                ) {
                    CaseView(
                        skin = skin,
                        fonts = fonts,
                        song = song,
                        artworkUrl = artworkUrl,
                        durationMs = durationMs,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Smoked acrylic door sheen + signature top-left accent corner + bottom-right dot triangle
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent, Color.White.copy(alpha = 0.05f)),
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
            )
            val tri = min(w, h) * 0.25f
            val triPath = Path().apply {
                moveTo(10.dp.toPx(), 10.dp.toPx())
                lineTo(10.dp.toPx() + tri, 10.dp.toPx())
                lineTo(10.dp.toPx(), 10.dp.toPx() + tri)
                close()
            }
            drawPath(triPath, color = accent)
            drawPath(triPath, color = Color.White.copy(alpha = 0.35f), style = Stroke(1.dp.toPx()))

            val rows = 7
            val zone = min(w, h) * 0.28f
            val step = zone / rows
            val dotR = (step * 0.30f).coerceIn(1.5.dp.toPx(), 3.dp.toPx())
            for (r in 0 until rows) {
                val count = r + 1
                val y = h - 12.dp.toPx() - (rows - 1 - r) * step
                for (c in 0 until count) {
                    val x = w - 12.dp.toPx() - (count - 1 - c) * step
                    drawCircle(color = accent, radius = dotR, center = Offset(x, y))
                }
            }
        }
    }
}

@Composable
private fun SoundManFrostedCassette(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    sourceBadge: String,
    position: PlaybackPosition,
    durationMs: Long,
    reelAngleRad: () -> Float,
    modifier: Modifier = Modifier,
) {
    val labelBg = skin.colors.labelBg.toComposeColor()
    val accent = skin.colors.accent.toComposeColor()
    val labelInk = Color(DeckColorContrast.contrastInkFor(skin.colors.labelBg))
    val mutedInk = lerp(labelInk, labelBg, 0.36f)
    val durationText = remember(durationMs) { formatDeckDuration(durationMs) }

    Box(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFD9DBDF), Color(0xFFC5C7CB), Color(0xFFA2A5AA)),
                ),
            )
            .border(1.2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
    ) {
        // Static translucent frosted shell molding + waffle grid + left bridge
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val step = 5.dp.toPx()
            val gridPaintColor = Color.Black.copy(alpha = 0.08f)
            var gx = 0f
            while (gx < w) {
                drawLine(gridPaintColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 0.7f)
                gx += step
            }
            var gy = 0f
            while (gy < h) {
                drawLine(gridPaintColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 0.7f)
                gy += step
            }

            // Left tape-head bridge
            val bridge = Path().apply {
                moveTo(0f, h * 0.14f)
                lineTo(w * 0.24f, h * 0.21f)
                lineTo(w * 0.24f, h * 0.79f)
                lineTo(0f, h * 0.86f)
                close()
            }
            drawPath(bridge, color = Color(0xFFB7BAC0))
            drawPath(bridge, color = Color.Black.copy(alpha = 0.30f), style = Stroke(1.dp.toPx()))
            val holeColor = Color(0xFF1A191D)
            drawCircle(holeColor, radius = w * 0.025f, center = Offset(w * 0.11f, h * 0.27f))
            drawCircle(holeColor, radius = w * 0.025f, center = Offset(w * 0.11f, h * 0.73f))
            drawRect(holeColor, Offset(w * 0.135f, h * 0.37f), Size(w * 0.042f, w * 0.042f))
            drawRect(holeColor, Offset(w * 0.135f, h * 0.59f), Size(w * 0.042f, w * 0.042f))
        }

        // Right-side cream label strip + dynamic twin vertical hubs
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 42.dp, top = 14.dp, end = 12.dp, bottom = 14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(labelBg)
                .border(0.8.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(7.dp)),
        ) {
            // Vertical label metadata on right + spinning hubs on left/center
            Row(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                // Dark tape window slot with twin spinning hubs
                val isDesktopCassette = LocalIsDesktopLayout.current
                Box(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF18161B)),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val progress = if (durationMs > 0L) {
                            (position.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0.25f
                        }
                        val topC = Offset(w / 2f, h * 0.26f)
                        val botC = Offset(w / 2f, h * 0.74f)
                        val hubR = (w * 0.28f).coerceIn(10.dp.toPx(), 18.dp.toPx())
                        val minR = hubR * 1.25f
                        val maxR = if (isDesktopCassette) {
                            min(w * 0.44f, h * 0.21f).coerceAtLeast(minR + 4.dp.toPx())
                        } else {
                            (w * 0.44f).coerceAtLeast(minR + 5.dp.toPx())
                        }
                        val minSq = minR * minR
                        val maxSq = maxR * maxR
                        val topPack = sqrt((maxSq - progress * (maxSq - minSq)).toDouble()).toFloat()
                        val botPack = sqrt((minSq + progress * (maxSq - minSq)).toDouble()).toFloat()

                        drawCircle(Color(0xFF281D18), radius = topPack, center = topC)
                        drawCircle(Color(0xFF281D18), radius = botPack, center = botC)

                        val deg = (reelAngleRad() * 180f / PI.toFloat())
                        drawSoundManHub(topC, hubR, deg, accent)
                        drawSoundManHub(botC, hubR, deg, accent)
                    }
                }

                Spacer(Modifier.width(8.dp))

                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF424347))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "SOUNDMAN",
                            style = fonts.monoChip(size = 7.sp, color = Color.White, letterSpacing = 0.7.sp),
                            maxLines = 1,
                        )
                    }

                    Column {
                        Text(
                            text = song.title.ifBlank { "Untitled" },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.handwriting(size = 13.5.sp, color = labelInk),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = song.artist.ifBlank { "Artist" },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.uiBody(size = 10.sp, color = mutedInk),
                        )
                    }

                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(accent),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${sourceBadge.uppercase()} \u00B7 $durationText",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.monoChip(size = 7.5.sp, color = mutedInk),
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSoundManHub(center: Offset, radius: Float, angleDeg: Float, accent: Color) {
    drawCircle(Color(0xFFDCD8CE), radius = radius, center = center)
    drawCircle(Color(0xFF17161B), radius = radius * 0.48f, center = center)
    rotate(angleDeg, pivot = center) {
        val teeth = 6
        for (i in 0 until teeth) {
            val startAngle = i * 60f
            drawArc(
                color = if (i == 0) accent else Color.White.copy(alpha = 0.9f),
                startAngle = startAngle,
                sweepAngle = 32f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.74f, center.y - radius * 0.74f),
                size = Size(radius * 1.48f, radius * 1.48f),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Butt),
            )
        }
    }
}

@Composable
private fun SoundManMechanicalKey(
    skin: DeckSkin,
    isLuminousPlay: Boolean,
    isPlaying: Boolean,
    type: TransportKeyType,
    enabled: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    onTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onScanningChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var fingerDown by remember { mutableStateOf(false) }
    val travel by animateDpAsState(
        targetValue = if (fingerDown) 3.5.dp else 0.dp,
        animationSpec = tween(55),
        label = "smKeyOffset",
    )

    val lit = skin.colors.keyLit.toComposeColor()
    val topCol = if (isLuminousPlay) lerp(lit, Color.White, 0.25f) else Color(0xFFE7EAEE)
    val botCol = if (isLuminousPlay) lerp(lit, Color.Black, 0.14f) else Color(0xFFB7BDC4)
    val edgeCol = if (isLuminousPlay) skin.colors.keyLitEdge.toComposeColor() else Color(0xFF6B7178)
    val glyphCol = if (isLuminousPlay) skin.keyLitInk.toComposeColor() else Color(0xFF1D1E22)

    val a11y = when (type) {
        TransportKeyType.PLAY, TransportKeyType.PAUSE -> if (isPlaying) "Pause" else "Play"
        TransportKeyType.FF -> "Next track, hold to fast forward"
        TransportKeyType.REW -> "Previous track, hold to rewind"
        TransportKeyType.EJECT -> "Open queue"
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
            .semantics { contentDescription = a11y }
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
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.36f)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 4.dp)
                .offset(y = travel)
                .shadow(if (isLuminousPlay && isPlaying) 8.dp else 3.dp, RoundedCornerShape(9.dp), spotColor = lit)
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.verticalGradient(listOf(topCol, botCol)))
                .border(1.2.dp, edgeCol, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(width = 24.dp, height = 16.dp)) {
                val w = size.width
                val h = size.height
                when {
                    isLuminousPlay && isPlaying -> {
                        val tri = Path().apply {
                            moveTo(w * 0.12f, h * 0.16f)
                            lineTo(w * 0.50f, h * 0.50f)
                            lineTo(w * 0.12f, h * 0.84f)
                            close()
                        }
                        drawPath(tri, glyphCol)
                        drawRect(glyphCol, Offset(w * 0.60f, h * 0.18f), Size(w * 0.12f, h * 0.64f))
                        drawRect(glyphCol, Offset(w * 0.78f, h * 0.18f), Size(w * 0.12f, h * 0.64f))
                    }
                    isLuminousPlay -> {
                        val tri = Path().apply {
                            moveTo(w * 0.28f, h * 0.14f)
                            lineTo(w * 0.78f, h * 0.50f)
                            lineTo(w * 0.28f, h * 0.86f)
                            close()
                        }
                        drawPath(tri, glyphCol)
                    }
                    type == TransportKeyType.FF -> {
                        for (off in listOf(0.14f, 0.48f)) {
                            val tri = Path().apply {
                                moveTo(w * off, h * 0.20f)
                                lineTo(w * (off + 0.34f), h * 0.50f)
                                lineTo(w * off, h * 0.80f)
                                close()
                            }
                            drawPath(tri, glyphCol)
                        }
                    }
                    type == TransportKeyType.REW -> {
                        for (off in listOf(0.52f, 0.86f)) {
                            val tri = Path().apply {
                                moveTo(w * off, h * 0.20f)
                                lineTo(w * (off - 0.34f), h * 0.50f)
                                lineTo(w * off, h * 0.80f)
                                close()
                            }
                            drawPath(tri, glyphCol)
                        }
                    }
                    type == TransportKeyType.EJECT -> {
                        val tri = Path().apply {
                            moveTo(w * 0.50f, h * 0.16f)
                            lineTo(w * 0.80f, h * 0.56f)
                            lineTo(w * 0.20f, h * 0.56f)
                            close()
                        }
                        drawPath(tri, glyphCol)
                        drawRect(glyphCol, Offset(w * 0.20f, h * 0.68f), Size(w * 0.60f, h * 0.14f))
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun SoundManVerticalVolumeFader(
    skin: DeckSkin,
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
            .width(48.dp)
            .semantics { contentDescription = "Volume fader, $pct percent" }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val pad = 14.dp.toPx()
                    val usable = (size.height - pad * 2).coerceAtLeast(1f)
                    val next = (1f - (pos.y - pad) / usable).coerceIn(0f, 1f)
                    latestOnChange(next)
                    latestOnFinish()
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { start ->
                        val pad = 14.dp.toPx()
                        val usable = (size.height - pad * 2).coerceAtLeast(1f)
                        val next = (1f - (start.y - pad) / usable).coerceIn(0f, 1f)
                        dragLevel = next
                        latestOnChange(next)
                    },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val pad = 14.dp.toPx()
                        val usable = (size.height - pad * 2).coerceAtLeast(1f)
                        val next = (1f - (change.position.y - pad) / usable).coerceIn(0f, 1f)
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
        val h = maxHeight.coerceAtLeast(80.dp)
        val usable = (h - 28.dp).coerceAtLeast(24.dp)
        val thumbOffsetY = (1f - level) * usable.value

        Box(
            modifier = Modifier
                .width(6.dp)
                .height(usable + 8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF1E1B20))
                .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(3.dp)),
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .offset(y = thumbOffsetY.dp)
                .size(24.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFFF6F7F9), Color(0xFFBDC2C9))))
                .border(1.dp, Color.Black.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

@Composable
private fun SoundManQuickSwatchBar(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    activeThemeId: String,
    showCase: Boolean,
    onSelectThemeId: (String) -> Unit,
    onToggleCase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(OpenDeckMetrics.bottomRowHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(0.9.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SOUNDMAN_QUICK_SWATCHES.forEach { sw ->
                val selected = activeThemeId == sw.themeId
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(sw.dotColor)
                        .border(
                            width = if (selected) 2.dp else 0.8.dp,
                            color = if (selected) Color.White else Color.Black.copy(alpha = 0.4f),
                            shape = CircleShape,
                        )
                        .semantics { contentDescription = "SoundMan ${sw.label} colorway" }
                        .clickable(role = Role.Button) { onSelectThemeId(sw.themeId) },
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(skin.colors.accent.toComposeColor())
                .clickable(role = Role.Button, onClick = onToggleCase)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (showCase) "TAPE" else "COVER",
                style = fonts.monoChip(
                    size = 8.5.sp,
                    color = Color(DeckColorContrast.contrastInkFor(skin.colors.accent)),
                ),
            )
        }
    }
}
