// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.music.bitchord.R
import com.music.bitchord.ui.icons.OpenChordLikeIcon
import com.music.bitchord.ui.mochy.AnimatedPlayGlyph
import com.music.bitchord.ui.mochy.AnimatedSkipGlyph
import com.music.bitchord.ui.mochy.LocalMochyArtworkColor
import com.music.bitchord.ui.mochy.LocalModernPlayerParams
import com.music.bitchord.ui.mochy.MochySongCarousel
import com.music.bitchord.ui.mochy.MochyStrings
import com.music.bitchord.ui.mochy.SkipCycleState
import com.music.bitchord.ui.mochy.mochyFontFamily
import com.music.bitchord.ui.player.styles.ModernPlayerParams
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

internal val LocalStyleInteractive = compositionLocalOf<() -> Boolean> { { true } }

@Immutable
internal data class StyleTones(
    val played: Color,
    val remaining: Color,
    val ink: Color,
    val inkSoft: Color,
    val chip: Color,
)

@Composable
internal fun rememberStyleTones(): StyleTones {
    val seed = LocalMochyArtworkColor.current
    return remember(seed) {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(seed.toArgb(), hsl)
        val saturation = (hsl[1] * 0.42f).coerceIn(0.06f, 0.24f)
        fun tone(lightness: Float) = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], saturation, lightness)))
        StyleTones(
            played = tone(0.45f),
            remaining = tone(0.30f),
            ink = Color(0xFFF1ECEC),
            inkSoft = Color(0xFFF1ECEC).copy(alpha = 0.62f),
            chip = Color.White.copy(alpha = 0.22f),
        )
    }
}

internal fun Modifier.shadedTone(color: Color, light: Offset = Offset(0.15f, 0.05f)): Modifier = drawBehind {
    drawRect(color)
    drawRect(
        Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(size.width * light.x, size.height * light.y),
            radius = size.maxDimension * 0.9f,
        ),
    )
    drawRect(
        Brush.verticalGradient(
            0.55f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.16f),
        ),
    )
}

@Composable
internal fun StyleCircle(
    @DrawableRes icon: Int = 0,
    tones: StyleTones,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    enabled: Boolean = true,
    pill: Boolean = false,
    active: Boolean = false,
    glyph: (@Composable (Color) -> Unit)? = null,
) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
                alpha = if (enabled) 1f else 0.4f
            }
            .size(size)
            .clip(CircleShape)
            .background(
                when {
                    active -> ActiveFill
                    pill -> PillFill
                    else -> tones.chip
                },
            )
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        scope.launch { press.animateTo(0.86f, spring(dampingRatio = 0.6f, stiffness = 900f)) }
                        tryAwaitRelease()
                        scope.launch { press.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f)) }
                    },
                    onTap = { currentOnClick() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val tint = when {
            active -> Color.White
            pill -> Color.White.copy(alpha = 0.9f)
            else -> tones.ink
        }
        if (glyph != null) {
            glyph(tint)
        } else {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (pill) 20.dp else size * 0.5f),
            )
        }
    }
}

internal const val ChevronMenuDim = 0.72f
private val PillFill = Color.White.copy(alpha = 0.08f)
private val ActiveFill = Color.White.copy(alpha = 0.32f)

private class MenuItem(
    val label: String,
    @DrawableRes val icon: Int = 0,
    val active: Boolean = false,
    val glyph: (@Composable (Color) -> Unit)? = null,
    val onClick: () -> Unit,
)

private const val CirclePlayHeight = 0.48f
private const val CircleSkipWidth = 0.46f

@Composable
internal fun TransportCircles(tones: StyleTones, size: Dp = 30.dp, vertical: Boolean = false, spacing: Dp = 8.dp) {
    val params = LocalModernPlayerParams.current ?: return
    val scope = rememberCoroutineScope()
    val previous = remember { SkipCycleState() }
    val next = remember { SkipCycleState() }
    val content: @Composable () -> Unit = {
        StyleCircle(
            tones = tones,
            size = size,
            enabled = params.hasPrevious && !params.controlsLocked,
            onClick = {
                scope.launch { previous.step() }
                params.onPrevious()
            },
            glyph = { tint -> AnimatedSkipGlyph(cycle = previous, backwards = true, color = tint, width = size * CircleSkipWidth) },
        )
        StyleCircle(
            tones = tones,
            size = size,
            enabled = !params.controlsLocked,
            glyph = { tint -> AnimatedPlayGlyph(playing = params.isPlaying, color = tint, height = size * CirclePlayHeight) },
            onClick = params.onPlayPause,
        )
        StyleCircle(
            tones = tones,
            size = size,
            enabled = params.hasNext && !params.controlsLocked,
            onClick = {
                scope.launch { next.step() }
                params.onNext()
            },
            glyph = { tint -> AnimatedSkipGlyph(cycle = next, backwards = false, color = tint, width = size * CircleSkipWidth) },
        )
    }
    if (vertical) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) { content() }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing)) { content() }
    }
}

@Immutable
internal class StyleActions(
    val onOtherMenu: () -> Unit,
    val onEditPlayer: () -> Unit,
    val onLyrics: (() -> Unit)? = null,
    val onQueue: (() -> Unit)? = null,
    val onClose: () -> Unit = {},
)

internal fun styleActionsFromParams(params: ModernPlayerParams) = StyleActions(
    onOtherMenu = params.onOpenMenu,
    onEditPlayer = params.onOpenAppearance,
    onLyrics = params.onOpenLyrics,
    onQueue = params.onOpenQueue,
    onClose = params.onClose,
)

internal fun Modifier.styleGestures(
    enabled: Boolean,
    onToggle: () -> Unit,
    carousel: MochySongCarousel?,
    params: ModernPlayerParams?,
): Modifier =
    if (!enabled) this else this
        .pointerInput(enabled) {
            detectTapGestures(onDoubleTap = { onToggle() })
        }
        .styleSongSwipe(carousel, params)

internal fun Modifier.styleSongSwipe(
    carousel: MochySongCarousel?,
    params: ModernPlayerParams?,
): Modifier =
    if (carousel == null || params == null) this else pointerInput(carousel, params.song.videoId, params.hasPrevious, params.hasNext) {
        val tracker = VelocityTracker()
        val flingPx = 500.dp.toPx()
        var travelled = 0f
        var mine = false
        try {
            detectHorizontalDragGestures(
                onDragStart = {
                    travelled = 0f
                    tracker.resetTracking()
                    carousel.startDrag()
                    mine = true
                },
                onDragEnd = {
                    mine = false
                    carousel.release(
                        travelledPx = travelled,
                        velocityX = tracker.calculateVelocity().x,
                        widthPx = size.width.toFloat(),
                        flingPx = flingPx,
                        hasPrevious = params.hasPrevious && !params.controlsLocked,
                        hasNext = params.hasNext && !params.controlsLocked,
                    )
                },
                onDragCancel = {
                    mine = false
                    carousel.cancelDrag()
                },
                onHorizontalDrag = { change, amount ->
                    tracker.addPointerInputChange(change)
                    travelled += amount
                    carousel.dragTo(
                        travelledPx = travelled,
                        widthPx = size.width.toFloat(),
                        hasPrevious = params.hasPrevious && !params.controlsLocked,
                        hasNext = params.hasNext && !params.controlsLocked,
                    )
                },
            )
        } finally {
            if (mine) {
                mine = false
                carousel.cancelDrag()
            }
        }
    }

@Composable
internal fun BoxScope.StyleMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    tones: StyleTones,
    actions: StyleActions,
    atBottom: Boolean,
    end: Dp,
    edge: Dp,
    buttonSize: Dp = 30.dp,
    showButton: Boolean = true,
    pill: Boolean = false,
    queue: Boolean = false,
    atStart: Boolean = false,
) {
    val params = LocalModernPlayerParams.current
    val fontFamily = mochyFontFamily()
    val corner = when {
        atStart && atBottom -> Alignment.BottomStart
        atStart -> Alignment.TopStart
        atBottom -> Alignment.BottomEnd
        else -> Alignment.TopEnd
    }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(open) {
        reveal.animateTo(if (open) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 420f))
    }
    val menuVisible = remember(reveal) { derivedStateOf { reveal.value > 0.001f } }
    if (menuVisible.value) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black.copy(alpha = ChevronMenuDim * reveal.value.coerceIn(0f, 1f))) }
                .pointerInput(Unit) { detectTapGestures { onOpenChange(false) } },
        )
        val shuffleAndRepeat = if (params != null) {
            val liked = params.likeStatus?.name == "LIKE"
            listOf(
                MenuItem(
                    label = if (liked) MochyStrings.LIKED else MochyStrings.LIKE,
                    active = liked,
                    glyph = { tint ->
                        OpenChordLikeIcon(
                            isLiked = liked,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(if (pill) 20.dp else (buttonSize + 6.dp) * 0.5f),
                        )
                    },
                ) { params.onToggleLike() },
                MenuItem(MochyStrings.SHUFFLE, R.drawable.mochy_shuffle, active = params.shuffleEnabled) {
                    params.onToggleShuffle()
                },
                MenuItem(
                    label = if (params.repeatMode == 1) MochyStrings.REPEAT_ONE else MochyStrings.REPEAT,
                    icon = if (params.repeatMode == 1) R.drawable.mochy_repeat_one else R.drawable.mochy_repeat,
                    active = params.repeatMode != 0,
                ) { params.onCycleRepeat() },
            )
        } else emptyList()

        val rows = listOfNotNull(
            actions.onLyrics?.let { openFn -> MenuItem(MochyStrings.LYRICS, R.drawable.mochy_lyrics) { onOpenChange(false); openFn() } },
            actions.onQueue?.takeIf { queue }?.let { openFn -> MenuItem(MochyStrings.QUEUE, R.drawable.mochy_queue_music) { onOpenChange(false); openFn() } },
        ) + shuffleAndRepeat + listOf(
            MenuItem(MochyStrings.OTHER_MENU, R.drawable.mochy_more_horiz) { onOpenChange(false); actions.onOtherMenu() },
            MenuItem(MochyStrings.EDIT_PLAYER, R.drawable.mochy_tune) { onOpenChange(false); actions.onEditPlayer() },
        )

        val itemGap = 10.dp
        val roomForRows = LocalConfiguration.current.screenHeightDp.dp - edge - buttonSize - itemGap
        Column(
            modifier = Modifier
                .align(corner)
                .padding(
                    start = if (atStart) end - 3.dp else 0.dp,
                    end = if (atStart) 0.dp else end - 3.dp,
                    top = if (atBottom) 0.dp else edge + buttonSize + itemGap,
                    bottom = if (atBottom) edge + buttonSize + itemGap else 0.dp,
                )
                .then(if ((buttonSize + 6.dp + itemGap) * rows.size > roomForRows) Modifier.verticalScroll(rememberScrollState(), reverseScrolling = atBottom) else Modifier),
            horizontalAlignment = if (atStart) Alignment.Start else Alignment.End,
            verticalArrangement = Arrangement.spacedBy(itemGap),
        ) {
            rows.forEachIndexed { index, item ->
                val order = if (atBottom) rows.size - 1 - index else index
                val currentItemOnClick by rememberUpdatedState(item.onClick)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .graphicsLayer {
                            val delay = order * 0.12f
                            val p = ((reveal.value - delay) / (1f - delay)).coerceIn(0f, 1.2f)
                            alpha = p.coerceIn(0f, 1f)
                            val away = if (atBottom) 1f else -1f
                            translationY = (1f - p) * 28.dp.toPx() * away
                            val s = 0.7f + 0.3f * p
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(if (atStart) 0f else 1f, 0.5f)
                        },
                ) {
                    val label = @Composable {
                        Text(
                            text = item.label,
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                letterSpacing = (-0.01).em,
                                color = if (pill) Color.White else tones.ink,
                            ),
                            modifier = Modifier
                                .pointerInput(Unit) {
                                    detectTapGestures { currentItemOnClick() }
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                    }
                    if (!atStart) label()
                    StyleCircle(icon = item.icon, tones = tones, size = buttonSize + 6.dp, onClick = item.onClick, pill = pill, active = item.active, glyph = item.glyph)
                    if (atStart) label()
                }
            }
        }
    }
    if (showButton) {
        Box(
            modifier = Modifier
                .align(corner)
                .padding(
                    start = if (atStart) end else 0.dp,
                    end = if (atStart) 0.dp else end,
                    top = if (atBottom) 0.dp else edge,
                    bottom = if (atBottom) edge else 0.dp,
                ),
        ) {
            MenuChevron(open, tones, buttonSize, pill, opensDown = !atBottom, onOpenChange)
        }
    }
}

@Composable
internal fun MenuChevron(open: Boolean, tones: StyleTones, size: Dp, pill: Boolean, opensDown: Boolean, onOpenChange: (Boolean) -> Unit) {
    val turn = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) { turn.animateTo(if (open) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
    StyleCircle(
        icon = R.drawable.mochy_expand_less,
        tones = tones,
        size = size,
        pill = pill,
        onClick = { onOpenChange(!open) },
        modifier = Modifier.graphicsLayer {
            rotationZ = (if (opensDown) 180f else 0f) + turn.value * 180f
        },
    )
}

@Stable
internal class StyleSplits {
    var upright by mutableStateOf<(() -> Float)?>(null)
    var sideways by mutableStateOf<(() -> Float)?>(null)
    operator fun get(landscape: Boolean) = if (landscape) sideways else upright
    operator fun set(landscape: Boolean, value: (() -> Float)?) {
        if (landscape) sideways = value else upright = value
    }
}

internal val LocalStyleSplits = compositionLocalOf<StyleSplits?> { null }

@Composable
internal fun ReportSplit(landscape: Boolean, boundary: () -> Float) {
    val splits = LocalStyleSplits.current ?: return
    val current by rememberUpdatedState(boundary)
    DisposableEffect(splits, landscape) {
        val read = { current() }
        splits[landscape] = read
        onDispose { if (splits[landscape] === read) splits[landscape] = null }
    }
}

internal fun DrawScope.drawSplit(
    played: Color,
    remaining: Color,
    vertical: Boolean,
    boundary: Float,
) {
    val b = boundary.coerceIn(0f, 1f)
    if (vertical) {
        val y = size.height * b
        drawRect(played, size = size.copy(height = y))
        drawRect(remaining, topLeft = Offset(0f, y), size = size.copy(height = size.height - y))
        drawRect(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent), endY = y.coerceAtLeast(1f)),
            size = size.copy(height = y),
        )
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent),
                startY = y,
                endY = y + size.height * 0.18f,
            ),
            topLeft = Offset(0f, y),
            size = size.copy(height = size.height * 0.18f),
        )
        drawRect(Color.White.copy(alpha = 0.10f), topLeft = Offset(0f, y - 1f), size = size.copy(height = 1.5f))
    } else {
        val x = size.width * b
        drawRect(played, size = size.copy(width = x))
        drawRect(remaining, topLeft = Offset(x, 0f), size = size.copy(width = size.width - x))
        drawRect(
            Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), endX = x.coerceAtLeast(1f)),
            size = size.copy(width = x),
        )
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent),
                startX = x,
                endX = x + size.width * 0.14f,
            ),
            topLeft = Offset(x, 0f),
            size = size.copy(width = size.width * 0.14f),
        )
        drawRect(Color.White.copy(alpha = 0.10f), topLeft = Offset(x - 1f, 0f), size = size.copy(width = 1.5f))
    }
}

private const val ToneFadeMs = 700

@Composable
internal fun StyleStage(
    tones: StyleTones,
    modifier: Modifier = Modifier,
    background: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.(landscape: Boolean) -> Unit,
) {
    val splits = remember { StyleSplits() }
    val played = animateColorAsState(tones.played, tween(ToneFadeMs), label = "playedTone")
    val remaining = animateColorAsState(tones.remaining, tween(ToneFadeMs), label = "remainingTone")
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (background != null) Modifier else Modifier.drawBehind {
                        val split = splits[landscape]
                        if (split == null) drawRect(played.value)
                        else drawSplit(played.value, remaining.value, vertical = !landscape, boundary = split())
                    },
                ),
        ) {
            if (background != null) {
                Box(modifier = Modifier.fillMaxSize(), content = background)
            }
            CompositionLocalProvider(LocalStyleSplits provides splits) {
                Box(modifier = Modifier.fillMaxSize()) { content(landscape) }
            }
        }
    }
}

@Composable
internal fun StyleFrame(
    preview: Boolean,
    modifier: Modifier,
    tones: StyleTones,
    background: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.(landscape: Boolean, menuOpen: Boolean, setMenuOpen: (Boolean) -> Unit, carousel: MochySongCarousel?) -> Unit,
) {
    val params = LocalModernPlayerParams.current
    val carousel = if (preview || params == null) null else rememberStyleCarousel(params)
    var menuOpen by remember { mutableStateOf(false) }
    val fontFamily = mochyFontFamily()
    StyleStage(
        tones = tones,
        background = background,
        modifier = modifier.then(
            if (preview) {
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            } else Modifier,
        ),
    ) { landscape ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .styleGestures(
                    enabled = !preview && params != null && !params.controlsLocked,
                    onToggle = { params?.onPlayPause?.invoke() },
                    carousel = carousel,
                    params = params,
                ),
        ) {
            ProvideTextStyle(TextStyle(fontFamily = fontFamily)) {
                content(landscape, menuOpen, { menuOpen = it }, carousel)
            }
        }
    }
}

@Composable
internal fun rememberStyleCarousel(params: ModernPlayerParams): MochySongCarousel {
    val scope = rememberCoroutineScope()
    val carousel = remember(scope) { MochySongCarousel(scope) }
    carousel.update(params)
    return carousel
}

internal class StyleInsets(val start: Dp, val top: Dp, val end: Dp, val bottom: Dp)

@Composable
internal fun styleInsets(landscape: Boolean): StyleInsets {
    val direction = LocalLayoutDirection.current
    val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val status = if (landscape) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return StyleInsets(
        start = sides.calculateStartPadding(direction),
        top = status,
        end = sides.calculateEndPadding(direction),
        bottom = sides.calculateBottomPadding(),
    )
}

@Immutable
internal class Responsive(val shortSideDp: Float) {
    fun dp(fraction: Float, min: Dp, max: Dp): Dp = (shortSideDp * fraction).dp.coerceIn(min, max)
    fun sp(fraction: Float, min: Float, max: Float): TextUnit = (shortSideDp * fraction).coerceIn(min, max).sp
}

@Composable
internal fun rememberResponsive(): Responsive {
    val configuration = LocalConfiguration.current
    val short = minOf(configuration.screenWidthDp, configuration.screenHeightDp).toFloat()
    return remember(short) { Responsive(short) }
}

internal fun smooth(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

internal fun sin01(t: Float): Float = sin(PI.toFloat() * t.coerceIn(0f, 1f))
