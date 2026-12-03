// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size as CoilSize
import com.music.bitchord.R
import com.music.bitchord.data.appearance.BedsideClockFace
import com.music.bitchord.data.appearance.BedsideNightTint
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.mochy.AnimatedPlayGlyph
import com.music.bitchord.ui.mochy.AnimatedSkipGlyph
import com.music.bitchord.ui.mochy.LocalMochyArtworkColor
import com.music.bitchord.ui.mochy.LocalModernPlayerParams
import com.music.bitchord.ui.mochy.MochySongCarousel
import com.music.bitchord.ui.mochy.MochyStrings
import com.music.bitchord.ui.mochy.SkipCycleState
import com.music.bitchord.ui.mochy.carouselText
import com.music.bitchord.ui.mochy.damageBoundary
import com.music.bitchord.ui.mochy.makeTimeString
import com.music.bitchord.ui.mochy.mochyFontFamily
import com.music.bitchord.ui.mochy.rememberLivePosition
import com.music.bitchord.ui.mochy.unlockThen
import com.music.bitchord.ui.mochy.withLyricsOffset
import com.music.bitchord.ui.player.styles.ModernPlayerParams
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.random.Random

private val BedsideOrange = Color(0xFFF4A68C)
private const val DotsLingerMs = 1_400L
private const val ChromeLingerMs = 4_000L
private const val RestAfterMs = 15_000L
private const val ShowMs = 260
private const val HideMs = 700
private const val SleepInMs = 2_400
private const val DriftEveryMs = 60_000L
private const val DriftMoveMs = 4_000
private val DriftRange = 8.dp
private const val InkDim = 0.5f
private const val CoverDim = 0.65f
private const val SoftAlpha = 0.55f
private val Luma = floatArrayOf(0.2126f, 0.7152f, 0.0722f)

private val WhiteInk = ColorProducer { Color.White }
private val SoftWhiteInk = ColorProducer { Color.White.copy(alpha = SoftAlpha) }

@Immutable
internal class BedsideTime(
    val hour: Int,
    val minute: Int,
    val hours: String,
    val minutes: String,
    val period: String?,
    val date: String,
    val shortDate: String,
)

private fun readBedsideTime(context: Context, nowMs: Long): BedsideTime {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val is24 = DateFormat.is24HourFormat(context)
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val hourShown = if (is24) hour24 else ((hour24 % 12).let { if (it == 0) 12 else it })
    val period = if (is24) null else if (hour24 < 12) "AM" else "PM"
    val fullDate = DateFormat.format("EEEE, MMM d", cal).toString()
    val shortDate = DateFormat.format("EEE d", cal).toString()
    return BedsideTime(
        hour = hour24,
        minute = minute,
        hours = if (is24) hourShown.toString().padStart(2, '0') else hourShown.toString(),
        minutes = minute.toString().padStart(2, '0'),
        period = period,
        date = fullDate,
        shortDate = shortDate,
    )
}

@Composable
private fun rememberBedsideTime(live: Boolean): BedsideTime {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (live) {
        DisposableEffect(context) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    now = System.currentTimeMillis()
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            now = System.currentTimeMillis()
            onDispose { context.unregisterReceiver(receiver) }
        }
    }
    return remember(now) { readBedsideTime(context, now) }
}

@Stable
internal class BedsideRest(live: Boolean) {
    var fingerDown by mutableStateOf(false)
    var wakes by mutableIntStateOf(0)
        private set
    var chromeShown by mutableStateOf(live)
        private set
    var resting by mutableStateOf(false)
        private set
    private var dotsShown by mutableStateOf(false)

    val chrome = Animatable(if (live) 1f else 0f)
    val dots = Animatable(0f)
    val sleep = Animatable(0f)
    val drift = Animatable(Offset.Zero, Offset.VectorConverter)

    fun wake() {
        wakes++
    }

    suspend fun settle() {
        chromeShown = true
        dotsShown = true
        resting = false
        if (fingerDown) return
        delay(DotsLingerMs)
        dotsShown = false
        delay(ChromeLingerMs - DotsLingerMs)
        chromeShown = false
        delay(RestAfterMs - ChromeLingerMs)
        resting = true
    }

    suspend fun followDots() {
        snapshotFlow { dotsShown }.collectLatest { shown -> dots.animateTo(if (shown) 1f else 0f, tween(if (shown) ShowMs else HideMs)) }
    }
}

@Composable
private fun rememberBedsideRest(live: Boolean): BedsideRest {
    val rest = remember(live) { BedsideRest(live) }
    if (!live) return rest
    val driftPx = with(LocalDensity.current) { DriftRange.toPx() }
    LaunchedEffect(rest) { snapshotFlow { rest.fingerDown to rest.wakes }.collectLatest { rest.settle() } }
    LaunchedEffect(rest) { snapshotFlow { rest.chromeShown }.collectLatest { shown -> rest.chrome.animateTo(if (shown) 1f else 0f, tween(if (shown) ShowMs else HideMs)) } }
    LaunchedEffect(rest) { rest.followDots() }
    LaunchedEffect(rest) { snapshotFlow { rest.resting }.collectLatest { resting -> rest.sleep.animateTo(if (resting) 1f else 0f, tween(if (resting) SleepInMs else ShowMs)) } }
    LaunchedEffect(rest, driftPx) {
        snapshotFlow { rest.resting }.collectLatest { drifting ->
            if (!drifting) {
                rest.drift.animateTo(Offset.Zero, tween(ShowMs))
                return@collectLatest
            }
            while (isActive) {
                delay(DriftEveryMs)
                val target = Offset((Random.nextFloat() * 2f - 1f) * driftPx, (Random.nextFloat() * 2f - 1f) * driftPx)
                rest.drift.animateTo(target, tween(DriftMoveMs))
            }
        }
    }
    return rest
}

private fun Modifier.watchTouches(rest: BedsideRest): Modifier = pointerInput(rest) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.any { it.pressed }
            if (down != rest.fingerDown) rest.fingerDown = down
        }
    }
}

private fun Modifier.bedsideChrome(rest: BedsideRest): Modifier = graphicsLayer {
    alpha = rest.chrome.value
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

private fun Modifier.nightTint(ink: BedsideInk): Modifier = this
    .graphicsLayer { compositingStrategy = if (ink.tinting()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (ink.tinting()) drawRect(ink.ink(), blendMode = BlendMode.Modulate)
    }

@Stable
internal class BedsideInk(
    private val rest: BedsideRest,
    private val tint: State<Color?>,
) {
    fun ink(): Color {
        val sleep = rest.sleep.value
        val t = tint.value
        val colour = if (t == null) Color.White else lerp(Color.White, t, sleep)
        return colour.copy(alpha = 1f - InkDim * sleep)
    }

    val main = ColorProducer { ink() }
    val soft = ColorProducer { ink().let { it.copy(alpha = it.alpha * SoftAlpha) } }

    fun tinting(): Boolean = rest.sleep.value > 0f

    fun greyFilter(): ColorFilter? {
        val amount = if (tint.value == null) 0f else rest.sleep.value
        if (amount == 0f) return null
        return ColorFilter.colorMatrix(tintMatrix(Color.White, amount, 1f))
    }

    fun coverFilter(): ColorFilter? {
        val sleep = rest.sleep.value
        val t = tint.value
        val amount = if (t == null) 0f else sleep
        val bright = 1f - CoverDim * sleep
        if (amount == 0f && bright == 1f) return null
        return ColorFilter.colorMatrix(tintMatrix(t ?: Color.White, amount, bright))
    }
}

private fun coverTint(seed: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    if (hsl[1] < 0.12f) return BedsideOrange
    return Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], 0.85f, 0.62f)))
}

private fun tintMatrix(tint: Color, amount: Float, bright: Float): ColorMatrix {
    val keep = 1f - amount
    val channels = floatArrayOf(tint.red, tint.green, tint.blue)
    val values = FloatArray(20)
    for (row in 0..2) {
        for (column in 0..2) {
            val mixed = amount * channels[row] * Luma[column] + if (row == column) keep else 0f
            values[row * 5 + column] = mixed * bright
        }
    }
    values[18] = 1f
    return ColorMatrix(values)
}

@Composable
private fun rememberBedsideInk(rest: BedsideRest): BedsideInk {
    val mode by AppSettings.bedsideNightTint.collectAsState()
    val seed = LocalMochyArtworkColor.current
    val resolved = when (mode) {
        BedsideNightTint.OFF -> null
        BedsideNightTint.ORANGE -> BedsideOrange
        BedsideNightTint.COVER -> coverTint(seed)
    }
    val tintState = rememberUpdatedState(resolved)
    return remember(rest) { BedsideInk(rest, tintState) }
}

@Composable
private fun KeepScreenAwakeIfEnabled(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val previous = view.keepScreenOn
        if (enabled) view.keepScreenOn = true
        onDispose { if (enabled) view.keepScreenOn = previous }
    }
}

@Composable
private fun rememberBedsideCoverPainter(url: String?, sizePx: Int = 720): Painter {
    val context = LocalContext.current
    var lastKey by remember { mutableStateOf<MemoryCache.Key?>(null) }
    val request = remember(url, sizePx) {
        ImageRequest.Builder(context)
            .data(url)
            .size(CoilSize(sizePx, sizePx))
            .placeholderMemoryCacheKey(lastKey)
            .crossfade(220)
            .build()
    }
    val painter = rememberAsyncImagePainter(request)
    LaunchedEffect(painter) {
        painter.state.collect { state ->
            if (state is AsyncImagePainter.State.Success) lastKey = state.result.memoryCacheKey
        }
    }
    return painter
}

private fun DrawScope.drawCoverPainter(painter: Painter, filter: ColorFilter? = null) {
    if (!size.isSpecified || size.width <= 0f || size.height <= 0f || size.width.isNaN() || size.height.isNaN()) return
    val intrinsic = painter.intrinsicSize
    if (!intrinsic.isSpecified ||
        intrinsic.width.isNaN() || intrinsic.height.isNaN() ||
        intrinsic.width <= 0f || intrinsic.height <= 0f ||
        intrinsic.width.isInfinite() || intrinsic.height.isInfinite()
    ) {
        return
    }
    val scale = max(size.width / intrinsic.width, size.height / intrinsic.height)
    val w = intrinsic.width * scale
    val h = intrinsic.height * scale
    if (w <= 0f || h <= 0f || w.isNaN() || h.isNaN() || w.isInfinite() || h.isInfinite()) return
    clipRect(0f, 0f, size.width, size.height) {
        translate((size.width - w) / 2f, (size.height - h) / 2f) {
            with(painter) { draw(Size(w, h), colorFilter = filter) }
        }
    }
}

private class BedsideInsets(val start: Dp, val top: Dp, val end: Dp, val bottom: Dp)

@Composable
private fun bedsideInsets(landscape: Boolean): BedsideInsets {
    val direction = LocalLayoutDirection.current
    val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val status = if (landscape) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return BedsideInsets(
        start = sides.calculateStartPadding(direction),
        top = status,
        end = sides.calculateEndPadding(direction),
        bottom = sides.calculateBottomPadding(),
    )
}

@Composable
internal fun MochyBedsideClockPlayer(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val live = !preview
    val keepAwake by AppSettings.bedsideKeepAwake.collectAsState()
    val face by AppSettings.bedsideClockFace.collectAsState()
    KeepScreenAwakeIfEnabled(live && keepAwake)

    val tones = rememberStyleTones()
    val rest = rememberBedsideRest(live)
    val ink = rememberBedsideInk(rest)
    val time = rememberBedsideTime(live)
    val cover = rememberBedsideCoverPainter(params.remoteArtUrl ?: params.song.thumbnailUrl)
    val actions = remember(params) { styleActionsFromParams(params) }
    val carousel = rememberStyleCarousel(params)

    StyleStage(
        tones = tones,
        background = { Spacer(Modifier.fillMaxSize().background(Color.Black)) },
        modifier = modifier,
    ) { landscape ->
        val context = LocalContext.current
        var menuOpen by remember { mutableStateOf(false) }
        LaunchedEffect(rest) { snapshotFlow { rest.resting }.collect { if (it) menuOpen = false } }
        val sections = rememberPagerState { 2 }
        val close = remember(context, params) { { context.unlockThen { params.onClose() } } }
        val pull = rememberPullToClose(sections, close)
        val insets = bedsideInsets(landscape)

        Box(
            Modifier
                .fillMaxSize()
                .then(if (live) Modifier.watchTouches(rest).catchStrayDrags(close) else Modifier),
        ) {
            VerticalPager(
                state = sections,
                flingBehavior = bedsidePagerFling(sections),
                beyondViewportPageCount = if (live) 1 else 0,
                userScrollEnabled = live,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(pull)
                    .graphicsLayer {
                        val drift = rest.drift.value
                        translationX = drift.x
                        translationY = drift.y
                    },
            ) { page ->
                val pageMod = Modifier
                    .fillMaxSize()
                    .padding(start = insets.start, top = insets.top, end = insets.end, bottom = insets.bottom)
                    .then(if (live) Modifier.bedsideTaps(params.onPlayPause, params.onOpenAppearance) else Modifier)
                if (page == 0) {
                    val pager = rememberPagerState(initialPage = BedsideClockFace.entries.indexOf(face).coerceAtLeast(0)) { BedsideClockFace.entries.size }
                    LaunchedEffect(face) {
                        val target = BedsideClockFace.entries.indexOf(face)
                        if (target >= 0 && pager.settledPage != target && !pager.isScrollInProgress) pager.scrollToPage(target)
                    }
                    LaunchedEffect(pager) {
                        snapshotFlow { pager.settledPage }.collect { AppSettings.setBedsideClockFace(BedsideClockFace.entries[it]) }
                    }
                    HorizontalPager(state = pager, modifier = pageMod) { clockPage ->
                        BedsideClockFaceView(BedsideClockFace.entries[clockPage], time, ink, cover)
                    }
                } else {
                    BedsideNowPlayingView(params = params, carousel = carousel, ink = ink, rest = rest, tones = tones, time = time, modifier = pageMod)
                }
            }
            if (live) {
                PageDots(count = 2, position = { sections.currentPage + sections.currentPageOffsetFraction }, vertical = true, rest = rest, modifier = Modifier.align(Alignment.CenterEnd).padding(end = insets.end + 12.dp))
                Box(Modifier.fillMaxSize().padding(top = insets.top + 6.dp, end = insets.end + 18.dp)) {
                    BedsideHandle(rest = rest, onClose = close, modifier = Modifier.align(Alignment.TopCenter))
                }
                StyleMenu(
                    open = menuOpen,
                    onOpenChange = { menuOpen = it },
                    tones = tones,
                    actions = actions,
                    atBottom = false,
                    end = insets.end + 18.dp,
                    edge = insets.top + 18.dp,
                    buttonSize = 40.dp,
                )
            }
        }
    }
}

@Composable
internal fun MochyBedsideTilesPlayer(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val live = !preview
    val keepAwake by AppSettings.bedsideKeepAwake.collectAsState()
    KeepScreenAwakeIfEnabled(live && keepAwake)

    val tones = rememberStyleTones()
    val rest = rememberBedsideRest(live)
    val ink = rememberBedsideInk(rest)
    val time = rememberBedsideTime(live)
    val actions = remember(params) { styleActionsFromParams(params) }
    val carousel = rememberStyleCarousel(params)

    StyleStage(
        tones = tones,
        background = { Spacer(Modifier.fillMaxSize().background(Color.Black)) },
        modifier = modifier,
    ) { landscape ->
        val context = LocalContext.current
        var menuOpen by remember { mutableStateOf(false) }
        LaunchedEffect(rest) { snapshotFlow { rest.resting }.collect { if (it) menuOpen = false } }
        val music = rememberPagerState { 2 }
        val info = rememberPagerState { 5 }
        val close = remember(context, params) { { context.unlockThen { params.onClose() } } }
        val insets = bedsideInsets(landscape)
        val position = rememberLivePosition(animated = live)

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .then(if (live) Modifier.watchTouches(rest).catchStrayDrags(close) else Modifier),
        ) {
            val wide = maxWidth > maxHeight
            val drift = Modifier.graphicsLayer {
                val offset = rest.drift.value
                translationX = offset.x
                translationY = offset.y
            }
            val musicPad = if (wide) BedsideInsets(insets.start, insets.top, 0.dp, insets.bottom) else BedsideInsets(insets.start, insets.top, insets.end, 0.dp)
            val infoPad = if (wide) BedsideInsets(0.dp, insets.top, insets.end, insets.bottom) else BedsideInsets(insets.start, 0.dp, insets.end, insets.bottom)
            val musicTile: @Composable (Modifier) -> Unit = { tileMod ->
                Box(tileMod.styleSongSwipe(carousel, params).bedsideTaps(params.onPlayPause, params.onOpenAppearance)) {
                    VerticalPager(state = music, flingBehavior = bedsidePagerFling(music), modifier = Modifier.fillMaxSize().nestedScroll(rememberPullToClose(music, close))) { page ->
                        if (page == 0) {
                            MusicCoverTile(params, carousel, ink, wide, musicPad)
                        } else {
                            MusicCardTile(params, carousel, ink)
                        }
                    }
                    PageDots(count = 2, position = { music.currentPage + music.currentPageOffsetFraction }, vertical = true, rest = rest, modifier = Modifier.align(Alignment.CenterStart).padding(start = musicPad.start + 12.dp))
                }
            }
            val infoTile: @Composable (Modifier) -> Unit = { tileMod ->
                Box(tileMod.bedsideTaps(params.onPlayPause, params.onOpenAppearance)) {
                    VerticalPager(state = info, flingBehavior = bedsidePagerFling(info), modifier = Modifier.fillMaxSize()) { page ->
                        InfoTilePageView(page = page, params = params, time = time, ink = ink, position = position, padding = infoPad)
                    }
                    PageDots(count = 5, position = { info.currentPage + info.currentPageOffsetFraction }, vertical = true, rest = rest, modifier = Modifier.align(Alignment.CenterEnd).padding(end = infoPad.end + 12.dp))
                }
            }

            if (wide) {
                Row(Modifier.fillMaxSize().then(drift)) {
                    musicTile(Modifier.weight(0.54f).fillMaxHeight())
                    infoTile(Modifier.weight(0.46f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize().then(drift)) {
                    musicTile(Modifier.weight(0.5f).fillMaxWidth())
                    infoTile(Modifier.weight(0.5f).fillMaxWidth())
                }
            }

            if (live) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .then(if (wide) Modifier.fillMaxWidth(0.46f) else Modifier.fillMaxWidth())
                        .padding(top = insets.top, end = insets.end),
                ) {
                    BedsideHandle(rest, close, Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
                }
                StyleMenu(
                    open = menuOpen,
                    onOpenChange = { menuOpen = it },
                    tones = tones,
                    actions = actions,
                    atBottom = false,
                    end = insets.end + 16.dp,
                    edge = insets.top + 16.dp,
                    buttonSize = 34.dp,
                )
            }
        }
    }
}

@Composable
private fun MusicCoverTile(
    params: ModernPlayerParams,
    carousel: MochySongCarousel,
    ink: BedsideInk,
    landscape: Boolean,
    padding: BedsideInsets,
) {
    val painter = rememberBedsideCoverPainter(params.remoteArtUrl ?: params.song.thumbnailUrl)
    Box(Modifier.fillMaxSize().nightTint(ink)) {
        Spacer(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val under = Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f))
                    val beside = Brush.horizontalGradient(0.5f to Color.Transparent, 1f to Color.Black)
                    onDrawBehind {
                        drawCoverPainter(painter, ink.greyFilter())
                        drawRect(under)
                        if (landscape) drawRect(beside)
                    }
                },
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = padding.start + 30.dp, end = padding.end + 22.dp, bottom = padding.bottom + 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    for (slot in carousel.slots) {
                        key(slot.uid) {
                            Column(Modifier.carouselText(carousel, slot)) {
                                BasicText(slot.title, style = bedsideLabelStyle(20.dp, FontWeight.Bold), color = WhiteInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BasicText(slot.artist, style = bedsideLabelStyle(13.dp), color = SoftWhiteInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Icon(
                    painter = painterResource(if (params.likeStatus?.name == "LIKE") R.drawable.mochy_favorite else R.drawable.mochy_favorite_border),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(32.dp).clickable { params.onToggleLike() }.padding(5.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            ProgressBarLine(params, { Color.White }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                val scope = rememberCoroutineScope()
                val prev = remember { SkipCycleState() }
                val next = remember { SkipCycleState() }
                Box(Modifier.size(40.dp).clickable(enabled = params.hasPrevious && !params.controlsLocked) { scope.launch { prev.step() }; params.onPrevious() }, contentAlignment = Alignment.Center) {
                    AnimatedSkipGlyph(prev, backwards = true, color = Color.White, width = 24.dp)
                }
                Box(Modifier.size(44.dp).clickable(enabled = !params.controlsLocked, onClick = params.onPlayPause), contentAlignment = Alignment.Center) {
                    AnimatedPlayGlyph(params.isPlaying, color = Color.White, height = 22.dp)
                }
                Box(Modifier.size(40.dp).clickable(enabled = params.hasNext && !params.controlsLocked) { scope.launch { next.step() }; params.onNext() }, contentAlignment = Alignment.Center) {
                    AnimatedSkipGlyph(next, backwards = false, color = Color.White, width = 24.dp)
                }
            }
        }
    }
}

@Composable
private fun MusicCardTile(
    params: ModernPlayerParams,
    carousel: MochySongCarousel,
    ink: BedsideInk,
) {
    BoxWithConstraints(Modifier.fillMaxSize().nightTint(ink), contentAlignment = Alignment.Center) {
        val cover = minOf(maxHeight - 140.dp, maxWidth - 150.dp).coerceAtLeast(72.dp)
        val inner = cover + 60.dp
        val painter = rememberBedsideCoverPainter(params.remoteArtUrl ?: params.song.thumbnailUrl)
        Column(
            Modifier
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF1C1C1E))
                .padding(18.dp)
                .width(inner),
        ) {
            BasicText(MochyStrings.BEDSIDE_NOW_PLAYING, style = bedsideLabelStyle(11.dp, FontWeight.SemiBold), color = SoftWhiteInk)
            BasicText(params.song.title, style = bedsideLabelStyle(18.dp, FontWeight.Bold), color = WhiteInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(
                    Modifier
                        .size(cover)
                        .clip(RoundedCornerShape(14.dp))
                        .drawBehind {
                            drawRect(Color.White.copy(alpha = 0.12f))
                            drawCoverPainter(painter, ink.greyFilter())
                        },
                )
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val scope = rememberCoroutineScope()
                    val prev = remember { SkipCycleState() }
                    val next = remember { SkipCycleState() }
                    Box(Modifier.size(36.dp).clickable(enabled = params.hasPrevious) { scope.launch { prev.step() }; params.onPrevious() }, contentAlignment = Alignment.Center) {
                        AnimatedSkipGlyph(prev, backwards = true, color = Color.White, width = 20.dp)
                    }
                    Box(Modifier.size(38.dp).clickable(onClick = params.onPlayPause), contentAlignment = Alignment.Center) {
                        AnimatedPlayGlyph(params.isPlaying, color = Color.White, height = 20.dp)
                    }
                    Box(Modifier.size(36.dp).clickable(enabled = params.hasNext) { scope.launch { next.step() }; params.onNext() }, contentAlignment = Alignment.Center) {
                        AnimatedSkipGlyph(next, backwards = false, color = Color.White, width = 20.dp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            ProgressBarLine(params, { Color.White }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun InfoTilePageView(
    page: Int,
    params: ModernPlayerParams,
    time: BedsideTime,
    ink: BedsideInk,
    position: com.music.bitchord.ui.mochy.LivePosition,
    padding: BedsideInsets,
) {
    val lines = remember(params.lyrics) { params.lyrics.orEmpty().filter { !it.isGap && it.text.isNotBlank() } }
    when (page) {
        0 -> if (lines.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .nightTint(ink)
                    .padding(start = 18.dp, top = padding.top + 28.dp, end = padding.end + 30.dp),
            ) {
                ExpressiveLyrics(
                    lines = lines,
                    position = position.withLyricsOffset(),
                    color = ink.ink(),
                    baseSize = with(LocalDensity.current) { 26.dp.toSp() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else StackedTileView(time, ink)
        2 -> BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AnalogDial(time, ink, Modifier.size(minOf(maxHeight * 0.76f, maxWidth * 0.72f)), ring = true)
        }
        3 -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val digits = minOf(maxHeight * 0.17f, maxWidth * 0.15f)
            Box(Modifier.align(Alignment.TopEnd).padding(top = padding.top + 30.dp, end = padding.end + 34.dp)) {
                FlipDigits("${time.hours}:${time.minutes}", clockStyle(digits, FontWeight.ExtraBold), ink.main)
            }
            BedsideBarsView(params.isPlaying, ink, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(maxHeight * 0.4f).padding(horizontal = 12.dp))
        }
        4 -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val digits = minOf(maxHeight * 0.17f, maxWidth * 0.15f)
            AnalogDial(time, ink, Modifier.align(Alignment.TopEnd).padding(top = padding.top + 30.dp, end = padding.end + 34.dp).size(digits * 1.2f), ring = true)
            BedsideBarsView(params.isPlaying, ink, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(maxHeight * 0.4f).padding(horizontal = 12.dp))
        }
        else -> StackedTileView(time, ink)
    }
}

@Composable
private fun StackedTileView(time: BedsideTime, ink: BedsideInk) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val line = minOf(maxHeight * 0.3f, maxWidth * 0.36f)
        val style = clockStyle(line, FontWeight.ExtraBold, lineHeight = 0.86f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(time.shortDate.lowercase(Locale.getDefault()), style = bedsideLabelStyle(line * 0.17f, FontWeight.Bold), color = ink.main)
            Spacer(Modifier.height(line * 0.1f))
            FlipDigits(time.hours.padStart(2, '0'), style, ink.main)
            FlipDigits(time.minutes, style, ink.main)
        }
    }
}

@Composable
private fun BedsideBarsView(playing: Boolean, ink: BedsideInk, modifier: Modifier) {
    val levels = remember { BarLevels() }
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing) {
        var last = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.1f)
            last = now
            val arr = levels.target(levels.count)
            val t = (now / 1_000_000_000.0).toFloat()
            if (playing) {
                for (i in arr.indices) {
                    arr[i] = (0.4f + 0.3f * sin(t * 4.2f + i * 0.6f) + 0.2f * cos(t * 6.8f - i * 0.35f)).coerceIn(0.06f, 0.96f)
                }
            } else levels.silence()
            levels.ease(dt)
            frame.longValue = now
            if (!playing && levels.settled()) break
        }
    }
    Spacer(
        modifier
            .damageBoundary()
            .drawBehind {
                frame.longValue
                if (size.width <= 0f || size.height <= 0f) return@drawBehind
                val width = 14.dp.toPx()
                val gap = 20.dp.toPx()
                val count = ((size.width + gap) / (width + gap)).toInt().coerceIn(4, 24)
                levels.resize(count)
                val start = (size.width - (count * width + (count - 1) * gap)) / 2f
                val rest = 14.dp.toPx()
                val colour = ink.ink()
                for (i in 0 until count) {
                    val height = (rest + (size.height - rest) * levels.shown[i]).coerceAtLeast(1f)
                    drawRoundRect(
                        color = colour,
                        topLeft = Offset(start + i * (width + gap), size.height - height),
                        size = Size(width, (height + width).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(width / 2f),
                    )
                }
            },
    )
}

@Composable
private fun BedsideNowPlayingView(
    params: ModernPlayerParams,
    carousel: MochySongCarousel,
    ink: BedsideInk,
    rest: BedsideRest,
    tones: StyleTones,
    time: BedsideTime,
    modifier: Modifier = Modifier,
) {
    val painter = rememberBedsideCoverPainter(params.remoteArtUrl ?: params.song.thumbnailUrl)
    BoxWithConstraints(modifier.fillMaxSize().styleSongSwipe(carousel, params)) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            val pad = maxHeight * 0.12f
            val cover = minOf(maxHeight * 0.7f, maxWidth * 0.38f)
            val titleSize = maxHeight * 0.075f
            Row(Modifier.fillMaxSize().padding(horizontal = pad * 1.3f), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(cover).clip(RoundedCornerShape(22.dp)).drawBehind { drawCoverPainter(painter, ink.coverFilter()) })
                Spacer(Modifier.width(pad))
                Column(Modifier.weight(1f)) {
                    BasicText("${time.hours}:${time.minutes}", style = bedsideLabelStyle(titleSize * 0.62f, FontWeight.SemiBold), color = ink.soft)
                    Spacer(Modifier.height(titleSize * 0.5f))
                    BasicText(params.song.title, style = bedsideLabelStyle(titleSize, FontWeight.Bold), color = ink.main, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(titleSize * 0.2f))
                    BasicText(params.song.artist, style = bedsideLabelStyle(titleSize * 0.66f), color = ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(titleSize * 0.9f))
                    ProgressBarLine(params, ink::ink, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(titleSize * 0.9f))
                    Box(Modifier.bedsideChrome(rest)) { TransportCircles(tones, size = 46.dp, spacing = 16.dp) }
                }
            }
        } else {
            val pad = maxWidth * 0.09f
            val cover = minOf(maxWidth - pad * 2, maxHeight * 0.42f)
            val titleSize = maxWidth * 0.068f
            Column(Modifier.fillMaxSize().padding(horizontal = pad), verticalArrangement = Arrangement.Center) {
                Spacer(Modifier.size(cover).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(22.dp)).drawBehind { drawCoverPainter(painter, ink.coverFilter()) })
                Spacer(Modifier.height(pad))
                BasicText("${time.hours}:${time.minutes}", style = bedsideLabelStyle(titleSize * 0.62f, FontWeight.SemiBold), color = ink.soft)
                Spacer(Modifier.height(titleSize * 0.5f))
                BasicText(params.song.title, style = bedsideLabelStyle(titleSize, FontWeight.Bold), color = ink.main, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(titleSize * 0.2f))
                BasicText(params.song.artist, style = bedsideLabelStyle(titleSize * 0.66f), color = ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(titleSize * 0.9f))
                ProgressBarLine(params, ink::ink, Modifier.fillMaxWidth())
                Spacer(Modifier.height(titleSize * 0.9f))
                Box(Modifier.bedsideChrome(rest)) { TransportCircles(tones, size = 46.dp, spacing = 16.dp) }
            }
        }
    }
}

@Composable
private fun ProgressBarLine(params: ModernPlayerParams, color: () -> Color, modifier: Modifier) {
    val position = rememberLivePosition(animated = true)
    val haptic = LocalHapticFeedback.current
    val duration = params.durationMs.coerceAtLeast(1L)
    val enabled = !params.controlsLocked && params.durationMs > 0L
    val currentEnabled by rememberUpdatedState(enabled)
    val currentDuration by rememberUpdatedState(duration)
    val currentOnSeekMs by rememberUpdatedState(params.onSeekMs)
    var draggingFraction by remember { mutableFloatStateOf(-1f) }

    Spacer(
        modifier
            .defaultMinSize(minHeight = 28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (!currentEnabled || size.width <= 0) return@detectTapGestures
                    val frac = (offset.x / size.width).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnSeekMs((frac * currentDuration).roundToLong())
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (!currentEnabled || size.width <= 0) return@detectHorizontalDragGestures
                        draggingFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onHorizontalDrag = { change, _ ->
                        if (draggingFraction >= 0f && size.width > 0) {
                            draggingFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                            change.consume()
                        }
                    },
                    onDragEnd = {
                        if (draggingFraction >= 0f) {
                            val target = (draggingFraction * currentDuration).roundToLong()
                            draggingFraction = -1f
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSeekMs(target)
                        }
                    },
                    onDragCancel = { draggingFraction = -1f },
                )
            }
            .drawBehind {
                if (size.width <= 0f || size.height <= 0f) return@drawBehind
                val ink = color()
                val dragging = draggingFraction >= 0f
                val trackH = if (dragging) 6.dp.toPx() else 4.dp.toPx()
                val top = (size.height - trackH) / 2f
                val radius = CornerRadius(trackH / 2f)
                drawRoundRect(
                    color = ink.copy(alpha = 0.22f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackH),
                    cornerRadius = radius,
                )
                val frac = if (dragging) draggingFraction.coerceIn(0f, 1f) else (position.positionMs().toFloat() / duration).coerceIn(0f, 1f)
                val fillW = (size.width * frac).coerceIn(0f, size.width)
                if (fillW > 0f) {
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(0f, top),
                        size = Size(fillW, trackH),
                        cornerRadius = radius,
                    )
                }
                val thumbR = if (dragging) 7.dp.toPx() else 4.5.dp.toPx()
                drawCircle(
                    color = ink,
                    radius = thumbR,
                    center = Offset(fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)), size.height / 2f),
                )
            },
    )
}

@Composable
private fun BedsideClockFaceView(
    face: BedsideClockFace,
    time: BedsideTime,
    ink: BedsideInk,
    cover: Painter,
) {
    when (face) {
        BedsideClockFace.BIG -> BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val digits = minOf(maxHeight * 0.5f, maxWidth / 2.9f)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(time.date, style = bedsideLabelStyle(digits * 0.13f), color = ink.soft)
                Spacer(Modifier.height(digits * 0.04f))
                Row(verticalAlignment = Alignment.Top) {
                    FlipDigits("${time.hours}:${time.minutes}", clockStyle(digits, FontWeight.SemiBold), ink.main)
                    time.period?.let { BasicText(it, style = bedsideLabelStyle(digits * 0.14f), color = ink.soft) }
                }
            }
        }
        BedsideClockFace.STACKED -> BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val landscape = maxWidth > maxHeight
            val line = if (landscape) maxHeight * 0.44f else minOf(maxWidth * 0.5f, maxHeight * 0.3f)
            val style = clockStyle(line, FontWeight.Bold, lineHeight = 0.86f)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FlipDigits(time.hours.padStart(2, '0'), style, ink.main)
                FlipDigits(time.minutes, style, ink.soft)
                Spacer(Modifier.height(line * 0.12f))
                BasicText(time.date, style = bedsideLabelStyle(line * 0.15f), color = ink.soft)
            }
        }
        BedsideClockFace.ANALOG -> BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val landscape = maxWidth > maxHeight
            val dial = if (landscape) maxHeight * 0.78f else minOf(maxWidth * 0.78f, maxHeight * 0.5f)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dial * 0.1f)) {
                AnalogDial(time, ink, Modifier.size(dial))
                BasicText(time.date, style = bedsideLabelStyle(dial * 0.07f), color = ink.soft)
            }
        }
        BedsideClockFace.COVER -> {
            val measurer = rememberTextMeasurer()
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val digits = minOf(maxHeight * 0.58f, maxWidth / 2.75f).coerceAtLeast(12.dp)
                val style = clockStyle(digits, FontWeight.Black)
                val text = "${time.hours}:${time.minutes}"
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText(time.date, style = bedsideLabelStyle(digits * 0.12f), color = ink.soft)
                    Spacer(Modifier.height(digits * 0.04f))
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(digits)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithCache {
                                val layout = measurer.measure(text, style)
                                val topLeft = Offset((size.width - layout.size.width) / 2f, (size.height - layout.size.height) / 2f)
                                onDrawBehind {
                                    drawRect(ink.ink())
                                    drawCoverPainter(cover, ink.coverFilter())
                                    drawText(layout, color = Color.Black, topLeft = topLeft, blendMode = BlendMode.DstIn)
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalogDial(time: BedsideTime, ink: BedsideInk, modifier: Modifier, ring: Boolean = false) {
    val minuteTurn = remember { Animatable(time.minute * 6f) }
    val hourTurn = remember { Animatable((time.hour % 12) * 30f + time.minute * 0.5f) }
    LaunchedEffect(time.hour, time.minute) {
        val mTarget = time.minute * 6f
        val hTarget = (time.hour % 12) * 30f + time.minute * 0.5f
        launch { minuteTurn.animateTo(minuteTurn.value + (((mTarget - minuteTurn.value) % 360f + 540f) % 360f - 180f), HandSpring) }
        launch { hourTurn.animateTo(hourTurn.value + (((hTarget - hourTurn.value) % 360f + 540f) % 360f - 180f), HandSpring) }
    }
    Spacer(modifier.drawWithCache {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val ticks = FloatArray(60 * 4)
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90.0)
            val inner = when {
                ring -> r * 0.86f
                i % 5 == 0 -> r * 0.84f
                else -> r * 0.92f
            }
            ticks[i * 4] = c.x + cos(a).toFloat() * inner
            ticks[i * 4 + 1] = c.y + sin(a).toFloat() * inner
            ticks[i * 4 + 2] = c.x + cos(a).toFloat() * r * 0.98f
            ticks[i * 4 + 3] = c.y + sin(a).toFloat() * r * 0.98f
        }
        val major = r * if (ring) 0.03f else 0.022f
        val minor = r * if (ring) 0.03f else 0.01f
        onDrawBehind {
            val colour = ink.ink()
            val faint = colour.copy(alpha = colour.alpha * if (ring) 0.55f else 0.35f)
            for (i in 0 until 60) {
                val bold = !ring && i % 5 == 0
                drawLine(
                    color = if (bold) colour else faint,
                    start = Offset(ticks[i * 4], ticks[i * 4 + 1]),
                    end = Offset(ticks[i * 4 + 2], ticks[i * 4 + 3]),
                    strokeWidth = if (bold) major else minor,
                    cap = StrokeCap.Round,
                )
            }
            rotate(hourTurn.value, c) {
                drawLine(colour, c, Offset(c.x, c.y - r * 0.48f), strokeWidth = r * if (ring) 0.075f else 0.055f, cap = StrokeCap.Round)
            }
            rotate(minuteTurn.value, c) {
                drawLine(colour, c, Offset(c.x, c.y - r * 0.74f), strokeWidth = r * if (ring) 0.06f else 0.032f, cap = StrokeCap.Round)
            }
            if (!ring) {
                drawCircle(colour, r * 0.045f, c)
                drawCircle(Color.Black, r * 0.018f, c)
            }
        }
    })
}

@Composable
private fun FlipDigits(text: String, style: TextStyle, color: ColorProducer) {
    Row {
        text.forEachIndexed { index, char ->
            key(text.length - index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        (slideInVertically(DigitSlide) { it / 3 } + fadeIn(tween(420))) togetherWith
                            (slideOutVertically(DigitSlide) { -it / 3 } + fadeOut(tween(260))) using
                            SizeTransform(clip = false)
                    },
                    contentAlignment = Alignment.Center,
                    label = "bedsideDigit",
                ) { shown ->
                    BasicText(shown.toString(), style = style, color = color)
                }
            }
        }
    }
}

private val DigitSlide = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.85f, stiffness = 260f)
private val HandSpring = spring<Float>(dampingRatio = 0.62f, stiffness = 140f)

@Composable
private fun Dp.toSp(): TextUnit = with(LocalDensity.current) { this@toSp.toSp() }

@Composable
private fun clockStyle(size: Dp, weight: FontWeight, lineHeight: Float = 1f): TextStyle {
    val sp = size.toSp()
    return TextStyle(
        fontFamily = mochyFontFamily(),
        fontWeight = weight,
        fontSize = sp,
        lineHeight = sp * lineHeight,
        fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    )
}

@Composable
private fun bedsideLabelStyle(size: Dp, weight: FontWeight = FontWeight.Medium) = TextStyle(
    fontFamily = mochyFontFamily(),
    fontWeight = weight,
    fontSize = size.toSp(),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

@Composable
private fun Dp.dpToSp(): TextUnit = with(LocalDensity.current) { this@dpToSp.toSp() }

@Composable
private fun bedsidePagerFling(state: PagerState): TargetedFlingBehavior = PagerDefaults.flingBehavior(
    state = state,
    snapPositionalThreshold = 0.2f,
    snapAnimationSpec = spring(dampingRatio = 0.92f, stiffness = 520f),
)

@Composable
private fun PageDots(count: Int, position: () -> Float, vertical: Boolean, rest: BedsideRest, modifier: Modifier) {
    val dotSize = 6.dp
    val dotGap = 8.dp
    val length = dotSize * count + dotGap * (count - 1)
    Spacer(
        modifier
            .size(if (vertical) DpSize(dotSize, length) else DpSize(length, dotSize))
            .drawBehind {
                val shown = rest.dots.value
                if (shown <= 0.01f) return@drawBehind
                val radius = dotSize.toPx() / 2f
                val step = dotSize.toPx() + dotGap.toPx()
                val at = position()
                for (i in 0 until count) {
                    val near = (1f - abs(at - i)).coerceIn(0f, 1f)
                    val along = radius + i * step
                    drawCircle(
                        color = Color.White.copy(alpha = shown * (0.3f + 0.7f * near)),
                        radius = radius,
                        center = if (vertical) Offset(radius, along) else Offset(along, radius),
                    )
                }
            },
    )
}

@Composable
private fun BedsideHandle(rest: BedsideRest, onClose: () -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier
            .size(72.dp, 36.dp)
            .bedsideChrome(rest)
            .pointerInput(onClose) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier
                .size(40.dp, 4.dp)
                .drawBehind { drawRoundRect(Color.White.copy(alpha = 0.45f), size = size, cornerRadius = CornerRadius(size.height / 2f)) },
        )
    }
}

private fun Modifier.bedsideTaps(onToggle: () -> Unit, onEdit: () -> Unit): Modifier =
    pointerInput(onToggle, onEdit) {
        detectTapGestures(onDoubleTap = { onToggle() }, onLongPress = { onEdit() })
    }

private fun Modifier.catchStrayDrags(onClose: () -> Unit): Modifier =
    pointerInput(onClose) {
        val closePx = 28.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop * 1.6f
            var total = Offset.Zero
            var claimed = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed || (!claimed && change.isConsumed)) break
                total += change.positionChange()
                if (!claimed && total.getDistance() > slop) claimed = true
                if (claimed) change.consume()
            }
            if (claimed && total.y > closePx && total.y > abs(total.x)) onClose()
        }
    }

private class BedsidePullToClose(
    private val pager: PagerState,
    private val onClose: () -> Unit,
    private val closePx: Float,
    private val flingPx: Float,
) : NestedScrollConnection {
    private var fresh = true
    private var startedAtTop = false
    private var pulled = 0f
    private var closed = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (fresh && source == NestedScrollSource.UserInput) {
            fresh = false
            startedAtTop = pager.currentPage == 0 && abs(pager.currentPageOffsetFraction) < 0.01f
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || !startedAtTop || available.y <= 0f) return Offset.Zero
        pulled += available.y
        if (!closed && pulled > closePx) {
            closed = true
            onClose()
        }
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!closed && startedAtTop && pulled > 0f && available.y > flingPx) {
            closed = true
            onClose()
        }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        fresh = true
        pulled = 0f
        closed = false
        return Velocity.Zero
    }
}

@Composable
private fun rememberPullToClose(pager: PagerState, onClose: () -> Unit): BedsidePullToClose {
    val density = LocalDensity.current
    return remember(pager, onClose, density) {
        with(density) { BedsidePullToClose(pager, onClose, 28.dp.toPx(), 900.dp.toPx()) }
    }
}
