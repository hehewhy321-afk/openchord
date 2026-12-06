package com.music.bitchord.ui.audiolab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.LabFormat
import com.music.bitchord.playback.audiolab.StageBox
import com.music.bitchord.playback.audiolab.StageListener
import com.music.bitchord.playback.audiolab.StagePresets
import com.music.bitchord.playback.audiolab.StageSettings
import com.music.bitchord.playback.audiolab.StageSource
import com.music.bitchord.playback.audiolab.StageSpeakers
import com.music.bitchord.playback.audiolab.StageWalls
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal const val ListenerKey = -1
private const val DefaultCameraYaw = -28f
private const val DefaultCameraPitch = 24f
private const val CameraDistance = 3.4f
private const val HeadSize = 0.085f

internal fun stageSourceColor(source: StageSource): Color = when (source) {
    StageSource.Vocal -> Color(0xFFF2D46B)
    StageSource.Center -> Color(0xFFF2A46B)
    StageSource.Left -> Color(0xFF6BBAF2)
    StageSource.Right -> Color(0xFFF28BA8)
    StageSource.Ambience -> Color(0xFF6BD9C4)
    StageSource.Sub -> Color(0xFFB98CF2)
}

internal fun stageSourceLabel(source: StageSource): String = when (source) {
    StageSource.Vocal -> "Vocal"
    StageSource.Center -> "Center"
    StageSource.Left -> "Left"
    StageSource.Right -> "Right"
    StageSource.Ambience -> "Ambience"
    StageSource.Sub -> "Sub"
}

internal class Projected(val point: Offset, val depth: Float, val scale: Float)

internal class StageView(size: Size, box: StageBox, yawDegrees: Float, pitchDegrees: Float) {
    private val unit = 1f / max(box.width, max(box.depth, box.height)) * 2f
    val halfX = box.width / 2 * unit
    val halfY = box.height / 2 * unit
    val halfZ = box.depth / 2 * unit

    private val yawCos = cos(Math.toRadians(yawDegrees.toDouble())).toFloat()
    private val yawSin = sin(Math.toRadians(yawDegrees.toDouble())).toFloat()
    private val pitchCos = cos(Math.toRadians(pitchDegrees.toDouble())).toFloat()
    private val pitchSin = sin(Math.toRadians(pitchDegrees.toDouble())).toFloat()
    private val center = Offset(size.width / 2, size.height / 2)

    private val focal: Float = run {
        val radius = sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ)
        min(size.width, size.height) / 2 * 1.08f * sqrt((CameraDistance * CameraDistance - radius * radius).coerceAtLeast(0.1f)) / radius
    }

    val floorSquash = abs(pitchSin)

    fun pixels(at: Projected, worldSize: Float) = focal * worldSize / at.depth
    fun worldX(x: Float) = x * halfX
    fun worldY(y: Float) = (y - 0.5f) * 2 * halfY
    fun worldZ(z: Float) = z * halfZ

    fun project(x: Float, y: Float, z: Float): Projected = projectWorld(worldX(x), worldY(y), worldZ(z))

    fun projectWorld(wx: Float, wy: Float, wz: Float): Projected {
        val x1 = wx * yawCos + wz * yawSin
        val z1 = -wx * yawSin + wz * yawCos
        val y2 = wy * pitchCos + z1 * pitchSin
        val z2 = -wy * pitchSin + z1 * pitchCos
        val depth = z2 + CameraDistance
        val k = focal / depth
        return Projected(Offset(center.x + x1 * k, center.y - y2 * k), depth, CameraDistance / depth)
    }

    fun onLevel(point: Offset, y: Float): Pair<Float, Float>? {
        val planeY = worldY(y)
        val eye = toWorld(0f, 0f, -CameraDistance)
        val dir = toWorld((point.x - center.x) / focal, -(point.y - center.y) / focal, 1f)
        if (abs(dir[1]) < 1e-4f) return null
        val t = (planeY - eye[1]) / dir[1]
        if (t <= 0f) return null
        return (eye[0] + dir[0] * t) / halfX to (eye[2] + dir[2] * t) / halfZ
    }

    fun heightPixels(x: Float, y: Float, z: Float): Float {
        val a = project(x, y, z).point
        val b = project(x, y + 0.5f, z).point
        return max(1f, (a - b).getDistance() * 2)
    }

    private fun toWorld(cx: Float, cy: Float, cz: Float): FloatArray {
        val y1 = cy * pitchCos - cz * pitchSin
        val z1 = cy * pitchSin + cz * pitchCos
        val wx = cx * yawCos - z1 * yawSin
        val wz = cx * yawSin + z1 * yawCos
        return floatArrayOf(wx, y1, wz)
    }
}

private class StageMark(
    val key: Int,
    val source: StageSource,
    val x: Float,
    val y: Float,
    val z: Float,
    val label: TextLayoutResult?,
    val level: Float,
    val quiet: Boolean,
    val spread: Float = 0f,
)

private val RoomEdges = arrayOf(
    intArrayOf(0, 1), intArrayOf(1, 3), intArrayOf(3, 2), intArrayOf(2, 0),
    intArrayOf(4, 5), intArrayOf(5, 7), intArrayOf(7, 6), intArrayOf(6, 4),
    intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7),
)

private fun DrawScope.drawStage(
    view: StageView,
    marks: List<StageMark>,
    listener: StageListener,
    selected: Int?,
    on: Float,
    compact: Boolean = false,
) {
    drawRoomBox(view, on)
    if (selected != null && !compact) {
        val mark = marks.firstOrNull { it.key == selected }
        if (mark != null) drawGuides(view, mark.x, mark.z, stageSourceColor(mark.source))
        else if (selected == ListenerKey) drawGuides(view, listener.x, listener.z, Color.White)
    }
    drawFacing(view, listener, on)

    val headDepth = view.project(listener.x, listener.y, listener.z).depth
    val ordered = marks.sortedByDescending { view.project(it.x, it.y, it.z).depth }
    var headDrawn = false
    for (mark in ordered) {
        if (!headDrawn && view.project(mark.x, mark.y, mark.z).depth < headDepth) {
            drawHead(view, listener, selected == ListenerKey, on, compact)
            headDrawn = true
        }
        drawMark(view, mark, selected == mark.key, on, compact)
    }
    if (!headDrawn) drawHead(view, listener, selected == ListenerKey, on, compact)
}

private fun DrawScope.drawRoomBox(view: StageView, on: Float) {
    val grid = Color.White.copy(alpha = 0.035f + 0.03f * on)
    for (i in 0..4) {
        val t = -1f + i * 0.5f
        drawLine(grid, view.project(t, 0f, -1f).point, view.project(t, 0f, 1f).point, 1.dp.toPx())
        drawLine(grid, view.project(-1f, 0f, t).point, view.project(1f, 0f, t).point, 1.dp.toPx())
    }
    val corners = Array(8) { i ->
        view.project(if (i and 1 == 0) -1f else 1f, if (i and 4 == 0) 0f else 1f, if (i and 2 == 0) -1f else 1f)
    }
    val farthest = corners.maxOf { it.depth }
    for ((a, b) in RoomEdges) {
        val back = corners[a].depth == farthest || corners[b].depth == farthest
        val alpha = (if (back) 0.18f else 0.34f) * (0.6f + 0.4f * on)
        drawLine(Color.White.copy(alpha = alpha), corners[a].point, corners[b].point, 1.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawGuides(view: StageView, x: Float, z: Float, color: Color) {
    val line = color.copy(alpha = 0.22f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
    drawLine(line, view.project(-1f, 0f, z).point, view.project(1f, 0f, z).point, 1.dp.toPx(), pathEffect = dash)
    drawLine(line, view.project(x, 0f, -1f).point, view.project(x, 0f, 1f).point, 1.dp.toPx(), pathEffect = dash)
}

private fun DrawScope.drawFacing(view: StageView, listener: StageListener, on: Float) {
    val base = Math.toRadians(listener.yaw.toDouble())
    val reach = 0.55f
    val path = Path()
    val start = view.projectWorld(view.worldX(listener.x), view.worldY(0f), view.worldZ(listener.z)).point
    path.moveTo(start.x, start.y)
    for (step in -4..4) {
        val angle = base + Math.toRadians(step * 6.0)
        val wx = view.worldX(listener.x) + sin(angle).toFloat() * reach
        val wz = view.worldZ(listener.z) + cos(angle).toFloat() * reach
        val p = view.projectWorld(wx, view.worldY(0f), wz).point
        path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(
        path,
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.12f * (0.5f + 0.5f * on)), Color.Transparent),
            center = start,
            radius = view.pixels(view.project(listener.x, 0f, listener.z), reach) + 1f,
        ),
    )
}

private fun DrawScope.drawStem(view: StageView, x: Float, y: Float, z: Float, color: Color, alpha: Float) {
    val top = view.project(x, y, z)
    val floor = view.project(x, 0f, z)
    val rx = 8.dp.toPx() * floor.scale
    val ry = rx * (0.2f + 0.7f * view.floorSquash)
    drawOval(color.copy(alpha = 0.2f * alpha), Offset(floor.point.x - rx, floor.point.y - ry), Size(rx * 2, ry * 2))
    drawLine(
        color.copy(alpha = 0.32f * alpha),
        floor.point,
        top.point,
        1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
    )
}

private fun DrawScope.drawMark(view: StageView, mark: StageMark, selected: Boolean, on: Float, compact: Boolean) {
    val color = stageSourceColor(mark.source)
    val alpha = (if (mark.quiet) 0.35f else 1f) * (0.55f + 0.45f * on)
    val p = view.project(mark.x, mark.y, mark.z)
    drawStem(view, mark.x, mark.y, mark.z, color, alpha)

    if (mark.spread > 0f) {
        val left = view.project((mark.x - mark.spread).coerceIn(-1f, 1f), mark.y, mark.z).point
        val right = view.project((mark.x + mark.spread).coerceIn(-1f, 1f), mark.y, mark.z).point
        drawLine(color.copy(alpha = 0.3f * alpha), left, right, 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color.copy(alpha = 0.5f * alpha), 2.5.dp.toPx() * p.scale, left)
        drawCircle(color.copy(alpha = 0.5f * alpha), 2.5.dp.toPx() * p.scale, right)
    }

    val base = (if (compact) 3.5f else 6f).dp.toPx() * p.scale
    val r = base * (1f + 0.6f * mark.level * on)
    val glow = r * (2.4f + 1.4f * mark.level * on)
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.42f * alpha), Color.Transparent), center = p.point, radius = glow),
        radius = glow,
        center = p.point,
    )
    if (mark.source == StageSource.Sub) {
        drawRoundRect(color.copy(alpha = alpha), Offset(p.point.x - r, p.point.y - r), Size(r * 2, r * 2), CornerRadius(r * 0.4f))
    } else {
        drawCircle(color.copy(alpha = alpha), r, p.point)
    }
    drawCircle(Color.White.copy(alpha = 0.55f * alpha), r * 0.32f, p.point + Offset(-r * 0.3f, -r * 0.3f))
    if (selected) drawCircle(Color.White.copy(alpha = 0.9f), r + 4.dp.toPx(), p.point, style = Stroke(1.5.dp.toPx()))
    if (!compact && mark.label != null) {
        drawText(
            mark.label,
            color = Color.White.copy(alpha = 0.85f * alpha),
            topLeft = Offset(p.point.x - mark.label.size.width / 2f, p.point.y + r + 5.dp.toPx()),
        )
    }
}

private class HeadPart(val point: Offset, val depth: Float, val radius: Float, val color: Color)

private fun DrawScope.drawHead(view: StageView, listener: StageListener, selected: Boolean, on: Float, compact: Boolean) {
    val alpha = 0.7f + 0.3f * on
    drawStem(view, listener.x, listener.y, listener.z, Color.White, alpha)
    val cx = view.worldX(listener.x)
    val cy = view.worldY(listener.y)
    val cz = view.worldZ(listener.z)
    val center = view.projectWorld(cx, cy, cz)
    val size = if (compact) HeadSize * 0.8f else HeadSize
    val radius = max(view.pixels(center, size), (if (compact) 5 else 9).dp.toPx())
    val yaw = Math.toRadians(listener.yaw.toDouble())
    val fx = sin(yaw).toFloat()
    val fz = cos(yaw).toFloat()
    val rx = fz
    val rz = -fx

    fun part(forward: Float, right: Float, up: Float, partRadius: Float, color: Color): HeadPart {
        val p = view.projectWorld(
            cx + (fx * forward + rx * right) * size,
            cy + up * size,
            cz + (fz * forward + rz * right) * size,
        )
        return HeadPart(p.point, p.depth, radius * partRadius, color)
    }

    val cup = Color(0xFFE5E5EA).copy(alpha = alpha)
    val parts = mutableListOf(
        part(0f, -1.02f, 0f, 0.36f, cup),
        part(0f, 1.02f, 0f, 0.36f, cup),
        part(1.02f, 0f, -0.05f, 0.2f, Color(0xFFF2C6B4).copy(alpha = alpha)),
    )
    if (!compact) {
        parts += part(0.86f, -0.36f, 0.22f, 0.09f, Color(0xFF1C1C1E))
        parts += part(0.86f, 0.36f, 0.22f, 0.09f, Color(0xFF1C1C1E))
    }
    val (behind, front) = parts.partition { it.depth > center.depth }
    behind.forEach { drawCircle(it.color, it.radius, it.point) }
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFF7F7F9).copy(alpha = alpha), Color(0xFF8E8E96).copy(alpha = alpha)),
            center = center.point + Offset(-radius * 0.35f, -radius * 0.4f),
            radius = radius * 1.7f,
        ),
        radius = radius,
        center = center.point,
    )
    front.forEach { drawCircle(it.color, it.radius, it.point) }

    val left = part(0f, -1.02f, 0.25f, 0f, cup).point
    val right = part(0f, 1.02f, 0.25f, 0f, cup).point
    val top = part(0f, 0f, 1.25f, 0f, cup).point
    val control = top * 2f - (left + right) / 2f
    drawPath(
        Path().apply {
            moveTo(left.x, left.y)
            quadraticTo(control.x, control.y, right.x, right.y)
        },
        Color.White.copy(alpha = 0.9f * alpha),
        style = Stroke(max(1.5.dp.toPx(), radius * 0.16f), cap = StrokeCap.Round),
    )
    if (selected) drawCircle(Color.White.copy(alpha = 0.9f), radius + 6.dp.toPx(), center.point, style = Stroke(1.5.dp.toPx()))
}

@Composable
internal fun StageCard(controller: AudioLabController, onOpen: () -> Unit) {
    val state by controller.state.collectAsState()
    val stage = state.stage
    EffectCard(
        picture = { Box(Modifier.fillMaxSize().clickable(onClick = onOpen)) { StagePicture(stage) } },
        header = {
            LabToggleRow(
                title = "3D Sims",
                subtitle = if (stage.enabled) "Virtual 3D acoustics active" else null,
                checked = stage.enabled,
                onCheckedChange = { on -> controller.updateStage { it.copy(enabled = on) } },
            )
        },
        expanded = false,
        options = {},
        footer = {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                LabTextAction("Open 3D Room", Icons.AutoMirrored.Rounded.ArrowForward, onClick = onOpen)
            }
        },
    )
}

@Composable
private fun StagePicture(settings: StageSettings) {
    val on by animateFloatAsState(if (settings.enabled) 1f else 0f, tween(400), label = "stageCardOn")
    PictureCanvas { t, clock ->
        val yaw = DefaultCameraYaw + sin(t * 0.35f) * 22f * (0.4f + 0.6f * on)
        val view = StageView(size, settings.box, yaw, DefaultCameraPitch + 6f)
        val level = min(1f, clock.level.level * 2.2f) * on
        val soloing = settings.objects.any { it.solo && !it.muted }
        val box = settings.box
        val marks = settings.objects.map { o ->
            StageMark(
                key = o.id,
                source = o.source,
                x = o.x,
                y = o.y,
                z = o.z,
                label = null,
                level = level,
                quiet = o.muted || (soloing && !o.solo),
                spread = if (o.source == StageSource.Ambience) o.width * min(3f, box.width * 0.35f) / (box.width / 2) else 0f,
            )
        }
        drawStage(view, marks, settings.listener, selected = null, on = on, compact = true)
    }
}

private class StageLastFrame {
    var view: StageView? = null
}

private class StageSpot(val x: Float, val y: Float, val z: Float)

@Composable
fun StageLabScreen(
    controller: AudioLabController,
    onBack: () -> Unit,
) {
    ListenToAudio()
    val state by controller.state.collectAsState()
    val stage = state.stage
    val levels by controller.liveStageLevels.collectAsState()
    var selected by rememberSaveable { mutableStateOf<Int?>(stage.objects.firstOrNull()?.id) }
    var showAddDialog by remember { mutableStateOf(false) }

    val shownSelection by remember(stage.objects, selected) {
        derivedStateOf { selected?.takeIf { it == ListenerKey || stage.objects.any { o -> o.id == it } } }
    }

    AudioLabPage(
        title = LabTitle("3D", "Sims", firstSize = 40.sp, secondSize = 84.sp, firstDim = true),
        onBack = onBack,
    ) {
        InteractiveStageRoom(
            stage = stage,
            selected = shownSelection,
            levels = levels,
            onSelect = { selected = it },
            onMove = { key, spot ->
                if (key == ListenerKey) {
                    controller.updateStageListener { it.copy(x = spot.x, y = spot.y, z = spot.z) }
                } else {
                    controller.updateStageObject(key) { it.copy(x = spot.x, y = spot.y, z = spot.z) }
                }
            },
            onAdd = { showAddDialog = true },
        )
        Spacer(Modifier.height(14.dp))
        StageControlsCard(controller, stage, shownSelection) { selected = it }
        Spacer(Modifier.height(14.dp))
        LabCard(padding = 14.dp) {
            LabSectionLabel("Presets", Modifier.padding(horizontal = 6.dp))
            LabChips(
                chips = StagePresets.All.map { LabChip(it.id, it.name) },
                selectedKey = stage.presetId,
                onSelect = controller::applyStagePreset,
            )
        }
        Spacer(Modifier.height(14.dp))
        LabCard(padding = 14.dp) {
            LabSectionLabel("Room Acoustics", Modifier.padding(horizontal = 6.dp))
            LabSegmented(
                options = listOf("Soft", "Wood", "Concrete"),
                selectedIndex = stage.walls.ordinal,
                onSelect = { i -> controller.updateStage { it.copy(walls = StageWalls.entries[i], presetId = null) } },
                height = 42.dp,
            )
            Spacer(Modifier.height(10.dp))
            val box = stage.box
            LabPanel {
                LabSlider(
                    label = "Room Size",
                    valueText = "${box.width.roundToInt()}m × ${box.depth.roundToInt()}m",
                    value = stage.roomSize,
                    onValueChange = { v -> controller.updateStage { it.copy(roomSize = v, presetId = null) } },
                    valueRange = 0f..1f,
                )
                LabSlider(
                    label = "Room Amount",
                    valueText = "${(stage.roomAmount * 100).roundToInt()}%",
                    value = stage.roomAmount,
                    onValueChange = { v -> controller.updateStage { it.copy(roomAmount = v, presetId = null) } },
                    valueRange = 0f..1f,
                )
                LabSlider(
                    label = "Output Level",
                    valueText = LabFormat.gainLabel(stage.levelDb.toDouble()),
                    value = stage.levelDb,
                    onValueChange = { v -> controller.updateStage { it.copy(levelDb = (v * 2).roundToInt() / 2f) } },
                    valueRange = -12f..6f,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        LabCard(padding = 14.dp) {
            LabSectionLabel("On Speakers", Modifier.padding(horizontal = 6.dp))
            LabSegmented(
                options = listOf("Off", "Stereo", "Keep 3D"),
                selectedIndex = stage.onSpeakers.ordinal,
                onSelect = { i -> controller.updateStage { it.copy(onSpeakers = StageSpeakers.entries[i]) } },
                height = 42.dp,
            )
            Text(
                "3D binaural rendering is built for headphones; on speakers you can turn it off or fold to stereo.",
                fontFamily = labFontFamily(),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = LabColors.Secondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = LabColors.Card,
            titleContentColor = Color.White,
            title = { Text("Add Sound Source", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StageSource.entries.forEach { source ->
                        val count = stage.objects.count { it.source == source }
                        val canAdd = count < StagePresets.MaxCopiesPerSource
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(LabColors.Row)
                                .clickable(enabled = canAdd) {
                                    controller.addStageObject(source)?.let { selected = it }
                                    showAddDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(stageSourceColor(source)))
                            Spacer(Modifier.size(10.dp))
                            Text(
                                stageSourceLabel(source),
                                color = if (canAdd) Color.White else LabColors.Faint,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text("$count/${StagePresets.MaxCopiesPerSource}", color = LabColors.Secondary, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Close", color = LabColors.Secondary)
                }
            },
        )
    }
}

@Composable
private fun InteractiveStageRoom(
    stage: StageSettings,
    selected: Int?,
    levels: FloatArray,
    onSelect: (Int) -> Unit,
    onMove: (key: Int, spot: StageSpot) -> Unit,
    onAdd: () -> Unit,
    height: Dp = 360.dp,
) {
    var yaw by rememberSaveable { mutableFloatStateOf(DefaultCameraYaw) }
    var pitch by rememberSaveable { mutableFloatStateOf(DefaultCameraPitch) }
    val on by animateFloatAsState(if (stage.enabled) 1f else 0f, tween(400), label = "stageRoomOn")
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val fontFamily = labFontFamily()
    val labelStyle = remember(fontFamily) {
        TextStyle(fontFamily = fontFamily, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
    val labels = remember(stage.objects, labelStyle) {
        stage.objects.associate { it.id to measurer.measure(stageSourceLabel(it.source), labelStyle) }
    }
    val frame = remember { StageLastFrame() }
    val currentStage by rememberUpdatedState(stage)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnMove by rememberUpdatedState(onMove)
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val time = rememberLabTime(held, moving = { stage.enabled })

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(26.dp))
            .background(LabColors.Stage)
            .border(1.dp, LabColors.StageLine, RoundedCornerShape(26.dp))
            .damageBoundary(),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .trackOnScreen(onScreen)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val view = frame.view ?: return@awaitEachGesture
                        val hit = hitTestStage(view, currentStage, down.position, 28.dp.toPx())
                        if (hit != null) currentOnSelect(hit)
                        val lifted = hit ?: currentSelected
                        var dragging = false
                        var lifting = false
                        var grab: Pair<Float, Float>? = null
                        var lastCentroid = Offset.Zero
                        var liftFrom: StageSpot? = null
                        var liftY = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2 && lifted != null) {
                                val centroid = pressed.fold(Offset.Zero) { sum, c -> sum + c.position } / pressed.size.toFloat()
                                if (!lifting) {
                                    lifting = true
                                    lastCentroid = centroid
                                    liftFrom = spotOf(currentStage, lifted)
                                    liftY = liftFrom?.y ?: 0f
                                }
                                liftFrom?.let { from ->
                                    liftY = (liftY - (centroid.y - lastCentroid.y) / view.heightPixels(from.x, liftY, from.z)).coerceIn(0f, 1f)
                                    currentOnMove(lifted, StageSpot(from.x, liftY, from.z))
                                }
                                lastCentroid = centroid
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            if (lifting) {
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            val change = pressed.first()
                            if (!dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                            if (!dragging) continue
                            val spot = hit?.let { spotOf(currentStage, it) }
                            if (hit != null && spot != null) {
                                val now = view.onLevel(change.position, spot.y)
                                if (now != null) {
                                    val offset = grab ?: (view.onLevel(down.position, spot.y)?.let { (spot.x - it.first) to (spot.z - it.second) } ?: (0f to 0f))
                                    grab = offset
                                    currentOnMove(
                                        hit,
                                        StageSpot(
                                            (now.first + offset.first).coerceIn(-0.95f, 0.95f),
                                            spot.y,
                                            (now.second + offset.second).coerceIn(-0.95f, 0.95f),
                                        ),
                                    )
                                }
                            } else {
                                val delta = change.positionChange()
                                yaw = (yaw + delta.x * 0.4f) % 360f
                                pitch = (pitch + delta.y * 0.35f).coerceIn(5f, 80f)
                            }
                            change.consume()
                        }
                    }
                },
        ) {
            time.value
            val view = StageView(size, stage.box, yaw, pitch).also { frame.view = it }
            val soloing = stage.objects.any { it.solo && !it.muted }
            val box = stage.box
            val marks = stage.objects.map { o ->
                val rawLevel = levels.getOrElse(o.source.ordinal) { 0f }
                StageMark(
                    key = o.id,
                    source = o.source,
                    x = o.x,
                    y = o.y,
                    z = o.z,
                    label = labels[o.id],
                    level = rawLevel.coerceIn(0f, 1f),
                    quiet = o.muted || (soloing && !o.solo),
                    spread = if (o.source == StageSource.Ambience) o.width * min(3f, box.width * 0.35f) / (box.width / 2) else 0f,
                )
            }
            drawStage(view, marks, stage.listener, selected = selected, on = on, compact = false)
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(LabColors.Row)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add source", tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Text(
            "Drag dots to move · Drag space to orbit",
            fontFamily = labFontFamily(),
            fontSize = 11.sp,
            color = LabColors.Faint,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
}

private fun spotOf(stage: StageSettings, key: Int): StageSpot? =
    if (key == ListenerKey) StageSpot(stage.listener.x, stage.listener.y, stage.listener.z)
    else stage.objects.firstOrNull { it.id == key }?.let { StageSpot(it.x, it.y, it.z) }

private fun hitTestStage(view: StageView, stage: StageSettings, point: Offset, radiusPx: Float): Int? {
    var bestKey: Int? = null
    var bestDist = radiusPx
    val lp = view.project(stage.listener.x, stage.listener.y, stage.listener.z).point
    val ld = (lp - point).getDistance()
    if (ld < bestDist) {
        bestDist = ld
        bestKey = ListenerKey
    }
    stage.objects.forEach { o ->
        val p = view.project(o.x, o.y, o.z).point
        val d = (p - point).getDistance()
        if (d < bestDist) {
            bestDist = d
            bestKey = o.id
        }
    }
    return bestKey
}

@Composable
private fun StageControlsCard(
    controller: AudioLabController,
    stage: StageSettings,
    selected: Int?,
    onSelect: (Int) -> Unit,
) {
    LabCard(padding = 14.dp) {
        LabToggleRow(
            title = "3D Sims Room",
            checked = stage.enabled,
            onCheckedChange = { on -> controller.updateStage { it.copy(enabled = on) } },
            leadingDot = true,
        )
        Spacer(Modifier.height(10.dp))
        val chips = buildList {
            add(LabChip(ListenerKey.toString(), "Listener", Color.White))
            stage.objects.forEach { o ->
                add(LabChip(o.id.toString(), stageSourceLabel(o.source), stageSourceColor(o.source)))
            }
        }
        LabChips(
            chips = chips,
            selectedKey = selected?.toString(),
            onSelect = { onSelect(it.toInt()) },
        )
        Spacer(Modifier.height(10.dp))
        if (selected == ListenerKey) {
            LabPanel {
                LabSlider(
                    label = "Listener Facing",
                    valueText = "${stage.listener.yaw.roundToInt()}°",
                    value = stage.listener.yaw,
                    onValueChange = { y -> controller.updateStageListener { it.copy(yaw = y.roundToInt().toFloat()) } },
                    valueRange = -180f..180f,
                )
                LabSlider(
                    label = "Height",
                    valueText = "${(stage.listener.y * 100).roundToInt()}%",
                    value = stage.listener.y,
                    onValueChange = { y -> controller.updateStageListener { it.copy(y = y) } },
                    valueRange = 0f..1f,
                )
            }
        } else {
            val obj = stage.objects.firstOrNull { it.id == selected }
            if (obj != null) {
                val canRemove = stage.objects.count { it.source == obj.source } > 1
                LabPanel {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabChipAction("Mute", active = obj.muted) {
                            controller.updateStageObject(obj.id) { it.copy(muted = !it.muted) }
                        }
                        LabChipAction("Solo", active = obj.solo) {
                            controller.updateStageObject(obj.id) { it.copy(solo = !it.solo) }
                        }
                        if (canRemove) {
                            Spacer(Modifier.weight(1f))
                            LabChipAction("Remove", active = false, tint = Color(0xFFFF8A80)) {
                                controller.removeStageObject(obj.id)
                            }
                        }
                    }
                    LabSlider(
                        label = "Source Level",
                        valueText = LabFormat.gainLabel(obj.levelDb.toDouble()),
                        value = obj.levelDb,
                        onValueChange = { db -> controller.updateStageObject(obj.id) { it.copy(levelDb = (db * 2).roundToInt() / 2f) } },
                        valueRange = -12f..6f,
                    )
                    LabSlider(
                        label = "Height",
                        valueText = "${(obj.y * 100).roundToInt()}%",
                        value = obj.y,
                        onValueChange = { y -> controller.updateStageObject(obj.id) { it.copy(y = y) } },
                        valueRange = 0f..1f,
                    )
                    if (obj.source == StageSource.Ambience) {
                        LabSlider(
                            label = "Spread Width",
                            valueText = "${(obj.width * 100).roundToInt()}%",
                            value = obj.width,
                            onValueChange = { w -> controller.updateStageObject(obj.id) { it.copy(width = w) } },
                            valueRange = 0f..1f,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabChipAction(
    label: String,
    active: Boolean,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Color.White else LabColors.Stage)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            fontFamily = labFontFamily(),
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = if (active) Color.Black else tint,
        )
    }
}
