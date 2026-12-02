// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.customise

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.appearance.BlurQuality
import com.music.bitchord.data.appearance.CustomizationDefaults
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.appearance.SongSwipeAction
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.mochy.LabCard
import com.music.bitchord.ui.mochy.LabColors
import com.music.bitchord.ui.mochy.LabToggleRow
import com.music.bitchord.ui.mochy.MochyAnimationSpeeds
import com.music.bitchord.ui.mochy.MochyStrings
import com.music.bitchord.ui.mochy.MochySwitch
import com.music.bitchord.ui.mochy.animationSpeedLabel
import com.music.bitchord.ui.mochy.mochyFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MinBlurStrength = 10f
private const val MaxBlurStrength = 50f
private const val DefaultBlurStrength = CustomizationDefaults.BLUR_STRENGTH_DP
private val BlurPreviewWidth = 104.dp
private val PillShape = RoundedCornerShape(14.dp)

@Composable
private fun pillTextStyle() = TextStyle(
    fontFamily = mochyFontFamily(),
    fontWeight = FontWeight.SemiBold,
    fontSize = 11.sp,
    letterSpacing = (-0.02).em,
)

@Composable
internal fun BlurSection(modifier: Modifier = Modifier) {
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsState()
    val progressive by AppSettings.progressiveBlur.collectAsState()
    val quality by AppSettings.blurQuality.collectAsState()
    val strength by AppSettings.blurStrengthDp.collectAsState()
    val haptic = LocalHapticFeedback.current
    var lastTick by remember { mutableIntStateOf((strength / 5f).roundToInt()) }
    val blurOn = !reduceBlur
    val changed = reduceBlur || !progressive || quality != BlurQuality.HIGH || abs(strength - DefaultBlurStrength) >= 0.5f

    Column(modifier.fillMaxWidth()) {
        EffectCard(
            title = MochyStrings.BLUR,
            checked = blurOn,
            onCheckedChange = { AppSettings.setReduceDynamicBlur(!it) },
            canReset = changed,
            onReset = {
                AppSettings.setReduceDynamicBlur(false)
                AppSettings.setProgressiveBlur(true)
                AppSettings.setBlurQuality(BlurQuality.HIGH)
                AppSettings.setBlurStrengthDp(DefaultBlurStrength)
                lastTick = (DefaultBlurStrength / 5f).roundToInt()
            },
            preview = { BlurPreview() },
            previewWidth = BlurPreviewWidth,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer { alpha = if (blurOn) 1f else 0.45f },
            ) {
                PillSwitchRow(
                    title = MochyStrings.PROGRESSIVE_BLUR,
                    checked = progressive,
                    onCheckedChange = AppSettings::setProgressiveBlur,
                    enabled = blurOn,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(LabColors.Row)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(MochyStrings.BLUR_QUALITY, style = pillTextStyle(), color = Color.White)
                    Spacer(Modifier.height(7.dp))
                    MiniSegmented(
                        options = listOf(MochyStrings.LOW, MochyStrings.HIGH),
                        selectedIndex = if (quality == BlurQuality.LOW) 0 else 1,
                        onSelect = { AppSettings.setBlurQuality(if (it == 0) BlurQuality.LOW else BlurQuality.HIGH) },
                        enabled = blurOn,
                    )
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = MochyStrings.BLUR_STRENGTH,
            valueText = String.format(MochyStrings.PX_FMT, strength.roundToInt()),
            startLabel = String.format(MochyStrings.PX_FMT, MinBlurStrength.roundToInt()),
            endLabel = String.format(MochyStrings.PX_FMT, MaxBlurStrength.roundToInt()),
            fraction = ((strength - MinBlurStrength) / (MaxBlurStrength - MinBlurStrength)).coerceIn(0f, 1f),
            onFractionChange = { f ->
                val next = MinBlurStrength + f * (MaxBlurStrength - MinBlurStrength)
                val tick = (next / 5f).roundToInt()
                if (tick != lastTick) {
                    lastTick = tick
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                AppSettings.setBlurStrengthDp(next)
            },
            enabled = blurOn,
        )
    }
}

@Composable
internal fun ElementBlurSection(modifier: Modifier = Modifier) {
    val elementBlur by AppSettings.elementBlur.collectAsState()
    EffectCard(
        title = MochyStrings.ELEMENT_BLUR,
        checked = elementBlur,
        onCheckedChange = AppSettings::setElementBlur,
        preview = { ElementBlurPreview() },
        modifier = modifier,
    ) {
        Text(
            text = MochyStrings.ELEMENT_BLUR_DESC,
            style = captionStyle(),
            color = Color.White.copy(alpha = 0.5f),
        )
    }
}

@Composable
internal fun AnimationSection(modifier: Modifier = Modifier) {
    val reduceAnim by AppSettings.reduceAnimation.collectAsState()
    val speed by AppSettings.animationSpeed.collectAsState()
    val enabled = !reduceAnim
    val haptic = LocalHapticFeedback.current
    val stops = MochyAnimationSpeeds
    val index = stops.indexOfFirst { it >= speed - 0.01f }.takeIf { it >= 0 } ?: stops.lastIndex

    Column(modifier.fillMaxWidth()) {
        EffectCard(
            title = MochyStrings.ANIMATION,
            checked = enabled,
            onCheckedChange = { AppSettings.setReduceAnimation(!it) },
            value = if (enabled) animationSpeedLabel(speed) else MochyStrings.OFF,
            preview = { AnimationPreview() },
        ) {
            Text(
                text = if (abs(speed - 1f) < 0.05f) MochyStrings.ANIMATION_FOLLOWS else MochyStrings.ANIMATION_ON_TOP,
                style = captionStyle(),
                color = Color.White.copy(alpha = 0.5f),
            )
        }
        Spacer(Modifier.height(11.dp))
        CustomiseSliderCard(
            title = MochyStrings.ANIMATION_SPEED,
            valueText = animationSpeedLabel(speed),
            startLabel = MochyStrings.SLOWER,
            endLabel = MochyStrings.FASTER,
            fraction = index / stops.lastIndex.toFloat(),
            onFractionChange = { f ->
                val next = stops[(f * stops.lastIndex).roundToInt()]
                if (abs(next - speed) > 0.01f) {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    AppSettings.setAnimationSpeed(next)
                }
            },
            enabled = enabled,
        )
    }
}

@Composable
internal fun LyricsStyleSection(modifier: Modifier = Modifier) {
    val style by AppSettings.lyricsMotionStyle.collectAsState()
    val glow by AppSettings.lyricsGlow.collectAsState()
    val tinted by AppSettings.lyricsTinted.collectAsState()
    val blur by AppSettings.lyricsBlur.collectAsState()

    Column(modifier.fillMaxWidth()) {
        StylePagerSection(
            category = MochyStrings.LYRICS_ANIMATION,
            styles = LyricsMotionStyle.entries,
            selected = style,
            nameOf = { lyricStyleName(it) },
            onSelect = AppSettings::setLyricsMotionStyle,
        ) { LyricsStylePreview(it) }
        Spacer(Modifier.height(11.dp))
        LabCard(padding = 20.dp, modifier = Modifier.padding(horizontal = CustomisePageMargin)) {
            LabToggleRow(
                title = "Optical word glow",
                subtitle = "Soft halo bloom behind the active sung syllable.",
                checked = glow,
                onCheckedChange = AppSettings::setLyricsGlow,
            )
            LabToggleRow(
                title = "Focus blur on inactive lines",
                subtitle = "Gently defocuses past and upcoming lyric lines.",
                checked = blur,
                onCheckedChange = AppSettings::setLyricsBlur,
            )
            LabToggleRow(
                title = "Album-tinted sung highlight",
                subtitle = "Tints sung lyrics with the artwork palette color.",
                checked = tinted,
                onCheckedChange = AppSettings::setLyricsTinted,
            )
        }
    }
}

private fun lyricStyleName(style: LyricsMotionStyle): String = when (style) {
    LyricsMotionStyle.MOTION -> MochyStrings.LYRICS_STYLE_MOTION
    LyricsMotionStyle.LEGACY -> MochyStrings.LYRICS_STYLE_LEGACY
    LyricsMotionStyle.BORING -> MochyStrings.LYRICS_STYLE_BORING
    LyricsMotionStyle.PLAIN -> MochyStrings.LYRICS_STYLE_PLAIN
}

@Composable
internal fun TopBarSection(modifier: Modifier = Modifier) {
    val hideStatus by AppSettings.hideStatusBarInPlayer.collectAsState()
    val shown = !hideStatus
    EffectCard(
        title = MochyStrings.TOP_BAR,
        checked = shown,
        onCheckedChange = { AppSettings.setHideStatusBarInPlayer(!it) },
        value = if (shown) MochyStrings.TOP_BAR_SHOWN else MochyStrings.TOP_BAR_HIDDEN,
        preview = { StatusBarPreview(shown = shown) },
        modifier = modifier,
    ) {
        Text(
            text = MochyStrings.TOP_BAR_DESC,
            style = captionStyle(),
            color = Color.White.copy(alpha = 0.5f),
        )
    }
}

@Composable
internal fun BottomBarSection(modifier: Modifier = Modifier) {
    val hideNav by AppSettings.hideNavBarInPlayer.collectAsState()
    val shown = !hideNav
    EffectCard(
        title = MochyStrings.BOTTOM_BAR,
        checked = shown,
        onCheckedChange = { AppSettings.setHideNavBarInPlayer(!it) },
        value = if (shown) MochyStrings.TOP_BAR_SHOWN else MochyStrings.TOP_BAR_HIDDEN,
        floatingPreview = true,
        preview = { NavBarPreview(shown = shown) },
        modifier = modifier,
    ) {
        Text(
            text = MochyStrings.BOTTOM_BAR_DESC,
            style = captionStyle(),
            color = Color.White.copy(alpha = 0.5f),
        )
    }
}

@Composable
internal fun GestureSection(modifier: Modifier = Modifier) {
    val rightAction by AppSettings.swipeRightAction.collectAsState()
    val leftAction by AppSettings.swipeLeftAction.collectAsState()
    val swipeAnywhere by AppSettings.swipeDownAnywhereToClose.collectAsState()
    val haptic = LocalHapticFeedback.current
    val fontFamily = mochyFontFamily()

    Column(modifier.fillMaxWidth()) {
        Text(
            text = MochyStrings.GESTURE,
            style = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                letterSpacing = (-0.05).em,
            ),
            color = Color.White,
        )
        Spacer(Modifier.height(14.dp))
        SwipeActionCard(
            title = MochyStrings.SWIPE_RIGHT,
            subtitle = MochyStrings.SWIPE_RIGHT_DESC,
            selected = rightAction,
            onSelect = {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                AppSettings.setSwipeRightAction(it)
            },
        )
        Spacer(Modifier.height(14.dp))
        SwipeActionCard(
            title = MochyStrings.SWIPE_LEFT,
            subtitle = MochyStrings.SWIPE_LEFT_DESC,
            selected = leftAction,
            onSelect = {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                AppSettings.setSwipeLeftAction(it)
            },
        )
        Spacer(Modifier.height(14.dp))
        LabCard(padding = 20.dp) {
            Text(
                MochyStrings.PLAYER_GESTURES,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = (-0.02).em,
                color = LabColors.Primary,
            )
            Text(
                MochyStrings.PLAYER_GESTURES_DESC,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = LabColors.Secondary,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(14.dp))
            LabToggleRow(
                title = MochyStrings.SWIPE_DOWN_ANYWHERE,
                subtitle = MochyStrings.SWIPE_DOWN_ANYWHERE_DESC,
                checked = swipeAnywhere,
                onCheckedChange = AppSettings::setSwipeDownAnywhereToClose,
            )
        }
    }
}

@Composable
private fun SwipeActionCard(
    title: String,
    subtitle: String,
    selected: SongSwipeAction,
    onSelect: (SongSwipeAction) -> Unit,
) {
    val fontFamily = mochyFontFamily()
    LabCard(padding = 18.dp) {
        Text(
            text = title,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = Color.White,
        )
        Text(
            text = subtitle,
            fontFamily = fontFamily,
            fontSize = 12.sp,
            color = LabColors.Secondary,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
        )
        MiniSegmented(
            options = SongSwipeAction.entries.map {
                when (it) {
                    SongSwipeAction.QUEUE -> "Queue"
                    SongSwipeAction.PLAY_NEXT -> "Next"
                    SongSwipeAction.LIKE -> "Like"
                    SongSwipeAction.DOWNLOAD -> "Save"
                    SongSwipeAction.OFF -> "Off"
                }
            },
            selectedIndex = SongSwipeAction.entries.indexOf(selected).coerceAtLeast(0),
            onSelect = { onSelect(SongSwipeAction.entries[it]) },
            enabled = true,
        )
    }
}

@Composable
private fun EffectCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    preview: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    previewWidth: Dp = PreviewWidth,
    floatingPreview: Boolean = false,
    canReset: Boolean = false,
    onReset: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(StyleCardHeight)
            .clip(CardShape)
            .background(LabColors.Card),
    ) {
        PreviewFrame(
            modifier = Modifier.align(Alignment.BottomEnd),
            width = previewWidth,
            top = 58.dp,
            floating = floatingPreview,
            content = preview,
        )
        CardTitle(title = title, canReset = canReset, onReset = onReset)
        MochySwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 18.dp),
        )
        Column(
            modifier = Modifier.padding(
                start = CardTextInset,
                top = 52.dp,
                end = previewWidth + 30.dp,
            ),
            content = content,
        )
        if (value != null) {
            BasicText(
                text = value,
                style = cardValueStyle(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = CardTextInset, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun PillSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(LabColors.Row)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Text(title, style = pillTextStyle(), color = Color.White, modifier = Modifier.weight(1f))
        Box(Modifier.size(width = 38.dp, height = 24.dp), contentAlignment = Alignment.Center) {
            MochySwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.requiredSize(52.dp, 32.dp).scale(0.72f),
            )
        }
    }
}

@Composable
private fun MiniSegmented(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, enabled: Boolean) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(LabColors.Card)
            .padding(2.dp),
    ) {
        val segment = maxWidth / options.size.coerceAtLeast(1)
        val offset by animateDpAsState(segment * selectedIndex, spring(dampingRatio = 0.82f, stiffness = 520f), label = "miniSegment")
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .clip(RoundedCornerShape(11.dp))
                .background(Color.White),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    if (index == selectedIndex) Color.Black else Color.White,
                    tween(160),
                    label = "miniSegmentText",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, null, enabled = enabled) { onSelect(index) },
                ) {
                    Text(label, style = pillTextStyle(), color = color, maxLines = 1)
                }
            }
        }
    }
}
