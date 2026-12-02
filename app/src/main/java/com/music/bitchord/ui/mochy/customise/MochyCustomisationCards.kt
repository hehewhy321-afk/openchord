// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.customise

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.ui.mochy.LabColors
import com.music.bitchord.ui.mochy.MochyStrings
import com.music.bitchord.ui.mochy.mochyFontFamily
import com.music.bitchord.ui.mochy.pressBounce
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal val CustomisePageMargin = 20.dp
internal const val MaxCoverRadius = 32f
internal const val DefaultCoverRadius = 12f

internal val CardShape = RoundedCornerShape(22.dp)
internal val SliderCardShape = RoundedCornerShape(20.dp)
private val RoundingCardHeight = 186.dp
internal val StyleCardHeight = 187.dp
internal val CardTextInset = 22.dp

private val SwatchWidth = 146.dp
private val SwatchHeight = 135.dp
private val SwatchColor = Color(0xFFD9D9D9)

private val ArcGap = 19.dp
private val ArcTail = 12.dp
private val HighlightColor = Color.White.copy(alpha = 0.9f)

@Composable
internal fun cardLabelStyle() = TextStyle(
    fontFamily = mochyFontFamily(),
    fontWeight = FontWeight.SemiBold,
    fontSize = 15.sp,
    lineHeight = 16.sp,
    letterSpacing = (-0.03).em,
)

@Composable
internal fun cardValueStyle() = TextStyle(
    fontFamily = mochyFontFamily(),
    fontWeight = FontWeight.Bold,
    fontSize = 32.sp,
    lineHeight = 34.sp,
    letterSpacing = (-0.045).em,
    color = Color.White,
)

@Composable
internal fun smallLabelStyle() = TextStyle(
    fontFamily = mochyFontFamily(),
    fontWeight = FontWeight.Medium,
    fontSize = 9.sp,
    letterSpacing = (-0.01).em,
)

@Composable
internal fun captionStyle() = TextStyle(
    fontFamily = mochyFontFamily(),
    fontWeight = FontWeight.Medium,
    fontSize = 10.sp,
    letterSpacing = (-0.01).em,
)

@Composable
fun CoverRoundingSection(
    radiusPx: Float,
    onRadiusChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var lastTick by remember { mutableIntStateOf((radiusPx / 5f).roundToInt()) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(RoundingCardHeight)
                .clip(CardShape)
                .background(LabColors.Card),
        ) {
            RoundingSwatch(radiusPx = radiusPx, modifier = Modifier.matchParentSize())
            CardTitle(
                title = MochyStrings.COVER_ROUNDING,
                canReset = abs(radiusPx - DefaultCoverRadius) >= 0.5f,
                onReset = { onRadiusChange(DefaultCoverRadius) },
            )
            BasicText(
                text = "${radiusPx.roundToInt()}px",
                style = cardValueStyle(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = CardTextInset, bottom = 24.dp),
            )
        }

        Spacer(Modifier.height(11.dp))

        CustomiseSliderCard(
            title = MochyStrings.CUSTOMIZE_IT,
            startLabel = MochyStrings.SQUARE,
            endLabel = MochyStrings.MORE_ROUNDED,
            fraction = radiusPx / MaxCoverRadius,
            onFractionChange = { f ->
                val next = f * MaxCoverRadius
                val tick = (next / 5f).roundToInt()
                if (tick != lastTick) {
                    lastTick = tick
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                onRadiusChange(next)
            },
        )
    }
}

@Composable
internal fun CardTitle(title: String, canReset: Boolean, onReset: (() -> Unit)?) {
    val haptic = LocalHapticFeedback.current
    Row(modifier = Modifier.padding(start = CardTextInset, top = CardTextInset)) {
        Text(text = title, style = cardLabelStyle(), color = Color.White.copy(alpha = 0.9f))
        if (onReset != null) {
            Icon(
                painter = painterResource(R.drawable.mochy_refresh),
                contentDescription = MochyStrings.RESET,
                tint = Color.White.copy(alpha = if (canReset) 0.8f else 0.25f),
                modifier = Modifier
                    .offset(x = 2.dp, y = (-9).dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canReset) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onReset()
                    }
                    .padding(8.dp),
            )
        }
    }
}

@Composable
internal fun CustomiseSliderCard(
    title: String,
    startLabel: String,
    endLabel: String,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueText: String? = null,
    enabled: Boolean = true,
) {
    val sliderTitleStyle = TextStyle(
        fontFamily = mochyFontFamily(),
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        letterSpacing = (-0.03).em,
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SliderCardShape)
            .background(LabColors.Card)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(start = CardTextInset, end = CardTextInset, top = 16.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = title, style = sliderTitleStyle, color = Color.White, modifier = Modifier.weight(1f))
            if (valueText != null) Text(text = valueText, style = sliderTitleStyle, color = Color.White.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(4.dp))
        BareSlider(fraction = fraction, onFractionChange = onFractionChange, enabled = enabled)
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(startLabel, style = smallLabelStyle(), color = Color.White.copy(alpha = 0.5f))
            Text(endLabel, style = smallLabelStyle(), color = Color.White.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun RoundingSwatch(radiusPx: Float, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val r = radiusPx.coerceIn(0f, MaxCoverRadius).dp.toPx()
        val left = size.width - SwatchWidth.toPx()
        val bottom = SwatchHeight.toPx()
        drawRoundRect(
            color = SwatchColor,
            topLeft = Offset(left, -r),
            size = Size(size.width - left + r, bottom + r),
            cornerRadius = CornerRadius(r, r),
        )

        val gap = ArcGap.toPx()
        val tail = ArcTail.toPx()
        val arcR = r + gap
        val x = left - gap
        val y = bottom + gap
        val path = Path().apply {
            moveTo(x, y - arcR - tail)
            lineTo(x, y - arcR)
            arcTo(
                rect = Rect(left = x, top = y - arcR * 2f, right = x + arcR * 2f, bottom = y),
                startAngleDegrees = 180f,
                sweepAngleDegrees = -90f,
                forceMoveTo = false,
            )
            lineTo(x + arcR + tail, y)
        }
        drawPath(path = path, color = Color.White, style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun BareSlider(fraction: Float, onFractionChange: (Float) -> Unit, enabled: Boolean) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val shown = fraction.coerceIn(0f, 1f)
    val currentShown by rememberUpdatedState(shown)
    val currentOnChange by rememberUpdatedState(onFractionChange)

    fun updateFromX(x: Float) {
        currentOnChange((x / widthPx).coerceIn(0f, 1f))
    }

    var dragX by remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { delta ->
        dragX += delta
        updateFromX(dragX)
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> updateFromX(offset.x) }
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = { offset ->
                    dragX = offset.x.coerceIn(0f, widthPx)
                    if (abs(dragX - currentShown * widthPx) > 12f) updateFromX(dragX)
                },
            ),
    ) {
        val y = size.height / 2f
        val stroke = 3.5.dp.toPx()
        val endX = size.width
        drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, y), Offset(endX, y), strokeWidth = stroke, cap = StrokeCap.Round)
        val fillX = (endX * shown).coerceAtLeast(stroke / 2f)
        drawLine(Color.White, Offset(0f, y), Offset(fillX, y), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun <T> StylePagerSection(
    category: String,
    styles: List<T>,
    selected: T,
    nameOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    caption: String = MochyStrings.SWIPE_CAPTION,
    preview: @Composable BoxScope.(T) -> Unit,
) {
    val startIndex = remember(styles) { styles.indexOf(selected).coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = startIndex) { styles.size }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = CustomisePageMargin, end = CustomisePageMargin + 4.dp),
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val style = styles[page]
            StyleCard(
                category = category,
                title = nameOf(style),
                highlighted = style == selected,
                onClick = {
                    if (style != selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(style)
                    }
                    if (pagerState.currentPage != page) scope.launch { pagerState.animateScrollToPage(page) }
                },
            ) { preview(style) }
        }
        StyleCaption(caption, Modifier.padding(start = CustomisePageMargin))
    }
}

@Composable
internal fun PlayerStyleCard(
    selected: PlayerAppearanceLayout,
    onOpenEditor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        StyleCard(
            category = MochyStrings.PLAYER_STYLES,
            title = selected.displayName,
            highlighted = false,
            onClick = onOpenEditor,
        ) { PlayerStylePreview(layout = selected) }
        StyleCaption(MochyStrings.PLAYER_CAPTION)
    }
}

@Composable
private fun StyleCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = captionStyle(),
        color = Color.White.copy(alpha = 0.45f),
        modifier = modifier.padding(top = 10.dp),
    )
}

@Composable
internal fun StyleCard(
    category: String,
    title: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    preview: @Composable BoxScope.() -> Unit,
) {
    val ring by animateColorAsState(
        targetValue = if (highlighted) HighlightColor else Color.Transparent,
        animationSpec = tween(220),
        label = "styleHighlight",
    )
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressBounce(interaction, pressedScale = 0.97f)
            .fillMaxWidth()
            .height(StyleCardHeight)
            .clip(CardShape)
            .background(LabColors.Card)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        PreviewFrame(modifier = Modifier.align(Alignment.BottomEnd), content = preview)
        Text(
            text = category,
            style = cardLabelStyle(),
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.padding(start = CardTextInset, top = CardTextInset),
        )
        BasicText(
            text = title,
            style = cardValueStyle(),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 32.sp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = CardTextInset, bottom = 24.dp, end = PreviewWidth + 28.dp),
        )
        Box(modifier = Modifier.matchParentSize().border(2.dp, ring, CardShape))
    }
}
