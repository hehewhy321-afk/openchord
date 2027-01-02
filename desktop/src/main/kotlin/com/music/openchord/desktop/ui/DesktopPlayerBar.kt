package com.music.openchord.desktop.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.LiquidDownloadButton
import com.music.bitchord.ui.components.TrackDownloadUi
import com.music.bitchord.ui.icons.OpenChordLikeIcon
import com.music.bitchord.ui.player.ThinSlider
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.openchord.desktop.audio.PlaybackStateSnapshot

/**
 * Persistent bottom playback bar for the desktop window: artwork, title/artist,
 * local like toggle, transport controls, seek bar, elapsed/duration timestamps,
 * video/audio & download & minimal-mode controls, and responsive volume slider.
 */
@Composable
fun DesktopPlayerBar(
    currentSong: Song?,
    playbackState: PlaybackStateSnapshot,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onExpandPlayer: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    videoModeEnabled: Boolean = false,
    canSwitchAudioVideo: Boolean = false,
    onToggleVideoMode: () -> Unit = {},
    onToggleAudioVideoVersion: () -> Unit = {},
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    canDownload: Boolean = false,
    onToggleDownload: () -> Unit = {},
    minimalPlayerMode: Boolean = false,
    onToggleMinimalMode: () -> Unit = {},
    floatingLyricsEnabled: Boolean = false,
    onToggleFloatingLyrics: () -> Unit = {},
    connectedPeerCount: Int = 0,
    onOpenDevices: () -> Unit = {},
    showDownloadButton: Boolean = true,
    mixingActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val artShape = coverCornerShape(10.dp)
    val barShape = RoundedCornerShape(18.dp)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(barShape)
                .border(
                    width = 1.dp,
                    color = outlineColor.copy(alpha = 0.55f),
                    shape = barShape,
                ),
            shape = barShape,
            color = Color.Transparent,
            shadowElevation = 10.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                surfaceColor.copy(alpha = 0.94f),
                                surfaceColor.copy(alpha = 0.86f),
                            ),
                        ),
                    ),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompact = maxWidth < 840.dp
                val isWide = maxWidth > 1200.dp
                val horizontalPadding = if (isCompact) 10.dp else 16.dp
                val sectionGap = when {
                    isCompact -> 8.dp
                    isWide -> 20.dp
                    else -> 14.dp
                }
                val artSize = if (isCompact) 44.dp else 52.dp
                val actionButtonSize = if (isCompact) 28.dp else 32.dp
                val volumeWidth = when {
                    maxWidth < 760.dp -> 0.dp
                    isCompact -> 56.dp
                    isWide -> 116.dp
                    else -> 88.dp
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCompact) 78.dp else 84.dp)
                        .padding(horizontal = horizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(sectionGap),
                ) {
                    // Left: artwork, track info, and local like toggle
                    Row(
                        modifier = Modifier.weight(if (isCompact) 0.28f else 0.30f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(artShape)
                                .clickable(enabled = currentSong != null, onClick = onExpandPlayer)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(artSize)
                                    .clip(artShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (currentSong?.thumbnailUrl != null) {
                                    AsyncImage(
                                        model = currentSong.artworkAt(ROW_ART_PX),
                                        contentDescription = currentSong.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = BitChordIcons.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(if (isCompact) 20.dp else 24.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(if (isCompact) 8.dp else 12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentSong?.title ?: "Nothing playing",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = currentSong?.artist?.ifBlank { "OpenChord Desktop" }
                                            ?: "Pick a track to start",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (mixingActive) {
                                        val pulse = rememberInfiniteTransition(label = "mixingPulse")
                                        val dotAlpha by pulse.animateFloat(
                                            initialValue = 0.35f,
                                            targetValue = 1f,
                                            animationSpec = infiniteRepeatable(
                                                animation = tween(850, easing = LinearEasing),
                                                repeatMode = RepeatMode.Reverse,
                                            ),
                                            label = "mixingDotAlpha",
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            MaterialTheme.colorScheme.primary.copy(alpha = dotAlpha),
                                                        ),
                                                )
                                                Text(
                                                    text = "Mixing",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = onToggleLike,
                            enabled = currentSong != null,
                            modifier = Modifier.size(actionButtonSize),
                        ) {
                            OpenChordLikeIcon(
                                isLiked = isLiked,
                                contentDescription = if (isLiked) "Unlike" else "Like",
                                tint = if (isLiked) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (showDownloadButton && currentSong != null && canDownload) {
                            val dlUi = when {
                                downloadProgress != null -> TrackDownloadUi.Downloading(downloadProgress)
                                isDownloaded -> TrackDownloadUi.Downloaded
                                else -> TrackDownloadUi.Idle
                            }
                            Spacer(Modifier.width(2.dp))
                            LiquidDownloadButton(
                                state = dlUi,
                                onClick = onToggleDownload,
                                size = actionButtonSize,
                                iconSize = 16.dp,
                                tint = MaterialTheme.colorScheme.onSurface,
                                accent = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    // Center: transport controls + seek bar
                    Column(
                        modifier = Modifier.weight(0.42f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 8.dp),
                        ) {
                            IconButton(
                                onClick = onPrevious,
                                enabled = currentSong != null,
                                modifier = Modifier.size(if (isCompact) 30.dp else 34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(if (isCompact) 34.dp else 38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (playbackState.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    IconButton(
                                        onClick = onTogglePlayPause,
                                        enabled = currentSong != null,
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        Icon(
                                            imageVector = if (playbackState.isPlaying) {
                                                Icons.Rounded.Pause
                                            } else {
                                                BitChordIcons.Play
                                            },
                                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(if (isCompact) 18.dp else 20.dp),
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = onNext,
                                enabled = currentSong != null,
                                modifier = Modifier.size(if (isCompact) 30.dp else 34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        val durationMs = playbackState.durationMs.coerceAtLeast(0L)
                        val engineFraction = if (durationMs > 0L) {
                            (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        var scrubbing by remember { mutableStateOf(false) }
                        var scrubFraction by remember { mutableFloatStateOf(0f) }
                        val displayedFraction = if (scrubbing) scrubFraction else engineFraction
                        val displayedPosMs = if (scrubbing && durationMs > 0L) {
                            (scrubFraction * durationMs).toLong()
                        } else {
                            playbackState.positionMs
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 8.dp),
                        ) {
                            Text(
                                text = formatDurationMs(displayedPosMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ThinSlider(
                                value = displayedFraction,
                                onValueChange = { nextFrac ->
                                    scrubbing = true
                                    scrubFraction = nextFrac.coerceIn(0f, 1f)
                                },
                                onValueChangeFinished = {
                                    if (durationMs > 0L) {
                                        onSeekMs((scrubFraction * durationMs).toLong())
                                    }
                                    scrubbing = false
                                },
                                enabled = currentSong != null && durationMs > 0L,
                                isPlaying = playbackState.isPlaying,
                                idleHeight = 5.dp,
                                activeHeight = 9.dp,
                                touchHeight = 24.dp,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = MaterialTheme.colorScheme.surfaceVariant,
                                thumbColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp),
                            )
                            Text(
                                text = formatDurationMs(durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Right: video/audio, download, appearance, minimal mode, volume, expand
                    Row(
                        modifier = Modifier.weight(if (isCompact) 0.30f else 0.28f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            space = if (isCompact) 1.dp else 4.dp,
                            alignment = Alignment.End,
                        ),
                    ) {
                        if (currentSong != null && (currentSong.isVideo || canSwitchAudioVideo)) {
                            IconButton(
                                onClick = onToggleVideoMode,
                                modifier = Modifier.size(actionButtonSize),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OndemandVideo,
                                    contentDescription = if (videoModeEnabled) "Hide Video" else "Video Mode",
                                    tint = if (videoModeEnabled) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (!isCompact && canSwitchAudioVideo && currentSong.isVideo) {
                                IconButton(
                                    onClick = onToggleAudioVideoVersion,
                                    modifier = Modifier.size(actionButtonSize),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Audiotrack,
                                        contentDescription = "Switch to Audio Version",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        if (!isCompact) {
                            IconButton(
                                onClick = onOpenAppearance,
                                modifier = Modifier.size(actionButtonSize),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = "Player Appearance",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = onOpenDevices,
                            modifier = Modifier.size(actionButtonSize),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Devices,
                                contentDescription = if (connectedPeerCount > 0) {
                                    "Devices ($connectedPeerCount connected)"
                                } else {
                                    "Devices"
                                },
                                tint = if (connectedPeerCount > 0) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = onToggleFloatingLyrics,
                            modifier = Modifier.size(actionButtonSize),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = if (floatingLyricsEnabled) "Disable Floating Lyrics" else "Enable Floating Lyrics",
                                tint = if (floatingLyricsEnabled) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = onToggleMinimalMode,
                            modifier = Modifier.size(actionButtonSize),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = if (minimalPlayerMode) "Exit Minimal Mode" else "Minimal Mode",
                                tint = if (minimalPlayerMode) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        var lastNonZeroVolume by remember { mutableFloatStateOf(1f) }
                        val vol = playbackState.volume.coerceIn(0f, 1f)
                        if (vol > 0.01f) lastNonZeroVolume = vol

                        IconButton(
                            onClick = {
                                if (vol > 0.01f) onVolumeChange(0f)
                                else onVolumeChange(lastNonZeroVolume.coerceAtLeast(0.25f))
                            },
                            modifier = Modifier.size(actionButtonSize),
                        ) {
                            Icon(
                                imageVector = if (vol <= 0.01f) {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = if (vol <= 0.01f) "Unmute" else "Mute",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (volumeWidth > 0.dp) {
                            Slider(
                                value = vol,
                                onValueChange = onVolumeChange,
                                modifier = Modifier
                                    .width(volumeWidth)
                                    .height(22.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                ),
                            )
                        }
                        IconButton(
                            onClick = onExpandPlayer,
                            enabled = currentSong != null,
                            modifier = Modifier.size(actionButtonSize),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Expand Now Playing",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
}

private fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
