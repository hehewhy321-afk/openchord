// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.appearance.DeckLayoutId
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.theme.stableStatusBarInsets

/**
 * Hosts the active OpenDeck hardware layout inside BitChord's Now Playing screen,
 * driven directly by BitChord's existing playback state and callbacks.
 */
@Composable
internal fun OpenDeckNowPlayingHost(
    layoutId: DeckLayoutId,
    skin: DeckSkin,
    song: Song,
    remoteArtUrl: String?,
    isPlaying: Boolean,
    isLoading: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    queue: List<Song>,
    queueIndex: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    likeStatus: LikeStatus,
    controlsLocked: Boolean,
    volumeLevel: Float,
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
    @Suppress("UNUSED_PARAMETER") onResetToClassic: () -> Unit,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    onCloseSubpanel: () -> Unit,
    lyricsOverlayContent: @Composable () -> Unit,
    queueOverlayContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onRequestCollapse: (() -> Unit)? = null,
) {
    val pageBg = skin.colors.pageBg.toComposeColor()
    val isDesktop = LocalIsDesktopLayout.current
    val desktopCollapse = if (isDesktop) onRequestCollapse else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg),
    ) {
        if (lyricsOpen || queueOpen) {
            // Preserve BitChord's native word-synced lyrics and queue overlays cleanly.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEE101012))
                    .then(
                        if (isDesktop) Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                        else Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.union(stableStatusBarInsets()))
                            .navigationBarsPadding(),
                    ),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artist,
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onCloseSubpanel) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Back to deck",
                                tint = Color.White,
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (lyricsOpen) lyricsOverlayContent() else queueOverlayContent()
                    }
                }
            }
        } else {
            when (layoutId) {
                DeckLayoutId.CLASSIC -> ClassicWalkmanLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.SOUND_MAN_III -> SoundManLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.COMPACT_DECK -> CompactDeckLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.VINYL_DECK -> VinylDeckLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.FLOPPY_DECK -> FloppyDeckLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.REEL_DECK -> ReelDeckLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.BOOM_BOX -> BoomBoxLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.HIFI_RACK -> HiFiRackLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )

                DeckLayoutId.DECK_SHELL -> DeckShellLayout(
                    skin = skin,
                    song = song,
                    remoteArtUrl = remoteArtUrl,
                    isPlaying = isPlaying,
                    position = position,
                    durationMs = durationMs,
                    queue = queue,
                    queueIndex = queueIndex,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    likeStatus = likeStatus,
                    controlsLocked = controlsLocked,
                    volumeLevel = volumeLevel,
                    motionVisible = !lyricsOpen && !queueOpen,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onSeekFraction = onSeekFraction,
                    onToggleLike = onToggleLike,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenOutput = onOpenOutput,
                    onOpenMenu = onOpenMenu,
                    onOpenAppearance = onOpenAppearance,
                    onCollapse = desktopCollapse,
                )
            }
            if (!isDesktop && onRequestCollapse != null) {
                IconButton(
                    onClick = onRequestCollapse,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing.union(stableStatusBarInsets()))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.28f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse player",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}
