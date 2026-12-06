// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import com.music.bitchord.ui.theme.stableStatusBarInsets

/**
 * Classic Walkman deck layout:
 * - Header (`bitchord` wordmark + Like / Appearance / More actions)
 * - Source LED chip (`SPEAKER`, `BT`, `USB DAC`, `HI-RES`, etc.) + `NEXT` queue pill + `LYRICS` pill
 * - Interactive double-hairline progress scrubber
 * - Perforated dot speaker grille with twin spring-physics VU meters
 * - Recessed cassette / jewel-case bay next to 5-key mechanical transport column (portrait)
 *   or twin side-by-side panels (landscape)
 * - 7-segment `DSEG7 Classic` timer + perspective cylindrical volume dial
 */
@Composable
internal fun ClassicWalkmanLayout(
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
    var ejected by remember { mutableStateOf(false) }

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
            ?: if (outputFormat.bitPerfect) "BIT-PERF" else null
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
        val isCompactHeight = rootMaxHeight < 660.dp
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
                                .padding(horizontal = OpenDeckMetrics.pageMargin, vertical = 8.dp)
                        },
                    ),
                horizontalArrangement = Arrangement.spacedBy(if (isDesktop) desktopSpec.columnGapDp.dp else 14.dp),
            ) {
                // Left column: header, status row, scrubber, speaker + VU, timer + volume
                Column(
                    modifier = Modifier
                        .weight(1f)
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

                    ProgressScrubberRule(
                        skin = skin,
                        position = position,
                        durationMs = durationMs,
                        enabled = !controlsLocked,
                        onSeekFraction = onSeekFraction,
                    )

                    SpeakerPanel(
                        skin = skin,
                        fonts = fonts,
                        leftLevel = { motion.leftLevel },
                        rightLevel = { motion.rightLevel },
                        height = when {
                            isDesktop -> desktopSpec.speakerPanelHeightDp.dp
                            rootMaxHeight < 400.dp -> 118.dp
                            else -> 146.dp
                        },
                        modifier = if (isDesktop) Modifier.weight(1f) else Modifier.weight(1f, fill = false),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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

                // Right column: cassette/case bay + horizontal transport keys
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                        ejected = ejected,
                        reduceMotion = reduceMotion,
                        onToggleFlip = { showCase = !showCase },
                        onOpenLyrics = onOpenLyrics,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    DeckKeyColumn(
                        skin = skin,
                        fonts = fonts,
                        isPlaying = isPlaying,
                        controlsLocked = controlsLocked,
                        hasPrevious = hasPrevious,
                        hasNext = hasNext,
                        position = position,
                        durationMs = durationMs,
                        vertical = false,
                        onPlayPause = onPlayPause,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onSeek = onSeek,
                        onEject = {
                            ejected = !ejected
                            onOpenQueue()
                        },
                        onScanningChanged = { isScanning = it },
                    )
                }
            }
        } else {
            // Portrait Classic Walkman layout (anchored cleanly to 480dp max content width)
            Column(
                modifier = Modifier
                    .widthIn(max = OpenDeckMetrics.maxContentWidth)
                    .fillMaxSize()
                    .then(if (isCompactHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = OpenDeckMetrics.pageMargin, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp),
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

                ProgressScrubberRule(
                    skin = skin,
                    position = position,
                    durationMs = durationMs,
                    enabled = !controlsLocked,
                    onSeekFraction = onSeekFraction,
                )

                val speakerH = when {
                    rootMaxHeight < 660.dp -> 140.dp
                    rootMaxHeight < 760.dp -> 162.dp
                    else -> OpenDeckMetrics.speakerHeight
                }
                SpeakerPanel(
                    skin = skin,
                    fonts = fonts,
                    leftLevel = { motion.leftLevel },
                    rightLevel = { motion.rightLevel },
                    height = speakerH,
                )

                val deckModifier = if (isCompactHeight) {
                    Modifier
                        .fillMaxWidth()
                        .height(318.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                }

                Row(
                    modifier = deckModifier,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
                        ejected = ejected,
                        reduceMotion = reduceMotion,
                        onToggleFlip = { showCase = !showCase },
                        onOpenLyrics = onOpenLyrics,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )

                    DeckKeyColumn(
                        skin = skin,
                        fonts = fonts,
                        isPlaying = isPlaying,
                        controlsLocked = controlsLocked,
                        hasPrevious = hasPrevious,
                        hasNext = hasNext,
                        position = position,
                        durationMs = durationMs,
                        vertical = true,
                        onPlayPause = onPlayPause,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onSeek = onSeek,
                        onEject = {
                            ejected = !ejected
                            onOpenQueue()
                        },
                        onScanningChanged = { isScanning = it },
                        modifier = Modifier
                            .width(OpenDeckMetrics.keyPanelWidth)
                            .fillMaxHeight(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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

/** Leaf wrapper reading `position.positionMs` so scrubber updates isolate invalidations. */
@Composable
private fun ProgressScrubberRule(
    skin: DeckSkin,
    position: PlaybackPosition,
    durationMs: Long,
    enabled: Boolean,
    onSeekFraction: (Float) -> Unit,
) {
    val progress = if (durationMs > 0L) {
        (position.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    DeckProgressRule(
        skin = skin,
        progress = progress,
        enabled = enabled,
        onSeekFraction = onSeekFraction,
    )
}
