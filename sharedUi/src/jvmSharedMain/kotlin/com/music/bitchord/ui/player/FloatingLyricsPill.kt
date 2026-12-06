// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.graphics.ColorUtils
import com.music.bitchord.ui.graphics.forPixelAccess
import com.music.bitchord.ui.graphics.paletteSwatches
import com.music.bitchord.ui.graphics.toImageBitmap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Layout metrics shared by [FloatingLyricsPill] and its host windows on Android and Desktop. */
object FloatingPillMetrics {
    val CoverSize: Dp = 58.dp
    val CoverGap: Dp = 10.dp
    val ShadowMargin: Dp = 12.dp
    val BaseBubbleWidth: Dp = 256.dp
    val TailWidth: Dp = 8.dp
    val TailHeight: Dp = 13.dp
    const val TailAtFraction: Float = 0.60f
    const val AutoCollapseMs: Long = 4_500L

    fun bubbleWidth(prefs: FloatingLyricsPreferences): Dp {
        val clamped = prefs.clamped()
        return (BaseBubbleWidth.value * clamped.widthScale).dp
    }

    fun bubbleHeight(prefs: FloatingLyricsPreferences): Dp {
        val clamped = prefs.clamped()
        val extra = ((clamped.fontSizeSp - FloatingLyricsPreferences.DEFAULT_FONT_SIZE_SP).coerceAtLeast(0f) * 2.2f).dp
        return 58.dp + extra
    }

    fun collapsedWidth(prefs: FloatingLyricsPreferences): Dp {
        val clamped = prefs.clamped()
        val coverPart = if (clamped.showThumbnail) CoverSize + CoverGap else 0.dp
        return ShadowMargin * 2 + coverPart + bubbleWidth(clamped)
    }

    fun expandedHeight(prefs: FloatingLyricsPreferences, controlsExpanded: Boolean): Dp {
        val clamped = prefs.clamped()
        val body = maxOf(if (clamped.showThumbnail) CoverSize else 0.dp, bubbleHeight(clamped))
        val controls = if (controlsExpanded && clamped.showControls) 72.dp else 0.dp
        return ShadowMargin * 2 + body + controls
    }
}

/**
 * Mochy-Music-inspired Floating Lyrics pill:
 * - Small album artwork disc (`CoverDisc`) with circular playback `ProgressRing`
 * - Speech bubble with dynamic contrast-safe artwork tint, adjustable corner radius, opacity,
 *   width scale, and font size
 * - Active synced lyric line with word/syllable sweep highlight + secondary translation/reading
 *   or upcoming line + 3-dot instrumental break indicator
 * - Tap/hover-expandable quick controls (`Previous`, `Play/Pause`, `Next`, `Lock`, `Restore`, `Close`)
 */
@Composable
fun FloatingLyricsPill(
    songTitle: String,
    songArtist: String,
    thumbnailUrl: String?,
    isPlaying: Boolean,
    durationMs: Long,
    playbackPosition: PlaybackPosition,
    lyrics: List<LyricLine>?,
    preferences: FloatingLyricsPreferences,
    modifier: Modifier = Modifier,
    secondaryLyrics: List<LyricLine>? = null,
    lyricsOffsetMs: Int = 0,
    dockEnd: Boolean = false,
    tucked: Boolean = false,
    lifted: Boolean = false,
    expanded: Boolean = false,
    isHovered: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
    onPrevious: () -> Unit = {},
    onPlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onSeekTo: ((Long) -> Unit)? = null,
    onToggleLock: () -> Unit = {},
    onRestoreApp: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    val prefs = remember(preferences) { preferences.clamped() }
    var interactionTick by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }

    // Auto-collapse quick controls after inactivity when not hovered or scrubbing.
    LaunchedEffect(expanded, interactionTick, isHovered, scrubbing, prefs.showControls) {
        if (!prefs.showControls && expanded) {
            onExpandedChange(false)
            return@LaunchedEffect
        }
        if (!expanded || isHovered || scrubbing) return@LaunchedEffect
        delay(FloatingPillMetrics.AutoCollapseMs)
        onExpandedChange(false)
    }

    // Frame-accurate playback clock independent of host window focus/RESUMED state so lyrics keep
    // sweeping smoothly even when the main window is minimized or in the background.
    val livePositionMs = remember { mutableLongStateOf(playbackPosition.positionMs) }
    LaunchedEffect(songTitle, songArtist, isPlaying, playbackPosition) {
        var lastReadingMs = playbackPosition.positionMs
        var lastSampleNanos = playbackPosition.sampledAtNanos
        var lastSeeks = playbackPosition.seeks
        livePositionMs.longValue = lastReadingMs

        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val reportedPos = playbackPosition.positionMs
                val reportedSample = playbackPosition.sampledAtNanos
                val reportedSeeks = playbackPosition.seeks
                val playingNow = playbackPosition.isPlaying ?: isPlaying

                if (reportedSeeks != lastSeeks || reportedSample != lastSampleNanos || reportedPos != lastReadingMs) {
                    lastSeeks = reportedSeeks
                    lastSampleNanos = reportedSample
                    lastReadingMs = reportedPos
                    livePositionMs.longValue = reportedPos
                    lastFrameNanos = frameNanos
                } else if (playingNow && playbackPosition.advancing) {
                    val dtMs = if (lastFrameNanos > 0L) {
                        ((frameNanos - lastFrameNanos) / 1_000_000L).coerceIn(0L, 64L)
                    } else {
                        16L
                    }
                    lastFrameNanos = frameNanos
                    val advanced = livePositionMs.longValue + dtMs
                    livePositionMs.longValue = if (durationMs > 0L) advanced.coerceAtMost(durationMs) else advanced
                } else {
                    lastFrameNanos = frameNanos
                }
            }
            if (!(playbackPosition.isPlaying ?: isPlaying)) {
                // Wait until snapshot changes rather than spinning while paused.
                snapshotFlow {
                    Triple(playbackPosition.positionMs, playbackPosition.seeks, playbackPosition.isPlaying ?: isPlaying)
                }.collect { (pos, _, nowPlaying) ->
                    livePositionMs.longValue = pos
                    if (nowPlaying) return@collect
                }
            }
        }
    }

    val accent = rememberFloatingCoverAccent(thumbnailUrl)
    val targetColors = remember(accent) { FloatingPillColors.from(accent) }
    val bubbleBaseColor by animateColorAsState(
        targetValue = targetColors.bubble.copy(alpha = prefs.opacity),
        animationSpec = tween(550),
        label = "floatingBubbleColor",
    )
    val inkColor by animateColorAsState(
        targetValue = targetColors.ink,
        animationSpec = tween(550),
        label = "floatingInkColor",
    )
    val pillColors = remember(bubbleBaseColor, inkColor) {
        FloatingPillColors(
            bubble = bubbleBaseColor,
            ink = inkColor,
            waiting = inkColor.copy(alpha = 0.44f),
            soft = inkColor.copy(alpha = 0.64f),
        )
    }

    val tuckProgress by animateFloatAsState(
        targetValue = if (tucked) 1f else 0f,
        animationSpec = if (tucked) {
            spring(dampingRatio = 1f, stiffness = 900f)
        } else {
            spring(dampingRatio = 0.62f, stiffness = 420f)
        },
        label = "floatingTuck",
    )
    val liftScale by animateFloatAsState(
        targetValue = if (lifted) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 500f),
        label = "floatingLift",
    )

    val bubbleWidth = FloatingPillMetrics.bubbleWidth(prefs)
    val bubbleHeight = FloatingPillMetrics.bubbleHeight(prefs)
    val coverShape: Shape = if (prefs.cornerDp >= 18) {
        CircleShape
    } else {
        RoundedCornerShape((prefs.cornerDp - 2).coerceIn(4, 24).dp)
    }

    val showExpandedControls = expanded && prefs.showControls && !tucked

    val toggleControls: () -> Unit = {
        interactionTick++
        if (prefs.showControls) {
            onExpandedChange(!expanded)
        } else {
            onRestoreApp()
        }
    }

    val coverComposable: @Composable () -> Unit = {
        FloatingCoverDisc(
            thumbnailUrl = thumbnailUrl,
            coverShape = coverShape,
            isCircular = prefs.cornerDp >= 18,
            cornerDp = prefs.cornerDp,
            progressProvider = {
                if (durationMs > 0L) (livePositionMs.longValue.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                else 0f
            },
            accentColor = pillColors.ink,
            bubbleColor = pillColors.bubble,
            liftScale = liftScale,
            onTap = toggleControls,
            onLongPress = onRestoreApp,
        )
    }

    val bubbleComposable: @Composable (Modifier) -> Unit = { bubbleModifier ->
        FloatingSpeechBubble(
            modifier = bubbleModifier
                .width(bubbleWidth)
                .graphicsLayer {
                    val scale = 1f - 0.28f * tuckProgress
                    scaleX = scale
                    scaleY = scale
                    alpha = (1f - tuckProgress * 1.6f).coerceIn(0f, 1f)
                    translationX = (if (dockEnd) 18.dp.toPx() else -18.dp.toPx()) * tuckProgress
                    transformOrigin = TransformOrigin(if (dockEnd) 1f else 0f, 0.5f)
                },
            songTitle = songTitle,
            songArtist = songArtist,
            lyrics = lyrics,
            secondaryLyrics = secondaryLyrics,
            positionProvider = { livePositionMs.longValue },
            offsetMs = lyricsOffsetMs,
            prefs = prefs,
            colors = pillColors,
            showTail = prefs.showThumbnail && prefs.cornerDp >= 8,
            dockEnd = dockEnd,
            bubbleMinHeight = bubbleHeight,
            onTap = toggleControls,
            onLongPress = onRestoreApp,
            controlsExpanded = showExpandedControls,
            isPlaying = isPlaying,
            durationMs = durationMs,
            onScrubbingChange = {
                scrubbing = it
                interactionTick++
            },
            onPrevious = {
                interactionTick++
                onPrevious()
            },
            onPlayPause = {
                interactionTick++
                onPlayPause()
            },
            onNext = {
                interactionTick++
                onNext()
            },
            onSeekTo = onSeekTo?.let { seek ->
                { pos ->
                    interactionTick++
                    seek(pos)
                }
            },
            onToggleLock = {
                interactionTick++
                onToggleLock()
            },
            onRestoreApp = {
                interactionTick++
                onRestoreApp()
            },
            onClose = onClose,
        )
    }

    Box(
        modifier = modifier.padding(FloatingPillMetrics.ShadowMargin),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(FloatingPillMetrics.CoverGap),
        ) {
            if (prefs.showThumbnail && !dockEnd) {
                coverComposable()
            }
            if (!tucked || tuckProgress < 0.99f) {
                bubbleComposable(Modifier)
            }
            if (prefs.showThumbnail && dockEnd) {
                coverComposable()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloatingCoverDisc(
    thumbnailUrl: String?,
    coverShape: Shape,
    isCircular: Boolean,
    cornerDp: Int,
    progressProvider: () -> Float,
    accentColor: Color,
    bubbleColor: Color,
    liftScale: Float,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalPlatformContext.current
    val request = remember(thumbnailUrl, context) {
        thumbnailUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url.artworkAt(ROW_ART_PX))
                .build()
        }
    }

    Box(
        modifier = Modifier
            .size(FloatingPillMetrics.CoverSize)
            .graphicsLayer {
                scaleX = liftScale
                scaleY = liftScale
            }
            .drawBehind {
                // Soft Mochy ambient drop shadow behind the cover disc.
                val shadowRadius = if (isCircular) size.minDimension / 2f else (cornerDp - 2).coerceIn(4, 24).dp.toPx()
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.24f),
                    topLeft = Offset(0f, 3.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(shadowRadius, shadowRadius),
                )
            }
            .clip(coverShape)
            .background(Color(0xFF282B30))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
                onLongClick = onLongPress,
                onDoubleClick = onLongPress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = "Floating Lyrics Cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = "Floating Lyrics Cover",
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(24.dp),
            )
        }

        // Circular or rounded-rect playback ProgressRing around the edge of the cover.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 2.5.dp.toPx()
            val insetPx = 3.5.dp.toPx()
            val ringSize = Size(size.width - insetPx * 2f, size.height - insetPx * 2f)
            val progress = progressProvider().coerceIn(0f, 1f)
            val trackColor = Color.Black.copy(alpha = 0.26f)
            val headColor = lerp(Color.White, bubbleColor.copy(alpha = 1f), 0.25f)

            if (isCircular) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(insetPx, insetPx),
                    size = ringSize,
                    style = Stroke(width = strokePx),
                )
                if (progress > 0.002f) {
                    drawArc(
                        color = headColor.copy(alpha = 0.94f),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(insetPx, insetPx),
                        size = ringSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            } else {
                val r = (cornerDp - 4).coerceIn(2, 22).dp.toPx()
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(insetPx, insetPx),
                    size = ringSize,
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx),
                )
                if (progress > 0.002f) {
                    drawArc(
                        color = accentColor.copy(alpha = 0.85f),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(insetPx, insetPx),
                        size = ringSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloatingSpeechBubble(
    modifier: Modifier,
    songTitle: String,
    songArtist: String,
    lyrics: List<LyricLine>?,
    secondaryLyrics: List<LyricLine>?,
    positionProvider: () -> Long,
    offsetMs: Int,
    prefs: FloatingLyricsPreferences,
    colors: FloatingPillColors,
    showTail: Boolean,
    dockEnd: Boolean,
    bubbleMinHeight: Dp,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    controlsExpanded: Boolean,
    isPlaying: Boolean,
    durationMs: Long,
    onScrubbingChange: (Boolean) -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: ((Long) -> Unit)?,
    onToggleLock: () -> Unit,
    onRestoreApp: () -> Unit,
    onClose: () -> Unit,
) {
    val corner = prefs.cornerDp.dp
    val tailWidth = FloatingPillMetrics.TailWidth
    val tailHeight = FloatingPillMetrics.TailHeight
    val bubbleMinHeightPx = with(LocalDensity.current) { bubbleMinHeight.toPx() }
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .drawBehind {
                // Soft ambient shadow behind the bubble.
                val cPx = corner.toPx()
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.22f),
                    topLeft = Offset(0f, 4.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(cPx, cPx),
                )
            }
            .drawWithCache {
                val cornerPx = corner.toPx()
                val tailY = (bubbleMinHeightPx * FloatingPillMetrics.TailAtFraction).coerceIn(cornerPx.coerceAtLeast(10f), size.height - 10f)
                val outline = if (showTail) {
                    floatingBubblePath(
                        size = size,
                        corner = cornerPx,
                        tailWidth = tailWidth.toPx(),
                        tailHeight = tailHeight.toPx(),
                        tailY = tailY,
                        dockEnd = dockEnd,
                    )
                } else {
                    Path().apply {
                        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(cornerPx, cornerPx)))
                    }
                }
                onDrawBehind {
                    drawPath(outline, color = colors.bubble)
                    drawPath(outline, color = colors.ink.copy(alpha = 0.14f), style = Stroke(width = 1.dp.toPx()))
                }
            }
            .clip(RoundedCornerShape(corner))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
                onLongClick = onLongPress,
                onDoubleClick = onLongPress,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        val display = resolveFloatingLyricsDisplay(
            lines = lyrics,
            positionMs = positionProvider(),
            offsetMs = offsetMs,
            songTitle = songTitle,
            songArtist = songArtist,
            secondaryLines = secondaryLyrics,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((bubbleMinHeight - 16.dp).coerceAtLeast(38.dp)),
            contentAlignment = Alignment.CenterStart,
        ) {
            AnimatedContent(
                targetState = Triple(display.activeLineIndex, display.isInfoFallback, display.dotsLit >= 0),
                transitionSpec = {
                    (fadeIn(tween(220)) togetherWith fadeOut(tween(180)))
                },
                label = "floatingLyricsLineTransition",
            ) { (_, _, _) ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (display.dotsLit >= 0) {
                        InterludeDotsRow(
                            dotsLit = display.dotsLit,
                            inkColor = colors.ink,
                            waitingColor = colors.waiting,
                            modifier = Modifier.padding(vertical = 3.dp),
                        )
                    } else {
                        SweepingPrimaryLine(
                            display = display,
                            fontSizeSp = prefs.fontSizeSp,
                            inkColor = colors.ink,
                            waitingColor = colors.waiting,
                        )
                    }

                    val secondary = display.secondaryText
                    if (!secondary.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = secondary,
                            color = colors.soft,
                            fontSize = (prefs.fontSizeSp - 2f).coerceAtLeast(10f).sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = (prefs.fontSizeSp + 1f).sp,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsExpanded,
            enter = expandVertically(tween(220, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (durationMs > 0L && onSeekTo != null) {
                    MiniSeekBar(
                        positionProvider = positionProvider,
                        durationMs = durationMs,
                        colors = colors,
                        onScrubbingChange = onScrubbingChange,
                        onSeekTo = onSeekTo,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillControlButton(
                        icon = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = colors.ink,
                        onClick = onPrevious,
                    )
                    PillControlButton(
                        icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = colors.ink,
                        highlightColor = colors.ink.copy(alpha = 0.14f),
                        onClick = onPlayPause,
                    )
                    PillControlButton(
                        icon = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = colors.ink,
                        onClick = onNext,
                    )
                    PillControlButton(
                        icon = if (prefs.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (prefs.locked) "Unlock position" else "Lock position",
                        tint = if (prefs.locked) colors.ink else colors.soft,
                        highlightColor = if (prefs.locked) colors.ink.copy(alpha = 0.16f) else Color.Transparent,
                        onClick = onToggleLock,
                    )
                    PillControlButton(
                        icon = Icons.Rounded.OpenInNew,
                        contentDescription = "Restore player",
                        tint = colors.soft,
                        onClick = onRestoreApp,
                    )
                    PillControlButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close floating lyrics",
                        tint = colors.soft,
                        onClick = onClose,
                    )
                }
            }
        }
    }
}

@Composable
private fun SweepingPrimaryLine(
    display: FloatingLyricsDisplayState,
    fontSizeSp: Float,
    inkColor: Color,
    waitingColor: Color,
) {
    val measurer = rememberTextMeasurer(cacheSize = 8)
    val layoutDirection = LocalLayoutDirection.current
    val style = remember(fontSizeSp) {
        TextStyle(
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 4f).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
        )
    }
    val text = display.primaryText
    val textLayout = remember(text, style, layoutDirection) {
        measurer.measure(
            text = text,
            style = style,
            softWrap = false,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            layoutDirection = layoutDirection,
        )
    }

    var slideX by remember(display.activeLineIndex, text) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height((fontSizeSp + 6f).dp)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val fogPx = 12.dp.toPx().coerceAtMost(size.width * 0.12f)
                val edgeMask = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    (fogPx / size.width.coerceAtLeast(1f)).coerceIn(0.01f, 0.2f) to Color.Black,
                    (1f - fogPx / size.width.coerceAtLeast(1f)).coerceIn(0.8f, 0.99f) to Color.Black,
                    1f to Color.Transparent,
                )
                onDrawWithContent {
                    drawContent()
                    if (textLayout.size.width > size.width) {
                        drawRect(edgeMask, blendMode = BlendMode.DstIn)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val textWidth = textLayout.size.width.toFloat()
            val overflow = (textWidth - size.width).coerceAtLeast(0f)
            val revealed = display.revealedChars
            val len = text.length
            val targetX = if (overflow > 0f && len > 0) {
                val headFraction = (revealed / len.toFloat()).coerceIn(0f, 1f)
                val headPx = textWidth * headFraction
                (headPx - size.width * 0.60f).coerceIn(0f, overflow)
            } else {
                0f
            }
            slideX += (targetX - slideX) * 0.22f
            if (abs(targetX - slideX) < 0.5f) slideX = targetX

            val yOffset = ((size.height - textLayout.size.height) / 2f).coerceAtLeast(0f)
            val topLeft = Offset(-slideX, yOffset)

            val isWordSynced = display.activeLine?.isWordSynced == true
            when {
                display.isInfoFallback || !isWordSynced -> {
                    drawText(textLayoutResult = textLayout, color = inkColor, topLeft = topLeft)
                }
                revealed <= 0f -> {
                    drawText(textLayoutResult = textLayout, color = waitingColor, topLeft = topLeft)
                }
                revealed >= len -> {
                    drawText(textLayoutResult = textLayout, color = inkColor, topLeft = topLeft)
                }
                else -> {
                    val idx = revealed.toInt().coerceIn(0, (len - 1).coerceAtLeast(0))
                    val frac = (revealed - idx).coerceIn(0f, 1f)
                    val x0 = runCatching { textLayout.getHorizontalPosition(idx, usePrimaryDirection = true) }.getOrElse { 0f }
                    val x1 = runCatching { textLayout.getHorizontalPosition((idx + 1).coerceAtMost(len), usePrimaryDirection = true) }.getOrElse { textWidth }
                    val headX = x0 + (x1 - x0) * frac - slideX
                    val softPx = fontSizeSp.sp.toPx() * 0.55f
                    val leadPx = 2.dp.toPx()
                    val brush = Brush.horizontalGradient(
                        0f to inkColor,
                        1f to waitingColor,
                        startX = headX - softPx,
                        endX = headX + leadPx,
                    )
                    drawText(textLayoutResult = textLayout, brush = brush, topLeft = topLeft)
                }
            }
        }
    }
}

@Composable
private fun InterludeDotsRow(
    dotsLit: Int,
    inkColor: Color,
    waitingColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 1..FLOATING_INTERLUDE_DOTS) {
            val lit by animateFloatAsState(
                targetValue = if (dotsLit >= i) 1f else 0f,
                animationSpec = tween(300),
                label = "floatingDot$i",
            )
            Box(
                modifier = Modifier
                    .size((6f + 1.5f * lit).dp)
                    .clip(CircleShape)
                    .background(lerp(waitingColor, inkColor, lit)),
            )
        }
    }
}

@Composable
private fun MiniSeekBar(
    positionProvider: () -> Long,
    durationMs: Long,
    colors: FloatingPillColors,
    onScrubbingChange: (Boolean) -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    var scrubFraction by remember { mutableFloatStateOf(-1f) }
    val pos = positionProvider().coerceIn(0L, durationMs)
    val shownFraction = if (scrubFraction >= 0f) scrubFraction else (pos.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val shownMs = if (scrubFraction >= 0f) (scrubFraction * durationMs).toLong() else pos

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .pointerInput(durationMs) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onScrubbingChange(true)
                        val at = { x: Float -> (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) }
                        scrubFraction = at(down.position.x)
                        down.consume()
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                scrubFraction = at(change.position.x)
                                change.consume()
                            }
                            if (scrubFraction >= 0f && durationMs > 0L) {
                                onSeekTo((scrubFraction * durationMs).toLong())
                            }
                        } finally {
                            scrubFraction = -1f
                            onScrubbingChange(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(4.dp)) {
                val trackY = size.height / 2f
                drawLine(
                    color = colors.waiting,
                    start = Offset(0f, trackY),
                    end = Offset(size.width, trackY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                val headX = size.width * shownFraction
                drawLine(
                    color = colors.ink,
                    start = Offset(0f, trackY),
                    end = Offset(headX, trackY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                if (scrubFraction >= 0f) {
                    drawCircle(color = colors.ink, radius = 5.dp.toPx(), center = Offset(headX, trackY))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatFloatingTime(shownMs),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.soft,
            )
            Text(
                text = formatFloatingTime(durationMs),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.soft,
            )
        }
    }
}

@Composable
private fun PillControlButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    highlightColor: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(highlightColor),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
    }
}

private fun floatingBubblePath(
    size: Size,
    corner: Float,
    tailWidth: Float,
    tailHeight: Float,
    tailY: Float,
    dockEnd: Boolean,
): Path {
    val body = Path().apply {
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner, corner)))
    }
    val x: (Float) -> Float = { from -> if (dockEnd) size.width - from else from }
    val tail = Path().apply {
        moveTo(x(2f), tailY - tailHeight / 2f)
        quadraticTo(x(-tailWidth * 0.55f), tailY - tailHeight * 0.1f, x(-tailWidth), tailY + tailHeight * 0.08f)
        quadraticTo(x(-tailWidth * 0.4f), tailY + tailHeight * 0.4f, x(2f), tailY + tailHeight / 2f)
        close()
    }
    return Path().apply { op(body, tail, PathOperation.Union) }
}

private fun formatFloatingTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        val minStr = minutes.toString().padStart(2, '0')
        val secStr = seconds.toString().padStart(2, '0')
        "$hours:$minStr:$secStr"
    } else {
        val secStr = seconds.toString().padStart(2, '0')
        "$minutes:$secStr"
    }
}

@Composable
private fun rememberFloatingCoverAccent(thumbnailUrl: String?): Color? {
    val context = LocalPlatformContext.current
    var accent by remember(thumbnailUrl) { mutableStateOf(thumbnailUrl?.let { floatingAccentCache[it] }) }
    LaunchedEffect(thumbnailUrl) {
        if (thumbnailUrl.isNullOrBlank()) {
            accent = null
            return@LaunchedEffect
        }
        val cached = floatingAccentCache[thumbnailUrl]
        if (cached != null) {
            accent = cached
            return@LaunchedEffect
        }
        val extracted = runCatching {
            val request = ImageRequest.Builder(context)
                .data(thumbnailUrl.artworkAt(ROW_ART_PX))
                .size(96)
                .forPixelAccess()
                .build()
            val result = SingletonImageLoader.get(context).execute(request)
            val bitmap = (result as? SuccessResult)?.image?.toImageBitmap() ?: return@runCatching null
            withContext(Dispatchers.Default) {
                val swatches = paletteSwatches(bitmap, 16, clearFilters = false)
                    .ifEmpty { paletteSwatches(bitmap, 16, clearFilters = true) }
                val best = swatches.maxByOrNull { swatch ->
                    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(swatch.rgb, it) }
                    hsl[1] * sqrt(swatch.population.toFloat())
                }
                best?.let { Color(it.rgb) }
            }
        }.getOrNull()
        if (extracted != null) {
            floatingAccentCache[thumbnailUrl] = extracted
            accent = extracted
        }
    }
    return accent
}

private val floatingAccentCache = object : LinkedHashMap<String, Color>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, Color>): Boolean = size > 64
}
