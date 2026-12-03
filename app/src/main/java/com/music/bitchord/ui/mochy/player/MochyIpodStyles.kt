// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Matrix
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.annotation.RequiresApi
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size as CoilSize
import com.music.bitchord.data.appearance.IpodTheme
import com.music.bitchord.data.appearance.IpodWheelColor
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.mochy.LivePosition
import com.music.bitchord.ui.mochy.MochyStrings
import com.music.bitchord.ui.mochy.damageBoundary
import com.music.bitchord.ui.mochy.findActivity
import com.music.bitchord.ui.mochy.mochyFontFamily
import com.music.bitchord.ui.mochy.rememberLivePosition
import com.music.bitchord.ui.mochy.rememberPlayedSeconds
import com.music.bitchord.ui.mochy.vibrator
import com.music.bitchord.ui.player.styles.ModernPlayerParams
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.roundToInt

private const val MockScreenWidth = 474f
private const val MockHeader = 28f
private const val MockRow = 46.6f
private const val MockArtRow = 66f
private const val MockScrollbar = 11f
private const val CenterRatio = 0.467f
private const val DeadZone = 0.22f
private const val Notch = (2 * PI / 24).toFloat()
private const val HoldMs = 450L
private const val MenuHoldMoreMs = 450L
private const val ScanRepeatMs = 180L
private const val StreakGapMs = 160L
private const val ScreenLeft = 43f / 572f
private const val ScreenWidth = 486f / 572f
private const val ScreenAspect = 367f / 486f
private const val WheelShare = 375f / 572f
private const val BodyAspect = 1248f / 572f
private const val BezelShare = 6f / 486f
private const val TallEdge = 0.049f
private const val TallWheel = 0.727f
private const val ScreenCornerShare = 0.045f

@Immutable
private class IpodBodyColors(val top: Color, val bottom: Color, val chevron: Color, val bezel: Color, val light: Boolean) {
    val brush: Brush = Brush.verticalGradient(listOf(top, bottom))
}

@Immutable
private class IpodWheelColors(val face: Color, val edge: Color, val ink: Color, val center: Color, val centerPressed: Color, val pressGlow: Color)

@Immutable
private class IpodScreenColors(
    val background: Color,
    val ink: Color,
    val softInk: Color,
    val quietInk: Color,
    val header: Brush,
    val headerLine: Color,
    val track: Brush,
    val trackLine: Color,
    val scrollTrack: Brush,
    val artBlank: Color,
)

@Immutable
private class IpodLook(val body: IpodBodyColors, val wheel: IpodWheelColors, val screen: IpodScreenColors, val shadow: Boolean, val tall: Boolean)

private val SilverBody = IpodBodyColors(Color(0xFFE9E9E9), Color(0xFFD9D9D9), Color(0xFF555555), Color(0xFF8A8A8A), light = true)
private val BlackBody = IpodBodyColors(Color(0xFF7D7C7D), Color(0xFF1E1E1E), Color(0xFFE0E0E0), Color(0xFF0E0E0E), light = false)
private val DarkBody = IpodBodyColors(Color.Black, Color.Black, Color(0xFF5E5E5E), Color(0xFF1C1C1C), light = false)

private val WhiteWheel = IpodWheelColors(Color.White, Color(0xFFB9B9B9), Color(0xFFAFAFAF), Color(0xFFE6E6E6), Color(0xFFD4D4D4), Color(0x14000000))
private val BlackWheel = IpodWheelColors(Color(0xFF2A2A2A), Color(0xFF1A1A1A), Color.White, Color(0xFF7D7C7D), Color(0xFF656465), Color(0x1FFFFFFF))
private val RedWheel = IpodWheelColors(Color(0xFFDE2029), Color(0xFF1A1A1A), Color.White, Color(0xFF5D5C5D), Color(0xFF4A494A), Color(0x24FFFFFF))
private val DarkWheel = IpodWheelColors(Color(0xFF121212), Color(0xFF242424), Color(0xFF8A8A8A), Color(0xFF050505), Color(0xFF1C1C1C), Color(0x14FFFFFF))

private val LightScreen = IpodScreenColors(
    background = Color.White, ink = Color.Black, softInk = Color(0xFF6F6F6F), quietInk = Color(0xFF8A8A8A),
    header = Brush.verticalGradient(listOf(Color(0xFFFDFDFD), Color(0xFFE2E4E6), Color(0xFFA9AEB3))),
    headerLine = Color(0xFF8C8C8C),
    track = Brush.verticalGradient(listOf(Color(0xFFFDFDFD), Color(0xFFE6E6E6), Color(0xFFD4D4D4), Color(0xFFF2F2F2))),
    trackLine = Color(0xFFC4C4C4),
    scrollTrack = Brush.horizontalGradient(listOf(Color(0xFFDADADA), Color(0xFFF6F6F6), Color(0xFFDADADA))),
    artBlank = Color(0xFFD9D9D9),
)

private val DarkScreen = IpodScreenColors(
    background = Color(0xFF0B0B0B), ink = Color(0xFFF2F2F2), softInk = Color(0xFF9C9C9C), quietInk = Color(0xFF6A6A6A),
    header = Brush.verticalGradient(listOf(Color(0xFF3A3A3A), Color(0xFF242424), Color(0xFF151515))),
    headerLine = Color(0xFF2E2E2E),
    track = Brush.verticalGradient(listOf(Color(0xFF3A3A3A), Color(0xFF262626), Color(0xFF1C1C1C), Color(0xFF2E2E2E))),
    trackLine = Color(0xFF444444),
    scrollTrack = Brush.horizontalGradient(listOf(Color(0xFF1E1E1E), Color(0xFF2E2E2E), Color(0xFF1E1E1E))),
    artBlank = Color(0xFF222222),
)

private fun buildIpodLook(theme: IpodTheme, wheel: IpodWheelColor, tall: Boolean): IpodLook {
    val body = when (theme) {
        IpodTheme.SILVER -> SilverBody
        IpodTheme.BLACK, IpodTheme.U2 -> BlackBody
        IpodTheme.TRUE_DARK -> DarkBody
    }
    val wheelColors = when (wheel) {
        IpodWheelColor.WHITE -> WhiteWheel
        IpodWheelColor.BLACK -> BlackWheel
        IpodWheelColor.RED -> RedWheel
        IpodWheelColor.THEME -> when (theme) {
            IpodTheme.SILVER -> WhiteWheel
            IpodTheme.BLACK -> BlackWheel
            IpodTheme.U2 -> RedWheel
            IpodTheme.TRUE_DARK -> DarkWheel
        }
    }
    val screen = if (theme == IpodTheme.TRUE_DARK) DarkScreen else LightScreen
    return IpodLook(body, wheelColors, screen, shadow = true, tall = tall)
}

@Immutable
private class IpodGeometry(
    val body: Rect,
    val corner: Float,
    val unit: Float,
    val chevron: Offset?,
    val screen: Rect,
    val wheel: Rect,
) {
    val bezel: Float get() = screen.width * BezelShare
    val screenCorner: Float get() = screen.width * ScreenCornerShare
}

private fun phoneGeometry(w: Float, h: Float, top: Float, bottom: Float, tall: Boolean): IpodGeometry {
    val chevron = Offset(w / 2f, top + w * 0.064f)
    val floor = h - bottom
    if (tall) {
        val edge = w * TallEdge
        val diameter = w * TallWheel
        val wheelBottom = floor - w * 0.08f
        val cy = wheelBottom - diameter / 2f
        val screenTop = top + w * 0.04f
        val screenBottom = cy - diameter / 2f - w * 0.09f
        if (screenBottom - screenTop >= (w - edge * 2f) * 0.75f) {
            return IpodGeometry(Rect(0f, 0f, w, h), 0f, w, null, Rect(edge, screenTop, w - edge, screenBottom), Rect(Offset(w / 2f, cy), diameter / 2f))
        }
    }
    val screenTop = chevron.y + w * 0.091f
    val screen = Rect(w * ScreenLeft, screenTop, w * (ScreenLeft + ScreenWidth), screenTop + w * ScreenWidth * ScreenAspect)
    val diameter = minOf(w * WheelShare, (floor - screen.bottom) * 0.84f)
    val cy = (screen.bottom + (h - screen.bottom) * 0.548f).coerceAtMost(floor - diameter / 2f - w * 0.04f)
    return IpodGeometry(Rect(0f, 0f, w, h), 0f, w, chevron, screen, Rect(Offset(w / 2f, cy), diameter / 2f))
}

private fun deviceGeometry(w: Float, h: Float, top: Float, bottom: Float, tall: Boolean): IpodGeometry {
    val room = h - top - bottom
    val bodyW = minOf(w * 0.88f, room * 0.94f / BodyAspect)
    val bodyH = bodyW * BodyAspect
    val body = Rect(Offset((w - bodyW) / 2f, top + (room - bodyH) / 2f), Size(bodyW, bodyH))
    val screenTop = body.top + bodyW * 0.1976f
    val screenLeft = body.left + bodyW * ScreenLeft
    val wheel = Rect(Offset(body.center.x, body.top + bodyW * 1.5752f), bodyW * WheelShare / 2f)
    val screenBottom = if (tall) wheel.top - bodyW * 0.08f else screenTop + bodyW * ScreenWidth * ScreenAspect
    return IpodGeometry(body, bodyW * 0.1224f, bodyW, Offset(body.center.x, body.top + bodyW * 0.1066f), Rect(screenLeft, screenTop, screenLeft + bodyW * ScreenWidth, screenBottom), wheel)
}

private class IpodBodyPaint(geometry: IpodGeometry, look: IpodLook) {
    private val body = geometry.body
    private val corner = CornerRadius(geometry.corner)
    private val fill = Brush.verticalGradient(listOf(look.body.top, look.body.bottom), startY = body.top, endY = body.bottom)
    private val shadeDown = if (look.shadow) Brush.verticalGradient(0f to Color(0x0D000000), 0.03f to Color.Transparent, 0.86f to Color.Transparent, 1f to Color(0x3A000000), startY = body.top, endY = body.bottom) else null
    private val shadeSides = if (look.shadow) Brush.horizontalGradient(0f to Color(0x1C000000), 0.045f to Color.Transparent, 0.955f to Color.Transparent, 1f to Color(0x1C000000), startX = body.left, endX = body.right) else null

    fun DrawScope.draw(onBlack: Boolean) {
        if (onBlack) drawRect(Color.Black)
        drawRoundRect(fill, body.topLeft, body.size, corner)
        shadeDown?.let { drawRoundRect(it, body.topLeft, body.size, corner) }
        shadeSides?.let { drawRoundRect(it, body.topLeft, body.size, corner) }
    }
}

private fun Modifier.placeRect(rect: Rect, density: Density): Modifier = with(density) {
    offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }.size(rect.width.toDp(), rect.height.toDp())
}

private enum class IpodBar { PROGRESS, VOLUME, SCRUB }

private sealed class IpodScreenPage(val title: String) {
    data object Main : IpodScreenPage("OpenChord")
    data object Queue : IpodScreenPage(MochyStrings.QUEUE)
    data object NowPlaying : IpodScreenPage(MochyStrings.IPOD_NOW_PLAYING)
    data object Settings : IpodScreenPage("Appearance")
}

private data class IpodRowItem(val title: String, val opensPage: Boolean, val onActivate: () -> Unit)

@Stable
private class IpodSessionState(private val scope: CoroutineScope) {
    var page by mutableStateOf<IpodScreenPage>(IpodScreenPage.NowPlaying)
    var selectedMain by mutableIntStateOf(0)
    var selectedQueue by mutableIntStateOf(0)
    var firstQueue by mutableIntStateOf(0)
    var bar by mutableStateOf(IpodBar.PROGRESS)
    var volume by mutableFloatStateOf(0.5f)
    var scrubMs by mutableLongStateOf(-1L)
    var touchedAt by mutableLongStateOf(0L)
    val stack = mutableStateListOf<IpodScreenPage>(IpodScreenPage.Main, IpodScreenPage.NowPlaying)

    fun push(target: IpodScreenPage) {
        if (page == target) return
        stack.add(target)
        page = target
    }

    fun back(): Boolean {
        if (bar != IpodBar.PROGRESS) {
            bar = IpodBar.PROGRESS
            return true
        }
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        page = stack.last()
        return true
    }

    fun backToMain() {
        bar = IpodBar.PROGRESS
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        page = IpodScreenPage.Main
    }
}

@Immutable
private class IpodScale(val width: Dp, val height: Dp, private val fontScale: Float) {
    fun dp(mock: Float): Dp = width * (mock / MockScreenWidth)
    fun sp(mock: Float): TextUnit = (dp(mock).value / fontScale).sp
    val header: Dp get() = dp(MockHeader)
    val content: Dp get() = height - header
    fun rows(art: Boolean): Int = (content / dp(if (art) MockArtRow else MockRow)).roundToInt().coerceAtLeast(3)
    fun rowHeight(art: Boolean): Dp = content / rows(art)
}

@Stable
private class IpodHaptics(context: Context) {
    private val motor: Vibrator? = context.vibrator()?.takeIf { it.hasVibrator() }
    private val tickEffect = effect(true)
    private val pressEffect = effect(false)

    fun tick() = play(tickEffect, 8L)
    fun press() = play(pressEffect, 16L)
    fun release() = play(tickEffect, 6L)
    fun click() = play(pressEffect, 16L)

    private fun play(effect: Any?, fallbackMs: Long) {
        val m = motor ?: return
        HapticsThread.handler.post {
            runCatching {
                if (Build.VERSION.SDK_INT >= 26 && effect is VibrationEffect) m.vibrate(effect)
                else @Suppress("DEPRECATION") m.vibrate(fallbackMs)
            }
        }
    }

    private fun effect(isTick: Boolean): Any? {
        val m = motor ?: return null
        if (Build.VERSION.SDK_INT >= 30) {
            val id = if (isTick) VibrationEffect.Composition.PRIMITIVE_TICK else VibrationEffect.Composition.PRIMITIVE_CLICK
            if (m.areAllPrimitivesSupported(id)) {
                return VibrationEffect.startComposition().addPrimitive(id, if (isTick) 0.55f else 0.85f).compose()
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            return VibrationEffect.createPredefined(if (isTick) VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_CLICK)
        }
        if (Build.VERSION.SDK_INT >= 26) {
            return VibrationEffect.createOneShot(if (isTick) 8L else 16L, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        return null
    }
}

private object HapticsThread {
    val handler: Handler by lazy {
        val thread = HandlerThread("MochyIpodHaptics").apply { start() }
        Handler(thread.looper)
    }
}

@Composable
internal fun MochyIpodPlayer(
    params: ModernPlayerParams,
    modifier: Modifier = Modifier,
) {
    val theme by AppSettings.ipodTheme.collectAsState()
    val wheelColor by AppSettings.ipodWheelColor.collectAsState()
    val tall by AppSettings.ipodTallScreen.collectAsState()
    val look = remember(theme, wheelColor, tall) { buildIpodLook(theme, wheelColor, tall) }

    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val session = remember(scope) { IpodSessionState(scope) }
    val haptics = remember(context) { IpodHaptics(context) }
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    val currentParams by rememberUpdatedState(params)

    val view = LocalView.current
    LaunchedEffect(view, look.body.light) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = look.body.light
    }

    LaunchedEffect(session.bar, session.touchedAt) {
        if (session.bar == IpodBar.PROGRESS) return@LaunchedEffect
        delay(if (session.bar == IpodBar.VOLUME) 1_600L else 4_000L)
        session.bar = IpodBar.PROGRESS
    }

    val topBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topPx = with(density) { topBar.toPx() }
    val bottomPx = with(density) { bottomBar.toPx() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val bigScreen = maxWidth >= 600.dp && maxHeight >= 600.dp
        val geometry = remember(wPx, hPx, topPx, bottomPx, bigScreen, look.tall) {
            if (bigScreen) deviceGeometry(wPx, hPx, topPx, bottomPx, look.tall) else phoneGeometry(wPx, hPx, topPx, bottomPx, look.tall)
        }
        val bodyPaint = remember(geometry, look) { IpodBodyPaint(geometry, look) }
        val screenShape = remember(geometry) { RoundedCornerShape(geometry.screenCorner.coerceAtLeast(1f)) }
        val scale = remember(geometry, density.fontScale) {
            with(density) { IpodScale(geometry.screen.width.toDp(), geometry.screen.height.toDp(), density.fontScale) }
        }

        Canvas(Modifier.fillMaxSize()) { with(bodyPaint) { draw(onBlack = bigScreen) } }

        // Top chevron to collapse player
        geometry.chevron?.let { chevron ->
            val target = with(density) { Rect(Offset(chevron.x - 32.dp.toPx(), chevron.y - 24.dp.toPx()), Size(64.dp.toPx(), 48.dp.toPx())) }
            Box(
                modifier = Modifier
                    .placeRect(target, density)
                    .pointerInput(currentParams) { detectTapGestures { currentParams.onClose() } }
                    .drawWithCache {
                        val half = geometry.unit * 0.0367f
                        val depth = geometry.unit * 0.026f
                        val path = Path().apply {
                            moveTo(size.width / 2f - half, size.height / 2f - depth / 2f)
                            lineTo(size.width / 2f, size.height / 2f + depth / 2f)
                            lineTo(size.width / 2f + half, size.height / 2f - depth / 2f)
                        }
                        val stroke = Stroke(width = geometry.unit * 0.0075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        onDrawBehind { drawPath(path, look.body.chevron, style = stroke) }
                    },
            )
        }

        val bezelSize = with(density) { geometry.bezel.coerceAtLeast(1f).toDp() }
        Box(
            modifier = Modifier
                .placeRect(geometry.screen, density)
                .clip(screenShape)
                .background(look.body.bezel)
                .border(bezelSize, look.body.bezel, screenShape)
                .padding(bezelSize)
                .clip(screenShape)
                .background(look.screen.background),
        ) {
            IpodLcdScreen(
                session = session,
                params = params,
                look = look,
                scale = scale,
                modifier = Modifier.fillMaxSize(),
            )
        }

        IpodClickWheelView(
            colors = look.wheel,
            accelerates = session.page == IpodScreenPage.Queue,
            haptics = haptics,
            onRotate = { steps ->
                when (session.page) {
                    IpodScreenPage.Main -> {
                        val next = (session.selectedMain + steps).coerceIn(0, 3)
                        if (next != session.selectedMain) {
                            session.selectedMain = next
                            true
                        } else false
                    }
                    IpodScreenPage.Queue -> {
                        val count = currentParams.queue.size
                        if (count == 0) false else {
                            val next = (session.selectedQueue + steps).coerceIn(0, count - 1)
                            if (next != session.selectedQueue) {
                                session.selectedQueue = next
                                val visible = scale.rows(false)
                                val maxFirst = (count - visible).coerceAtLeast(0)
                                session.firstQueue = session.firstQueue.coerceIn((next - visible + 1).coerceAtLeast(0), minOf(next, maxFirst))
                                true
                            } else false
                        }
                    }
                    IpodScreenPage.NowPlaying -> {
                        if (session.bar == IpodBar.SCRUB) {
                            val duration = currentParams.durationMs.coerceAtLeast(1L)
                            val from = if (session.scrubMs >= 0L) session.scrubMs else currentParams.positionMs
                            val step = (duration / 100L).coerceIn(1_000L, 10_000L)
                            val target = (from + steps * step).coerceIn(0L, duration)
                            session.touchedAt = SystemClock.uptimeMillis()
                            if (target == from) false else {
                                session.scrubMs = target
                                true
                            }
                        } else {
                            val max = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                            val now = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
                            val target = (now + steps).coerceIn(0, max)
                            session.bar = IpodBar.VOLUME
                            session.touchedAt = SystemClock.uptimeMillis()
                            if (target != now) runCatching { audio?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
                            val reached = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: target
                            session.volume = reached.toFloat() / max
                            reached != now
                        }
                    }
                    else -> false
                }
            },
            onMenu = { if (!session.back()) currentParams.onClose() },
            onMenuHeld = { session.backToMain() },
            onCenter = {
                when (session.page) {
                    IpodScreenPage.NowPlaying -> {
                        if (session.bar == IpodBar.SCRUB && session.scrubMs >= 0L) {
                            currentParams.onSeekMs(session.scrubMs)
                            session.scrubMs = -1L
                        }
                        session.bar = if (session.bar == IpodBar.SCRUB) IpodBar.PROGRESS else IpodBar.SCRUB
                        session.touchedAt = SystemClock.uptimeMillis()
                    }
                    IpodScreenPage.Main -> when (session.selectedMain) {
                        0 -> session.push(IpodScreenPage.NowPlaying)
                        1 -> session.push(IpodScreenPage.Queue)
                        2 -> currentParams.onOpenLyrics()
                        3 -> currentParams.onOpenAppearance()
                    }
                    IpodScreenPage.Queue -> {
                        if (session.selectedQueue in currentParams.queue.indices) {
                            currentParams.onJumpToQueueIndex(session.selectedQueue)
                            session.push(IpodScreenPage.NowPlaying)
                        }
                    }
                    else -> session.push(IpodScreenPage.NowPlaying)
                }
            },
            onNext = { if (!currentParams.controlsLocked) currentParams.onNext() },
            onPrevious = { if (!currentParams.controlsLocked) currentParams.onPrevious() },
            onPlayPause = { if (!currentParams.controlsLocked) currentParams.onPlayPause() },
            onScan = { forward ->
                val dur = currentParams.durationMs.coerceAtLeast(1L)
                val target = (currentParams.positionMs + if (forward) 4_000L else -4_000L).coerceIn(0L, dur)
                currentParams.onSeekMs(target)
            },
            modifier = Modifier.placeRect(geometry.wheel, density),
        )
    }
}

@Composable
private fun IpodLcdScreen(
    session: IpodSessionState,
    params: ModernPlayerParams,
    look: IpodLook,
    scale: IpodScale,
    modifier: Modifier,
) {
    Column(modifier) {
        IpodHeaderBar(title = session.page.title, playing = params.isPlaying, screen = look.screen, scale = scale)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (session.page) {
                IpodScreenPage.Main -> IpodMainMenuView(session, params, look, scale)
                IpodScreenPage.Queue -> IpodQueueView(session, params, look, scale)
                IpodScreenPage.NowPlaying, IpodScreenPage.Settings -> IpodNowPlayingView(session, params, look.screen, scale)
            }
        }
    }
}

@Composable
private fun IpodHeaderBar(title: String, playing: Boolean, screen: IpodScreenColors, scale: IpodScale) {
    val context = LocalContext.current
    val battery = remember { mutableFloatStateOf(1f) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val sc = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (lvl >= 0 && sc > 0) battery.floatValue = lvl.toFloat() / sc
            }
        }
        val sticky = ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        sticky?.let {
            val lvl = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val sc = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (lvl >= 0 && sc > 0) battery.floatValue = lvl.toFloat() / sc
        }
        onDispose { context.unregisterReceiver(receiver) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(scale.header)
            .drawBehind {
                drawRect(screen.header)
                drawRect(screen.headerLine, topLeft = Offset(0f, size.height - 1.dp.toPx()), size = Size(size.width, 1.dp.toPx()))
            },
    ) {
        Text(
            text = title,
            fontFamily = mochyFontFamily(),
            color = screen.ink,
            fontSize = scale.sp(18f),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = scale.dp(9f), end = scale.dp(84f)),
        )
        Canvas(Modifier.align(Alignment.CenterEnd).padding(end = scale.dp(10f)).size(scale.dp(60f), scale.dp(16f))) {
            val unit = size.height / 16f
            val h = 14f * unit
            val top = (size.height - h) / 2f
            if (playing) {
                val path = Path().apply { moveTo(0f, top); lineTo(13f * unit, top + h / 2f); lineTo(0f, top + h); close() }
                drawPath(path, IpodPlayBrush)
            } else {
                drawRect(IpodPlayBrush, topLeft = Offset(0f, top), size = Size(4.5f * unit, h))
                drawRect(IpodPlayBrush, topLeft = Offset(7.5f * unit, top), size = Size(4.5f * unit, h))
            }
            val bw = 36f * unit
            val bh = 15f * unit
            val left = size.width - bw
            val bTop = (size.height - bh) / 2f
            val nub = 2.5f * unit
            val bodyW = bw - nub
            drawRoundRect(Color(0xFF6E6E6E), topLeft = Offset(left, bTop), size = Size(bodyW, bh), cornerRadius = CornerRadius(2f * unit))
            drawRect(Color(0xFF6E6E6E), topLeft = Offset(left + bodyW, bTop + bh * 0.3f), size = Size(nub, bh * 0.4f))
            val inset = 1.5f * unit
            val innerW = bodyW - inset * 2f
            drawRect(Color.White, topLeft = Offset(left + inset, bTop + inset), size = Size(innerW, bh - inset * 2f))
            drawRect(
                brush = if (battery.floatValue < 0.2f) IpodBatteryLow else IpodBatteryFull,
                topLeft = Offset(left + inset, bTop + inset),
                size = Size(innerW * battery.floatValue.coerceIn(0.06f, 1f), bh - inset * 2f),
            )
        }
    }
}

@Composable
private fun IpodMainMenuView(
    session: IpodSessionState,
    params: ModernPlayerParams,
    look: IpodLook,
    scale: IpodScale,
) {
    val rows = listOf(
        IpodRowItem(MochyStrings.IPOD_NOW_PLAYING, true) { session.push(IpodScreenPage.NowPlaying) },
        IpodRowItem(MochyStrings.QUEUE, true) { session.push(IpodScreenPage.Queue) },
        IpodRowItem(MochyStrings.LYRICS, true) { params.onOpenLyrics() },
        IpodRowItem(MochyStrings.EDIT_PLAYER, true) { params.onOpenAppearance() },
    )
    val covers = remember(params.queue, params.remoteArtUrl, params.song) {
        (listOfNotNull(params.remoteArtUrl ?: params.song.thumbnailUrl) + params.queue.mapNotNull { it.thumbnailUrl }).distinct().take(12)
    }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth(0.5f).fillMaxHeight()) {
            val rowH = scale.rowHeight(false)
            rows.forEachIndexed { idx, row ->
                IpodRowView(row, selected = idx == session.selectedMain, height = rowH, screen = look.screen, scale = scale) {
                    session.selectedMain = idx
                    row.onActivate()
                }
            }
        }
        Box(
            Modifier
                .fillMaxHeight()
                .width(scale.dp(2f))
                .background(look.screen.headerLine),
        )
        Box(Modifier.weight(1f).fillMaxHeight().background(look.screen.artBlank)) {
            val cover = covers.firstOrNull()
            if (cover != null) {
                AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun IpodQueueView(
    session: IpodSessionState,
    params: ModernPlayerParams,
    look: IpodLook,
    scale: IpodScale,
) {
    val visible = scale.rows(false)
    val rowH = scale.rowHeight(false)
    val queue = params.queue
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(MochyStrings.IPOD_NO_ALBUMS, color = look.screen.quietInk, fontSize = scale.sp(17f), fontWeight = FontWeight.Bold)
        }
        return
    }
    val scrolls = queue.size > visible
    val count = (queue.size - session.firstQueue).coerceIn(0, visible)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(end = if (scrolls) scale.dp(MockScrollbar) else 0.dp)) {
            for (slot in 0 until count) {
                val index = session.firstQueue + slot
                val item = queue[index]
                val row = IpodRowItem(item.title, opensPage = false) {
                    session.selectedQueue = index
                    params.onJumpToQueueIndex(index)
                    session.push(IpodScreenPage.NowPlaying)
                }
                IpodRowView(row, selected = index == session.selectedQueue, height = rowH, screen = look.screen, scale = scale, onClick = row.onActivate)
            }
        }
        if (scrolls) {
            Canvas(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(scale.dp(MockScrollbar))) {
                drawRect(look.screen.scrollTrack)
                drawRect(look.screen.trackLine, style = Stroke(1f))
                val thumb = (size.height * visible / queue.size).coerceAtLeast(size.width * 1.6f)
                val maxFirst = (queue.size - visible).coerceAtLeast(1)
                val top = (size.height - thumb) * session.firstQueue / maxFirst
                drawRect(IpodThumbBrush, topLeft = Offset(1f, top), size = Size(size.width - 2f, thumb))
            }
        }
    }
}

@Composable
private fun IpodRowView(
    row: IpodRowItem,
    selected: Boolean,
    height: Dp,
    screen: IpodScreenColors,
    scale: IpodScale,
    onClick: () -> Unit,
) {
    val ink = if (selected) Color.White else screen.ink
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .then(if (selected) Modifier.background(IpodSelectionBrush) else Modifier)
            .pointerInput(row.title) { detectTapGestures { onClick() } }
            .padding(horizontal = scale.dp(10f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.title,
            fontFamily = mochyFontFamily(),
            color = ink,
            fontSize = scale.sp(18.5f),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (row.opensPage) {
            Canvas(Modifier.padding(start = scale.dp(6f)).size(scale.dp(9f), scale.dp(15f))) {
                val path = Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2f); lineTo(0f, size.height) }
                drawPath(path, ink, style = Stroke(width = size.width * 0.36f, cap = StrokeCap.Square))
            }
        }
    }
}

@Composable
private fun IpodNowPlayingView(
    session: IpodSessionState,
    params: ModernPlayerParams,
    screen: IpodScreenColors,
    scale: IpodScale,
) {
    val context = LocalContext.current
    val position = rememberLivePosition(animated = false)
    val duration = params.durationMs.coerceAtLeast(1L)
    val artUrl = params.remoteArtUrl ?: params.song.thumbnailUrl

    val height = scale.dp(205f)
    val width = scale.dp(174f)
    val left = scale.dp(28f)
    val top = ((scale.content - scale.dp(45f) - height) / 2f).coerceAtLeast(scale.dp(20f))
    val sidePx = with(LocalDensity.current) { height.roundToPx().coerceAtLeast(1) }
    val painter = rememberAsyncImagePainter(
        remember(artUrl, sidePx) { ImageRequest.Builder(context).data(artUrl).size(CoilSize(sidePx, sidePx)).crossfade(220).build() },
    )
    val matrix = remember { Matrix() }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val l = left.toPx()
            val t = top.toPx()
            val w = width.toPx()
            val h = height.toPx()
            val corners = floatArrayOf(l, t, l + w, t + h * 0.08f, l + w, t + h * 0.92f, l, t + h)
            drawQuadWithReflection(painter, sidePx.toFloat(), corners, screen.artBlank, screen.background, 0.17f, matrix)
        }
        Column(
            modifier = Modifier
                .offset(scale.dp(248f), top)
                .width(scale.dp(MockScreenWidth - 248f - 14f))
                .height(height),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = params.song.title,
                fontFamily = mochyFontFamily(),
                color = screen.ink,
                fontSize = scale.sp(20f),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.graphicsLayer().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, repeatDelayMillis = 2000, velocity = 24.dp),
            )
            if (params.song.artist.isNotBlank()) {
                Text(params.song.artist, fontFamily = mochyFontFamily(), color = screen.softInk, fontSize = scale.sp(16.5f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!params.song.albumName.isNullOrBlank()) {
                Text(params.song.albumName.orEmpty(), fontFamily = mochyFontFamily(), color = screen.softInk, fontSize = scale.sp(15.5f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Crossfade(
            targetState = session.bar == IpodBar.VOLUME,
            animationSpec = tween(160),
            label = "ipodBar",
            modifier = Modifier.offset(y = scale.content - scale.dp(48f)).fillMaxWidth().height(scale.dp(36f)),
        ) { volumeShown ->
            if (volumeShown) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.align(Alignment.CenterStart).padding(start = scale.dp(101f)).size(scale.dp(268f), scale.dp(24f))) {
                        drawRect(screen.track)
                        drawRect(screen.trackLine, style = Stroke(1f))
                        val w = size.width * session.volume.coerceIn(0f, 1f)
                        if (w > 0f) clipRect(right = w) { drawRect(IpodFillBrush) }
                    }
                }
            } else {
                val haptic = LocalHapticFeedback.current
                val playedSec = rememberPlayedSeconds(position)
                val shownMs = if (session.scrubMs >= 0L) session.scrubMs else playedSec * 1000L
                val scrubbing = session.bar == IpodBar.SCRUB
                val enabled = !params.controlsLocked && params.durationMs > 0L
                val currentEnabled by rememberUpdatedState(enabled)
                val currentDuration by rememberUpdatedState(duration)
                val currentSeekMs by rememberUpdatedState(params.onSeekMs)
                Box(Modifier.fillMaxSize()) {
                    Text(ipodClock(shownMs), fontFamily = mochyFontFamily(), color = screen.ink, fontSize = scale.sp(16f), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterStart).padding(start = scale.dp(24f)))
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = scale.dp(101f))
                            .size(scale.dp(268f), scale.dp(34f))
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    if (!currentEnabled || size.width <= 0) return@detectTapGestures
                                    val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                    val target = (frac * currentDuration).toLong().coerceIn(0L, currentDuration)
                                    session.bar = IpodBar.SCRUB
                                    session.touchedAt = SystemClock.uptimeMillis()
                                    session.scrubMs = -1L
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentSeekMs(target)
                                }
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        if (!currentEnabled || size.width <= 0) return@detectHorizontalDragGestures
                                        val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                        session.bar = IpodBar.SCRUB
                                        session.touchedAt = SystemClock.uptimeMillis()
                                        session.scrubMs = (frac * currentDuration).toLong().coerceIn(0L, currentDuration)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        if (!currentEnabled || size.width <= 0) return@detectHorizontalDragGestures
                                        val frac = (change.position.x / size.width).coerceIn(0f, 1f)
                                        session.touchedAt = SystemClock.uptimeMillis()
                                        session.scrubMs = (frac * currentDuration).toLong().coerceIn(0L, currentDuration)
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        if (session.scrubMs >= 0L) {
                                            val target = session.scrubMs
                                            session.scrubMs = -1L
                                            session.touchedAt = SystemClock.uptimeMillis()
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentSeekMs(target)
                                        }
                                    },
                                    onDragCancel = { session.scrubMs = -1L },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.fillMaxWidth().height(scale.dp(24f)).graphicsLayer()) {
                            val ms = if (session.scrubMs >= 0L) session.scrubMs else position.positionMs()
                            val fraction = (ms.toFloat() / duration).coerceIn(0f, 1f)
                            drawRect(screen.track)
                            drawRect(screen.trackLine, style = Stroke(1f))
                            val w = size.width * fraction
                            if (w > 0f) clipRect(right = w) { drawRect(IpodFillBrush) }
                            if (scrubbing || session.scrubMs >= 0L) {
                                val x = size.width * fraction
                                val half = size.height * 0.5f
                                val cy = size.height / 2f
                                val path = Path().apply {
                                    moveTo(x, cy - half); lineTo(x + half * 0.75f, cy); lineTo(x, cy + half); lineTo(x - half * 0.75f, cy); close()
                                }
                                drawPath(path, IpodDiamondBrush)
                                drawPath(path, Color(0xFF2873BA), style = Stroke(1.2f))
                            }
                        }
                    }
                    Text("-" + ipodClock((duration - shownMs).coerceAtLeast(0L)), fontFamily = mochyFontFamily(), color = screen.ink, fontSize = scale.sp(16f), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterEnd).padding(end = scale.dp(24f)))
                }
            }
        }
    }
}

private fun DrawScope.drawQuadWithReflection(
    painter: Painter,
    side: Float,
    corners: FloatArray,
    blank: Color,
    background: Color,
    reflect: Float,
    matrix: Matrix,
) {
    val canvas = drawContext.canvas.nativeCanvas
    matrix.setPolyToPoly(floatArrayOf(0f, 0f, side, 0f, side, side, 0f, side), 0, corners, 0, 4)
    canvas.save()
    canvas.concat(matrix)
    drawRect(blank, size = Size(side, side))
    with(painter) { draw(Size(side, side)) }
    canvas.restore()
    if (reflect <= 0f) return
    val mirrored = floatArrayOf(
        corners[6] + (corners[6] - corners[0]), corners[7] + (corners[7] - corners[1]),
        corners[4] + (corners[4] - corners[2]), corners[5] + (corners[5] - corners[3]),
        corners[4], corners[5],
        corners[6], corners[7],
    )
    matrix.setPolyToPoly(floatArrayOf(0f, 0f, side, 0f, side, side, 0f, side), 0, mirrored, 0, 4)
    canvas.save()
    canvas.concat(matrix)
    drawRect(blank, size = Size(side, side))
    with(painter) { draw(Size(side, side)) }
    drawRect(
        Brush.verticalGradient(0f to background, (1f - reflect).coerceIn(0f, 1f) to background, 1f to background.copy(alpha = 0.62f), startY = 0f, endY = side),
        size = Size(side, side),
    )
    canvas.restore()
}

private fun ipodClock(ms: Long): String {
    val total = ms / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = (total % 60L).toString().padStart(2, '0')
    return if (h > 0L) "$h:${m.toString().padStart(2, '0')}:$s" else "${m.toString().padStart(2, '0')}:$s"
}

private enum class RingZone { MENU, NEXT, PLAY, PREVIOUS }
private enum class RingStart { Tap, Spin, Cancel }

@Composable
private fun IpodClickWheelView(
    colors: IpodWheelColors,
    accelerates: Boolean,
    haptics: IpodHaptics,
    onRotate: (Int) -> Boolean,
    onMenu: () -> Unit,
    onMenuHeld: () -> Unit,
    onCenter: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onScan: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val fontFamily = mochyFontFamily()
    val glow = remember { Animatable(0f) }
    var glowZone by remember { mutableStateOf<RingZone?>(null) }

    val cRotate by rememberUpdatedState(onRotate)
    val cMenu by rememberUpdatedState(onMenu)
    val cMenuHeld by rememberUpdatedState(onMenuHeld)
    val cCenter by rememberUpdatedState(onCenter)
    val cNext by rememberUpdatedState(onNext)
    val cPrev by rememberUpdatedState(onPrevious)
    val cPlay by rememberUpdatedState(onPlayPause)
    val cScan by rememberUpdatedState(onScan)
    val cAccel by rememberUpdatedState(accelerates)

    fun flash(zone: RingZone?) {
        glowZone = zone
        scope.launch { glow.snapTo(1f) }
    }
    fun dim() {
        scope.launch { glow.animateTo(0f, tween(260)) }
    }

    Spacer(
        modifier = modifier
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                val spinner = WheelSpinner()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val middle = Offset(size.width / 2f, size.height / 2f)
                    val outer = minOf(size.width, size.height) / 2f
                    val fromCenter = (down.position - middle).getDistance()
                    if (fromCenter > outer) return@awaitEachGesture
                    down.consume()
                    val onNotch = { direction: Int, at: Long ->
                        if (cRotate(spinner.steps(direction, at, cAccel))) haptics.tick()
                    }
                    if (fromCenter <= outer * CenterRatio) {
                        flash(null)
                        try {
                            if (withTimeoutOrNull(HoldMs) { awaitLift(down.id) } == true) {
                                haptics.click()
                                cCenter()
                            }
                        } finally { dim() }
                    } else {
                        val zone = wheelZone(down.position - middle)
                        flash(zone)
                        try {
                            val start = withTimeoutOrNull(HoldMs) { awaitRingStart(down.id, down.position, slop) }
                            when {
                                start == RingStart.Tap -> {
                                    haptics.click()
                                    when (zone) {
                                        RingZone.MENU -> cMenu()
                                        RingZone.NEXT -> cNext()
                                        RingZone.PLAY -> cPlay()
                                        RingZone.PREVIOUS -> cPrev()
                                    }
                                }
                                start == RingStart.Spin -> {
                                    dim()
                                    spinWheel(down.id, middle, outer, down.position, onNotch)
                                }
                                start == RingStart.Cancel -> Unit
                                zone == RingZone.NEXT || zone == RingZone.PREVIOUS -> {
                                    haptics.press()
                                    while (true) {
                                        cScan(zone == RingZone.NEXT)
                                        haptics.tick()
                                        if (withTimeoutOrNull(ScanRepeatMs) { awaitLift(down.id) } != null) break
                                    }
                                    haptics.release()
                                }
                                zone == RingZone.MENU -> when (withTimeoutOrNull(MenuHoldMoreMs) { awaitRingStart(down.id, down.position, slop) }) {
                                    RingStart.Tap -> { haptics.click(); cMenu() }
                                    RingStart.Spin -> { dim(); spinWheel(down.id, middle, outer, down.position, onNotch) }
                                    RingStart.Cancel -> Unit
                                    null -> { haptics.press(); cMenuHeld(); awaitLift(down.id) }
                                }
                                else -> when (awaitRingStart(down.id, down.position, slop)) {
                                    RingStart.Tap -> { haptics.click(); cPlay() }
                                    RingStart.Spin -> { dim(); spinWheel(down.id, middle, outer, down.position, onNotch) }
                                    RingStart.Cancel -> Unit
                                }
                            }
                        } finally { dim() }
                    }
                }
            }
            .drawWithCache {
                val radius = size.minDimension / 2f
                val middle = Offset(size.width / 2f, size.height / 2f)
                val label = measurer.measure(
                    "MENU",
                    TextStyle(color = colors.ink, fontSize = (radius * 0.088f).toSp(), fontWeight = FontWeight.Black, fontFamily = fontFamily, letterSpacing = 0.04.em),
                )
                val labelAt = Offset(middle.x - label.size.width / 2f, middle.y - radius * 0.82f - label.size.height / 2f)
                val iconH = radius * 0.085f
                val next = wheelSkipIcon(Offset(middle.x + radius * 0.80f, middle.y), iconH, forward = true)
                val previous = wheelSkipIcon(Offset(middle.x - radius * 0.80f, middle.y), iconH, forward = false)
                val play = wheelPlayPauseIcon(Offset(middle.x, middle.y + radius * 0.80f), iconH * 1.05f)
                val hairline = Stroke(width = 1.2f)
                val sectors = RingZone.entries.associateWith { wheelSector(it, middle, radius, radius * CenterRatio) }
                onDrawBehind {
                    drawCircle(colors.face, radius, middle)
                    drawCircle(colors.edge, radius - 0.6f, middle, style = hairline)
                    val lit = glow.value
                    val zone = glowZone
                    if (lit > 0.001f && zone != null) drawPath(sectors.getValue(zone), colors.pressGlow.copy(alpha = colors.pressGlow.alpha * lit))
                    drawText(label, topLeft = labelAt)
                    drawPath(next, colors.ink)
                    drawPath(previous, colors.ink)
                    drawPath(play, colors.ink)
                    val centerLit = if (zone == null) lit else 0f
                    drawCircle(lerp(colors.center, colors.centerPressed, centerLit), radius * CenterRatio, middle)
                    drawCircle(colors.edge, radius * CenterRatio - 0.6f, middle, style = hairline)
                }
            },
    )
}

private fun wheelSkipIcon(center: Offset, height: Float, forward: Boolean): Path {
    val unit = height / 16f
    val width = 33f * unit
    val left = center.x - width / 2f
    val top = center.y - height / 2f
    fun x(v: Float) = if (forward) left + v * unit else left + width - v * unit
    fun y(v: Float) = top + v * unit
    return Path().apply {
        moveTo(x(4f), y(1.07f)); lineTo(x(16f), y(8f)); lineTo(x(4f), y(14.93f)); close()
        moveTo(x(17f), y(1.07f)); lineTo(x(29f), y(8f)); lineTo(x(17f), y(14.93f)); close()
        moveTo(x(29f), y(0.5f)); lineTo(x(33f), y(0.5f)); lineTo(x(33f), y(15.5f)); lineTo(x(29f), y(15.5f)); close()
    }
}

private fun wheelPlayPauseIcon(center: Offset, height: Float): Path {
    val unit = height / 18f
    val left = center.x - 39f * unit / 2f
    val top = center.y - height / 2f
    fun x(v: Float) = left + v * unit
    fun y(v: Float) = top + v * unit
    return Path().apply {
        moveTo(x(4.5f), y(1.2f)); lineTo(x(18f), y(9f)); lineTo(x(4.5f), y(16.8f)); close()
        moveTo(x(26f), y(1f)); lineTo(x(30f), y(1f)); lineTo(x(30f), y(17f)); lineTo(x(26f), y(17f)); close()
        moveTo(x(35f), y(1f)); lineTo(x(39f), y(1f)); lineTo(x(39f), y(17f)); lineTo(x(35f), y(17f)); close()
    }
}

private fun wheelSector(zone: RingZone, middle: Offset, outer: Float, inner: Float): Path {
    val start = when (zone) { RingZone.MENU -> -135f; RingZone.NEXT -> -45f; RingZone.PLAY -> 45f; RingZone.PREVIOUS -> 135f }
    val outerRect = Rect(middle, outer)
    val innerRect = Rect(middle, inner)
    return Path().apply { arcTo(outerRect, start, 90f, forceMoveTo = true); arcTo(innerRect, start + 90f, -90f, forceMoveTo = false); close() }
}

private fun wheelZone(from: Offset): RingZone {
    val deg = ((Math.toDegrees(atan2(from.y, from.x).toDouble()) + 90.0 + 360.0) % 360.0)
    return when {
        deg < 45.0 || deg >= 315.0 -> RingZone.MENU
        deg < 135.0 -> RingZone.NEXT
        deg < 225.0 -> RingZone.PLAY
        else -> RingZone.PREVIOUS
    }
}

private suspend fun AwaitPointerEventScope.awaitRingStart(id: PointerId, from: Offset, slop: Float): RingStart {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id } ?: return RingStart.Cancel
        event.changes.forEach { it.consume() }
        if (!change.pressed) return RingStart.Tap
        if ((change.position - from).getDistance() > slop) return RingStart.Spin
    }
}

private suspend fun AwaitPointerEventScope.awaitLift(id: PointerId): Boolean {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id } ?: return false
        event.changes.forEach { it.consume() }
        if (!change.pressed) return true
    }
}

private suspend fun AwaitPointerEventScope.spinWheel(
    id: PointerId,
    middle: Offset,
    outer: Float,
    start: Offset,
    onNotch: (Int, Long) -> Unit,
) {
    var last: Float? = (start - middle).let { atan2(it.y.toDouble(), it.x.toDouble()).toFloat() }
    var travelled = 0f
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id } ?: return
        event.changes.forEach { it.consume() }
        if (!change.pressed) return
        val p = change.position - middle
        if (p.getDistance() < outer * DeadZone) {
            last = null
            continue
        }
        val angle = atan2(p.y.toDouble(), p.x.toDouble()).toFloat()
        val before = last
        last = angle
        if (before == null) continue
        var diff = angle - before
        while (diff > PI) diff -= (2 * PI).toFloat()
        while (diff < -PI) diff += (2 * PI).toFloat()
        travelled += diff
        while (travelled >= Notch) { travelled -= Notch; onNotch(1, change.uptimeMillis) }
        while (travelled <= -Notch) { travelled += Notch; onNotch(-1, change.uptimeMillis) }
    }
}

private class WheelSpinner {
    private var lastAt = 0L
    private var lastDir = 0
    private var streakStart = 0L
    fun steps(direction: Int, at: Long, accelerates: Boolean): Int {
        if (direction != lastDir || at - lastAt > StreakGapMs) streakStart = at
        lastAt = at
        lastDir = direction
        if (!accelerates) return direction
        val sec = ((at - streakStart) / 1000L).toInt().coerceIn(0, 4)
        return direction * (1 shl sec)
    }
}

private val IpodPlayBrush = Brush.verticalGradient(listOf(Color(0xFF9AD6FF), Color(0xFF2A8BDD)))
private val IpodBatteryFull = Brush.verticalGradient(listOf(Color(0xFFD9F5B6), Color(0xFF9BD563), Color(0xFF6DAE34)))
private val IpodBatteryLow = Brush.verticalGradient(listOf(Color(0xFFFFC2B8), Color(0xFFF0624D), Color(0xFFC9311F)))
private val IpodSelectionBrush = Brush.verticalGradient(listOf(Color(0xFF3CB8FF), Color(0xFF347AB5)))
private val IpodThumbBrush = Brush.horizontalGradient(listOf(Color(0xFF6F7B88), Color(0xFFA9B4BF), Color(0xFF5B6673)))
private val IpodFillBrush = Brush.verticalGradient(listOf(Color(0xFFAADDFD), Color(0xFF4CA4EE), Color(0xFF2B7BC4), Color(0xFF59B3F7)))
private val IpodDiamondBrush = Brush.verticalGradient(listOf(Color(0xFFD6EFFF), Color(0xFF4FA7F0), Color(0xFF1E67B1)))
