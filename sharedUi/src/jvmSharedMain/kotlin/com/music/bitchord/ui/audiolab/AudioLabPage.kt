package com.music.bitchord.ui.audiolab

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.music.bitchord.playback.audiolab.AudioLabState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

private val SheetCorner = 40.dp
private val SheetShape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)
private val ContentMaxWidth = 680.dp
private val SideMargin = 24.dp
private val BackSize = 32.dp
internal val LabArtOverhang = 64.dp

private const val LabBackdropMaxStep = 60
private val LabBackdropShapes = Array(LabBackdropMaxStep + 1) { step ->
    RoundedCornerShape((step * 0.5f).dp)
}

class LabTitle(
    val first: String,
    val second: String,
    val firstSize: TextUnit = 46.sp,
    val secondSize: TextUnit = 46.sp,
    val firstDim: Boolean = false,
    val secondDim: Boolean = false,
    val secondBadge: String? = null,
)

/**
 * Mochy-Music Audio Lab page shell: dot-grid backdrop with parallax shrink/blur/round
 * and fixed two-line title + optional animated art, covered by a `#000000` rounded sheet.
 */
@Composable
fun AudioLabPage(
    title: LabTitle,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    art: (@Composable BoxScope.(hidden: State<Boolean>) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val statusTop = audioLabStatusTopPadding()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val wide = maxWidth > ContentMaxWidth + SideMargin * 2
        val inset = if (wide) (maxWidth - ContentMaxWidth) / 2 + SideMargin else SideMargin
        val titleScale = (maxWidth / 400.dp).coerceIn(1f, 1.6f)
        val viewport = maxHeight

        SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
            val headerHeight = subcompose("measure") {
                LabHeader(title, subtitle, inset, statusTop, titleScale)
            }.maxOfOrNull { it.measure(loose).height } ?: 0
            val headerDp = headerHeight.toDp()

            val backdrop = subcompose("backdrop") {
                LabBackdrop(scroll, headerHeight) {
                    if (art != null) {
                        val hidden = remember(headerHeight) {
                            derivedStateOf { scroll.value >= headerHeight * 0.6f }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .fillMaxWidth(if (wide) 0.4f else 0.5f)
                                .height(headerDp + LabArtOverhang)
                                .padding(top = statusTop + 24.dp),
                        ) { art(hidden) }
                    }
                    LabHeader(title, subtitle, inset, statusTop, titleScale)
                }
            }.map { it.measure(constraints) }

            val body = subcompose("body") {
                Box(Modifier.fillMaxSize().graphicsLayer()) {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        Spacer(Modifier.height(headerDp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = viewport - headerDp + SheetCorner)
                                .background(LabColors.SheetColor, SheetShape),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = ContentMaxWidth)
                                    .fillMaxWidth()
                                    .padding(horizontal = SideMargin)
                                    .padding(top = 30.dp, bottom = 48.dp),
                                content = content,
                            )
                        }
                    }
                    TopScrim(scroll, headerHeight, statusTop)
                    LabBackButton(onBack, Modifier.padding(start = inset, top = statusTop + 14.dp))
                }
            }.map { it.measure(constraints) }

            layout(constraints.maxWidth, constraints.maxHeight) {
                backdrop.forEach { it.place(0, 0) }
                body.forEach { it.place(0, 0) }
            }
        }
    }
}

@Composable
private fun LabBackdrop(
    scroll: ScrollState,
    headerHeight: Int,
    content: @Composable BoxScope.() -> Unit,
) {
    val covered = (scroll.value / headerHeight.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
    val blurPx = with(LocalDensity.current) { 18.dp.toPx() * covered }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val scale = 1f - 0.07f * covered
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 0f)
                alpha = 1f - 0.4f * covered
                shape = LabBackdropShapes[(covered * LabBackdropMaxStep + 0.5f).toInt()]
                clip = covered > 0f
            }
            .audioLabBackdropBlur(blurPx)
            .background(LabColors.PageBackdrop)
            .dotGrid(),
        content = content,
    )
}

@Composable
fun LabSheetTitle(text: String, modifier: Modifier = Modifier) {
    val fontFamily = labFontFamily()
    Text(
        text,
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = (-0.02).em,
        color = Color(0xFF8E8E93),
        modifier = modifier.padding(start = 4.dp, top = 6.dp, bottom = 12.dp),
    )
}

@Composable
fun LabGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(Color(0xFF1A1A1C))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun LabHeader(
    title: LabTitle,
    subtitle: String?,
    inset: Dp,
    statusTop: Dp,
    scale: Float,
) {
    val fontFamily = labFontFamily()
    val fontScale = LocalDensity.current.fontScale
    val keep = fontScale.coerceAtMost(1.15f) / fontScale * scale
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = inset,
                end = inset,
                top = statusTop + 14.dp + BackSize + 18.dp,
                bottom = SheetCorner + 26.dp,
            ),
    ) {
        Text(
            title.first,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = title.firstSize * keep,
            lineHeight = title.firstSize * keep * 0.95f,
            letterSpacing = (-0.035).em,
            color = if (title.firstDim) Color(0xFF8A8A8E) else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            softWrap = false,
        )
        if (title.second.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title.second,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = title.secondSize * keep,
                    lineHeight = title.secondSize * keep * 0.92f,
                    letterSpacing = (-0.04).em,
                    color = if (title.secondDim) Color(0xFF8A8A8E) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    softWrap = false,
                    modifier = Modifier.offset(y = (-2).dp),
                )
                title.secondBadge?.let { badge ->
                    Spacer(Modifier.width(12.dp))
                    LabBadge(badge)
                }
            }
        }
        if (subtitle != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                subtitle.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 0.06.em,
                color = Color(0xFF8A8A8E),
                maxLines = 2,
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
    }
}

@Composable
private fun LabBadge(text: String) {
    val fontFamily = labFontFamily()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF2C2C2E))
            .border(1.5.dp, Color(0xFFFFF59D), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            letterSpacing = 0.08.em,
            color = Color(0xFFFFD866),
            maxLines = 1,
        )
    }
}

@Composable
private fun TopScrim(scroll: ScrollState, headerHeight: Int, statusTop: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(statusTop + 64.dp)
            .graphicsLayer {
                val reach = headerHeight - (statusTop + 64.dp).toPx()
                alpha = ((scroll.value - reach) / 48.dp.toPx()).coerceIn(0f, 1f)
            }
            .background(Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 0.85f), Color.Transparent))),
    )
}

@Composable
fun LabBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(BackSize)
            .pressBounce(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .background(Color(0xFF5E5E62))
            .clickable(interaction, null, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
            contentDescription = "Back",
            tint = Color.White,
            modifier = Modifier.size(14.dp).offset(x = 2.dp),
        )
    }
}

private fun Modifier.dotGrid(): Modifier = drawWithCache {
    val step = 12.dp.toPx().roundToInt().coerceAtLeast(2)
    val tile = ImageBitmap(step, step)
    val paint = Paint().apply {
        color = Color.White.copy(alpha = 0.06f)
        isAntiAlias = true
    }
    androidx.compose.ui.graphics.Canvas(tile).drawCircle(Offset(step / 2f, step / 2f), 0.9.dp.toPx(), paint)
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind { drawRect(brush) }
}

// ---- Header card & FxCardStack ------------------------------------------------------------

internal val LabCardStart = 22.dp
internal val LabCardBottom = 18.dp
internal val LabCardWidth = 128.dp
internal val LabCardHeight = 186.dp
private val HeaderCardShape = RoundedCornerShape(26.dp)

@Composable
internal fun LabHeaderCardFrame(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .size(LabCardWidth, LabCardHeight)
            .clip(HeaderCardShape)
            .background(LabColors.CardSurface)
            .border(1.5.dp, LabColors.CardEdge, HeaderCardShape),
        content = content,
    )
}

@Composable
internal fun LabCardFace(
    modifier: Modifier = Modifier,
    topStart: String? = null,
    topEnd: String? = null,
    label: String? = null,
    bars: @Composable (Modifier) -> Unit,
) {
    val fontFamily = labFontFamily()
    Column(modifier.fillMaxSize().padding(12.dp)) {
        if (topStart != null || topEnd != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                topStart?.let {
                    Text(it, fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = LabColors.CardInk, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                topEnd?.let {
                    Text(it, fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = LabColors.CardInk, maxLines = 1)
                }
            }
        }
        if (label != null) {
            Text(
                label.uppercase(),
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = (20f * (7f / label.length).coerceAtMost(1f)).coerceAtLeast(13f).sp,
                letterSpacing = (-0.01).em,
                color = Color(0xFFA2A2A8),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(LabColors.CardPanel),
        ) {
            bars(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 14.dp))
        }
    }
}

data class ActiveEffect(val key: String, val label: String)

fun activeEffectsOf(state: AudioLabState): List<ActiveEffect> = buildList {
    if (state.stage.enabled) add(ActiveEffect("stage", "3D Sims"))
    if (state.mixer.enabled) add(ActiveEffect("mixer", "Mixer"))
    if (state.reverb.enabled) add(ActiveEffect("reverb", "Reverb"))
    if (state.loudness.enabled) add(ActiveEffect("loudness", "Loudness"))
    if (state.spatial.enabled) add(ActiveEffect("spatial", "Spatial"))
    if (state.eightD.enabled) add(ActiveEffect("eight_d", "8D Audio"))
    if (state.spatial.surround) add(ActiveEffect("surround", "Surround"))
    if (state.spatial.mono) add(ActiveEffect("mono", "Mono"))
    if (!state.playback.isNormal) add(ActiveEffect("playback", "Speed"))
    if (state.volume.enabled) add(ActiveEffect("volume", "Volume"))
}

private const val ShownCards = 3
private const val FrontSeconds = 3_200L
private const val IdleKey = "idle"

private class StackCard(val key: String, val label: String?) {
    var leaving by mutableStateOf(false)
    var lastDepth = 0
}

@Composable
fun BoxScope.FxCardStack(effects: List<ActiveEffect>, hidden: State<Boolean>) {
    val spectrum = rememberLabSpectrum(10)
    val cards = remember { mutableStateListOf<StackCard>() }
    val wanted = if (effects.isEmpty()) listOf(IdleKey) else effects.map { it.key }
    LaunchedEffect(wanted) {
        val labels = effects.associate { it.key to it.label }
        val staying = wanted.map { key ->
            cards.firstOrNull { it.key == key }?.also { it.leaving = false } ?: StackCard(key, labels[key])
        }
        val going = cards.filter { it.key !in wanted }.onEach { it.leaving = true }
        cards.clear()
        cards.addAll(staying + going)
    }

    val staying = cards.filterNot { it.leaving }
    val count = staying.size
    var front by remember { mutableIntStateOf(0) }
    LaunchedEffect(count) {
        while (count > 1) {
            delay(FrontSeconds)
            snapshotFlow { hidden.value }.first { !it }
            front++
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .damageBoundary()
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = count > 1) { front++ },
    ) {
        if (count > ShownCards) {
            Text(
                "+${count - ShownCards} MORE",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = LabColors.CardInk,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 26.dp, bottom = LabCardHeight + 46.dp),
            )
        }
        cards.forEach { card ->
            key(card.key) {
                val index = staying.indexOf(card)
                val depth = if (index >= 0) (index - front).mod(count) else card.lastDepth
                card.lastDepth = depth
                StackedCard(
                    card = card,
                    depth = depth,
                    position = index + 1,
                    count = count,
                    spectrum = spectrum,
                    hidden = hidden,
                    onGone = { cards.remove(card) },
                )
            }
        }
    }
}

@Composable
private fun BoxScope.StackedCard(
    card: StackCard,
    depth: Int,
    position: Int,
    count: Int,
    spectrum: LabSpectrum,
    hidden: State<Boolean>,
    onGone: () -> Unit,
) {
    val place by animateFloatAsState(
        depth.toFloat(),
        spring(dampingRatio = 0.82f, stiffness = 170f),
        label = "labFan",
    )
    val rise = remember { Animatable(1f) }
    LaunchedEffect(card.leaving) {
        rise.animateTo(if (card.leaving) 1f else 0f, spring(dampingRatio = 0.86f, stiffness = 120f))
        if (card.leaving) onGone()
    }

    LabHeaderCardFrame(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = LabCardStart, bottom = LabCardBottom)
            .zIndex(-place)
            .graphicsLayer {
                translationX = 20.dp.toPx() * place
                translationY = -10.dp.toPx() * place + rise.value * (LabCardHeight + 80.dp).toPx()
                rotationZ = -10f + 5f * place
                val scale = 1f - 0.04f * place
                scaleX = scale
                scaleY = scale
                alpha = (ShownCards - place).coerceIn(0f, 1f)
            },
    ) {
        if (depth >= ShownCards && place >= ShownCards - 0.01f) return@LabHeaderCardFrame
        val label = card.label
        LabCardFace(
            modifier = Modifier.graphicsLayer { alpha = 1f - place.coerceIn(0f, 1f) },
            topStart = label?.let { "ON" },
            topEnd = label?.let { "$position/$count" },
            label = label,
        ) { barsModifier ->
            LabBars(spectrum = spectrum, hidden = hidden, modifier = barsModifier, color = LabColors.CardBars, fill = 0.42f)
        }
        if (label != null) {
            Text(
                label.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 0.08.em,
                color = LabColors.CardInk,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 18.dp, end = 6.dp)
                    .graphicsLayer { alpha = place.coerceIn(0f, 1f) }
                    .readingDown(),
            )
        }
    }
}

private fun Modifier.readingDown(): Modifier = layout { measurable, _ ->
    val text = measurable.measure(Constraints())
    layout(text.height, text.width) {
        text.placeWithLayer(
            x = -(text.width - text.height) / 2,
            y = (text.width - text.height) / 2,
        ) { rotationZ = 90f }
    }
}
