// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.customise

import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.appearance.HomeStyle
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.appearance.PlaylistStyle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.mochy.LabColors
import com.music.bitchord.ui.mochy.MochyBlurCache
import com.music.bitchord.ui.mochy.damageBoundary
import com.music.bitchord.ui.mochy.mochyFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

internal val PreviewWidth = 133.dp
private val FrameShape = RoundedCornerShape(topStart = 15.dp, topEnd = 15.dp)
private val FloatingFrameShape = RoundedCornerShape(15.dp)
internal val FrameFill = Color(0xFF2B2B2D)
internal val ArtFill = Brush.verticalGradient(listOf(Color(0xFF636365), Color(0xFF3F3F41)))
private val SoftArtFill = Brush.verticalGradient(listOf(Color(0xFF545456), FrameFill))
private val ArtLight = Color(0xFF7C7C7E)
internal val Ink = Color.White.copy(alpha = 0.92f)
internal val Bone = Color.White.copy(alpha = 0.2f)
internal val BoneDim = Color.White.copy(alpha = 0.1f)
private val Pill = RoundedCornerShape(50)

@Composable
internal fun PreviewFrame(
    modifier: Modifier = Modifier,
    width: Dp = PreviewWidth,
    top: Dp = 23.dp,
    floating: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .padding(top = top, end = 18.dp, bottom = if (floating) 18.dp else 0.dp)
            .width(width)
            .fillMaxHeight()
            .clip(if (floating) FloatingFrameShape else FrameShape)
            .background(FrameFill)
            .then(if (floating) Modifier else SinkingFoot),
        content = content,
    )
}

private val SinkingFoot = Modifier.drawWithCache {
    val top = size.height * 0.72f
    val foot = Brush.verticalGradient(0f to Color.Transparent, 1f to LabColors.Card, startY = top, endY = size.height)
    onDrawWithContent {
        drawContent()
        drawRect(foot, topLeft = Offset(0f, top))
    }
}

@Composable
internal fun PlaylistStylePreview(style: PlaylistStyle, coverRadius: Dp) {
    when (style) {
        PlaylistStyle.FLOW -> Box(Modifier.fillMaxSize().background(ArtFill)) {
            TitleBars(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 38.dp))
        }
        PlaylistStyle.CLASSIC -> Column(Modifier.fillMaxSize().background(SoftArtFill).padding(top = 14.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(78.dp)
                    .background(ArtLight, RoundedCornerShape(scaledRadius(coverRadius, 0.28f))),
            )
            Spacer(Modifier.height(10.dp))
            TitleBars(Modifier.padding(start = 12.dp))
        }
        PlaylistStyle.MINIMAL -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 16.dp)) {
            Bar(56.dp, 7.dp)
            Spacer(Modifier.height(5.dp))
            Bar(26.dp, 8.dp)
            Spacer(Modifier.height(12.dp))
            repeat(4) {
                TrackRow(coverRadius)
                Spacer(Modifier.height(7.dp))
            }
        }
    }
}

@Composable
internal fun PlayerStylePreview(layout: PlayerAppearanceLayout) {
    when (layout) {
        PlayerAppearanceLayout.IPOD_CLASSIC -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(58.dp).background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(6.dp)))
            Spacer(Modifier.height(12.dp))
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(70.dp).background(Bone, CircleShape)) {
                Box(Modifier.size(24.dp).background(FrameFill, CircleShape))
            }
        }
        PlayerAppearanceLayout.POSTER -> Box(Modifier.fillMaxSize().background(ArtFill)) {
            Box(
                Modifier
                    .offset(x = (-18).dp, y = (-18).dp)
                    .size(106.dp)
                    .background(ArtLight.copy(alpha = 0.6f), CircleShape),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 22.dp)) {
                Bar(54.dp, 6.dp, BoneDim)
                Spacer(Modifier.height(5.dp))
                Bar(84.dp, 9.dp)
            }
        }
        PlayerAppearanceLayout.TIMELINE -> Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.45f).background(ArtFill))
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.55f).background(Color(0xFF1E2229)))
            Column(Modifier.align(Alignment.CenterStart).padding(start = 12.dp)) {
                Bar(42.dp, 12.dp, Ink)
                Spacer(Modifier.height(6.dp))
                Bar(42.dp, 12.dp, Bone)
            }
        }
        PlayerAppearanceLayout.BEDSIDE_CLOCK -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            modifier = Modifier.fillMaxSize().background(Color.Black),
        ) {
            Bar(46.dp, 5.dp, BoneDim)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Bar(40.dp, 26.dp, Bone)
                Bar(5.dp, 5.dp, Bone)
                Bar(40.dp, 26.dp, Bone)
            }
        }
        PlayerAppearanceLayout.BEDSIDE_TILES -> Column(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxWidth().weight(1f).background(ArtFill)) {
                Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp)) {
                    Bar(64.dp, 7.dp)
                    Spacer(Modifier.height(6.dp))
                    Bar(PreviewWidth - 36.dp, 2.5.dp, Bone)
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                Bar(24.dp, 4.dp, BoneDim)
                Bar(40.dp, 22.dp, Bone)
                Bar(40.dp, 22.dp, Bone)
            }
        }
        PlayerAppearanceLayout.LYRICS_STAGE -> Column(
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxSize().padding(start = 12.dp, top = 18.dp),
        ) {
            Bar(70.dp, 7.dp, BoneDim)
            Bar(100.dp, 9.dp)
            Bar(86.dp, 9.dp)
            Bar(64.dp, 7.dp, BoneDim)
            Bar(92.dp, 7.dp, BoneDim)
        }
        else -> Column(Modifier.fillMaxSize()) {
            if (layout == PlayerAppearanceLayout.TURNTABLE) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(96.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(80.dp).background(Bone, CircleShape)) {
                        Box(Modifier.size(26.dp).background(ArtLight, CircleShape))
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().height(96.dp).background(ArtFill))
            }
            Spacer(Modifier.height(10.dp))
            NowPlayingBars()
        }
    }
}

@Composable
internal fun HomeStylePreview(style: HomeStyle, coverRadius: Dp) {
    val radius = RoundedCornerShape(scaledRadius(coverRadius, 0.2f))
    when (style) {
        HomeStyle.MOCHY_HERO -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(108.dp).background(ArtFill)) {
                TitleBars(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 12.dp))
            }
            Spacer(Modifier.height(10.dp))
            Shelf(radius, Modifier.padding(start = 12.dp))
        }
        HomeStyle.LISTEN_NOW -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 16.dp)) {
            Bar(62.dp, 6.dp)
            Spacer(Modifier.height(9.dp))
            repeat(3) {
                ListenRow(radius)
                Spacer(Modifier.height(7.dp))
            }
            Spacer(Modifier.height(4.dp))
            Bar(44.dp, 5.dp)
            Spacer(Modifier.height(6.dp))
            Shelf(radius)
        }
        HomeStyle.HOP_IN -> Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 16.dp)) {
            Bar(34.dp, 6.dp)
            Spacer(Modifier.height(9.dp))
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(2) { HopTile(radius, Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(5.dp))
            }
            Spacer(Modifier.height(6.dp))
            Bar(44.dp, 5.dp)
            Spacer(Modifier.height(6.dp))
            Shelf(radius)
        }
        HomeStyle.SPEED_DIAL -> Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 16.dp)) {
            Bar(48.dp, 6.dp)
            Spacer(Modifier.height(8.dp))
            repeat(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(3) {
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(radius).background(ArtFill))
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun NowPlayingBars() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        TitleBars()
        Spacer(Modifier.height(8.dp))
        Bar(PreviewWidth, 2.5.dp, Bone)
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.size(9.dp).background(Bone, CircleShape))
            Box(Modifier.size(14.dp).background(Ink, CircleShape))
            Box(Modifier.size(9.dp).background(Bone, CircleShape))
        }
    }
}

@Composable
internal fun TitleBars(modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        Bar(42.dp, 4.5.dp)
        Bar(30.dp, 4.5.dp)
    }
}

@Composable
private fun TrackRow(coverRadius: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp).background(Bone, RoundedCornerShape(scaledRadius(coverRadius, 0.12f))))
        Spacer(Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Bar(48.dp, 4.dp)
            Bar(30.dp, 3.dp, BoneDim)
        }
    }
}

@Composable
private fun ListenRow(shape: RoundedCornerShape) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(22.dp).background(Bone, shape))
        Spacer(Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            Bar(52.dp, 4.dp)
            Bar(24.dp, 3.dp, BoneDim)
        }
        Box(Modifier.size(7.dp).background(Bone, CircleShape))
    }
}

@Composable
private fun HopTile(shape: RoundedCornerShape, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(24.dp).clip(shape).background(BoneDim),
    ) {
        Box(Modifier.size(24.dp).background(Bone))
        Spacer(Modifier.width(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Bar(18.dp, 3.5.dp)
            Bar(12.dp, 3.dp, BoneDim)
        }
    }
}

@Composable
private fun Shelf(shape: RoundedCornerShape, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        repeat(3) { Box(Modifier.size(34.dp).background(Bone, shape)) }
    }
}

@Composable
internal fun Bar(width: Dp, height: Dp, color: Color = Ink) {
    Box(Modifier.size(width, height).background(color, Pill))
}

private fun scaledRadius(coverRadius: Dp, scale: Float): Dp = (coverRadius * scale).coerceIn(0.dp, 14.dp)

private val PreviewDot = 26.dp
private val DotRoom = 64.dp
private val PreviewArt = Brush.linearGradient(listOf(Color(0xFFF28BA8), Color(0xFF8C9EF2), Color(0xFFF2A46B)))
private val PreviewTile = Brush.linearGradient(listOf(Color(0xFF6BD9C4), Color(0xFFB98CF2)))

@Composable
internal fun BlurPreview() {
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsState()
    val blurStrength by AppSettings.blurStrengthDp.collectAsState()
    val progressive by AppSettings.progressiveBlur.collectAsState()
    Box(Modifier.fillMaxSize().damageBoundary()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!reduceBlur) {
                        renderEffect = MochyBlurCache.get((blurStrength * 0.45f).coerceIn(4f, 22f), Shader.TileMode.CLAMP)
                    }
                },
        ) {
            drawRect(FrameFill)
            val side = 9.dp.toPx()
            drawRoundRect(
                brush = PreviewArt,
                topLeft = Offset(side, 6.dp.toPx()),
                size = Size(size.width - side * 2, 64.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )
            var y = 78.dp.toPx()
            repeat(4) { row ->
                drawRoundRect(
                    brush = if (row == 3) PreviewTile else Brush.linearGradient(listOf(Bone, Bone)),
                    topLeft = Offset(side, y),
                    size = Size(14.dp.toPx(), 14.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    color = Ink.copy(alpha = 0.6f),
                    topLeft = Offset(side + 19.dp.toPx(), y + 2.dp.toPx()),
                    size = Size(38.dp.toPx(), 4.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                drawRoundRect(
                    color = BoneDim,
                    topLeft = Offset(side + 19.dp.toPx(), y + 8.dp.toPx()),
                    size = Size(24.dp.toPx(), 3.dp.toPx()),
                    cornerRadius = CornerRadius(1.5f.dp.toPx()),
                )
                y += 20.dp.toPx()
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(
                    if (progressive) {
                        Brush.verticalGradient(listOf(FrameFill.copy(alpha = 0.85f), Color.Transparent))
                    } else {
                        Brush.verticalGradient(listOf(FrameFill.copy(alpha = 0.72f), FrameFill.copy(alpha = 0.72f)))
                    },
                ),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, top = 12.dp),
        ) {
            Box(Modifier.size(13.dp).background(Ink.copy(alpha = 0.7f), CircleShape))
            Spacer(Modifier.weight(1f))
            Bar(16.dp, 4.dp, Ink.copy(alpha = 0.7f))
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .size(width = 80.dp, height = 20.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (reduceBlur) Color(0xFF1F1F23).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.16f),
                ),
        )
    }
}

@Composable
internal fun ElementBlurPreview() {
    val elementBlur by AppSettings.elementBlur.collectAsState()
    val focus = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (isActive) {
            focus.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            delay(900)
            focus.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
            delay(500)
        }
    }
    Box(Modifier.fillMaxSize().damageBoundary(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .offset(y = (-14).dp)
                .size(DotRoom)
                .graphicsLayer {
                    val f = focus.value
                    val zoom = 0.62f + 0.38f * f
                    scaleX = zoom
                    scaleY = zoom
                    alpha = 0.35f + 0.65f * f
                    if (elementBlur) {
                        renderEffect = MochyBlurCache.element((1f - f) * 10.dp.toPx(), Shader.TileMode.CLAMP)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(PreviewDot).background(Color.White, CircleShape))
        }
    }
}

@Composable
internal fun AnimationPreview() {
    val reduceAnim by AppSettings.reduceAnimation.collectAsState()
    val speed by AppSettings.animationSpeed.collectAsState()
    val travel = remember { Animatable(0f) }
    LaunchedEffect(reduceAnim, speed) {
        var target = 1f
        while (isActive) {
            if (reduceAnim) {
                travel.snapTo(target)
                delay(750)
            } else {
                travel.animateTo(
                    target,
                    spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow * speed.coerceIn(0.4f, 2.2f)),
                )
                delay((650 / speed.coerceIn(0.4f, 2.2f)).toLong())
            }
            target = 1f - target
        }
    }
    Box(Modifier.fillMaxSize().damageBoundary()) {
        Box(
            Modifier
                .align(Alignment.Center)
                .offset(y = (-14).dp)
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(2.dp)
                .background(BoneDim, CircleShape),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    val span = (PreviewWidth - 20.dp - PreviewDot).toPx()
                    IntOffset((10.dp.toPx() + travel.value * span).roundToInt(), (-14).dp.roundToPx())
                }
                .size(PreviewDot)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
internal fun LyricsStylePreview(style: LyricsMotionStyle) {
    val elementBlur by AppSettings.elementBlur.collectAsState()
    val fontFamily = mochyFontFamily()
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1700)
            step = (step + 1) % 3
        }
    }
    val lines = listOf(
        "if i am a stone" to false,
        "would you still love me?" to false,
        "of course, my love" to true,
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 11.dp, vertical = 14.dp),
    ) {
        lines.forEachIndexed { idx, (text, right) ->
            val active = idx == step
            val distance = kotlin.math.abs(idx - step)
            val lift by animateFloatAsState(
                targetValue = if (active && style.risesWords) -2.5f else 0f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 360f),
                label = "lyricLift",
            )
            val scale by animateFloatAsState(
                targetValue = if (active) 1.03f else 0.94f,
                animationSpec = tween(260),
                label = "lyricScale",
            )
            Text(
                text = text,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                textAlign = if (right) TextAlign.End else TextAlign.Start,
                color = when {
                    active -> Color.White
                    else -> Color.White.copy(alpha = if (style.usesGlow) 0.34f else 0.28f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = lift.dp.toPx()
                        scaleX = scale
                        scaleY = scale
                        if (elementBlur && !active && style != LyricsMotionStyle.PLAIN) {
                            val blurPx = (distance * 1.8f).dp.toPx()
                            renderEffect = MochyBlurCache.element(blurPx, Shader.TileMode.CLAMP)
                        }
                    },
            )
        }
    }
}

@Composable
internal fun StatusBarPreview(shown: Boolean) {
    val visible by animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "statusBarPreview")
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 10.dp)
                .graphicsLayer {
                    alpha = visible
                    translationY = -(1f - visible) * 8.dp.toPx()
                },
        ) {
            Bar(18.dp, 5.dp)
            Spacer(Modifier.weight(1f))
            repeat(3) {
                Box(Modifier.padding(start = 2.5.dp).size(4.dp).background(Ink, CircleShape))
            }
        }
        Box(
            Modifier
                .padding(horizontal = 10.dp)
                .fillMaxWidth()
                .height(72.dp)
                .background(ArtFill, RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.height(10.dp))
        TitleBars(Modifier.padding(start = 10.dp))
    }
}

private val NavPreviewScreen = Color(0xFF4B4B4D)

@Composable
internal fun NavBarPreview(shown: Boolean) {
    val visible by animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "navBarPreview")
    Spacer(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val stripHeight = 21.dp.toPx()
                val lip = 2.dp.toPx()
                val strip = Brush.verticalGradient(listOf(Color(0xFF707072), Color(0xFF505052)), startY = 0f, endY = stripHeight)
                val centerY = stripHeight / 2f
                val spacing = 38.dp.toPx()
                val recentsX = size.width / 2f - spacing
                val backX = size.width / 2f + spacing
                val lineHalf = 5.5.dp.toPx()
                val lineGap = 1.9.dp.toPx()
                val lineWidth = 1.dp.toPx()
                val back = Path().apply {
                    moveTo(backX - 4.5.dp.toPx(), centerY)
                    lineTo(backX + 4.5.dp.toPx(), centerY - 5.dp.toPx())
                    lineTo(backX + 4.5.dp.toPx(), centerY + 5.dp.toPx())
                    close()
                }
                val roundedTip = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
                onDrawBehind {
                    drawRect(NavPreviewScreen)
                    val shownBy = visible
                    if (shownBy == 0f) return@onDrawBehind
                    translate(top = size.height - stripHeight - lip + (1f - shownBy) * 8.dp.toPx()) {
                        drawRect(strip, size = Size(size.width, stripHeight + lip))
                        for (n in -1..1) {
                            val x = recentsX + n * lineGap * 2
                            drawLine(Color.White.copy(alpha = 0.85f * shownBy), Offset(x, centerY - lineHalf), Offset(x, centerY + lineHalf), strokeWidth = lineWidth)
                        }
                        drawCircle(Color.White.copy(alpha = 0.85f * shownBy), radius = 5.5.dp.toPx(), center = Offset(size.width / 2f, centerY), style = Stroke(1.3.dp.toPx()))
                        drawPath(back, Color.White.copy(alpha = 0.85f * shownBy), style = roundedTip)
                    }
                }
            },
    )
}
