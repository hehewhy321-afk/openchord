package com.music.bitchord.ui.audiolab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.BusFocus
import com.music.bitchord.playback.audiolab.FxKind
import com.music.bitchord.playback.audiolab.FxKnob
import com.music.bitchord.playback.audiolab.KnobScale
import com.music.bitchord.playback.audiolab.LabFormat
import com.music.bitchord.playback.audiolab.MixBus
import com.music.bitchord.playback.audiolab.MixSlot
import com.music.bitchord.playback.audiolab.MixerBuiltIns
import kotlin.math.ln
import kotlin.math.roundToInt

private val BusPalette = listOf(
    Color(0xFF6BBAF2),
    Color(0xFFF28BA8),
    Color(0xFF8FD98B),
    Color(0xFFF2D46B),
    Color(0xFF6BD9C4),
    Color(0xFFB98CF2),
    Color(0xFFF2A46B),
    Color.White,
)

private fun busColor(bus: MixBus): Color =
    if (bus.isMaster) Color.White else BusPalette[bus.color.mod(BusPalette.size - 1)]

@Composable
internal fun MixerCard(controller: AudioLabController, onOpen: () -> Unit) {
    val state by controller.state.collectAsState()
    val mixer = state.mixer
    val levelsL by controller.liveMixerLevelsL.collectAsState()
    val levelsR by controller.liveMixerLevelsR.collectAsState()
    val effects = (mixer.buses + mixer.master).sumOf { it.slots.size }

    EffectCard(
        picture = {
            Box(Modifier.fillMaxSize().clickable(onClick = onOpen)) {
                val buses = mixer.buses + mixer.master
                Canvas(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
                    val count = buses.size.coerceAtLeast(1)
                    val slot = size.width / count
                    val bar = (slot * 0.42f).coerceAtMost(26.dp.toPx())
                    val r = CornerRadius(bar / 2, bar / 2)
                    for ((i, bus) in buses.withIndex()) {
                        val idx = if (bus.isMaster) 7 else bus.id.coerceIn(0, 6)
                        val levelDb = maxOf(levelsL.getOrElse(idx) { -60f }, levelsR.getOrElse(idx) { -60f })
                        val fill = if (mixer.enabled) ((levelDb + 60f) / 60f).coerceIn(0.06f, 1f) else 0.06f
                        val x = slot * i + (slot - bar) / 2
                        drawRoundRect(LabColors.StageLine, Offset(x, 0f), Size(bar, size.height), r)
                        val h = size.height * fill
                        drawRoundRect(
                            busColor(bus).copy(alpha = if (mixer.enabled) 0.9f else 0.35f),
                            Offset(x, size.height - h),
                            Size(bar, h),
                            r,
                        )
                    }
                }
            }
        },
        header = {
            LabToggleRow(
                title = "Mixer",
                subtitle = null,
                checked = mixer.enabled,
                onCheckedChange = controller::setMixerEnabled,
            )
        },
        expanded = false,
        options = {},
        footer = {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$effects active effect${if (effects == 1) "" else "s"} across ${mixer.buses.size} bus${if (mixer.buses.size == 1) "" else "es"}",
                    fontFamily = labFontFamily(),
                    fontSize = 13.sp,
                    color = LabColors.Secondary,
                )
                Spacer(Modifier.weight(1f))
                LabTextAction("Open Mixer", Icons.AutoMirrored.Rounded.ArrowForward, onClick = onOpen)
            }
        },
    )
}

@Composable
fun MixerLabScreen(
    controller: AudioLabController,
    onBack: () -> Unit,
) {
    ListenToAudio()
    val state by controller.state.collectAsState()
    val mixer = state.mixer
    var addTargetBusId by remember { mutableStateOf<Int?>(null) }

    AudioLabPage(
        title = LabTitle("DSP", "Mixer", firstSize = 40.sp, secondSize = 84.sp, firstDim = true),
        onBack = onBack,
        subtitle = "${mixer.buses.size} Buses · ${(mixer.buses + mixer.master).sumOf { it.slots.size }} Built-in FX",
    ) {
        LabCard(padding = 12.dp) {
            LabToggleRow(
                title = "Mixer Engine",
                subtitle = "13 built-in processors on stereo & mid/side buses",
                checked = mixer.enabled,
                onCheckedChange = controller::setMixerEnabled,
                leadingDot = true,
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LabSectionLabel("Buses", Modifier.weight(1f))
            LabTextAction("Add Bus", Icons.Rounded.Add, enabled = mixer.buses.size < 7) {
                controller.addMixerBus()
            }
        }
        val buses = mixer.buses + mixer.master
        buses.forEach { bus ->
            BusStripCard(
                bus = bus,
                canDelete = !bus.isMaster && mixer.buses.size > 1,
                controller = controller,
                onAddFx = { addTargetBusId = bus.id },
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    addTargetBusId?.let { targetId ->
        AddFxDialog(
            onPick = { kind ->
                controller.addMixerSlot(targetId, kind)
                addTargetBusId = null
            },
            onDismiss = { addTargetBusId = null },
        )
    }
}

@Composable
private fun BusStripCard(
    bus: MixBus,
    canDelete: Boolean,
    controller: AudioLabController,
    onAddFx: () -> Unit,
) {
    val color = busColor(bus)
    val focusChoices = remember { listOf(BusFocus.All, BusFocus.Mid, BusFocus.Side, BusFocus.Left, BusFocus.Right) }
    LabCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (bus.isMaster) "Master" else bus.name.ifBlank { "Bus ${bus.id + 1}" },
                fontFamily = labFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            if (canDelete) {
                IconButton(onClick = { controller.removeMixerBus(bus.id) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove bus", tint = LabColors.Secondary, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (!bus.isMaster) {
            Spacer(Modifier.height(8.dp))
            LabChips(
                chips = focusChoices.map { LabChip(it.name, it.name) },
                selectedKey = bus.focus.name,
                onSelect = { name ->
                    val next = BusFocus.valueOf(name)
                    controller.updateMixer { m -> m.withBus(bus.id) { it.copy(focus = next) }.copy(presetId = null) }
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        LabPanel {
            LabSlider(
                label = "Gain",
                valueText = LabFormat.gainLabel(bus.gainDb.toDouble()),
                value = bus.gainDb,
                onValueChange = { db ->
                    controller.updateMixer { m ->
                        m.withBus(bus.id) { it.copy(gainDb = (db * 2).roundToInt() / 2f) }.copy(presetId = null)
                    }
                },
                valueRange = -24f..12f,
            )
            LabSlider(
                label = "Pan",
                valueText = when {
                    bus.pan < -0.04f -> "L ${(-bus.pan * 100).roundToInt()}%"
                    bus.pan > 0.04f -> "R ${(bus.pan * 100).roundToInt()}%"
                    else -> "Center"
                },
                value = bus.pan,
                onValueChange = { p ->
                    val snapped = if (kotlin.math.abs(p) < 0.04f) 0f else (p * 100).roundToInt() / 100f
                    controller.updateMixer { m ->
                        m.withBus(bus.id) { it.copy(pan = snapped) }.copy(presetId = null)
                    }
                },
                valueRange = -1f..1f,
            )
        }
        if (bus.slots.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            bus.slots.forEach { slot ->
                SlotEditorCard(
                    slot = slot,
                    onToggleBypass = { controller.toggleMixerSlotBypass(slot.uid) },
                    onKnob = { idx, v -> controller.updateMixerSlotKnob(slot.uid, idx, v) },
                    onRemove = { controller.removeMixerSlot(bus.id, slot.uid) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            LabTextAction("Add Effect", Icons.Rounded.Add, onClick = onAddFx)
        }
    }
}

@Composable
private fun SlotEditorCard(
    slot: MixSlot,
    onToggleBypass: () -> Unit,
    onKnob: (Int, Float) -> Unit,
    onRemove: () -> Unit,
) {
    val kind = MixerBuiltIns.find(slot.kind) ?: return
    val values = kind.fit(slot.values)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LabColors.Stage)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(kind.name, fontFamily = labFontFamily(), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                Text(kind.category, fontFamily = labFontFamily(), fontSize = 11.sp, color = LabColors.Secondary)
            }
            LabSwitch(checked = !slot.bypass, onCheckedChange = { onToggleBypass() })
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove effect", tint = LabColors.Secondary, modifier = Modifier.size(16.dp))
            }
        }
        if (!slot.bypass) {
            Spacer(Modifier.height(8.dp))
            kind.knobs.forEachIndexed { idx, knob ->
                KnobRow(knob = knob, value = values[idx], onValueChange = { onKnob(idx, it) })
            }
        }
    }
}

@Composable
private fun KnobRow(
    knob: FxKnob,
    value: Float,
    onValueChange: (Float) -> Unit,
) {
    when (knob.scale) {
        KnobScale.Toggle -> {
            LabToggleRow(
                title = knob.name,
                checked = value >= 0.5f,
                onCheckedChange = { onValueChange(if (it) 1f else 0f) },
            )
        }
        KnobScale.Choice -> {
            val picked = value.roundToInt().coerceIn(0, (knob.choices.size - 1).coerceAtLeast(0))
            Column {
                Text(knob.name, fontFamily = labFontFamily(), fontSize = 12.sp, color = LabColors.Secondary)
                Spacer(Modifier.height(4.dp))
                LabChips(
                    chips = knob.choices.mapIndexed { i, label -> LabChip(i.toString(), label) },
                    selectedKey = picked.toString(),
                    onSelect = { onValueChange(it.toFloat()) },
                )
            }
        }
        KnobScale.Log -> {
            val lo = ln(knob.min.coerceAtLeast(1e-3f))
            val hi = ln(knob.max.coerceAtLeast(knob.min + 1e-3f))
            val cur = ln(value.coerceIn(knob.min, knob.max))
            val formatted = formatKnobValue(knob, value)
            LabSlider(
                label = knob.name,
                valueText = formatted,
                value = cur,
                onValueChange = { v -> onValueChange(kotlin.math.exp(v)) },
                valueRange = lo..hi,
            )
        }
        KnobScale.Linear, KnobScale.Int -> {
            val formatted = formatKnobValue(knob, value)
            LabSlider(
                label = knob.name,
                valueText = formatted,
                value = value,
                onValueChange = { v -> onValueChange(knob.clamp(v)) },
                valueRange = knob.min..knob.max,
            )
        }
    }
}

private fun formatKnobValue(knob: FxKnob, value: Float): String {
    val num = if (knob.scale == KnobScale.Int || value >= 100f) {
        value.roundToInt().toString()
    } else {
        LabFormat.formatOneDecimal(value.toDouble())
    }
    return if (knob.unit.isBlank()) num else "$num ${knob.unit}"
}

@Composable
private fun AddFxDialog(
    onPick: (FxKind) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LabColors.Card,
        titleContentColor = Color.White,
        title = { Text("Add Built-In Effect (${MixerBuiltIns.All.size})", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(MixerBuiltIns.All, key = { it.key }) { kind ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LabColors.Row)
                            .clickable { onPick(kind) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(kind.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
                            Text("${kind.category} · ${kind.description}", fontSize = 11.sp, color = LabColors.Secondary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LabColors.Secondary)
            }
        },
    )
}
