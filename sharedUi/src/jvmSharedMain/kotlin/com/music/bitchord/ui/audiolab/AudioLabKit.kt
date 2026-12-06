package com.music.bitchord.ui.audiolab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.playback.audiolab.AudioTap
import com.music.bitchord.playback.audiolab.SpectrumAnalyzer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** True when the host screen is obscured (e.g. expanded player sheet covering the page). */
val LocalAudioLabObscured = compositionLocalOf { mutableStateOf(false) }

/** Exact Mochy Audio Lab color palette & 10 EQ node hues. */
object LabColors {
    val PageBackdrop = Color(0xFF141416)
    val SheetColor = Color.Black
    val HubCard = Color(0xFF222225)
    val Sketch = Color(0xFF6A6A70)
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
    val StatusDotOn = Color(0xFF8BE07A)
    val StatusDotOff = Color(0xFF5C5C63)
    val CardSurface = Color(0xFF1C1C1F)
    val CardEdge = Color(0xFF36363C)
    val CardPanel = Color(0xFF141416)
    val CardBars = Color(0xFF5A5A60)
    val CardInk = Color(0xFF7E7E84)

    val Nodes = listOf(
        Color(0xFFF28BA8),
        Color(0xFFF2A46B),
        Color(0xFFF2D46B),
        Color(0xFF8FD98B),
        Color(0xFF6BD9C4),
        Color(0xFF6BBAF2),
        Color(0xFF8C9EF2),
        Color(0xFFB98CF2),
        Color(0xFFE08CF2),
        Color(0xFFF26B6B),
    )

    fun node(index: Int): Color = Nodes[index.mod(Nodes.size)]
}

@Composable
fun labFontFamily(): FontFamily = MaterialTheme.typography.bodyLarge.fontFamily ?: FontFamily.SansSerif

fun Modifier.damageBoundary(): Modifier = graphicsLayer()

@Composable
fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 620f),
        label = "labPressBounce",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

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
fun LabStage(
    modifier: Modifier = Modifier,
    height: Dp = 132.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(LabColors.Stage)
            .border(1.dp, LabColors.StageLine, RoundedCornerShape(18.dp))
            .damageBoundary(),
        content = content,
    )
}

private val SwitchTrackWidth = 52.dp
private val SwitchTrackHeight = 32.dp
private val SwitchThumbSize = 24.dp
private val SwitchThumbInset = (SwitchTrackHeight - SwitchThumbSize) / 2
private val SwitchGrey = Color(0xFF8E8E93)

@Composable
fun LabSwitch(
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
        label = "labSwitchTrack",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) Color.Transparent else SwitchGrey.copy(alpha = 0.45f * alpha),
        animationSpec = animSpec,
        label = "labSwitchBorder",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color.White.copy(alpha = alpha) else SwitchGrey.copy(alpha = alpha),
        animationSpec = animSpec,
        label = "labSwitchThumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) SwitchTrackWidth - SwitchThumbSize - SwitchThumbInset else SwitchThumbInset,
        animationSpec = tween(150),
        label = "labSwitchOffset",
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
fun LabToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingDot: Boolean = false,
) {
    val fontFamily = labFontFamily()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingDot) {
            val dot by animateColorAsState(
                if (checked) Color.White else Color(0xFFD9D9DE),
                tween(200),
                label = "labDot",
            )
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .drawBehind { drawRect(dot) },
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = if (enabled) LabColors.Primary else LabColors.Faint,
            )
            if (subtitle != null) {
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
        LabSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun LabSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 0,
) {
    val fontFamily = labFontFamily()
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = if (enabled) LabColors.Primary else LabColors.Faint,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = if (enabled) LabColors.Primary else LabColors.Faint,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                disabledThumbColor = LabColors.Faint,
                disabledActiveTrackColor = LabColors.Faint,
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.08f),
            ),
        )
    }
}

@Composable
fun LabPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LabColors.Row)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
fun LabCollapsible(
    visible: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(220, 60)),
        exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)) + fadeOut(tween(140)),
    ) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
fun LabSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val fontFamily = labFontFamily()
    Row(
        modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            letterSpacing = 1.4.sp,
            color = LabColors.Secondary,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
fun LabTextAction(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val fontFamily = labFontFamily()
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled && !busy, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            val turn = if (busy) {
                rememberInfiniteTransition(label = "labBusy")
                    .animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing)), label = "turn")
            } else {
                null
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) Color.White else LabColors.Faint,
                modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = turn?.value ?: 0f },
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = if (enabled) Color.White else LabColors.Faint,
        )
    }
}

data class LabChip(val key: String, val label: String, val dot: Color? = null)

@Composable
fun LabChips(
    chips: List<LabChip>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: ((String) -> Unit)? = null,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        chips.forEach { chip ->
            key(chip.key) { LabChipPill(chip, chip.key == selectedKey, onSelect, onLongPress) }
        }
        trailing()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LabChipPill(
    chip: LabChip,
    selected: Boolean,
    onSelect: (String) -> Unit,
    onLongPress: ((String) -> Unit)?,
) {
    val fontFamily = labFontFamily()
    val bg by animateColorAsState(if (selected) Color.White else LabColors.Chip, tween(180), label = "chipBg")
    val fg by animateColorAsState(if (selected) Color.Black else Color.White, tween(180), label = "chipFg")
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(bg)
            .then(
                if (onLongPress != null) {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onSelect(chip.key) },
                        onLongClick = { onLongPress(chip.key) },
                    )
                } else {
                    Modifier.clickable(interaction, null) { onSelect(chip.key) }
                },
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chip.dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(chip.dot))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            chip.label,
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun LabSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
) {
    val fontFamily = labFontFamily()
    val safeIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(LabColors.Card)
            .border(1.dp, LabColors.StageLine, RoundedCornerShape(height / 2))
            .padding(4.dp),
    ) {
        val segment = maxWidth / options.size.coerceAtLeast(1)
        val offset by animateDpAsState(
            segment * safeIndex,
            spring(dampingRatio = 0.82f, stiffness = 520f),
            label = "labSegment",
        )
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .background(Color.White),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    if (index == safeIndex) Color.Black else Color.White,
                    tween(160),
                    label = "labSegText",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(height / 2))
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun animatedDim(off: Boolean): Float =
    animateFloatAsState(if (off) 0.45f else 1f, tween(220), label = "labDim").value

@Composable
fun rememberOnScreen(): MutableState<Boolean> = remember { mutableStateOf(true) }

@Composable
fun rememberPicturesHeld(onScreen: State<Boolean>): State<Boolean> {
    val obscured = LocalAudioLabObscured.current
    return remember(obscured, onScreen) {
        derivedStateOf { !onScreen.value || obscured.value }
    }
}

@Composable
fun rememberLabTime(held: State<Boolean>, moving: () -> Boolean = { true }): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    val currentMoving by rememberUpdatedState(moving)
    LaunchedEffect(held) {
        var last = 0L
        while (true) {
            if (held.value) {
                snapshotFlow { held.value }.first { !it }
                last = 0L
            }
            if (!currentMoving()) {
                delay(250)
                last = 0L
                continue
            }
            withFrameNanos { now ->
                if (last != 0L) time.floatValue += ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
            }
        }
    }
    return time
}

@Composable
fun Modifier.trackOnScreen(state: MutableState<Boolean>): Modifier {
    val viewHeight = rememberLabViewportHeightPx()
    return onGloballyPositioned { coords ->
        val bounds = coords.boundsInWindow()
        val visible = bounds.height > 0f && bounds.bottom > 0f && bounds.top < viewHeight
        if (visible != state.value) state.value = visible
    }
}

@Composable
fun ListenToAudio() {
    DisposableEffect(Unit) {
        AudioTap.listen()
        onDispose { AudioTap.stopListening() }
    }
}

class LevelFollower {
    private val scratch = FloatArray(1024)
    var level = 0f
        private set
    var punch = 0f
        private set
    private var slow = 0f

    fun update(dt: Float) {
        val now = AudioTap.level(scratch)
        level += (now - level) * (if (now > level) 0.5f else 0.12f)
        slow += (now - slow) * 0.03f
        val p = ((now - slow * 1.25f) * 6f).coerceIn(0f, 1f)
        punch = if (p > punch) p else (punch - dt * 3f).coerceAtLeast(0f)
    }
}

/** 56-band log-frequency spectrum for live Audio Lab bars (`24..18000 Hz`). */
class LabSpectrum(val count: Int) {
    private val analyzer = SpectrumAnalyzer(
        DoubleArray(count) { i -> 45.0 * (14_000.0 / 45.0).pow(i / (count - 1.0).coerceAtLeast(1.0)) },
    )
    val values = FloatArray(count)
    private var lastUpdateMs = 0L

    fun update() {
        val now = System.nanoTime() / 1_000_000L
        if (now - lastUpdateMs < 8) return
        val dt = if (lastUpdateMs == 0L) 0f else ((now - lastUpdateMs) / 1000f).coerceAtMost(0.05f)
        lastUpdateMs = now
        val live = analyzer.update()
        val idleTime = now / 1000f
        val up = 1f - exp(-dt * 30f)
        val down = 1f - exp(-dt * 7f)
        for (i in 0 until count) {
            val target = if (live) {
                val tilt = 14f * i / (count - 1f).coerceAtLeast(1f)
                ((analyzer.levels[i] + tilt + 66f) / 54f).coerceIn(0f, 1f)
            } else {
                0.17f + 0.1f * sin(idleTime * 1.3f + i * 0.62f) + 0.05f * sin(idleTime * 2.1f - i * 1.13f)
            }
            values[i] += (target - values[i]) * (if (target > values[i]) up else down)
        }
    }
}

@Composable
fun rememberLabSpectrum(count: Int): LabSpectrum = remember(count) { LabSpectrum(count) }

@Composable
fun LabBars(
    spectrum: LabSpectrum,
    hidden: State<Boolean>,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF4C4C52),
    resolution: Float = 1f,
    depth: Float = 0f,
    fill: Float = 0.5f,
    detail: Boolean = false,
) {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val paused = remember(held, hidden) { derivedStateOf { held.value || hidden.value } }
    val time = rememberLabTime(paused)
    val shown = remember { FloatArray(spectrum.count) }
    val lastSample = remember { floatArrayOf(-1f) }

    Canvas(modifier.trackOnScreen(onScreen)) {
        val t = time.value
        spectrum.update()
        val r = resolution.coerceIn(0f, 1f)
        val bars = (7 + (spectrum.count - 7) * r).roundToInt().coerceIn(1, spectrum.count)
        val hold = (1f - r) * 0.16f
        if (lastSample[0] < 0f || t - lastSample[0] >= hold || t < lastSample[0]) {
            lastSample[0] = t
            for (b in 0 until bars) {
                val from = b * spectrum.count / bars
                val to = ((b + 1) * spectrum.count / bars).coerceAtLeast(from + 1)
                var sum = 0f
                for (i in from until to) sum += spectrum.values[i]
                shown[b] = sum / (to - from)
            }
        }
        val levels = if (r >= 0.95f) 0 else (3 + 45 * r * r).roundToInt()

        if (depth > 0.01f) {
            for (layer in 2 downTo 1) {
                val shift = layer * 8.dp.toPx() * depth
                drawBars(shown, bars, levels, r, fill, detail, color.copy(alpha = color.alpha * 0.35f * depth / layer), shift, -shift)
            }
        }
        drawBars(shown, bars, levels, r, fill, detail, color, 0f, 0f)
    }
}

private fun DrawScope.drawBars(
    values: FloatArray,
    bars: Int,
    levels: Int,
    resolution: Float,
    fill: Float,
    detail: Boolean,
    color: Color,
    dx: Float,
    dy: Float,
) {
    val slot = size.width / bars
    val barWidth = (slot * fill).coerceAtLeast(1.dp.toPx())
    val maxHeight = size.height
    for (b in 0 until bars) {
        val q = if (levels == 0) values[b] else (values[b] * levels).roundToInt() / levels.toFloat()
        val x = b * slot + (slot - barWidth) / 2 + dx
        if (resolution < 0.45f) {
            val cell = barWidth
            val pitch = cell * 1.25f
            val count = ceil(q * maxHeight / pitch).toInt().coerceAtLeast(1)
            for (k in 0 until count) {
                drawRect(color, Offset(x, size.height - (k + 1) * pitch + dy), Size(cell, cell))
            }
        } else {
            val height = (q * maxHeight).coerceAtLeast(barWidth)
            drawRoundRect(
                color,
                Offset(x, size.height - height + dy),
                Size(barWidth, height),
                CornerRadius(barWidth / 2),
            )
            if (detail && resolution > 0.85f && b < bars - 1) {
                val between = (values[b] + values[b + 1]) / 2 * maxHeight * 0.7f
                val lineX = x + barWidth + (slot - barWidth) / 2
                drawLine(
                    color.copy(alpha = color.alpha * 0.55f * (resolution - 0.85f) / 0.15f),
                    Offset(lineX, size.height + dy),
                    Offset(lineX, size.height - between + dy),
                    1.dp.toPx(),
                )
            }
        }
    }
}

private val LabSelectShape = RoundedCornerShape(16.dp)
private val LabSelectColor = Color(0xFF141416)
private val LabSelectEdge = Color(0xFF2A2A2F)
private val LabSelectEdgeOpen = Color(0xFF3C3C42)

@Composable
fun LabSelect(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    mutedIndex: Int = 0,
    maxListHeight: Dp = 264.dp,
) {
    val fontFamily = labFontFamily()
    var open by rememberSaveable { mutableStateOf(false) }
    val chevron by animateFloatAsState(
        if (open) 180f else 0f,
        spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "labSelectChevron",
    )
    val edge by animateColorAsState(if (open) LabSelectEdgeOpen else LabSelectEdge, tween(180), label = "labSelectEdge")
    val listScroll = rememberScrollState()

    AudioLabBackHandler(enabled = open) { open = false }

    Column(
        modifier
            .fillMaxWidth()
            .clip(LabSelectShape)
            .background(LabSelectColor)
            .border(1.dp, edge, LabSelectShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable { open = !open }
                .padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = options.getOrNull(selectedIndex).orEmpty(),
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = if (selectedIndex == mutedIndex) LabColors.Secondary else LabColors.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = if (open) Color.White else LabColors.Secondary,
                modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = chevron },
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(240, easing = FastOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(tween(160, 40)),
            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(120)),
        ) {
            Column {
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(LabSelectEdge))
                Column(
                    Modifier
                        .heightIn(max = maxListHeight)
                        .verticalScroll(listScroll)
                        .padding(6.dp),
                ) {
                    options.forEachIndexed { index, label ->
                        val picked = index == selectedIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (picked) LabColors.Row else Color.Transparent)
                                .selectable(selected = picked, role = Role.RadioButton) {
                                    onSelect(index)
                                    open = false
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                fontFamily = fontFamily,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 15.sp,
                                color = if (picked) LabColors.Primary else LabColors.Secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (picked) {
                                Box(
                                    Modifier.size(20.dp).clip(CircleShape).background(Color.White),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PresetNameDialog(
    title: String,
    initialName: String,
    placeholder: String,
    takenNames: List<String>,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initialName) }
    val trimmed = text.trim()
    val taken = trimmed.isNotEmpty() &&
        !trimmed.equals(initialName.trim(), ignoreCase = true) &&
        takenNames.any { it.trim().equals(trimmed, ignoreCase = true) }
    val canSave = trimmed.isNotEmpty() && !taken

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LabColors.Card,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (onDelete != null) {
                    IconButton(onClick = {
                        onDelete()
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFFF8A80))
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 32) text = it },
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (taken) {
                    Text("A preset with this name already exists.", color = Color(0xFFFF8A80), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(trimmed)
                    onDismiss()
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LabColors.Secondary)
            }
        },
    )
}
