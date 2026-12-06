package com.music.bitchord.ui.audiolab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.CrossfeedLevels
import com.music.bitchord.playback.audiolab.EightDPresets
import com.music.bitchord.playback.audiolab.LabFormat
import com.music.bitchord.playback.audiolab.LoudnessPresets
import com.music.bitchord.playback.audiolab.MAX_LAB_SPEED
import com.music.bitchord.playback.audiolab.MIN_LAB_SPEED
import com.music.bitchord.playback.audiolab.ReplayGainMode
import com.music.bitchord.playback.audiolab.ReverbPresets
import com.music.bitchord.playback.audiolab.SpatialMode
import com.music.bitchord.playback.audiolab.SpeedPresets
import com.music.bitchord.playback.audiolab.VolumeCurveShapes
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private val ActiveFxDot = Color(0xFF8BE07A)

@Composable
fun AudioFxLabScreen(
    controller: AudioLabController,
    host: AudioLabHostBridge,
    onOpenStage: () -> Unit,
    onOpenMixer: () -> Unit,
    onBack: () -> Unit,
) {
    ListenToAudio()
    val state by controller.state.collectAsState()
    val effects = activeEffectsOf(state)

    AudioLabPage(
        title = LabTitle("Audio", "FX", firstSize = 40.sp, secondSize = 84.sp, firstDim = true),
        onBack = onBack,
        art = { hidden -> FxCardStack(effects, hidden) },
    ) {
        FxPresetsSection(controller)
        Spacer(Modifier.height(24.dp))
        StageCard(controller = controller, onOpen = onOpenStage)
        Spacer(Modifier.height(14.dp))
        MixerCard(controller = controller, onOpen = onOpenMixer)
        Spacer(Modifier.height(14.dp))
        ReverbCard(controller)
        Spacer(Modifier.height(14.dp))
        EightDAudioCard(controller)
        Spacer(Modifier.height(14.dp))
        LoudnessCard(controller, host)
        Spacer(Modifier.height(14.dp))
        SpatialCard(controller)
        Spacer(Modifier.height(14.dp))
        MonoCard(controller)
        Spacer(Modifier.height(14.dp))
        AtmosCard(controller, host)
        Spacer(Modifier.height(14.dp))
        SpeedCard(controller)
        Spacer(Modifier.height(14.dp))
        VolumeCard(controller, host)
    }
}

/** Shared card frame used by every Audio FX module: animated picture stage, header switch, collapsible controls. */
@Composable
internal fun EffectCard(
    picture: @Composable () -> Unit,
    header: @Composable () -> Unit,
    expanded: Boolean,
    options: @Composable ColumnScope.() -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    LabCard(padding = 14.dp) {
        LabStage(height = 132.dp) { picture() }
        Spacer(Modifier.height(10.dp))
        header()
        LabCollapsible(expanded) {
            Spacer(Modifier.height(10.dp))
            options()
        }
        footer?.invoke(this)
    }
}

internal fun pct(v: Float): String = "${(v * 100f).roundToInt()}%"

// ---- FX Presets -----------------------------------------------------------------------------

@Composable
private fun FxPresetsSection(controller: AudioLabController) {
    val state by controller.state.collectAsState()
    val presets = state.fxPresets
    var showSaveDialog by remember { mutableStateOf(false) }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "FX PRESETS",
                fontFamily = labFontFamily(),
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 1.4.sp,
                color = LabColors.Secondary,
                modifier = Modifier.weight(1f),
            )
            LabTextAction("Save") { showSaveDialog = true }
            if (activeEffectsOf(state).isNotEmpty()) {
                Spacer(Modifier.width(12.dp))
                LabTextAction("Reset all") {
                    controller.updateReverb { it.copy(enabled = false) }
                    controller.updateEightD { it.copy(enabled = false) }
                    controller.updateLoudness { it.copy(enabled = false) }
                    controller.updateSpatial { it.copy(enabled = false, mono = false, surround = false) }
                    controller.updatePlayback { it.copy(speed = 1f, preservePitch = true, pitchSemitones = 0f) }
                    controller.updateVolume { it.copy(enabled = false) }
                    controller.updateStage { it.copy(enabled = false) }
                    controller.updateMixer { it.copy(enabled = false) }
                    controller.releaseFxPreset()
                }
            }
        }
        if (presets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LabColors.Card)
                    .clickable { showSaveDialog = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = LabColors.Secondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Save current effects stack as a preset",
                        fontFamily = labFontFamily(),
                        fontSize = 13.sp,
                        color = LabColors.Secondary,
                    )
                }
            }
        } else {
            LabCard(padding = 10.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (preset in presets) {
                        val active = state.fxPresetId == preset.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) Color.White.copy(alpha = 0.10f) else LabColors.Stage)
                                .clickable { controller.applyFxPreset(preset.id) }
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (active) ActiveFxDot else LabColors.Faint),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                preset.name,
                                fontFamily = labFontFamily(),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { controller.deleteFxPreset(preset.id) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete preset", tint = LabColors.Secondary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        PresetNameDialog(
            title = "Save FX Preset",
            initialName = "My Sound",
            placeholder = "Preset name",
            takenNames = presets.map { it.name },
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                controller.saveFxPreset(name)
                showSaveDialog = false
            },
        )
    }
}

// ---- Reverb ---------------------------------------------------------------------------------

@Composable
private fun ReverbCard(controller: AudioLabController) {
    val state by controller.state.collectAsState()
    val reverb = state.reverb
    EffectCard(
        picture = { ReverbPicture(reverb) },
        header = {
            LabToggleRow(
                title = "Reverb",
                checked = reverb.enabled,
                onCheckedChange = { on -> controller.updateReverb { it.copy(enabled = on) } },
            )
        },
        expanded = reverb.enabled,
        options = {
            LabChips(
                chips = ReverbPresets.All.map { LabChip(it.id, it.name) },
                selectedKey = reverb.presetId,
                onSelect = { id ->
                    ReverbPresets.All.firstOrNull { it.id == id }?.let { preset ->
                        controller.updateReverb { it.withPreset(preset) }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    "Mix", pct(reverb.mix), reverb.mix,
                    { v -> controller.updateReverb { it.copy(mix = v, presetId = null) } },
                    0f..1f,
                )
                LabSlider(
                    "Room size", pct(reverb.roomSize), reverb.roomSize,
                    { v -> controller.updateReverb { it.copy(roomSize = v, presetId = null) } },
                    0f..1f,
                )
                LabSlider(
                    "Damping", pct(reverb.damping), reverb.damping,
                    { v -> controller.updateReverb { it.copy(damping = v, presetId = null) } },
                    0f..1f,
                )
                LabSlider(
                    "Wet level", pct(reverb.wet), reverb.wet,
                    { v -> controller.updateReverb { it.copy(wet = v, presetId = null) } },
                    0f..1f,
                )
                LabSlider(
                    "Dry level", pct(reverb.dry), reverb.dry,
                    { v -> controller.updateReverb { it.copy(dry = v, presetId = null) } },
                    0f..1f,
                )
                LabSlider(
                    "Stereo width", pct(reverb.width), reverb.width,
                    { v -> controller.updateReverb { it.copy(width = v, presetId = null) } },
                    0f..1f,
                )
                LabSlider(
                    "Pre-delay", "${reverb.preDelayMs.roundToInt()} ms", reverb.preDelayMs,
                    { v -> controller.updateReverb { it.copy(preDelayMs = v.roundToInt().toFloat(), presetId = null) } },
                    0f..100f,
                )
                LabSlider(
                    "Low cut", "${reverb.lowCutHz.roundToInt()} Hz", reverb.lowCutHz,
                    { v -> controller.updateReverb { it.copy(lowCutHz = (v / 10f).roundToInt() * 10f, presetId = null) } },
                    0f..600f,
                )
            }
        },
    )
}

// ---- 8D Audio -------------------------------------------------------------------------------

private val EightDPresetChoices = listOf(
    Triple("chill", "Chill", EightDPresets.Chill),
    Triple("balanced", "Balanced", EightDPresets.Balanced),
    Triple("extreme", "Extreme", EightDPresets.Extreme),
)

@Composable
private fun EightDAudioCard(controller: AudioLabController) {
    val state by controller.state.collectAsState()
    val eightD = state.eightD
    EffectCard(
        picture = { OrbitIndicator(eightD) },
        header = {
            LabToggleRow(
                title = "8D Audio",
                checked = eightD.enabled,
                onCheckedChange = { on -> controller.updateEightD { it.copy(enabled = on) } },
            )
        },
        expanded = eightD.enabled,
        options = {
            LabChips(
                chips = EightDPresetChoices.map { (id, label, _) -> LabChip(id, label) },
                selectedKey = EightDPresetChoices.firstOrNull { (_, _, preset) ->
                    abs(preset.rotationSpeedHz - eightD.rotationSpeedHz) < 0.005f &&
                        abs(preset.depth - eightD.depth) < 0.01f &&
                        abs(preset.reverbLevel - eightD.reverbLevel) < 0.01f
                }?.first,
                onSelect = { id ->
                    EightDPresetChoices.firstOrNull { it.first == id }?.third?.let { preset ->
                        controller.updateEightD {
                            it.copy(
                                rotationSpeedHz = preset.rotationSpeedHz,
                                depth = preset.depth,
                                reverbLevel = preset.reverbLevel,
                            )
                        }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    "Rotation speed", "${LabFormat.formatTwoDecimals(eightD.rotationSpeedHz.toDouble())} Hz", eightD.rotationSpeedHz,
                    { v -> controller.updateEightD { it.copy(rotationSpeedHz = (v * 100f).roundToInt() / 100f) } },
                    0.05f..0.5f,
                )
                LabSlider(
                    "Orbit depth", pct(eightD.depth), eightD.depth,
                    { v -> controller.updateEightD { it.copy(depth = (v * 100f).roundToInt() / 100f) } },
                    0f..1f,
                )
                LabSlider(
                    "Room halo", pct(eightD.reverbLevel), eightD.reverbLevel,
                    { v -> controller.updateEightD { it.copy(reverbLevel = (v * 100f).roundToInt() / 100f) } },
                    0f..1f,
                )
            }
        },
    )
}

// ---- Loudness + Normalization ---------------------------------------------------------------

@Composable
private fun LoudnessCard(controller: AudioLabController, host: AudioLabHostBridge) {
    val state by controller.state.collectAsState()
    val loudness = state.loudness
    val rg = state.normalize
    val reductionDb by controller.liveLoudnessReductionDb.collectAsState()
    val normalizeOn = host.normalizationEnabled

    EffectCard(
        picture = { LoudnessPicture(loudness, reductionDb) },
        header = {
            LabToggleRow(
                title = "Loudness",
                checked = loudness.enabled,
                onCheckedChange = { on -> controller.updateLoudness { it.copy(enabled = on) } },
            )
        },
        expanded = loudness.enabled,
        options = {
            LabChips(
                chips = LoudnessPresets.All.map { LabChip(it.key, it.label) },
                selectedKey = LoudnessPresets.All.firstOrNull {
                    abs(it.boostDb - loudness.boostDb) < 0.05f &&
                        abs(it.compression - loudness.compression) < 0.01f
                }?.key,
                onSelect = { key ->
                    LoudnessPresets.All.firstOrNull { it.key == key }?.let { p ->
                        controller.updateLoudness { it.copy(boostDb = p.boostDb, compression = p.compression) }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    "Boost", "+${LabFormat.formatOneDecimal(loudness.boostDb.toDouble())} dB", loudness.boostDb,
                    { v -> controller.updateLoudness { it.copy(boostDb = (v * 2f).roundToInt() / 2f) } },
                    0f..12f,
                )
                LabSlider(
                    "Compression", pct(loudness.compression), loudness.compression,
                    { v -> controller.updateLoudness { it.copy(compression = (v * 100f).roundToInt() / 100f) } },
                    0f..1f,
                )
                Text(
                    "Stereo-linked compressor raises quiet detail while a look-ahead ceiling protects against clipping.",
                    fontFamily = labFontFamily(),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = LabColors.Secondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        footer = {
            Spacer(Modifier.height(6.dp))
            LabToggleRow(
                title = "Audio Normalization",
                checked = normalizeOn,
                onCheckedChange = { on -> host.onNormalizationChange(on) },
            )
            LabCollapsible(normalizeOn) {
                Spacer(Modifier.height(4.dp))
                LabPanel {
                    Text(
                        "REPLAYGAIN",
                        fontFamily = labFontFamily(),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 1.3.sp,
                        color = LabColors.Secondary,
                    )
                    LabChips(
                        chips = listOf(LabChip("track", "Track"), LabChip("album", "Album")),
                        selectedKey = if (rg.replayGainMode == ReplayGainMode.Album) "album" else "track",
                        onSelect = { key ->
                            controller.updateNormalize {
                                it.copy(replayGainMode = if (key == "album") ReplayGainMode.Album else ReplayGainMode.Track)
                            }
                        },
                    )
                    LabSlider(
                        "Preamp", LabFormat.gainLabel(rg.preampDb.toDouble()), rg.preampDb,
                        { v -> controller.updateNormalize { it.copy(preampDb = (v * 2f).roundToInt() / 2f) } },
                        -6f..6f,
                    )
                    Text(
                        "Applies ReplayGain tags or track loudness metadata so albums and playlists play at consistent volume.",
                        fontFamily = labFontFamily(),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = LabColors.Secondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
    )
}

// ---- Spatial --------------------------------------------------------------------------------

@Composable
private fun SpatialCard(controller: AudioLabController) {
    val state by controller.state.collectAsState()
    val spatial = state.spatial
    val stage = state.stage
    EffectCard(
        picture = { SpatialPicture(spatial) },
        header = {
            LabToggleRow(
                title = "Spatial Audio",
                checked = spatial.enabled,
                onCheckedChange = { on -> controller.updateSpatial { it.copy(enabled = on) } },
            )
        },
        expanded = spatial.enabled,
        options = {
            LabSegmented(
                options = listOf("Crossfeed", "Speakers"),
                selectedIndex = if (spatial.mode == SpatialMode.Crossfeed) 0 else 1,
                onSelect = { i ->
                    controller.updateSpatial {
                        it.copy(mode = if (i == 0) SpatialMode.Crossfeed else SpatialMode.Speakers)
                    }
                },
                height = 42.dp,
            )
            Spacer(Modifier.height(10.dp))
            if (spatial.mode == SpatialMode.Crossfeed) {
                LabChips(
                    chips = CrossfeedLevels.All.map { LabChip(it.key, it.label) },
                    selectedKey = CrossfeedLevels.All.firstOrNull {
                        abs(it.cutoffHz - spatial.cutoffHz) < 1f && abs(it.feedDb - spatial.feedDb) < 0.1f
                    }?.key,
                    onSelect = { key ->
                        CrossfeedLevels.All.firstOrNull { it.key == key }?.let { level ->
                            controller.updateSpatial { it.copy(cutoffHz = level.cutoffHz, feedDb = level.feedDb) }
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
                LabPanel {
                    LabSlider(
                        "Head shadow", "${spatial.cutoffHz.roundToInt()} Hz", spatial.cutoffHz,
                        { v -> controller.updateSpatial { it.copy(cutoffHz = (v / 10f).roundToInt() * 10f) } },
                        300f..1500f,
                    )
                    LabSlider(
                        "Crossfeed", "−${LabFormat.formatOneDecimal(spatial.feedDb.toDouble())} dB", 16f - spatial.feedDb,
                        { v -> controller.updateSpatial { it.copy(feedDb = ((16f - v) * 2f).roundToInt() / 2f) } },
                        1f..15f,
                    )
                    LabSlider(
                        "Amount", pct(spatial.amount), spatial.amount,
                        { v -> controller.updateSpatial { it.copy(amount = v) } },
                        0f..1f,
                    )
                }
            } else {
                LabPanel {
                    LabSlider(
                        "Speaker angle", "±${spatial.speakerAngle.roundToInt()}°", spatial.speakerAngle,
                        { v -> controller.updateSpatial { it.copy(speakerAngle = v.roundToInt().toFloat()) } },
                        10f..90f,
                    )
                    LabSlider(
                        "Amount", pct(spatial.amount), spatial.amount,
                        { v -> controller.updateSpatial { it.copy(amount = v) } },
                        0f..1f,
                    )
                    Text(
                        "Places a virtual stereo pair in front of your head with realistic interaural time and head-shadow cues.",
                        fontFamily = labFontFamily(),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = LabColors.Secondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        footer = if (stage.enabled && spatial.enabled) {
            {
                Text(
                    "3D Sims is active; Spatial Audio stays bypassed while the 3D stage renders room acoustics.",
                    fontFamily = labFontFamily(),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = LabColors.Secondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        } else null,
    )
}

// ---- Mono -----------------------------------------------------------------------------------

@Composable
private fun MonoCard(controller: AudioLabController) {
    val state by controller.state.collectAsState()
    val spatial = state.spatial
    LabCard(padding = 10.dp) {
        LabToggleRow(
            title = "Mono Audio",
            checked = spatial.mono,
            onCheckedChange = { on -> controller.updateSpatial { it.copy(mono = on) } },
            leadingDot = true,
        )
    }
}

// ---- Surround / Dolby Atmos -----------------------------------------------------------------

@Composable
private fun AtmosCard(controller: AudioLabController, host: AudioLabHostBridge) {
    val state by controller.state.collectAsState()
    val spatial = state.spatial
    EffectCard(
        picture = { AtmosPicture(enabled = spatial.surround, renderOnHeadphones = spatial.surround) },
        header = {
            LabToggleRow(
                title = "Dolby Atmos & Surround",
                checked = spatial.surround,
                onCheckedChange = { on -> controller.updateSpatial { it.copy(surround = on) } },
            )
        },
        expanded = false,
        options = {},
        footer = {
            Text(
                "Binaurally renders multichannel streams on headphones while passing stereo tracks cleanly untouched.",
                fontFamily = labFontFamily(),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = LabColors.Secondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                SupportPill("Decoder", host.atmosDecoderLabel)
                SupportPill("Spatializer", host.atmosSpatializerLabel)
            }
        },
    )
}

@Composable
private fun SupportPill(label: String, value: String) {
    Column {
        Text(
            label.uppercase(),
            fontFamily = labFontFamily(),
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 1.sp,
            color = LabColors.Faint,
        )
        Text(
            value,
            fontFamily = labFontFamily(),
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = LabColors.Secondary,
        )
    }
}

// ---- Speed & Pitch --------------------------------------------------------------------------

@Composable
private fun SpeedCard(controller: AudioLabController) {
    val state by controller.state.collectAsState()
    val playback = state.playback
    val reverb = state.reverb
    EffectCard(
        picture = { SpeedPicture(playback) },
        header = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Speed & Pitch",
                        fontFamily = labFontFamily(),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White,
                    )
                    Text(
                        if (playback.preservePitch) "Pitch stays locked" else "Pitch follows speed",
                        fontFamily = labFontFamily(),
                        fontSize = 12.sp,
                        color = LabColors.Secondary,
                    )
                }
                StepButton("−") {
                    controller.updatePlayback {
                        it.copy(speed = (((it.speed - 0.05f) * 100f).roundToInt() / 100f).coerceIn(MIN_LAB_SPEED, MAX_LAB_SPEED))
                    }
                }
                Text(
                    "${LabFormat.formatTwoDecimals(playback.speed.toDouble())}×",
                    fontFamily = labFontFamily(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                StepButton("+") {
                    controller.updatePlayback {
                        it.copy(speed = (((it.speed + 0.05f) * 100f).roundToInt() / 100f).coerceIn(MIN_LAB_SPEED, MAX_LAB_SPEED))
                    }
                }
            }
        },
        expanded = true,
        options = {
            LabChips(
                chips = SpeedPresets.All.map { LabChip(it.key, it.label) },
                selectedKey = if (abs(playback.speed - 0.85f) < 0.005f && !playback.preservePitch) {
                    if (reverb.enabled) "slowed_reverb" else "slowed"
                } else {
                    SpeedPresets.All.firstOrNull { p ->
                        !p.withReverb &&
                            abs(p.speed - playback.speed) < 0.005f &&
                            p.preservePitch == playback.preservePitch &&
                            (!p.preservePitch || abs(playback.pitchSemitones) < 0.05f)
                    }?.key
                },
                onSelect = { key ->
                    val p = SpeedPresets.All.first { it.key == key }
                    controller.updatePlayback {
                        it.copy(speed = p.speed, preservePitch = p.preservePitch, pitchSemitones = 0f)
                    }
                    if (p.withReverb) {
                        ReverbPresets.All.firstOrNull { it.id == "hall" }?.let { hall ->
                            controller.updateReverb { it.withPreset(hall).copy(enabled = true) }
                        }
                    } else if (key == "slowed" && reverb.enabled) {
                        controller.updateReverb { it.copy(enabled = false) }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    "Speed", "${LabFormat.formatTwoDecimals(playback.speed.toDouble())}×", log10(playback.speed),
                    { v ->
                        controller.updatePlayback {
                            it.copy(speed = (10f.pow(v) * 100f).roundToInt() / 100f)
                        }
                    },
                    log10(MIN_LAB_SPEED)..log10(MAX_LAB_SPEED),
                )
                LabToggleRow(
                    title = "Preserve pitch",
                    checked = playback.preservePitch,
                    onCheckedChange = { on -> controller.updatePlayback { it.copy(preservePitch = on) } },
                )
                LabCollapsible(playback.preservePitch) {
                    val semi = playback.pitchSemitones
                    val semiText = when {
                        abs(semi) < 0.05f -> "0 st"
                        semi > 0f -> "+${LabFormat.formatOneDecimal(semi.toDouble())} st"
                        else -> "−${LabFormat.formatOneDecimal(abs(semi).toDouble())} st"
                    }
                    LabSlider(
                        "Pitch shift", semiText, semi,
                        { v -> controller.updatePlayback { it.copy(pitchSemitones = (v * 2f).roundToInt() / 2f) } },
                        -12f..12f,
                    )
                }
                if (!playback.isNormal) {
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        LabTextAction("Reset speed & pitch") {
                            controller.updatePlayback { it.copy(speed = 1f, preservePitch = true, pitchSemitones = 0f) }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun StepButton(symbol: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(LabColors.Stage)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontFamily = labFontFamily(), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
    }
}

// ---- Volume Curve ---------------------------------------------------------------------------

@Composable
private fun VolumeCard(controller: AudioLabController, host: AudioLabHostBridge) {
    val state by controller.state.collectAsState()
    val curve = state.volume
    EffectCard(
        picture = { VolumeCurvePicture(curve, host.currentVolume) },
        header = {
            LabToggleRow(
                title = "Volume Curve",
                checked = curve.enabled,
                onCheckedChange = { on -> controller.updateVolume { it.copy(enabled = on) } },
            )
        },
        expanded = curve.enabled,
        options = {
            LabChips(
                chips = VolumeCurveShapes.All.map { LabChip(it.key, it.label) },
                selectedKey = VolumeCurveShapes.All.firstOrNull { abs(it.exponent - curve.exponent) < 0.05f }?.key,
                onSelect = { key ->
                    VolumeCurveShapes.All.firstOrNull { it.key == key }?.let { shape ->
                        controller.updateVolume { it.copy(exponent = shape.exponent) }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    "Curve steepness", "x^${LabFormat.formatOneDecimal(curve.exponent.toDouble())}", curve.exponent,
                    { v -> controller.updateVolume { it.copy(exponent = (v * 10f).roundToInt() / 10f) } },
                    1f..4f,
                )
                LabSlider(
                    "Max output limit", pct(curve.limit), curve.limit,
                    { v -> controller.updateVolume { it.copy(limit = (v * 100f).roundToInt() / 100f) } },
                    0.2f..1f,
                )
                Text(
                    "Gives finer control at low listening levels and optionally caps maximum loudness.",
                    fontFamily = labFontFamily(),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = LabColors.Secondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
    )
}
