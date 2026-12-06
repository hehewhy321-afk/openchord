// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player.styles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.components.LocalMinimalPlayerMode
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.RepeatModes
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
    val isDesktop = LocalIsDesktopLayout.current
    val pillBorder = if (isDesktop) tint.copy(alpha = 0.16f) else Color.Transparent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isDesktop) Modifier else Modifier.statusBarsPadding())
            .padding(
                horizontal = if (isDesktop) 28.dp else 18.dp,
                vertical = if (isDesktop) 14.dp else 10.dp,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(pillBg)
                .then(if (isDesktop) Modifier.border(1.dp, pillBorder, CircleShape) else Modifier)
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
                horizontalArrangement = Arrangement.spacedBy(if (isDesktop) 10.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderPillIcon(
                    onClick = {
                        haptics.play(Haptic.Tap)
                        params.onOpenAppearance()
                    },
                    bg = pillBg,
                    borderColor = pillBorder,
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
                    borderColor = pillBorder,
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
                    borderColor = pillBorder,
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
                    borderColor = pillBorder,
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
    borderColor: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .then(if (borderColor.alpha > 0f) Modifier.border(1.dp, borderColor, CircleShape) else Modifier)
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
    showQueueModesOnDesktop: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val isDesktop = LocalIsDesktopLayout.current
    val buttonSize = if (compact) 40.dp else 46.dp
    val playSize = if (compact) 52.dp else 62.dp
    val modeButtonSize = if (compact) 36.dp else 40.dp
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else if (isDesktop) 12.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isDesktop && showQueueModesOnDesktop) {
            HeaderPillIcon(
                onClick = {
                    haptics.play(Haptic.Tap)
                    params.onToggleShuffle()
                },
                bg = if (params.shuffleEnabled) accentFill.copy(alpha = 0.20f) else Color.Transparent,
                size = modeButtonSize,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (params.shuffleEnabled) accentFill else ink.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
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
        if (isDesktop && showQueueModesOnDesktop) {
            val repeatActive = params.repeatMode != RepeatModes.OFF
            HeaderPillIcon(
                onClick = {
                    haptics.play(Haptic.Tap)
                    params.onCycleRepeat()
                },
                bg = if (repeatActive) accentFill.copy(alpha = 0.20f) else Color.Transparent,
                size = modeButtonSize,
            ) {
                Icon(
                    imageVector = if (params.repeatMode == RepeatModes.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatActive) accentFill else ink.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }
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
    if (LocalIsDesktopLayout.current) {
        DesktopSeekBar(
            fraction = fraction,
            enabled = enabled,
            onSeekFraction = onSeekFraction,
            accentColor = accentColor,
            inactiveTrackColor = inactiveTrackColor,
            modifier = modifier,
        )
        return
    }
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

/**
 * Precision desktop seekbar supporting instant click-to-seek and smooth horizontal dragging
 * without the bulky vertical touch padding of Material 3 mobile Slider.
 */
@Composable
internal fun DesktopSeekBar(
    fraction: Float,
    enabled: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Color.White,
    inactiveTrackColor: Color = Color.White.copy(alpha = 0.22f),
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val latestEnabled by rememberUpdatedState(enabled)
    val latestSeek by rememberUpdatedState(onSeekFraction)
    val displayFraction = (if (dragging) dragFraction else fraction).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (latestEnabled && size.width > 0) {
                        latestSeek((offset.x / size.width).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (latestEnabled && size.width > 0) {
                            dragging = true
                            dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (latestEnabled && dragging && size.width > 0) {
                            change.consume()
                            dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        }
                    },
                    onDragEnd = {
                        if (dragging) {
                            latestSeek(dragFraction.coerceIn(0f, 1f))
                            dragging = false
                        }
                    },
                    onDragCancel = { dragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
            val trackH = if (dragging) 5.5.dp.toPx() else 4.dp.toPx()
            val trackTop = (size.height - trackH) / 2f
            val corner = CornerRadius(trackH / 2f)
            val activeAlpha = if (latestEnabled) 1f else 0.45f
            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(0f, trackTop),
                size = Size(size.width, trackH),
                cornerRadius = corner,
            )
            val fillW = (size.width * displayFraction).coerceIn(0f, size.width)
            if (fillW > 0f) {
                drawRoundRect(
                    color = accentColor.copy(alpha = activeAlpha),
                    topLeft = Offset(0f, trackTop),
                    size = Size(fillW, trackH),
                    cornerRadius = corner,
                )
            }
            val thumbR = if (dragging) 7.5.dp.toPx() else 5.5.dp.toPx()
            val thumbX = fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
            val center = Offset(thumbX, size.height / 2f)
            if (dragging) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.25f),
                    radius = thumbR + 4.dp.toPx(),
                    center = center,
                )
            }
            drawCircle(
                color = accentColor.copy(alpha = activeAlpha),
                radius = thumbR,
                center = center,
            )
        }
    }
}

@Composable
internal fun DesktopSeekBarWithTimestamps(
    positionMs: Long,
    durationMs: Long,
    fraction: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    ink: Color = Color.White,
    accentColor: Color = Color.White,
    inactiveTrackColor: Color = ink.copy(alpha = 0.20f),
    centerHint: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        DesktopSeekBar(
            fraction = fraction,
            enabled = durationMs > 0L,
            onSeekFraction = onSeekFraction,
            accentColor = accentColor,
            inactiveTrackColor = inactiveTrackColor,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatModernTime(positionMs),
                color = ink.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelMedium,
            )
            if (centerHint != null) {
                Text(
                    text = centerHint,
                    color = ink.copy(alpha = 0.45f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text(
                text = formatModernTime(durationMs),
                color = ink.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
