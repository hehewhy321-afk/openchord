// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.player.styles.ModernPlayerParams
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

val LocalModernPlayerParams = staticCompositionLocalOf<ModernPlayerParams?> { null }
val LocalMochyArtworkColor = staticCompositionLocalOf { Color(0xFF3E4858) }
val LocalMochyObscured = staticCompositionLocalOf { false }

internal object MochyStrings {
    const val CUSTOMISE_TITLE = "Customise"
    const val CUSTOMISE_SEARCH_HINT = "Search customisation"
    const val CUSTOMISE_NOTHING_MATCHES = "Nothing matches \"%s\""
    const val ICONS_TITLE = "Icons"
    const val ICONS_CAPTION = "Launcher icons apply right away on supported home screens."
    const val FONT_TITLE = "Typography"
    const val FONT_OPEN_CUSTOMIZER = "Fonts & typefaces"
    const val FONT_CUSTOM_SUMMARY = "%s · Custom overrides"
    const val COVER_ROUNDING = "Cover rounding"
    const val CUSTOMIZE_IT = "Customize it"
    const val SQUARE = "Square"
    const val MORE_ROUNDED = "More rounded"
    const val RESET = "Reset"
    const val PLAYLIST_STYLES = "Playlist styles"
    const val PLAYER_STYLES = "Player styles"
    const val HOME_STYLES = "Home styles"
    const val SWIPE_CAPTION = "Swipe sideways to browse styles, tap to apply."
    const val PLAYER_CAPTION = "Tap to open the player style & deck studio."
    const val BLUR = "Blur"
    const val PROGRESSIVE_BLUR = "Progressive blur"
    const val BLUR_QUALITY = "Blur quality"
    const val LOW = "Low"
    const val HIGH = "High"
    const val BLUR_STRENGTH = "Blur strength"
    const val PX_FMT = "%dpx"
    const val ELEMENT_BLUR = "Element blur"
    const val ELEMENT_BLUR_DESC = "Softens lyric transitions, zoom focus and floating menus."
    const val ANIMATION = "Animation"
    const val ANIMATION_SPEED = "Animation speed"
    const val ANIMATION_FOLLOWS = "Follows Android animation speed."
    const val ANIMATION_ON_TOP = "Scales motion timing across players and menus."
    const val SLOWER = "Slower"
    const val FASTER = "Faster"
    const val OFF = "Off"
    const val LYRICS_ANIMATION = "Lyrics animation"
    const val LYRICS_STYLE_MOTION = "Motion"
    const val LYRICS_STYLE_LEGACY = "Legacy"
    const val LYRICS_STYLE_BORING = "Calm"
    const val LYRICS_STYLE_PLAIN = "Plain"
    const val TOP_BAR = "Top bar"
    const val TOP_BAR_SHOWN = "Shown"
    const val TOP_BAR_HIDDEN = "Hidden"
    const val TOP_BAR_DESC = "Show the status clock and battery over the expanded player."
    const val BOTTOM_BAR = "Bottom bar"
    const val BOTTOM_BAR_DESC = "Keep the Android navigation bar visible in the player."
    const val GESTURE = "Gesture"
    const val SWIPE_RIGHT = "Swipe right"
    const val SWIPE_RIGHT_DESC = "Choose what dragging a track row right does."
    const val SWIPE_LEFT = "Swipe left"
    const val SWIPE_LEFT_DESC = "Choose what dragging a track row left does."
    const val PLAYER_GESTURES = "Player gestures"
    const val PLAYER_GESTURES_DESC = "Fine-tune how swiping interacts with the expanded player."
    const val SWIPE_DOWN_ANYWHERE = "Swipe down anywhere to close"
    const val SWIPE_DOWN_ANYWHERE_DESC = "Allow closing the player from anywhere instead of just the handle or artwork."

    const val LIKE = "Like"
    const val LIKED = "Liked"
    const val SHUFFLE = "Shuffle"
    const val REPEAT = "Repeat"
    const val REPEAT_ONE = "Repeat One"
    const val QUEUE = "Queue"
    const val LYRICS = "Lyrics"
    const val OTHER_MENU = "More options"
    const val EDIT_PLAYER = "Edit player style"
    const val NO_SYNCED_LYRICS = "No synced lyrics for this song"
    const val BEDSIDE_NOW_PLAYING = "NOW PLAYING"
    const val BEDSIDE_UNLOCK = "Unlock to leave"
    const val IPOD_MUSIC = "Music"
    const val IPOD_NOW_PLAYING = "Now Playing"
    const val IPOD_COVER_FLOW = "Cover Flow"
    const val IPOD_PLAYLISTS = "Playlists"
    const val IPOD_ARTISTS = "Artists"
    const val IPOD_ALBUMS = "Albums"
    const val IPOD_SONGS = "Songs"
    const val IPOD_LIKED = "Liked Songs"
    const val IPOD_SHUFFLE = "Shuffle Queue"
    const val IPOD_LOADING = "Loading…"
    const val IPOD_NO_ALBUMS = "No artwork in queue"
}

/**
 * Palette matching Mochy-Music's Customisation / AudioLab surfaces (`#000000` canvas + `#1C1C1E` card).
 */
object LabColors {
    val Card = Color(0xFF1C1C1E)
    val Stage = Color(0xFF0E0E10)
    val StageLine = Color(0xFF2E2E32)
    val Row = Color(0xFF26262A)
    val RowSelected = Color(0xFF34343A)
    val Chip = Color(0xFF232327)
    val Primary = Color.White
    val Secondary = Color(0xFF9A9AA0)
    val Faint = Color(0xFF5C5C63)
    val Ink = Color(0xFF8A8A92)
}

@Composable
fun mochyFontFamily(): FontFamily = MaterialTheme.typography.bodyLarge.fontFamily ?: FontFamily.SansSerif

@Composable
fun LabCard(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(LabColors.Card)
            .padding(padding),
        content = content,
    )
}

@Composable
fun LabBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(38.dp)
            .pressBounce(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(interactionSource = interaction, indication = null, onClick = onBack),
    ) {
        Icon(
            painter = painterResource(R.drawable.mochy_arrow_back),
            contentDescription = "Back",
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun LabToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val fontFamily = mochyFontFamily()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = if (enabled) LabColors.Primary else LabColors.Faint,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = if (enabled) LabColors.Secondary else LabColors.Faint,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        MochySwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

private val SwitchTrackWidth = 52.dp
private val SwitchTrackHeight = 32.dp
private val SwitchThumbSize = 24.dp
private val SwitchThumbInset = (SwitchTrackHeight - SwitchThumbSize) / 2
private val SwitchGrey = Color(0xFF8E8E93)

@Composable
fun MochySwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val alpha = if (enabled) 1f else 0.38f
    val animSpec = tween<Color>(150)

    val trackColor by animateColorAsState(
        targetValue = if (checked) SwitchGrey.copy(alpha = alpha) else Color.Transparent,
        animationSpec = animSpec,
        label = "mochyTrackColor",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) Color.Transparent else SwitchGrey.copy(alpha = 0.45f * alpha),
        animationSpec = animSpec,
        label = "mochyBorderColor",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color.White.copy(alpha = alpha) else SwitchGrey.copy(alpha = alpha),
        animationSpec = animSpec,
        label = "mochyThumbColor",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) SwitchTrackWidth - SwitchThumbSize - SwitchThumbInset else SwitchThumbInset,
        animationSpec = tween(150),
        label = "mochyThumbOffset",
    )

    Box(
        modifier = modifier
            .size(SwitchTrackWidth, SwitchTrackHeight)
            .toggleable(
                value = checked,
                enabled = enabled && onCheckedChange != null,
                role = Role.Switch,
                onValueChange = { onCheckedChange?.invoke(it) },
            )
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .border(1.dp, borderColor, RoundedCornerShape(50)),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(SwitchThumbSize)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 620f),
        label = "pressBounce",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.damageBoundary(): Modifier = graphicsLayer()

fun Modifier.bleedHorizontally(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx() * 2
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = (constraints.minWidth + extra).coerceAtLeast(0),
            maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else Constraints.Infinity,
        )
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.place(-margin.roundToPx(), 0)
    }
}

internal object MochyBlurCache {
    private data class Key(val quarterPx: Int, val tile: Shader.TileMode)

    private val lock = Any()
    private val cache = object : LruCache<Key, RenderEffect>(48) {
        override fun create(key: Key): RenderEffect? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
            val px = key.quarterPx * 0.25f
            if (px <= 0.4f) return null
            return AndroidRenderEffect.createBlurEffect(px, px, key.tile).asComposeRenderEffect()
        }
    }

    fun get(radiusPx: Float, tileMode: Shader.TileMode = Shader.TileMode.CLAMP): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radiusPx <= 0.4f) return null
        val q = (radiusPx * 4f).roundToInt().coerceIn(2, 480)
        return synchronized(lock) { cache.get(Key(q, tileMode)) }
    }

    fun element(radiusPx: Float, tileMode: Shader.TileMode = Shader.TileMode.CLAMP): RenderEffect? {
        val enabled = AppSettings.elementBlur.value && !AppSettings.reduceDynamicBlur.value
        if (!enabled) return null
        return get(radiusPx, tileMode)
    }
}

internal val MochyAnimationSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

internal fun animationSpeedLabel(speed: Float): String = when {
    abs(speed - 1.0f) < 0.05f -> "1×"
    abs(speed - 0.5f) < 0.05f -> "0.5×"
    abs(speed - 0.75f) < 0.05f -> "0.75×"
    abs(speed - 1.25f) < 0.05f -> "1.25×"
    abs(speed - 1.5f) < 0.05f -> "1.5×"
    else -> "2×"
}

internal fun makeTimeString(ms: Long): String {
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

internal fun String?.resizeArtworkUrl(width: Int, height: Int): String? {
    if (this.isNullOrBlank()) return this
    return when {
        contains("lh3.googleusercontent.com") -> replace(Regex("=w\\d+-h\\d+[^\"&\\s]*"), "=w$width-h$height-l90-rj")
        contains("yt3.ggpht.com") -> replace(Regex("=s\\d+[^\"&\\s]*"), "=s$width-c-k-c0x00ffffff-no-rj")
        else -> this
    }
}

internal fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun Context.vibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

internal fun Context.isDeviceLocked(): Boolean {
    val km = getSystemService(KeyguardManager::class.java) ?: return false
    return km.isKeyguardLocked
}

internal fun Context.unlockThen(action: () -> Unit) {
    val km = getSystemService(KeyguardManager::class.java)
    val activity = findActivity()
    if (km != null && km.isKeyguardLocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
        km.requestDismissKeyguard(
            activity,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    action()
                }
            },
        )
    } else {
        action()
    }
}

@Composable
internal fun ProvideMochyPlayerContext(
    params: ModernPlayerParams,
    content: @Composable () -> Unit,
) {
    val palette = rememberArtworkPalette(params.remoteArtUrl, dark = true, artPx = 128)
    CompositionLocalProvider(
        LocalModernPlayerParams provides params,
        LocalMochyArtworkColor provides palette.accent,
        content = content,
    )
}

/** Smooth 60-120fps playhead clock reading [PlaybackPosition] without recomposing the parent screen. */
@Stable
class LivePosition internal constructor(
    private val read: () -> Long,
    private val tick: () -> Long,
) {
    private var readAt = Long.MIN_VALUE
    private var cached = 0L

    fun positionMs(): Long {
        val now = tick()
        if (now != readAt) {
            readAt = now
            cached = read()
        }
        return cached
    }

    fun shifted(shiftMs: () -> Long): LivePosition = LivePosition(read = { read() + shiftMs() }, tick = tick)
}

@Composable
internal fun LivePosition.withLyricsOffset(): LivePosition {
    val offset by AppSettings.lyricsOffsetMs.collectAsState()
    return remember(this, offset) { shifted { offset.toLong() } }
}

@Composable
internal fun rememberLivePosition(animated: Boolean = true): LivePosition {
    val params = LocalModernPlayerParams.current
    val tick = remember { mutableLongStateOf(0L) }
    val posObj = params?.playbackPosition
    val playing = params?.isPlaying == true
    val fallbackPos = params?.positionMs ?: 0L

    LaunchedEffect(playing, animated, posObj) {
        tick.longValue++
        while (playing && animated) {
            withFrameMillis { tick.longValue = it }
        }
    }

    val currentPos by rememberUpdatedState(fallbackPos)
    val currentPlaying by rememberUpdatedState(playing)
    return remember(posObj) {
        LivePosition(
            read = {
                if (posObj == null) {
                    currentPos
                } else {
                    val base = posObj.positionMs.coerceAtLeast(0L)
                    if (currentPlaying && posObj.advancing && posObj.sampledAtNanos > 0L) {
                        val elapsedMs = ((System.nanoTime() - posObj.sampledAtNanos) / 1_000_000L).coerceIn(0L, 2_000L)
                        base + elapsedMs
                    } else {
                        base
                    }
                }
            },
            tick = { tick.longValue },
        )
    }
}

@Composable
internal fun rememberDurationMs(): Long {
    val params = LocalModernPlayerParams.current
    return (params?.durationMs ?: 1L).coerceAtLeast(1L)
}

@Composable
internal fun rememberPlayedSeconds(position: LivePosition): Long {
    val seconds by remember(position) { derivedStateOf { position.positionMs() / 1_000L } }
    return seconds
}

@Immutable
data class MochyCarouselSong(
    val uid: Int,
    val mediaId: String,
    val artworkUrl: String?,
    val title: String,
    val artist: String,
    val album: String,
    val step: Int,
)

@Stable
class MochySongCarousel(
    private val scope: CoroutineScope,
) {
    var slots by mutableStateOf<List<MochyCarouselSong>>(emptyList())
    var step by mutableIntStateOf(0)
    private val animOffset = Animatable(0f)
    val position: Float get() = step + animOffset.value
    val away: Float get() = abs(animOffset.value).coerceIn(0f, 1f)

    private var onPreviousCb: () -> Unit = {}
    private var onNextCb: () -> Unit = {}
    private var dragging = false

    fun update(params: ModernPlayerParams) {
        onPreviousCb = params.onPrevious
        onNextCb = params.onNext
        val q = params.queue
        val idx = params.queueIndex
        val list = ArrayList<MochyCarouselSong>(3)
        if (q.isNotEmpty() && idx in q.indices) {
            val prev = q.getOrNull(idx - 1)
            val curr = q[idx]
            val next = q.getOrNull(idx + 1)
            if (prev != null) list += prev.toSlot(step - 1, uid = -1)
            list += MochyCarouselSong(
                uid = 0,
                mediaId = curr.videoId,
                artworkUrl = params.remoteArtUrl ?: curr.thumbnailUrl,
                title = curr.title,
                artist = curr.artist,
                album = curr.albumName ?: "",
                step = step,
            )
            if (next != null) list += next.toSlot(step + 1, uid = 1)
        } else {
            val s = params.song
            list += MochyCarouselSong(
                uid = 0,
                mediaId = s.videoId,
                artworkUrl = params.remoteArtUrl ?: s.thumbnailUrl,
                title = s.title,
                artist = s.artist,
                album = s.albumName ?: "",
                step = step,
            )
        }
        slots = list
    }

    private fun Song.toSlot(slotStep: Int, uid: Int) = MochyCarouselSong(
        uid = uid,
        mediaId = videoId,
        artworkUrl = thumbnailUrl,
        title = title,
        artist = artist,
        album = albumName ?: "",
        step = slotStep,
    )

    fun offsetOf(slot: MochyCarouselSong): Float = slot.step - position

    fun startDrag() {
        dragging = true
    }

    fun dragTo(travelledPx: Float, widthPx: Float, hasPrevious: Boolean, hasNext: Boolean) {
        if (!dragging || widthPx <= 0f) return
        val raw = -travelledPx / widthPx
        val clamped = when {
            raw < 0f && !hasPrevious -> raw * 0.22f
            raw > 0f && !hasNext -> raw * 0.22f
            else -> raw.coerceIn(-1.15f, 1.15f)
        }
        scope.launch { animOffset.snapTo(clamped) }
    }

    fun release(travelledPx: Float, velocityX: Float, widthPx: Float, flingPx: Float, hasPrevious: Boolean, hasNext: Boolean) {
        dragging = false
        val threshold = widthPx * 0.26f
        val goPrev = hasPrevious && (travelledPx > threshold || velocityX > flingPx)
        val goNext = hasNext && (travelledPx < -threshold || velocityX < -flingPx)
        scope.launch {
            when {
                goPrev -> {
                    animOffset.animateTo(-1f, spring(dampingRatio = 0.88f, stiffness = 420f))
                    onPreviousCb()
                    animOffset.snapTo(0f)
                }
                goNext -> {
                    animOffset.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 420f))
                    onNextCb()
                    animOffset.snapTo(0f)
                }
                else -> animOffset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 460f))
            }
        }
    }

    fun cancelDrag() {
        dragging = false
        scope.launch { animOffset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 460f)) }
    }
}

@Composable
internal fun rememberMochyCarousel(params: ModernPlayerParams): MochySongCarousel {
    val scope = rememberCoroutineScope()
    val carousel = remember(scope) { MochySongCarousel(scope) }
    carousel.update(params)
    return carousel
}

internal fun Modifier.carouselText(carousel: MochySongCarousel, slot: MochyCarouselSong): Modifier = graphicsLayer {
    val offset = carousel.offsetOf(slot)
    translationX = offset * size.width * 1.1f
    alpha = (1f - abs(offset) * 1.25f).coerceIn(0f, 1f)
}

@Composable
internal fun CarouselPictures(
    carousel: MochySongCarousel?,
    fallbackUrl: String?,
    modifier: Modifier = Modifier,
    content: @Composable (url: String?, modifier: Modifier) -> Unit,
) {
    if (carousel == null || carousel.slots.isEmpty()) {
        content(fallbackUrl, modifier)
        return
    }
    Box(modifier = modifier.clipToBounds()) {
        for (slot in carousel.slots) {
            key(slot.uid) {
                content(
                    slot.artworkUrl ?: fallbackUrl,
                    Modifier.matchParentSize().graphicsLayer {
                        val d = carousel.offsetOf(slot)
                        translationX = d * size.width
                        alpha = (1f - abs(d) * 0.6f).coerceIn(0f, 1f)
                    },
                )
            }
        }
    }
}

@Composable
internal fun CarouselCrossfade(
    carousel: MochySongCarousel?,
    fallbackUrl: String?,
    modifier: Modifier = Modifier,
    content: @Composable (url: String?) -> Unit,
) {
    val primaryUrl = carousel?.slots?.firstOrNull { it.step == carousel.step }?.artworkUrl ?: fallbackUrl
    Box(modifier = modifier) {
        content(primaryUrl)
    }
}

/** Shared Mochy animated play & skip vector shapes drawn natively onto Canvas. */
@Immutable
internal class TransportShapes(
    val play: Path,
    val playSize: Size,
    val skip: Path,
    val skipSize: Size,
    val skipStep: Float,
    val pairWidth: Float,
    val playShift: Float,
)

private fun ImageVector.toFlatPath(): Path {
    val out = Path()
    fun walk(group: VectorGroup, dx: Float, dy: Float) {
        for (i in 0 until group.size) {
            when (val node = group[i]) {
                is VectorGroup -> walk(node, dx + node.translationX, dy + node.translationY)
                is VectorPath -> out.addPath(node.pathData.toPath(), Offset(dx, dy))
            }
        }
    }
    walk(root, 0f, 0f)
    return out
}

@Composable
internal fun rememberTransportShapes(small: Boolean = false): TransportShapes {
    val play = ImageVector.vectorResource(if (small) R.drawable.mochy_transport_play_small else R.drawable.mochy_transport_play)
    val skip = ImageVector.vectorResource(if (small) R.drawable.mochy_transport_skip_small else R.drawable.mochy_transport_skip)
    return remember(play, skip, small) {
        TransportShapes(
            play = play.toFlatPath(),
            playSize = Size(play.viewportWidth, play.viewportHeight),
            skip = skip.toFlatPath(),
            skipSize = Size(skip.viewportWidth, skip.viewportHeight),
            skipStep = if (small) 45f else 61f,
            pairWidth = if (small) 116.22f else 157.32f,
            playShift = if (small) 9.05f else 12.88f,
        )
    }
}

@Stable
internal class PlayGlyphState(playing: Boolean) {
    val squash = Animatable(1f)
    var showsPause by mutableStateOf(playing)
        private set

    suspend fun swapTo(playing: Boolean) {
        if (playing == showsPause && squash.value == 1f) return
        squash.animateTo(0.5f, tween(durationMillis = 110, easing = FastOutLinearInEasing))
        showsPause = playing
        squash.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = 420f))
    }
}

@Composable
internal fun rememberPlayGlyph(playing: Boolean): PlayGlyphState {
    val state = remember { PlayGlyphState(playing) }
    LaunchedEffect(playing) { state.swapTo(playing) }
    return state
}

internal fun DrawScope.drawPlayGlyph(
    shapes: TransportShapes,
    glyph: PlayGlyphState,
    unit: Float,
    color: Color,
) {
    val s = glyph.squash.value
    val cx = size.width / 2f
    val cy = size.height / 2f
    withTransform({ scale(s, s, Offset(cx, cy)) }) {
        if (glyph.showsPause) {
            val playHeight = shapes.playSize.height * unit
            val barW = playHeight * 0.29f
            val barH = playHeight * 0.86f
            val gap = playHeight * 0.145f
            val radius = CornerRadius(barW / 2f)
            drawRoundRect(color, Offset(cx - gap / 2f - barW, cy - barH / 2f), Size(barW, barH), radius)
            drawRoundRect(color, Offset(cx + gap / 2f, cy - barH / 2f), Size(barW, barH), radius)
        } else {
            val w = shapes.playSize.width * unit
            val h = shapes.playSize.height * unit
            withTransform({
                translate(cx + shapes.playShift * unit - w / 2f, cy - h / 2f)
                scale(unit, unit, Offset.Zero)
            }) {
                drawPath(shapes.play, color)
            }
        }
    }
}

@Stable
internal class SkipCycleState {
    val position = Animatable(0f)
    var target by mutableIntStateOf(0)
        private set

    suspend fun step() {
        target += 1
        position.animateTo(target.toFloat(), spring(dampingRatio = 0.6f, stiffness = 320f))
    }

    fun phase(): Float {
        val f = position.value - (target - 1)
        return if (f >= 0f) f else position.value - floor(position.value)
    }
}

internal fun DrawScope.drawSkipGlyph(
    shapes: TransportShapes,
    phase: Float,
    unit: Float,
    color: Color,
    backwards: Boolean,
) {
    val w = shapes.skipSize.width * unit
    val h = shapes.skipSize.height * unit
    val step = shapes.skipStep * unit
    val left = size.width / 2f - shapes.pairWidth * unit / 2f
    val top = size.height / 2f - h / 2f
    val f = phase.coerceAtLeast(0f)
    val gone = f.coerceAtMost(1f)
    withTransform({ if (backwards) scale(-1f, 1f, Offset(size.width / 2f, size.height / 2f)) }) {
        skipTriangle(shapes, left, top, w, h, unit, scale = f, alpha = (f * 2.5f).coerceIn(0f, 1f), color = color)
        skipTriangle(shapes, left + step * f, top, w, h, unit, scale = 1f, alpha = 1f, color = color)
        if (gone < 1f) {
            skipTriangle(shapes, left + step + step * 0.8f * gone, top, w, h, unit, scale = 1f - gone, alpha = 1f - gone, color = color)
        }
    }
}

private fun DrawScope.skipTriangle(
    shapes: TransportShapes,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    unit: Float,
    scale: Float,
    alpha: Float,
    color: Color,
) {
    if (scale <= 0.001f || alpha <= 0.001f) return
    withTransform({
        scale(scale, scale, Offset(x + w / 2f, y + h / 2f))
        translate(x, y)
        scale(unit, unit, Offset.Zero)
    }) {
        drawPath(shapes.skip, color, alpha = alpha)
    }
}

@Composable
internal fun AnimatedPlayGlyph(playing: Boolean, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val shapes = rememberTransportShapes()
    val glyph = rememberPlayGlyph(playing)
    Spacer(
        modifier = modifier
            .size(height)
            .drawBehind { drawPlayGlyph(shapes, glyph, size.height / shapes.playSize.height, color) },
    )
}

@Composable
internal fun AnimatedSkipGlyph(cycle: SkipCycleState, backwards: Boolean, color: Color, width: Dp, modifier: Modifier = Modifier) {
    val shapes = rememberTransportShapes()
    Spacer(
        modifier = modifier
            .size(width, width * (shapes.skipSize.height / shapes.pairWidth))
            .drawBehind { drawSkipGlyph(shapes, cycle.phase(), size.width / shapes.pairWidth, color, backwards) },
    )
}

internal enum class MochyLyricsAlignment { START, CENTER, END }

@Composable
internal fun MochyInterludeDots(
    startMs: Long,
    endMs: Long,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    alignment: MochyLyricsAlignment = MochyLyricsAlignment.CENTER,
) {
    val span = (endMs - startMs).coerceAtLeast(1L)
    val fills = remember { Array(3) { mutableFloatStateOf(0f) } }
    val height = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        height.animateTo(if (visible) 1f else 0f, tween(320))
    }
    LaunchedEffect(startMs, endMs, visible) {
        if (!visible) return@LaunchedEffect
        var lastPos = Long.MIN_VALUE
        while (isActive) {
            var pos = 0L
            withFrameMillis {
                pos = positionProvider()
                val progress = ((pos - startMs).toFloat() / span).coerceIn(0f, 1f)
                for (i in 0 until 3) {
                    val sliceStart = i / 3f
                    val t = ((progress - sliceStart) * 3f / 0.55f).coerceIn(0f, 1f)
                    fills[i].floatValue = t * t * (3f - 2f * t)
                }
            }
            if (pos == lastPos) delay(160L)
            lastPos = pos
        }
    }
    val align = when (alignment) {
        MochyLyricsAlignment.START -> Alignment.CenterStart
        MochyLyricsAlignment.CENTER -> Alignment.Center
        MochyLyricsAlignment.END -> Alignment.CenterEnd
    }
    Box(
        contentAlignment = align,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp * height.value),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            for (i in 0 until 3) {
                Spacer(
                    Modifier
                        .size(12.dp)
                        .drawBehind {
                            val a = 0.28f + 0.72f * fills[i].floatValue
                            drawCircle(Color.White.copy(alpha = a))
                        },
                )
            }
        }
    }
}
