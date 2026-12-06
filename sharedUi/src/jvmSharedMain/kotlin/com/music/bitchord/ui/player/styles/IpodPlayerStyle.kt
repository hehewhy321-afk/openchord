// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player.styles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.appearance.IpodTheme
import com.music.bitchord.data.appearance.IpodWheelColor
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.LocalCoverCornerRadiusDp
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.DesktopPlayerTier
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.player.computeDesktopPlayerLayoutSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Mochy-Music iPod Classic style: brushed hardware faceplate (`SILVER`/`BLACK`/`U2`/`TRUE_DARK`),
 * authentic backlit LCD window with Now Playing + interactive Queue Menu mode, and a responsive
 * circular Click Wheel that supports angular ring scrubbing & scrolling plus MENU / << / >> / Play / Center.
 */
@Composable
fun IpodClassicPlayerStyle(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val ipodTheme by PlayerSettings.ipodTheme.collectAsStateWithLifecycle()
    val wheelColorPref by PlayerSettings.ipodWheelColor.collectAsStateWithLifecycle()
    val tallScreen by PlayerSettings.ipodTallScreen.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()

    var showQueueMenu by remember { mutableStateOf(false) }
    var selectedMenuIdx by remember(params.queueIndex) {
        mutableIntStateOf(params.queueIndex.coerceIn(0, (params.queue.size - 1).coerceAtLeast(0)))
    }

    val bodyColor = Color(ipodTheme.bodyColor)
    val bezelColor = Color(ipodTheme.bezelColor)
    val bodyInk = if (ipodTheme.isDarkBody) Color.White else Color(0xFF1D1E22)

    val wheelFill = when (wheelColorPref) {
        IpodWheelColor.THEME -> when (ipodTheme) {
            IpodTheme.SILVER -> Color(0xFFF3F4F6)
            IpodTheme.BLACK -> Color(0xFF282A2F)
            IpodTheme.U2 -> Color(0xFFD62828)
            IpodTheme.TRUE_DARK -> Color(0xFF151618)
        }
        IpodWheelColor.WHITE -> Color(0xFFF5F6F8)
        IpodWheelColor.BLACK -> Color(0xFF232529)
        IpodWheelColor.RED -> Color(0xFFD62828)
    }
    val wheelInk = if (wheelColorPref == IpodWheelColor.WHITE ||
        (wheelColorPref == IpodWheelColor.THEME && ipodTheme == IpodTheme.SILVER)
    ) Color(0xFF565A64) else Color.White.copy(alpha = 0.88f)
    val centerFill = if (ipodTheme.isDarkBody) Color(0xFF121316) else Color(0xFFDFE2E6)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(bodyColor.copy(alpha = 0.96f), bodyColor, bezelColor),
                ),
            ),
    ) {
        val isDesktop = LocalIsDesktopLayout.current
        val userCornerDp = LocalCoverCornerRadiusDp.current
        val desktopSpec = remember(maxWidth, maxHeight, userCornerDp) {
            computeDesktopPlayerLayoutSpec(maxWidth.value, maxHeight.value, userCornerDp)
        }
        val compactHeight = maxHeight < 620.dp
        val sideBySide = if (isDesktop) desktopSpec.useSplitLayout else (maxWidth >= 760.dp && maxHeight < 660.dp)
        if (isDesktop && sideBySide) {
            DesktopIpodClassicContent(
                params = params,
                spec = desktopSpec,
                ipodTheme = ipodTheme,
                bodyColor = bodyColor,
                bezelColor = bezelColor,
                bodyInk = bodyInk,
                wheelFill = wheelFill,
                wheelInk = wheelInk,
                centerFill = centerFill,
                showQueueMenu = showQueueMenu,
                selectedMenuIdx = selectedMenuIdx,
                onToggleQueueMenu = { showQueueMenu = !showQueueMenu },
                onSelectMenuIndex = { idx -> selectedMenuIdx = idx },
                onHideQueueMenu = { showQueueMenu = false },
            )
            return@BoxWithConstraints
        }
        Column(
            modifier = Modifier
                .widthIn(max = if (sideBySide) 960.dp else 560.dp)
                .fillMaxSize()
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = if (compactHeight) 6.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Subtle chrome header for collapsing / customizing skin
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "⌄ Close",
                    color = bodyInk.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            haptics.play(Haptic.Tap)
                            params.onClose()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = ipodTheme.displayName,
                        color = bodyInk.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(bodyInk.copy(alpha = 0.08f))
                            .clickable {
                                val next = IpodTheme.entries[(IpodTheme.entries.indexOf(ipodTheme) + 1) % IpodTheme.entries.size]
                                PlayerSettings.setIpodTheme(next)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    Text(
                        text = "Style",
                        color = bodyInk.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(bodyInk.copy(alpha = 0.08f))
                            .clickable { params.onOpenAppearance() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(if (compactHeight) 6.dp else 10.dp))

            val lcdWindow: @Composable (Modifier) -> Unit = { lcdMod ->
                // Retro iPod Classic glossy LCD window
                Box(
                    modifier = lcdMod
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A0A0D))
                        .border(4.dp, Color(0xFF141518), RoundedCornerShape(14.dp))
                        .padding(4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF6F7FB)),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Classic top aqua/metallic title strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFD2D8E0))),
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (showQueueMenu) "Up Next Queue" else "Now Playing",
                                color = Color(0xFF1B1D22),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (params.isPlaying) "▶" else "⏸",
                                    color = Color(0xFF2873D8),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                // Retro green battery indicator
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(10.dp)
                                        .border(1.dp, Color(0xFF4F5561), RoundedCornerShape(2.dp))
                                        .padding(1.5.dp)
                                        .background(Color(0xFF4CAF50)),
                                )
                            }
                        }

                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFB5BCC7)))

                        if (showQueueMenu) {
                            IpodQueueLcdContent(
                                queue = params.queue,
                                currentIndex = params.queueIndex,
                                selectedIndex = selectedMenuIdx,
                                onSelectItem = { index ->
                                    haptics.play(Haptic.Tap)
                                    params.onJumpToQueueIndex(index)
                                    showQueueMenu = false
                                },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        } else {
                            IpodNowPlayingLcdContent(
                                params = params,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            val clickWheelBox: @Composable (Modifier) -> Unit = { wheelMod ->
                // Interactive circular Click Wheel
                BoxWithConstraints(
                    modifier = wheelMod,
                    contentAlignment = Alignment.Center,
                ) {
                    val wheelSize = minOf(maxWidth * 0.84f, maxHeight * 0.92f).coerceIn(132.dp, 268.dp)
                    IpodInteractiveClickWheel(
                        wheelFill = wheelFill,
                        wheelInk = wheelInk,
                        centerFill = centerFill,
                        onMenu = {
                            haptics.play(Haptic.Tap)
                            showQueueMenu = !showQueueMenu
                        },
                        onCenter = {
                            haptics.play(Haptic.Select)
                            if (showQueueMenu && params.queue.isNotEmpty()) {
                                params.onJumpToQueueIndex(selectedMenuIdx.coerceIn(0, params.queue.lastIndex))
                                showQueueMenu = false
                            } else {
                                params.onPlayPause()
                            }
                        },
                        onPlayPause = {
                            haptics.play(if (params.isPlaying) Haptic.Pause else Haptic.Resume)
                            params.onPlayPause()
                        },
                        onPrevious = {
                            haptics.play(Haptic.SkipPrevious)
                            params.onPrevious()
                        },
                        onNext = {
                            haptics.play(Haptic.SkipNext)
                            params.onNext()
                        },
                        onRotateNotches = { delta ->
                            if (showQueueMenu && params.queue.isNotEmpty()) {
                                selectedMenuIdx = (selectedMenuIdx + delta).coerceIn(0, params.queue.lastIndex)
                                haptics.play(Haptic.Tap)
                            } else {
                                val dur = params.durationMs.coerceAtLeast(1L)
                                val nextMs = (params.positionMs + delta * 4_000L).coerceIn(0L, dur)
                                params.onSeekMs(nextMs)
                                haptics.play(Haptic.Tap)
                            }
                        },
                        modifier = Modifier.size(wheelSize),
                    )
                }
            }

            if (sideBySide) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    lcdWindow(Modifier.weight(1.15f).fillMaxHeight(0.88f))
                    clickWheelBox(Modifier.weight(0.85f).fillMaxHeight())
                }
            } else {
                lcdWindow(Modifier.fillMaxWidth().weight(if (tallScreen) 0.56f else 0.46f))
                Spacer(Modifier.height(if (compactHeight) 10.dp else 18.dp))
                clickWheelBox(Modifier.weight(if (tallScreen) 0.44f else 0.54f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun IpodNowPlayingLcdContent(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val duration = params.durationMs.coerceAtLeast(1L)
    val frac = (params.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val trackPos = if (params.queue.isNotEmpty()) "${params.queueIndex + 1} of ${params.queue.size}" else "1 of 1"

    Column(
        modifier = modifier.padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = trackPos,
            color = Color(0xFF6B7280),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val lcdArtSize = minOf(maxWidth * 0.34f, maxHeight * 0.88f).coerceIn(64.dp, 132.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AsyncImage(
                    model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(lcdArtSize)
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.dp, Color(0xFFD0D5DD), RoundedCornerShape(4.dp))
                        .background(Color(0xFFE5E7EB)),
                )
                Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = params.song.title,
                    color = Color(0xFF111827),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = params.song.artist,
                    color = Color(0xFF4B5563),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                params.song.albumName?.takeIf { it.isNotBlank() }?.let { album ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = album,
                        color = Color(0xFF6B7280),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Classic aqua diamond/gloss progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFE2E6EC))
                    .border(0.8.dp, Color(0xFFBDC4D0), RoundedCornerShape(3.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(frac)
                        .background(
                            Brush.verticalGradient(listOf(Color(0xFF70B5F9), Color(0xFF2873D8))),
                        ),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatModernTime(params.positionMs),
                    color = Color(0xFF374151),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "-${formatModernTime((duration - params.positionMs).coerceAtLeast(0L))}",
                    color = Color(0xFF374151),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun IpodQueueLcdContent(
    queue: List<com.music.bitchord.data.model.Song>,
    currentIndex: Int,
    selectedIndex: Int,
    onSelectItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (queue.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("Queue is empty", color = Color(0xFF6B7280), fontSize = 13.sp)
        }
        return
    }
    LazyColumn(modifier = modifier) {
        itemsIndexed(queue) { index, song ->
            val selected = index == selectedIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (selected) Brush.verticalGradient(listOf(Color(0xFF5CA3F4), Color(0xFF256BD1)))
                        else Brush.verticalGradient(listOf(Color(0xFFF6F7FB), Color(0xFFF6F7FB))),
                    )
                    .clickable { onSelectItem(index) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = (if (index == currentIndex) "♪ " else "") + song.title,
                    color = if (selected) Color.White else Color(0xFF111827),
                    fontSize = 13.sp,
                    fontWeight = if (selected || index == currentIndex) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "›",
                    color = if (selected) Color.White else Color(0xFF9CA3AF),
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun IpodInteractiveClickWheel(
    wheelFill: Color,
    wheelInk: Color,
    centerFill: Color,
    onMenu: () -> Unit,
    onCenter: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRotateNotches: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(wheelFill)
            .border(1.5.dp, Color.Black.copy(alpha = 0.14f), CircleShape)
            .pointerInput(onMenu, onCenter, onPlayPause, onPrevious, onNext, onRotateNotches) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = minOf(cx, cy)
                    val dx0 = down.position.x - cx
                    val dy0 = down.position.y - cy
                    val dist0 = hypot(dx0, dy0)
                    if (dist0 > outerR) return@awaitEachGesture
                    down.consume()

                    if (dist0 < outerR * 0.36f) {
                        var moved = false
                        val finished = drag(down.id) { change ->
                            if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > 20f) {
                                moved = true
                            }
                            change.consume()
                        }
                        if (finished && !moved) onCenter()
                        return@awaitEachGesture
                    }

                    var lastAngle = atan2(dy0, dx0)
                    var accumRad = 0f
                    var totalAngle = 0f
                    var isSpinning = false
                    val notchStepRad = (18f * PI / 180.0).toFloat()

                    val finished = drag(down.id) { change ->
                        change.consume()
                        val angle = atan2(change.position.y - cy, change.position.x - cx)
                        var diff = angle - lastAngle
                        if (diff > PI.toFloat()) diff -= (2 * PI).toFloat()
                        if (diff < -PI.toFloat()) diff += (2 * PI).toFloat()
                        lastAngle = angle
                        accumRad += diff
                        totalAngle += abs(diff)
                        if (totalAngle > 0.16f) isSpinning = true
                        while (accumRad >= notchStepRad) {
                            accumRad -= notchStepRad
                            onRotateNotches(1)
                        }
                        while (accumRad <= -notchStepRad) {
                            accumRad += notchStepRad
                            onRotateNotches(-1)
                        }
                    }
                    if (finished && !isSpinning) {
                        val deg = ((Math.toDegrees(atan2(dy0.toDouble(), dx0.toDouble())) + 360.0) % 360.0)
                        when {
                            deg in 225.0..315.0 -> onMenu()
                            deg in 45.0..135.0 -> onPlayPause()
                            deg in 135.0..225.0 -> onPrevious()
                            else -> onNext()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Subtle bevel ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.Black.copy(alpha = 0.08f),
                radius = size.minDimension * 0.18f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        Text(
            text = "MENU",
            color = wheelInk,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp),
        )
        Icon(
            imageVector = Icons.Rounded.SkipPrevious,
            contentDescription = "Previous",
            tint = wheelInk,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp)
                .size(22.dp),
        )
        Icon(
            imageVector = Icons.Rounded.SkipNext,
            contentDescription = "Next",
            tint = wheelInk,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp)
                .size(22.dp),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = wheelInk,
                modifier = Modifier.size(17.dp),
            )
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = null,
                tint = wheelInk,
                modifier = Modifier.size(16.dp),
            )
        }

        // Tactile center Select button
        Box(
            modifier = Modifier
                .fillMaxSize(0.36f)
                .clip(CircleShape)
                .background(centerFill)
                .border(1.dp, Color.Black.copy(alpha = 0.18f), CircleShape),
        )
    }
}

@Composable
private fun DesktopIpodClassicContent(
    params: ModernPlayerParams,
    spec: com.music.bitchord.ui.player.DesktopPlayerLayoutSpec,
    ipodTheme: IpodTheme,
    bodyColor: Color,
    bezelColor: Color,
    bodyInk: Color,
    wheelFill: Color,
    wheelInk: Color,
    centerFill: Color,
    showQueueMenu: Boolean,
    selectedMenuIdx: Int,
    onToggleQueueMenu: () -> Unit,
    onSelectMenuIndex: (Int) -> Unit,
    onHideQueueMenu: () -> Unit,
) {
    val haptics = rememberHaptics()
    val isCompact = spec.tier == DesktopPlayerTier.COMPACT
    val enclosureMaxW = when (spec.tier) {
        DesktopPlayerTier.COMPACT -> 880.dp
        DesktopPlayerTier.STANDARD -> 1000.dp
        DesktopPlayerTier.WIDE -> 1120.dp
    }
    val enclosureMaxH = when (spec.tier) {
        DesktopPlayerTier.COMPACT -> 490.dp
        DesktopPlayerTier.STANDARD -> 560.dp
        DesktopPlayerTier.WIDE -> 620.dp
    }
    val duration = params.durationMs.coerceAtLeast(1L)
    val frac = (params.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val trackPos = if (params.queue.isNotEmpty()) "${params.queueIndex + 1} of ${params.queue.size}" else "1 of 1"
    val lcdArtSize = when (spec.tier) {
        DesktopPlayerTier.COMPACT -> 142.dp
        DesktopPlayerTier.STANDARD -> 178.dp
        DesktopPlayerTier.WIDE -> 208.dp
    }
    val backdropColor = if (ipodTheme.isDarkBody) Color(0xFF0A0B0E) else Color(0xFF1D1F25)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropColor),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Clean desktop top bar with theme quick-cycle, Queue, Lyrics, Appearance, More
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeaderPillIcon(
                        onClick = {
                            haptics.play(Haptic.Tap)
                            params.onClose()
                        },
                        bg = Color.White.copy(alpha = 0.12f),
                        borderColor = Color.White.copy(alpha = 0.16f),
                    ) {
                        Text("⌄", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    IpodTheme.entries.forEach { entry ->
                        val active = entry == ipodTheme
                        Text(
                            text = entry.displayName,
                            color = if (active) Color.Black else Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.10f))
                                .clickable { PlayerSettings.setIpodTheme(entry) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeaderPillIcon(
                        onClick = params.onOpenAppearance,
                        bg = Color.White.copy(alpha = 0.12f),
                        borderColor = Color.White.copy(alpha = 0.16f),
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Appearance", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    HeaderPillIcon(
                        onClick = params.onOpenLyrics,
                        bg = Color.White.copy(alpha = 0.12f),
                        borderColor = Color.White.copy(alpha = 0.16f),
                    ) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = "Lyrics", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    HeaderPillIcon(
                        onClick = params.onOpenMenu,
                        bg = Color.White.copy(alpha = 0.12f),
                        borderColor = Color.White.copy(alpha = 0.16f),
                    ) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Centered brushed-metal iPod Classic Desktop Chassis
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = spec.outerHorizontalPaddingDp.dp, vertical = spec.outerVerticalPaddingDp.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = enclosureMaxW)
                        .heightIn(max = enclosureMaxH)
                        .fillMaxSize()
                        .shadow(28.dp, RoundedCornerShape(30.dp))
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(bodyColor.copy(alpha = 0.98f), bodyColor, bezelColor),
                            ),
                        )
                        .border(1.8.dp, Color.White.copy(alpha = if (ipodTheme.isDarkBody) 0.14f else 0.55f), RoundedCornerShape(30.dp))
                        .padding(if (isCompact) 22.dp else 30.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 22.dp else 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: Glossy Backlit LCD Window
                    Box(
                        modifier = Modifier
                            .weight(1.26f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0A0A0D))
                            .border(4.dp, Color(0xFF141518), RoundedCornerShape(16.dp))
                            .padding(4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF6F7FB)),
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFD2D8E0))))
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (showQueueMenu) "Up Next Queue" else "Now Playing",
                                    color = Color(0xFF1B1D22),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (params.isPlaying) "▶" else "⏸",
                                        color = Color(0xFF2873D8),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(22.dp)
                                            .height(11.dp)
                                            .border(1.dp, Color(0xFF4F5561), RoundedCornerShape(2.dp))
                                            .padding(1.5.dp)
                                            .background(Color(0xFF4CAF50)),
                                    )
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFB5BCC7)))

                            if (showQueueMenu) {
                                IpodQueueLcdContent(
                                    queue = params.queue,
                                    currentIndex = params.queueIndex,
                                    selectedIndex = selectedMenuIdx,
                                    onSelectItem = { index ->
                                        haptics.play(Haptic.Tap)
                                        params.onJumpToQueueIndex(index)
                                        onHideQueueMenu()
                                    },
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(if (isCompact) 16.dp else 22.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = trackPos,
                                        color = Color(0xFF6B7280),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    ) {
                                        AsyncImage(
                                            model = params.remoteArtUrl.artworkAt(PLAYER_ART_PX),
                                            contentDescription = params.song.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(lcdArtSize)
                                                .shadow(6.dp, RoundedCornerShape(6.dp))
                                                .clip(RoundedCornerShape(6.dp))
                                                .border(1.dp, Color(0xFFD0D5DD), RoundedCornerShape(6.dp))
                                                .background(Color(0xFFE5E7EB)),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = params.song.title,
                                                color = Color(0xFF111827),
                                                fontSize = if (isCompact) 18.sp else 21.sp,
                                                lineHeight = if (isCompact) 22.sp else 26.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = params.song.artist,
                                                color = Color(0xFF4B5563),
                                                fontSize = if (isCompact) 14.sp else 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            params.song.albumName?.takeIf { it.isNotBlank() }?.let { album ->
                                                Text(
                                                    text = album,
                                                    color = Color(0xFF6B7280),
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    // Interactive clickable & draggable aqua progress bar
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(22.dp)
                                                .pointerInput(duration) {
                                                    detectTapGestures { offset ->
                                                        if (size.width > 0) {
                                                            params.onSeekFraction((offset.x / size.width).coerceIn(0f, 1f))
                                                        }
                                                    }
                                                }
                                                .pointerInput(duration) {
                                                    detectHorizontalDragGestures { change, _ ->
                                                        change.consume()
                                                        if (size.width > 0) {
                                                            params.onSeekFraction((change.position.x / size.width).coerceIn(0f, 1f))
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(11.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color(0xFFE2E6EC))
                                                    .border(0.8.dp, Color(0xFFBDC4D0), RoundedCornerShape(4.dp)),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth(frac)
                                                        .background(
                                                            Brush.verticalGradient(listOf(Color(0xFF70B5F9), Color(0xFF2873D8))),
                                                        ),
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = formatModernTime(params.positionMs),
                                                color = Color(0xFF374151),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "-${formatModernTime((duration - params.positionMs).coerceAtLeast(0L))}",
                                                color = Color(0xFF374151),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Right: Tactile Click Wheel
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(0.74f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val wheelSize = minOf(maxWidth * 0.92f, maxHeight * 0.92f).coerceIn(210.dp, 300.dp)
                        IpodInteractiveClickWheel(
                            wheelFill = wheelFill,
                            wheelInk = wheelInk,
                            centerFill = centerFill,
                            onMenu = {
                                haptics.play(Haptic.Tap)
                                onToggleQueueMenu()
                            },
                            onCenter = {
                                haptics.play(Haptic.Select)
                                if (showQueueMenu && params.queue.isNotEmpty()) {
                                    params.onJumpToQueueIndex(selectedMenuIdx.coerceIn(0, params.queue.lastIndex))
                                    onHideQueueMenu()
                                } else {
                                    params.onPlayPause()
                                }
                            },
                            onPlayPause = {
                                haptics.play(if (params.isPlaying) Haptic.Pause else Haptic.Resume)
                                params.onPlayPause()
                            },
                            onPrevious = {
                                haptics.play(Haptic.SkipPrevious)
                                params.onPrevious()
                            },
                            onNext = {
                                haptics.play(Haptic.SkipNext)
                                params.onNext()
                            },
                            onRotateNotches = { delta ->
                                if (showQueueMenu && params.queue.isNotEmpty()) {
                                    onSelectMenuIndex((selectedMenuIdx + delta).coerceIn(0, params.queue.lastIndex))
                                    haptics.play(Haptic.Tap)
                                } else {
                                    val nextMs = (params.positionMs + delta * 4_000L).coerceIn(0L, duration)
                                    params.onSeekMs(nextMs)
                                    haptics.play(Haptic.Tap)
                                }
                            },
                            modifier = Modifier.size(wheelSize),
                        )
                    }
                }
            }
        }
    }
}
