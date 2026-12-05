// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player.styles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalMinimalPlayerMode
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.PlayerSettings
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Immutable
data class ModernPlayerParams(
    val layout: PlayerAppearanceLayout,
    val song: Song,
    val remoteArtUrl: String?,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val queue: List<Song>,
    val queueIndex: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val likeStatus: LikeStatus?,
    val lyrics: List<LyricLine>?,
    val controlsLocked: Boolean,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekMs: (Long) -> Unit,
    val onSeekFraction: (Float) -> Unit,
    val onToggleLike: () -> Unit,
    val onOpenLyrics: () -> Unit,
    val onOpenQueue: () -> Unit,
    val onOpenAppearance: () -> Unit,
    val onOpenMenu: () -> Unit,
    val onClose: () -> Unit,
    val onJumpToQueueIndex: (Int) -> Unit,
    val playbackPosition: PlaybackPosition? = null,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val onToggleShuffle: () -> Unit = {},
    val onCycleRepeat: () -> Unit = {},
    val onOpenArtist: (String?, String) -> Unit = { _, _ -> },
    val onOpenAlbum: (String) -> Unit = {},
)

@Composable
internal fun ModernStyleHeader(
    params: ModernPlayerParams,
    tint: Color = Color.White,
    pillBg: Color = Color.White.copy(alpha = 0.12f),
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val hideNavBar by PlayerSettings.hideNavBarInPlayer.collectAsStateWithLifecycle()
    val minimalMode = hideNavBar || LocalMinimalPlayerMode.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(pillBg)
                .clickable {
                    haptics.play(Haptic.Tap)
                    params.onClose()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Collapse player",
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        if (!minimalMode) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderPillIcon(
                    onClick = {
                        haptics.play(Haptic.Tap)
                        params.onOpenAppearance()
                    },
                    bg = pillBg,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Player appearance",
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                HeaderPillIcon(
                    onClick = {
                        haptics.play(Haptic.Tap)
                        params.onOpenQueue()
                    },
                    bg = pillBg,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = tint,
                        modifier = Modifier.size(19.dp),
                    )
                }
                HeaderPillIcon(
                    onClick = {
                        haptics.play(Haptic.Tap)
                        params.onOpenLyrics()
                    },
                    bg = pillBg,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Lyrics",
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                HeaderPillIcon(
                    onClick = {
                        haptics.play(Haptic.Tap)
                        params.onOpenMenu()
                    },
                    bg = pillBg,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "More options",
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeaderPillIcon(
    onClick: () -> Unit,
    bg: Color,
    size: Dp = 40.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun ModernTransportStrip(
    params: ModernPlayerParams,
    ink: Color = Color.White,
    accentFill: Color = Color.White,
    accentInk: Color = Color.Black,
    pillFill: Color = Color.White.copy(alpha = 0.14f),
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val buttonSize = if (compact) 40.dp else 46.dp
    val playSize = if (compact) 52.dp else 62.dp
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderPillIcon(
            onClick = {
                haptics.play(Haptic.Tap)
                params.onToggleLike()
            },
            bg = pillFill,
            size = buttonSize,
        ) {
            Icon(
                imageVector = if (params.likeStatus == LikeStatus.LIKE) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Like",
                tint = if (params.likeStatus == LikeStatus.LIKE) Color(0xFFFA2D48) else ink,
                modifier = Modifier.size(if (compact) 19.dp else 21.dp),
            )
        }
        HeaderPillIcon(
            onClick = {
                if (!params.controlsLocked) {
                    haptics.play(Haptic.SkipPrevious)
                    params.onPrevious()
                }
            },
            bg = pillFill,
            size = buttonSize,
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = if (params.controlsLocked) ink.copy(alpha = 0.4f) else ink,
                modifier = Modifier.size(if (compact) 22.dp else 25.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(playSize)
                .clip(CircleShape)
                .background(accentFill)
                .clickable {
                    haptics.play(if (params.isPlaying) Haptic.Pause else Haptic.Resume)
                    params.onPlayPause()
                },
            contentAlignment = Alignment.Center,
        ) {
            if (params.isLoading) {
                CircularProgressIndicator(
                    color = accentInk,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                )
            } else {
                Icon(
                    imageVector = if (params.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (params.isPlaying) "Pause" else "Play",
                    tint = accentInk,
                    modifier = Modifier.size(if (compact) 26.dp else 32.dp),
                )
            }
        }
        HeaderPillIcon(
            onClick = {
                if (!params.controlsLocked && params.hasNext) {
                    haptics.play(Haptic.SkipNext)
                    params.onNext()
                }
            },
            bg = pillFill,
            size = buttonSize,
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = if (!params.controlsLocked && params.hasNext) ink else ink.copy(alpha = 0.4f),
                modifier = Modifier.size(if (compact) 22.dp else 25.dp),
            )
        }
    }
}

internal fun formatModernTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

internal fun activeSyncedLyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var found = -1
    for (i in lines.indices) {
        val line = lines[i]
        if (!line.isGap && line.text.isNotBlank() && line.timeMs <= positionMs) {
            found = i
        }
    }
    return found
}

internal data class ClockSnapshot(
    val hours: String,
    val minutes: String,
    val amPm: String,
    val dateLabel: String,
    val hour24: Int,
    val minute: Int,
    val second: Int,
)

@Composable
internal fun rememberClockSnapshot(): ClockSnapshot {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis()
            val intoSecond = tick % 1000L
            delay((1000L - intoSecond).coerceIn(100L, 1000L))
        }
    }
    return remember(tick) {
        val cal = Calendar.getInstance().apply { timeInMillis = tick }
        val h24 = cal.get(Calendar.HOUR_OF_DAY)
        val h12 = (h24 % 12).let { if (it == 0) 12 else it }
        val m = cal.get(Calendar.MINUTE)
        val s = cal.get(Calendar.SECOND)
        val amPm = if (h24 < 12) "AM" else "PM"
        val fmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        ClockSnapshot(
            hours = h12.toString(),
            minutes = m.toString().padStart(2, '0'),
            amPm = amPm,
            dateLabel = fmt.format(cal.time),
            hour24 = h24,
            minute = m,
            second = s,
        )
    }
}

@Composable
internal fun ModernSeekSlider(
    fraction: Float,
    durationMs: Long,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Color.White,
    inactiveTrackColor: Color = Color.White.copy(alpha = 0.22f),
    enabled: Boolean = durationMs > 0L,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val displayFraction = (if (dragging) dragFraction else fraction).coerceIn(0f, 1f)

    Slider(
        value = displayFraction,
        onValueChange = { next ->
            dragging = true
            dragFraction = next.coerceIn(0f, 1f)
        },
        onValueChangeFinished = {
            if (dragging) {
                onSeekFraction(dragFraction.coerceIn(0f, 1f))
                dragging = false
            }
        },
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = accentColor,
            activeTrackColor = accentColor,
            inactiveTrackColor = inactiveTrackColor,
            disabledThumbColor = accentColor.copy(alpha = 0.4f),
            disabledActiveTrackColor = accentColor.copy(alpha = 0.4f),
            disabledInactiveTrackColor = inactiveTrackColor.copy(alpha = 0.4f),
        ),
        modifier = modifier.fillMaxWidth(),
    )
}
