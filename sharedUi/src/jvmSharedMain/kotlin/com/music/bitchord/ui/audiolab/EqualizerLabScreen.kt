package com.music.bitchord.ui.audiolab

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.AutoEqCorrection
import com.music.bitchord.playback.audiolab.AutoEqFitter
import com.music.bitchord.playback.audiolab.AutoEqIndexState
import com.music.bitchord.playback.audiolab.AutoEqMeasurement
import com.music.bitchord.playback.audiolab.AutoEqModel
import com.music.bitchord.playback.audiolab.AutoEqTuning
import com.music.bitchord.playback.audiolab.FilterType
import com.music.bitchord.playback.audiolab.LabEqPreset
import com.music.bitchord.playback.audiolab.LabEqPresets
import com.music.bitchord.playback.audiolab.LabEqSettings
import com.music.bitchord.playback.audiolab.LabFormat
import com.music.bitchord.playback.audiolab.ParametricEqBand
import com.music.bitchord.playback.audiolab.ResponseCurve
import com.music.bitchord.playback.audiolab.SpectrumAnalyzer
import com.music.bitchord.playback.audiolab.AudioTap
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val GraphRangeDb = 12.0
private const val MinLog = 1.30103
private const val MaxLog = 4.30103
internal val GraphFrequencies: DoubleArray = ResponseCurve.logSpaced(220)
private val SpectrumBands = ResponseCurve.logSpaced(56, 24.0, 18_000.0)
private val GridFrequencies = listOf(20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10_000.0, 20_000.0)
private val GridLabels = listOf("20", "50", "100", "200", "500", "1k", "2k", "5k", "10k", "20k")

internal class Plot(val left: Float, val top: Float, val right: Float, val bottom: Float, val rangeDb: Double = GraphRangeDb) {
    fun x(f: Double): Float = left + ((log10(f) - MinLog) / (MaxLog - MinLog)).toFloat() * (right - left)
    fun frequencyAt(x: Float): Double = 10.0.pow(MinLog + ((x - left) / (right - left)).coerceIn(0f, 1f) * (MaxLog - MinLog))
    fun y(db: Double): Float = top + ((rangeDb - db) / (2 * rangeDb)).toFloat() * (bottom - top)
    fun gainAt(y: Float): Double = rangeDb - ((y - top) / (bottom - top)).coerceIn(0f, 1f) * 2 * rangeDb
}

private fun filterTypeLabel(type: FilterType): String = when (type) {
    FilterType.PK -> "Peak"
    FilterType.LSC -> "Low Shelf"
    FilterType.HSC -> "High Shelf"
    FilterType.LPQ -> "Low Pass"
    FilterType.HPQ -> "High Pass"
}

private fun ParametricEqBand.nodeGain(): Double = when (filterType) {
    FilterType.LPQ, FilterType.HPQ -> 0.0
    else -> gain
}

fun eqStatusLine(eq: LabEqSettings, presets: List<LabEqPreset>): String {
    if (!eq.enabled) return "Off"
    val curve = eq.presetId?.let { id ->
        LabEqPresets.BuiltIn.firstOrNull { it.id == id }?.name ?: presets.firstOrNull { it.id == id }?.name
    } ?: "Custom"
    val correction = eq.correction?.takeIf { eq.correctionEnabled }?.model
    return when {
        eq.isFlat -> "On · Flat"
        correction != null && eq.presetId == LabEqPresets.FlatId -> "On · $correction"
        correction != null -> "On · $curve + $correction"
        else -> "On · $curve"
    }
}

@Composable
fun EqualizerLabScreen(
    controller: AudioLabController,
    onBack: () -> Unit,
) {
    val state by controller.state.collectAsState()
    val eq = state.eq
    val presets = state.eqPresets
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedNode by rememberSaveable { mutableIntStateOf(0) }
    var nameDialog by remember { mutableStateOf<String?>(null) }

    ListenToAudio()

    fun takenNames(): List<String> = presets.map { it.name } + "Custom" + LabEqPresets.BuiltIn.map { it.name }

    AudioLabPage(
        title = LabTitle("Equal", "izer", firstSize = 46.sp, secondSize = 46.sp),
        onBack = onBack,
        subtitle = eqStatusLine(eq, presets),
    ) {
        LabCard(padding = 10.dp) {
            LabToggleRow(
                title = "Equalizer",
                subtitle = eqStatusLine(eq, presets),
                checked = eq.enabled,
                onCheckedChange = controller::setEqEnabled,
                leadingDot = true,
            )
        }
        Spacer(Modifier.height(14.dp))
        LabSegmented(options = listOf("Graph", "Bands", "AutoEQ"), selectedIndex = tab, onSelect = { tab = it })
        Spacer(Modifier.height(18.dp))

        val dim = animatedDim(!eq.enabled)
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(220, 60)) + slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 420f)) { it / 8 * dir }) togetherWith
                        fadeOut(tween(120))
                },
                label = "eqTab",
            ) { page ->
                Column(Modifier.fillMaxWidth()) {
                    when (page) {
                        0, 1 -> {
                            EqPresetsRow(
                                eq = eq,
                                presets = presets,
                                onPick = controller::applyEqPreset,
                                onReset = controller::resetEq,
                                onSave = { nameDialog = "" },
                                onEdit = { id -> nameDialog = id },
                            )
                            Spacer(Modifier.height(18.dp))
                            if (page == 0) {
                                EqGraphSection(
                                    nodes = eq.nodes,
                                    selected = selectedNode,
                                    onSelect = { selectedNode = it },
                                    onMove = { i, f, g -> controller.updateNode(i) { it.copy(frequency = f, gain = g) } },
                                    onAdd = { f, g -> controller.addNode(f, g).takeIf { it >= 0 }?.let { selectedNode = it } },
                                    onUpdate = controller::updateNode,
                                    onRemove = { i ->
                                        controller.removeNode(i)
                                        selectedNode = (i - 1).coerceAtLeast(0)
                                    },
                                    canAdd = eq.nodes.size < AudioLabController.MAX_NODES,
                                )
                            } else {
                                EqBandsSection(
                                    nodes = eq.nodes,
                                    onGain = { i, g -> controller.updateNode(i) { it.copy(gain = g) } },
                                )
                            }
                        }
                        else -> AutoEqTab(controller = controller, eq = eq)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            EqOutput(eq = eq, headroom = controller.autoHeadroom(eq), controller = controller)
        }
    }

    nameDialog?.let { target ->
        val editing = presets.firstOrNull { it.id == target }
        PresetNameDialog(
            title = if (editing != null) "Edit Preset" else "New Preset",
            initialName = editing?.name.orEmpty(),
            placeholder = "My curve",
            takenNames = takenNames(),
            onConfirm = { name ->
                if (editing != null) controller.renameEqPreset(editing.id, name) else controller.saveEqPreset(name)
            },
            onDelete = editing?.let { e -> { controller.deleteEqPreset(e.id) } },
            onDismiss = { nameDialog = null },
        )
    }
}

@Composable
private fun EqPresetsRow(
    eq: LabEqSettings,
    presets: List<LabEqPreset>,
    onPick: (String) -> Unit,
    onReset: () -> Unit,
    onSave: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val ownPicked = eq.presetId?.takeIf { id -> presets.any { it.id == id } }
    LabSectionLabel("Presets") {
        LabTextAction("Reset", Icons.Rounded.Refresh, onClick = onReset)
        if (ownPicked != null) LabTextAction("Edit", Icons.Rounded.Edit) { onEdit(ownPicked) }
        LabTextAction("Save", Icons.Rounded.Add, onClick = onSave)
    }
    val chips = buildList {
        if (eq.presetId == null) add(LabChip("custom", "Custom"))
        presets.forEach { add(LabChip(it.id, it.name, dot = Color.White)) }
        LabEqPresets.BuiltIn.forEach { add(LabChip(it.id, it.name)) }
    }
    LabChips(
        chips = chips,
        selectedKey = eq.presetId ?: "custom",
        onSelect = { if (it != "custom") onPick(it) },
        onLongPress = { id -> if (presets.any { it.id == id }) onEdit(id) },
    )
}

@Composable
private fun EqOutput(eq: LabEqSettings, headroom: Double, controller: AudioLabController) {
    LabSectionLabel("Output")
    LabCard(padding = 16.dp) {
        LabSlider(
            label = "Preamp",
            valueText = (if (eq.preamp > 0) "+" else "") + LabFormat.formatOneDecimal(eq.preamp) + " dB",
            value = eq.preamp.toFloat(),
            onValueChange = { controller.setEqPreamp((it * 2).roundToInt() / 2.0) },
            valueRange = -12f..6f,
        )
        Spacer(Modifier.height(6.dp))
        LabToggleRow(
            title = "Auto Preamp",
            subtitle = if (eq.autoPreamp) {
                if (headroom < -0.05) "Lowering by ${LabFormat.formatOneDecimal(-headroom)} dB to prevent clipping"
                else "No headroom needed"
            } else {
                "Off — boosts may clip"
            },
            checked = eq.autoPreamp,
            onCheckedChange = controller::setAutoPreamp,
        )
    }
}

// ---- Graph editor --------------------------------------------------------------------------

@Composable
fun EqGraphSection(
    nodes: List<ParametricEqBand>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, frequency: Double, gain: Double) -> Unit,
    onAdd: (frequency: Double, gain: Double) -> Unit,
    onUpdate: (index: Int, transform: (ParametricEqBand) -> ParametricEqBand) -> Unit,
    onRemove: (Int) -> Unit,
    canAdd: Boolean,
) {
    val index = selected.coerceIn(0, (nodes.size - 1).coerceAtLeast(0))
    val fontFamily = labFontFamily()
    LabSectionLabel("Graph Editor")
    LabCard(padding = 12.dp) {
        val node = nodes.getOrNull(index)
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "FREQUENCY RESPONSE",
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.2.sp,
                color = LabColors.Secondary,
                modifier = Modifier.weight(1f),
            )
            if (node != null) {
                Text(
                    "${LabFormat.frequencyLabel(node.frequency)} ${LabFormat.gainLabel(node.nodeGain())}",
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = LabColors.node(index),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        EqGraph(nodes = nodes, selected = index, onSelect = onSelect, onMove = onMove, onAdd = onAdd)
        Spacer(Modifier.height(10.dp))
        Text(
            "Drag a node to shape it · double-tap empty space to add one",
            fontFamily = fontFamily,
            fontSize = 12.sp,
            color = LabColors.Faint,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
    Spacer(Modifier.height(12.dp))

    val order = nodes.indices.sortedBy { nodes[it].frequency }
    LabChips(
        chips = order.map { LabChip(it.toString(), LabFormat.frequencyLabel(nodes[it].frequency), LabColors.node(it)) },
        selectedKey = index.toString(),
        onSelect = { onSelect(it.toInt()) },
        trailing = {
            if (canAdd) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(LabColors.Chip)
                        .clickable { onAdd(freeFrequency(nodes), 0.0) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, "Add band", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        },
    )
    Spacer(Modifier.height(12.dp))

    val node = nodes.getOrNull(index) ?: return
    NodeDetail(
        node = node,
        color = LabColors.node(index),
        canRemove = nodes.size > 1,
        onUpdate = { onUpdate(index, it) },
        onRemove = { onRemove(index) },
    )
}

private fun freeFrequency(nodes: List<ParametricEqBand>): Double {
    val logs = (nodes.map { log10(it.frequency) } + MinLog + MaxLog).sorted()
    var best = 3.0
    var widest = -1.0
    for (i in 0 until logs.size - 1) {
        val gap = logs[i + 1] - logs[i]
        if (gap > widest) {
            widest = gap
            best = (logs[i] + logs[i + 1]) / 2
        }
    }
    return 10.0.pow(best).roundToInt().toDouble()
}

@Composable
private fun EqGraph(
    nodes: List<ParametricEqBand>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, frequency: Double, gain: Double) -> Unit,
    onAdd: (frequency: Double, gain: Double) -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val curve = remember { ResponseCurve(GraphFrequencies) }
    val perNode = remember(nodes) {
        nodes.map { n -> DoubleArray(GraphFrequencies.size).also { if (n.enabled) curve.accumulate(n, it) } }
    }
    val total = remember(perNode) {
        DoubleArray(GraphFrequencies.size).also { sum -> perNode.forEach { r -> for (i in sum.indices) sum[i] += r[i] } }
    }
    val analyzer = remember { SpectrumAnalyzer(SpectrumBands) }
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val time = rememberLabTime(held) { AudioTap.isLive || analyzer.levels.any { it > -89f } }
    val lastSpectrumTime = remember { floatArrayOf(-1f) }

    val currentNodes by rememberUpdatedState(nodes)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnAdd by rememberUpdatedState(onAdd)
    var dragging by remember { mutableIntStateOf(-1) }
    val selectedPulse by animateFloatAsState(
        if (dragging >= 0) 1f else 0f,
        spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "eqDrag",
    )

    val fontFamily = labFontFamily()
    val labelStyle = TextStyle(fontFamily = fontFamily, fontSize = 10.sp, color = LabColors.Faint)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LabColors.Stage)
            .border(1.dp, LabColors.StageLine, RoundedCornerShape(18.dp))
            .damageBoundary()
            .trackOnScreen(onScreen)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        val plot = Plot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 24.dp.toPx())
                        val hit = nearest(currentNodes, plot, pos, 44.dp.toPx())
                        if (hit >= 0) currentOnSelect(hit)
                    },
                    onDoubleTap = { pos ->
                        val plot = Plot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 24.dp.toPx())
                        if (nearest(currentNodes, plot, pos, 30.dp.toPx()) < 0) {
                            currentOnAdd(plot.frequencyAt(pos.x).roundToInt().toDouble(), snap(plot.gainAt(pos.y)))
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val plot = Plot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 24.dp.toPx())
                    val hit = nearest(currentNodes, plot, down.position, 30.dp.toPx())
                    if (hit < 0) return@awaitEachGesture
                    down.consume()
                    currentOnSelect(hit)
                    dragging = hit
                    val grabbed = currentNodes[hit]
                    val dx = down.position.x - plot.x(grabbed.frequency)
                    val dy = down.position.y - plot.y(grabbed.nodeGain())
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val f = plot.frequencyAt(change.position.x - dx).roundToInt().toDouble()
                            val g = snap(plot.gainAt(change.position.y - dy))
                            currentOnMove(hit, f, g)
                        }
                    } finally {
                        dragging = -1
                    }
                }
            },
    ) {
        val plot = Plot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 24.dp.toPx())
        drawGrid(plot, measurer, labelStyle)

        val t = time.value
        if (t != lastSpectrumTime[0]) {
            lastSpectrumTime[0] = t
            analyzer.update()
        }
        drawSpectrum(plot, analyzer.levels)

        clipRect(plot.left, plot.top, plot.right, plot.bottom) {
            val zero = plot.y(0.0)
            perNode.forEachIndexed { i, response ->
                if (!nodes[i].enabled) return@forEachIndexed
                val color = LabColors.node(i)
                val emphasis = if (i == selected) 1f else 0.55f
                val path = curvePath(plot, response)
                val fill = Path().apply {
                    addPath(path)
                    lineTo(plot.right, zero)
                    lineTo(plot.left, zero)
                    close()
                }
                drawPath(fill, color.copy(alpha = 0.16f * emphasis))
                drawPath(path, color.copy(alpha = 0.75f * emphasis), style = Stroke(width = 1.2.dp.toPx()))
            }
            drawPath(
                curvePath(plot, total),
                Color.White,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        nodes.forEachIndexed { i, n ->
            val center = Offset(plot.x(n.frequency), plot.y(n.nodeGain().coerceIn(-GraphRangeDb, GraphRangeDb)))
            val color = if (n.enabled) LabColors.node(i) else LabColors.Faint
            val isSelected = i == selected
            val r = (if (isSelected) 8.5.dp else 6.5.dp).toPx() + if (isSelected) 3.dp.toPx() * selectedPulse else 0f
            if (isSelected) drawCircle(color.copy(alpha = 0.18f + 0.1f * selectedPulse), r * 2.1f, center)
            drawCircle(Color.Black, r + 2.dp.toPx(), center)
            drawCircle(color, r, center)
            if (isSelected) drawCircle(Color.White, r + 2.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
        }
    }
}

private fun snap(db: Double): Double {
    val g = (db * 10).roundToInt() / 10.0
    return if (abs(g) < 0.35) 0.0 else g.coerceIn(-GraphRangeDb, GraphRangeDb)
}

private fun nearest(nodes: List<ParametricEqBand>, plot: Plot, pos: Offset, radius: Float): Int {
    var best = -1
    var bestD = radius
    nodes.forEachIndexed { i, n ->
        val d = hypot(pos.x - plot.x(n.frequency), pos.y - plot.y(n.nodeGain().coerceIn(-GraphRangeDb, GraphRangeDb)))
        if (d < bestD) {
            bestD = d
            best = i
        }
    }
    return best
}

internal fun curvePath(plot: Plot, response: DoubleArray, frequencies: DoubleArray = GraphFrequencies): Path {
    val path = Path()
    for (i in frequencies.indices) {
        val x = plot.x(frequencies[i])
        val y = plot.y(response[i])
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

internal fun DrawScope.drawGrid(
    plot: Plot,
    measurer: TextMeasurer,
    style: TextStyle,
    yLabels: List<Pair<Double, String>> = listOf(12.0 to "+12", 6.0 to "+6", 0.0 to "0", -6.0 to "-6", -12.0 to "-12"),
) {
    val line = Color.White.copy(alpha = 0.06f)
    yLabels.forEach { (db, label) ->
        val y = plot.y(db)
        drawLine(if (db == 0.0) Color.White.copy(alpha = 0.16f) else line, Offset(plot.left, y), Offset(plot.right, y), 1.dp.toPx())
        val layout = measurer.measure(label, style)
        drawText(layout, topLeft = Offset(plot.left - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f))
    }
    GridFrequencies.forEachIndexed { i, f ->
        val x = plot.x(f)
        drawLine(line, Offset(x, plot.top), Offset(x, plot.bottom), 1.dp.toPx())
        val layout = measurer.measure(GridLabels[i], style)
        val lx = (x - layout.size.width / 2f).coerceIn(plot.left - 4.dp.toPx(), plot.right - layout.size.width.toFloat())
        drawText(layout, topLeft = Offset(lx, plot.bottom + 6.dp.toPx()))
    }
}

private fun DrawScope.drawSpectrum(plot: Plot, levels: FloatArray) {
    val height = (plot.bottom - plot.top) * 0.55f
    val path = Path()
    var any = false
    for (i in levels.indices) {
        val v = ((levels[i] + 78f) / 66f).coerceIn(0f, 1f)
        if (v > 0.01f) any = true
        val x = plot.x(SpectrumBands[i])
        val y = plot.bottom - v * height
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    if (!any) return
    val stroke = Path().apply { addPath(path) }
    path.lineTo(plot.right, plot.bottom)
    path.lineTo(plot.left, plot.bottom)
    path.close()
    drawPath(
        path,
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.01f)),
            startY = plot.bottom - height,
            endY = plot.bottom,
        ),
    )
    drawPath(stroke, Color.White.copy(alpha = 0.12f), style = Stroke(1.dp.toPx()))
}

@Composable
private fun NodeDetail(
    node: ParametricEqBand,
    color: Color,
    canRemove: Boolean,
    onUpdate: ((ParametricEqBand) -> ParametricEqBand) -> Unit,
    onRemove: () -> Unit,
) {
    val fontFamily = labFontFamily()
    LabCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Node · ${LabFormat.frequencyLabel(node.frequency)}",
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color.White,
                )
                Text(
                    "${filterTypeLabel(node.filterType).lowercase()} · Q ${LabFormat.formatOneDecimal(node.q)}" +
                        if (node.filterType == FilterType.LPQ || node.filterType == FilterType.HPQ) "" else " · ${LabFormat.gainLabel(node.gain)}",
                    fontFamily = fontFamily,
                    fontSize = 13.sp,
                    color = LabColors.Secondary,
                )
            }
            LabSwitch(checked = node.enabled, onCheckedChange = { on -> onUpdate { it.copy(enabled = on) } })
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(FilterType.LSC, FilterType.PK, FilterType.HSC).forEach { type ->
                val picked = node.filterType == type
                val bg by animateColorAsState(if (picked) Color(0xFFD1D1D6) else Color.Black, tween(160), label = "eqType")
                val fg by animateColorAsState(if (picked) Color.Black else Color.White, tween(160), label = "eqTypeText")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .border(1.dp, if (picked) Color.Transparent else LabColors.StageLine, RoundedCornerShape(14.dp))
                        .clickable {
                            onUpdate { it.copy(filterType = type, q = if (type == FilterType.PK) it.q else 0.7) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(filterTypeLabel(type), fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = fg)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        LabSlider(
            label = "Gain",
            valueText = LabFormat.gainLabel(node.gain),
            value = node.gain.toFloat(),
            onValueChange = { v -> onUpdate { it.copy(gain = snap(v.toDouble())) } },
            valueRange = -GraphRangeDb.toFloat()..GraphRangeDb.toFloat(),
        )
        Spacer(Modifier.height(10.dp))
        LabSlider(
            label = "Frequency",
            valueText = if (node.frequency >= 1000) "${LabFormat.formatTwoDecimals(node.frequency / 1000)} kHz" else "${node.frequency.roundToInt()} Hz",
            value = log10(node.frequency).toFloat(),
            onValueChange = { v -> onUpdate { it.copy(frequency = 10.0.pow(v.toDouble()).roundToInt().toDouble()) } },
            valueRange = MinLog.toFloat()..MaxLog.toFloat(),
        )
        Spacer(Modifier.height(10.dp))
        LabSlider(
            label = "Q",
            valueText = LabFormat.formatTwoDecimals(node.q),
            value = log10(node.q).toFloat(),
            onValueChange = { v -> onUpdate { it.copy(q = (10.0.pow(v.toDouble()) * 100).roundToInt() / 100.0) } },
            valueRange = -1f..1f,
        )
        if (canRemove) {
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LabColors.Row)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Text("Remove Node", fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color(0xFFFF8A80))
            }
        }
    }
}

// ---- Bands editor --------------------------------------------------------------------------

@Composable
fun EqBandsSection(
    nodes: List<ParametricEqBand>,
    onGain: (index: Int, gain: Double) -> Unit,
) {
    LabSectionLabel("Bands")
    LabCard(padding = 12.dp) {
        BandSliders(nodes, onGain)
        Spacer(Modifier.height(10.dp))
        Text(
            "Sweep a finger across the sliders to draw a curve",
            fontFamily = labFontFamily(),
            fontSize = 12.sp,
            color = LabColors.Faint,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

@Composable
private fun BandSliders(nodes: List<ParametricEqBand>, onGain: (Int, Double) -> Unit) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val columns = remember(nodes) {
        nodes.indices.filter { nodes[it].filterType != FilterType.LPQ && nodes[it].filterType != FilterType.HPQ }
            .sortedBy { nodes[it].frequency }
    }
    val currentNodes by rememberUpdatedState(nodes)
    val currentColumns by rememberUpdatedState(columns)
    val currentOnGain by rememberUpdatedState(onGain)
    var active by remember { mutableIntStateOf(-1) }

    val fontFamily = labFontFamily()
    val valueStyle = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = LabColors.Secondary)
    val freqStyle = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = LabColors.Faint)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LabColors.Stage)
            .border(1.dp, LabColors.StageLine, RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val top = 30.dp.toPx()
                    val bottom = size.height - 30.dp.toPx()
                    val cols = currentColumns
                    if (cols.isEmpty()) return@awaitEachGesture
                    val colWidth = size.width / cols.size
                    fun columnAt(x: Float) = (x / colWidth).toInt().coerceIn(0, cols.size - 1)
                    fun gainAt(y: Float): Double {
                        val g = GraphRangeDb - ((y - top) / (bottom - top)).coerceIn(0f, 1f) * 2 * GraphRangeDb
                        val r = (g * 2).roundToInt() / 2.0
                        return if (abs(r) < 0.5) 0.0 else r
                    }
                    var lastCol = columnAt(down.position.x)
                    var lastGain = gainAt(down.position.y)
                    active = lastCol
                    currentOnGain(cols[lastCol], lastGain)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val col = columnAt(change.position.x)
                            val gain = gainAt(change.position.y)
                            if (col != lastCol) {
                                val dir = if (col > lastCol) 1 else -1
                                var c = lastCol + dir
                                while (c != col) {
                                    val t = (c - lastCol).toDouble() / (col - lastCol)
                                    currentOnGain(cols[c], ((lastGain + (gain - lastGain) * t) * 2).roundToInt() / 2.0)
                                    c += dir
                                }
                            }
                            if (currentNodes[cols[col]].gain != gain) currentOnGain(cols[col], gain)
                            lastCol = col
                            lastGain = gain
                            active = col
                        }
                    } finally {
                        active = -1
                    }
                }
            },
    ) {
        if (columns.isEmpty()) return@Canvas
        val top = 30.dp.toPx()
        val bottom = size.height - 30.dp.toPx()
        val colWidth = size.width / columns.size
        fun y(db: Double) = top + ((GraphRangeDb - db) / (2 * GraphRangeDb)).toFloat() * (bottom - top)
        val zero = y(0.0)

        drawLine(
            Color.White.copy(alpha = 0.14f),
            Offset(10.dp.toPx(), zero),
            Offset(size.width - 10.dp.toPx(), zero),
            1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
        )

        val points = columns.mapIndexed { c, i -> Offset(colWidth * (c + 0.5f), y(nodes[i].gain)) }
        if (points.size > 1) {
            val path = Path().apply {
                moveTo(points[0].x, points[0].y)
                for (k in 0 until points.size - 1) {
                    val p0 = points[(k - 1).coerceAtLeast(0)]
                    val p1 = points[k]
                    val p2 = points[k + 1]
                    val p3 = points[(k + 2).coerceAtMost(points.size - 1)]
                    cubicTo(
                        p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
                        p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
                        p2.x, p2.y,
                    )
                }
            }
            drawPath(path, Color.White.copy(alpha = 0.28f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }

        val trackWidth = 4.dp.toPx()
        columns.forEachIndexed { c, i ->
            val node = nodes[i]
            val cx = colWidth * (c + 0.5f)
            val isActive = c == active
            val color = if (node.enabled) LabColors.node(i) else LabColors.Faint
            drawRoundRect(
                Color.White.copy(alpha = 0.08f),
                Offset(cx - trackWidth / 2, top),
                androidx.compose.ui.geometry.Size(trackWidth, bottom - top),
                androidx.compose.ui.geometry.CornerRadius(trackWidth / 2),
            )
            val gy = y(node.gain)
            drawRoundRect(
                color.copy(alpha = if (node.enabled) 0.9f else 0.4f),
                Offset(cx - trackWidth / 2, minOf(gy, zero)),
                androidx.compose.ui.geometry.Size(trackWidth, abs(gy - zero)),
                androidx.compose.ui.geometry.CornerRadius(trackWidth / 2),
            )
            val thumbW = (if (isActive) 28.dp else 24.dp).toPx()
            val thumbH = (if (isActive) 14.dp else 12.dp).toPx()
            drawRoundRect(
                Color.White,
                Offset(cx - thumbW / 2, gy - thumbH / 2),
                androidx.compose.ui.geometry.Size(thumbW, thumbH),
                androidx.compose.ui.geometry.CornerRadius(thumbH / 2),
            )
            val gainText = (if (node.gain > 0) "+" else "") +
                if (node.gain == node.gain.roundToInt().toDouble()) node.gain.roundToInt().toString() else LabFormat.formatOneDecimal(node.gain)
            val value = measurer.measure(gainText, if (isActive) valueStyle.copy(color = Color.White) else valueStyle)
            drawText(value, topLeft = Offset(cx - value.size.width / 2f, top - value.size.height - 8.dp.toPx()))
            val freq = measurer.measure(LabFormat.frequencyLabel(node.frequency).removeSuffix("Hz"), freqStyle)
            drawText(freq, topLeft = Offset(cx - freq.size.width / 2f, bottom + 9.dp.toPx()))
        }
    }
}

// ---- AutoEQ --------------------------------------------------------------------------------

private val OriginalColor = Color(0xFF6B9BF2)
private val CorrectedColor = Color(0xFFF28BA8)
private val TargetColor = Color(0xFF9A9AA0)

@Composable
private fun AutoEqTab(controller: AudioLabController, eq: LabEqSettings) {
    LaunchedEffect(Unit) { controller.openAutoEq() }
    val measurement by controller.autoEqMeasurement.collectAsState()
    val busy by controller.autoEqBusy.collectAsState()
    val error by controller.autoEqError.collectAsState()
    val correction = eq.correction
    val fontFamily = labFontFamily()

    LabSectionLabel("Headphone Correction")
    LabCard(padding = 12.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "FREQUENCY RESPONSE",
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.2.sp,
                color = LabColors.Secondary,
                modifier = Modifier.weight(1f),
            )
            Legend(OriginalColor, "Original")
            Spacer(Modifier.width(10.dp))
            Legend(TargetColor, "Target")
            Spacer(Modifier.width(10.dp))
            Legend(CorrectedColor, "Corrected")
        }
        Spacer(Modifier.height(8.dp))
        ResponseGraph(
            measurement = measurement.takeIf { correction != null && it?.entry?.path == correction.path },
            correction = correction,
        )
    }

    if (correction != null) {
        Spacer(Modifier.height(12.dp))
        SelectedHeadphone(
            correction = correction,
            enabled = eq.correctionEnabled,
            fitting = busy == "fit",
            canTune = measurement?.entry?.path == correction.path,
            controller = controller,
        )
    }

    AnimatedVisibility(error != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Text(error.orEmpty(), fontFamily = fontFamily, fontSize = 13.sp, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 10.dp, start = 6.dp))
    }

    Spacer(Modifier.height(14.dp))
    AutoEqDatabase(controller = controller, selectedPath = correction?.path, loadingPath = busy)
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, fontFamily = labFontFamily(), fontSize = 11.sp, color = LabColors.Secondary)
    }
}

@Composable
private fun ResponseGraph(measurement: AutoEqMeasurement?, correction: AutoEqCorrection?) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val fontFamily = labFontFamily()
    val style = TextStyle(fontFamily = fontFamily, fontSize = 10.sp, color = LabColors.Faint)
    val appear by animateFloatAsState(if (measurement != null) 1f else 0f, tween(600), label = "autoEqAppear")

    val curves = remember(measurement, correction) {
        if (measurement == null || correction == null) return@remember null
        val f = measurement.frequencies
        val response = ResponseCurve(f).response(correction.filters)
        val target = AutoEqFitter.tunedTarget(f, measurement.target, correction.tuning)
        val corrected = DoubleArray(f.size) { measurement.raw[it] + response[it] }
        fun mid(a: DoubleArray): Double {
            val idx = f.indices.filter { f[it] in 300.0..3000.0 }
            return if (idx.isEmpty()) 0.0 else idx.map { a[it] }.average()
        }
        val offRaw = mid(target) - mid(measurement.raw)
        val offCorrected = mid(target) - mid(corrected)
        val raw = DoubleArray(f.size) { measurement.raw[it] + offRaw }
        val cor = DoubleArray(f.size) { corrected[it] + offCorrected }
        val all = raw + target + cor
        val lo = floor((all.minOrNull() ?: -10.0) / 5) * 5 - 5
        val hi = ceil((all.maxOrNull() ?: 10.0) / 5) * 5 + 5
        Triple(Triple(raw, target, cor), lo, hi)
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LabColors.Stage)
            .border(1.dp, LabColors.StageLine, RoundedCornerShape(18.dp))
            .damageBoundary(),
    ) {
        val data = curves
        val lo = data?.second ?: -15.0
        val hi = data?.third ?: 15.0
        val range = (hi - lo) / 2
        val centre = (hi + lo) / 2
        val plot = Plot(30.dp.toPx(), 10.dp.toPx(), size.width - 10.dp.toPx(), size.height - 24.dp.toPx(), rangeDb = range)
        val step = if (range > 20) 10.0 else 5.0
        val labels = generateSequence(ceil(lo / step) * step) { it + step }
            .takeWhile { it <= hi }
            .map { (it - centre) to it.toInt().toString() }
            .toList()
        drawGrid(plot, measurer, style, labels)
        if (data == null || measurement == null) return@Canvas
        val (raw, target, cor) = data.first
        val f = measurement.frequencies
        fun shifted(a: DoubleArray) = DoubleArray(a.size) { a[it] - centre }
        clipRect(plot.left, plot.top, plot.left + (plot.right - plot.left) * appear, plot.bottom) {
            drawPath(
                curvePath(plot, shifted(target), f),
                TargetColor,
                style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
            )
            drawPath(curvePath(plot, shifted(raw), f), OriginalColor, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            drawPath(curvePath(plot, shifted(cor), f), CorrectedColor, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
    if (measurement == null) {
        Text(
            if (correction == null) "Pick your headphones below to correct their sound" else "Loading ${correction.model}…",
            fontFamily = fontFamily,
            fontSize = 12.sp,
            color = LabColors.Faint,
            modifier = Modifier.padding(top = 10.dp, start = 6.dp),
        )
    }
}

@Composable
private fun SelectedHeadphone(
    correction: AutoEqCorrection,
    enabled: Boolean,
    fitting: Boolean,
    canTune: Boolean,
    controller: AudioLabController,
) {
    val fontFamily = labFontFamily()
    LabCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF2C2C2E)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Headphones, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(correction.model, fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull("by ${correction.source}", correction.rig, "${correction.filters.size} filters").joinToString(" · "),
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    color = LabColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (fitting) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        LabToggleRow(title = "Apply Correction", checked = enabled, onCheckedChange = controller::setCorrectionEnabled)
        Spacer(Modifier.height(10.dp))

        val tuning = correction.tuning
        Column(Modifier.graphicsLayer { alpha = if (canTune) 1f else 0.4f }) {
            LabSectionLabel("Filter Bands")
            LabChips(
                chips = AutoEqTuning.BandChoices.map { LabChip(it.toString(), "$it bands") },
                selectedKey = tuning.bands.toString(),
                onSelect = { key -> if (canTune) controller.tuneAutoEq { it.copy(bands = key.toInt()) } },
            )
            Spacer(Modifier.height(12.dp))
            LabSectionLabel("Correct Up To")
            LabChips(
                chips = AutoEqTuning.MaxHzChoices.map { LabChip(it.toString(), "${it / 1000} kHz") },
                selectedKey = tuning.maxHz.toString(),
                onSelect = { key -> if (canTune) controller.tuneAutoEq { it.copy(maxHz = key.toInt()) } },
            )
            Spacer(Modifier.height(12.dp))
            LabSlider(
                label = "Bass",
                valueText = (if (tuning.bassDb > 0) "+" else "") + "${tuning.bassDb.roundToInt()} dB",
                value = tuning.bassDb.toFloat(),
                onValueChange = { v -> if (canTune) controller.tuneAutoEq { it.copy(bassDb = v.roundToInt().toDouble()) } },
                valueRange = -6f..6f,
                enabled = canTune,
            )
            Spacer(Modifier.height(6.dp))
            LabSlider(
                label = "Tilt",
                valueText = (if (tuning.tiltDbPerOctave > 0) "+" else "") + LabFormat.formatOneDecimal(tuning.tiltDbPerOctave) + " dB/oct",
                value = tuning.tiltDbPerOctave.toFloat(),
                onValueChange = { v -> if (canTune) controller.tuneAutoEq { it.copy(tiltDbPerOctave = (v * 10).roundToInt() / 10.0) } },
                valueRange = -1f..1f,
                enabled = canTune,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!tuning.isDefault) {
                LabTextAction("Use AutoEQ Fit", Icons.Rounded.Refresh, enabled = canTune) { controller.tuneAutoEq { AutoEqTuning() } }
            }
            Spacer(Modifier.weight(1f))
            LabTextAction("Remove", Icons.Rounded.Close) { controller.clearCorrection() }
        }
    }
}

@Composable
private fun AutoEqDatabase(controller: AudioLabController, selectedPath: String?, loadingPath: String?) {
    val index by controller.autoEqIndex.collectAsState()
    val results by controller.autoEqResults.collectAsState()
    val query by controller.autoEqQuery.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf<String?>(null) }
    val fontFamily = labFontFamily()

    LabCard(padding = 14.dp) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("AutoEQ Database", fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                Text("Measured corrections for thousands of headphones", fontFamily = fontFamily, fontSize = 12.sp, color = LabColors.Secondary)
            }
            val ready = index as? AutoEqIndexState.Ready
            if (ready != null) {
                Text("${ready.models.size} models", fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = LabColors.Secondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(LabColors.Row)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text("Search headphones…", fontFamily = fontFamily, fontSize = 15.sp, color = LabColors.Faint)
                }
                BasicTextField(
                    value = query,
                    onValueChange = {
                        controller.autoEqQuery.value = it
                        scope.launch { listState.scrollToItem(0) }
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = fontFamily, fontSize = 15.sp, color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    "Clear",
                    tint = LabColors.Secondary,
                    modifier = Modifier.size(18.dp).clip(CircleShape).clickable { controller.autoEqQuery.value = "" },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(LabColors.Stage)
                .border(1.dp, LabColors.StageLine, RoundedCornerShape(18.dp)),
        ) {
            when (val state = index) {
                AutoEqIndexState.Loading -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(7) { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(LabColors.Row))
                            Spacer(Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.height(12.dp).width((120 + (i * 37) % 90).dp).clip(RoundedCornerShape(6.dp)).background(LabColors.Row))
                                Box(Modifier.height(9.dp).width(70.dp).clip(RoundedCornerShape(5.dp)).background(LabColors.Chip))
                            }
                        }
                    }
                }
                is AutoEqIndexState.Failed -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.message, fontFamily = fontFamily, fontSize = 14.sp, color = LabColors.Secondary)
                    Spacer(Modifier.height(12.dp))
                    LabTextAction("Try Again", Icons.Rounded.Refresh) { controller.loadAutoEqIndex(refresh = true) }
                }
                is AutoEqIndexState.Ready -> {
                    if (results.isEmpty()) {
                        Text("No match for \"$query\"", fontFamily = fontFamily, fontSize = 14.sp, color = LabColors.Secondary, modifier = Modifier.align(Alignment.Center))
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(results, key = { it.name }) { model ->
                            ModelRow(
                                model = model,
                                expanded = expanded == model.name,
                                selectedPath = selectedPath,
                                loadingPath = loadingPath,
                                onClick = {
                                    if (model.entries.size == 1) controller.selectAutoEq(model.entries.first())
                                    else expanded = if (expanded == model.name) null else model.name
                                },
                                onPick = controller::selectAutoEq,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelRow(
    model: AutoEqModel,
    expanded: Boolean,
    selectedPath: String?,
    loadingPath: String?,
    onClick: () -> Unit,
    onPick: (com.music.bitchord.playback.audiolab.AutoEqEntry) -> Unit,
) {
    val fontFamily = labFontFamily()
    val picked = model.entries.any { it.path == selectedPath }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Headphones, null, tint = LabColors.Secondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(model.name, fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (model.entries.size == 1) model.entries.first().sourceLabel else "${model.entries.size} profiles",
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    color = LabColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                model.entries.size == 1 && loadingPath == model.entries.first().path ->
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                picked && model.entries.size == 1 -> Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        if (expanded) {
            model.entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 44.dp, end = 10.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (entry.path == selectedPath) LabColors.RowSelected else LabColors.Row)
                        .clickable { onPick(entry) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(entry.sourceLabel, fontFamily = fontFamily, fontSize = 13.sp, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    when {
                        loadingPath == entry.path -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        entry.path == selectedPath -> Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
