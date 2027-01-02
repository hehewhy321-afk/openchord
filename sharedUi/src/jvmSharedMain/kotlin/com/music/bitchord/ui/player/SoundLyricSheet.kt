// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.playback.SOUND_PITCH_SEMITONES
import com.music.bitchord.playback.SOUND_SPEED_MAX
import com.music.bitchord.playback.SOUND_SPEED_MIN
import com.music.bitchord.playback.SOUND_SPEED_STEP
import com.music.bitchord.playback.SoundOctave
import com.music.bitchord.playback.SoundRoom
import com.music.bitchord.playback.SoundStyle
import com.music.bitchord.playback.clampSoundSpeed
import com.music.bitchord.playback.soundEffectsActive
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.cancel
import com.music.bitchord.sharedui.resources.decrease_lyrics_offset
import com.music.bitchord.sharedui.resources.increase_lyrics_offset
import com.music.bitchord.sharedui.resources.lyrics_offset
import com.music.bitchord.sharedui.resources.lyrics_offset_description
import com.music.bitchord.sharedui.resources.sound_bit_perfect_continue
import com.music.bitchord.sharedui.resources.sound_bit_perfect_message
import com.music.bitchord.sharedui.resources.sound_bit_perfect_title
import com.music.bitchord.sharedui.resources.sound_effects_active
import com.music.bitchord.sharedui.resources.sound_effects_active_party
import com.music.bitchord.sharedui.resources.sound_effects_bit_perfect_paused
import com.music.bitchord.sharedui.resources.sound_effects_reset
import com.music.bitchord.sharedui.resources.sound_equalizer
import com.music.bitchord.sharedui.resources.sound_lyric_offset
import com.music.bitchord.sharedui.resources.sound_octave
import com.music.bitchord.sharedui.resources.sound_octave_higher
import com.music.bitchord.sharedui.resources.sound_octave_lower
import com.music.bitchord.sharedui.resources.sound_octave_original
import com.music.bitchord.sharedui.resources.sound_pitch
import com.music.bitchord.sharedui.resources.sound_room
import com.music.bitchord.sharedui.resources.sound_room_arena
import com.music.bitchord.sharedui.resources.sound_room_booth
import com.music.bitchord.sharedui.resources.sound_room_hall
import com.music.bitchord.sharedui.resources.sound_room_quiet
import com.music.bitchord.sharedui.resources.sound_room_room
import com.music.bitchord.sharedui.resources.sound_speed
import com.music.bitchord.sharedui.resources.sound_style
import com.music.bitchord.sharedui.resources.sound_style_acoustic
import com.music.bitchord.sharedui.resources.sound_style_bass
import com.music.bitchord.sharedui.resources.sound_style_bright
import com.music.bitchord.sharedui.resources.sound_style_original
import com.music.bitchord.sharedui.resources.sound_style_vocal
import com.music.bitchord.sharedui.resources.sound_style_warm
import com.music.bitchord.ui.components.MenuFrostDark
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.math.roundToInt

private val SoundDrawerShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
private val SoundControlShape = RoundedCornerShape(16.dp)
private val SoundChipShape = RoundedCornerShape(50)
private val SoundScrimColor = Color.Black.copy(alpha = 0.52f)
private val SoundAccentGreen = Color(0xFF34C759)
private const val LyricStepMs = 100

/**
 * The player's "Sound & lyric offset" sheet: sound style, playback speed, pitch,
 * lyric offset, octave, room reverb, and direct jump into Equalizer / Audio Lab.
 */
@Composable
fun SoundLyricSheet(
    hazeState: HazeState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val speed by PlayerSettings.playbackSpeed.collectAsStateWithLifecycle()
    val style by PlayerSettings.soundStyle.collectAsStateWithLifecycle()
    val semitones by PlayerSettings.soundPitchSemitones.collectAsStateWithLifecycle()
    val octave by PlayerSettings.soundOctave.collectAsStateWithLifecycle()
    val room by PlayerSettings.soundRoom.collectAsStateWithLifecycle()
    val offsetMs by PlayerSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val bitPerfectEnabled by PlayerSettings.bitPerfectEnabled.collectAsStateWithLifecycle()
    val party by PlayerPlatform.host.party.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()

    val active = soundEffectsActive(speed, style, semitones, octave, room)
    var pendingEffect by remember { mutableStateOf<(() -> Unit)?>(null) }
    var bitPerfectConfirmed by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!active) bitPerfectConfirmed = false
    }

    fun requestEffect(activeAfter: Boolean, apply: () -> Unit) {
        if (!active && activeAfter && bitPerfectEnabled && !bitPerfectConfirmed) {
            pendingEffect = apply
        } else {
            apply()
        }
    }

    fun activeWith(
        nextSpeed: Float = speed,
        nextStyle: SoundStyle = style,
        nextSemitones: Int = semitones,
        nextOctave: SoundOctave = octave,
        nextRoom: SoundRoom = room,
    ): Boolean = soundEffectsActive(nextSpeed, nextStyle, nextSemitones, nextOctave, nextRoom)

    Box(
        modifier = modifier
            .fillMaxSize()
            .containSheetGestures()
            .background(SoundScrimColor)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp)
                .clip(SoundDrawerShape)
                .background(MenuFrostDark.copy(alpha = 0.94f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .padding(bottom = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f)),
            )
            Text(
                text = stringResource(Res.string.sound_lyric_offset),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().height(36.dp).padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (active) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(SoundAccentGreen))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stringResource(
                            when {
                                party.inParty -> Res.string.sound_effects_active_party
                                bitPerfectEnabled -> Res.string.sound_effects_bit_perfect_paused
                                else -> Res.string.sound_effects_active
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(Res.string.sound_effects_reset),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = if (active) 0.88f else 0.30f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = active) {
                            haptics.play(Haptic.Tap)
                            PlayerSettings.resetSoundEffects()
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }

            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                SoundSectionLabel(stringResource(Res.string.sound_style), null)
                SoundChipRow {
                    SoundStyle.entries.forEach { entry ->
                        SoundChip(
                            label = stringResource(
                                when (entry) {
                                    SoundStyle.ORIGINAL -> Res.string.sound_style_original
                                    SoundStyle.WARM -> Res.string.sound_style_warm
                                    SoundStyle.BRIGHT -> Res.string.sound_style_bright
                                    SoundStyle.VOCAL -> Res.string.sound_style_vocal
                                    SoundStyle.BASS -> Res.string.sound_style_bass
                                    SoundStyle.ACOUSTIC -> Res.string.sound_style_acoustic
                                },
                            ),
                            selected = style == entry,
                        ) {
                            haptics.play(Haptic.Select)
                            requestEffect(activeWith(nextStyle = entry)) {
                                PlayerSettings.setSoundStyle(entry)
                            }
                        }
                    }
                }

                SoundSectionLabel(stringResource(Res.string.sound_speed), formatSpeed(speed))
                ThinSlider(
                    value = speedToFraction(speed),
                    onValueChange = { fraction ->
                        val next = fractionToSpeed(fraction)
                        if (next != speed) {
                            requestEffect(activeWith(nextSpeed = next)) {
                                PlayerSettings.setPlaybackSpeed(next)
                            }
                        }
                    },
                    idleHeight = 5.dp,
                    activeHeight = 8.dp,
                    activeColor = SoundAccentGreen,
                    modifier = Modifier.fillMaxWidth(),
                )
                SoundTickLabels(listOf(0.5f, 1f, 1.5f, 2f).map { String.format(Locale.getDefault(), "%.1f×", it) })

                SoundSectionLabel(
                    stringResource(Res.string.sound_pitch),
                    if (semitones == 0) "0" else String.format(Locale.getDefault(), "%+d", semitones),
                )
                ThinSlider(
                    value = pitchToFraction(semitones),
                    onValueChange = { fraction ->
                        val next = fractionToPitch(fraction)
                        if (next != semitones) {
                            haptics.play(Haptic.Select)
                            requestEffect(activeWith(nextSemitones = next)) {
                                PlayerSettings.setSoundPitchSemitones(next)
                            }
                        }
                    },
                    idleHeight = 5.dp,
                    activeHeight = 8.dp,
                    activeColor = SoundAccentGreen,
                    modifier = Modifier.fillMaxWidth(),
                )
                SoundTickLabels(listOf("-6", "0", "+6"))

                SoundSectionLabel(stringResource(Res.string.lyrics_offset), formatOffset(offsetMs))
                Text(
                    text = stringResource(Res.string.lyrics_offset_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SoundOffsetButton(
                        label = "−",
                        contentDescription = stringResource(Res.string.decrease_lyrics_offset),
                        enabled = offsetMs > MIN_LYRICS_OFFSET_MS,
                    ) {
                        haptics.play(Haptic.Select)
                        PlayerSettings.setLyricsOffsetMs(offsetMs - LyricStepMs)
                    }
                    ThinSlider(
                        value = offsetToFraction(offsetMs),
                        onValueChange = { PlayerSettings.setLyricsOffsetMs(fractionToOffset(it)) },
                        idleHeight = 5.dp,
                        activeHeight = 8.dp,
                        activeColor = SoundAccentGreen,
                        modifier = Modifier.weight(1f),
                    )
                    SoundOffsetButton(
                        label = "+",
                        contentDescription = stringResource(Res.string.increase_lyrics_offset),
                        enabled = offsetMs < MAX_LYRICS_OFFSET_MS,
                    ) {
                        haptics.play(Haptic.Select)
                        PlayerSettings.setLyricsOffsetMs(offsetMs + LyricStepMs)
                    }
                }

                SoundSectionLabel(stringResource(Res.string.sound_octave), null)
                SoundChipRow {
                    SoundOctave.entries.forEach { entry ->
                        SoundChip(
                            label = stringResource(
                                when (entry) {
                                    SoundOctave.LOWER -> Res.string.sound_octave_lower
                                    SoundOctave.ORIGINAL -> Res.string.sound_octave_original
                                    SoundOctave.HIGHER -> Res.string.sound_octave_higher
                                },
                            ),
                            selected = octave == entry,
                        ) {
                            haptics.play(Haptic.Select)
                            requestEffect(activeWith(nextOctave = entry)) {
                                PlayerSettings.setSoundOctave(entry)
                            }
                        }
                    }
                }

                SoundSectionLabel(stringResource(Res.string.sound_room), null)
                SoundChipRow {
                    SoundRoom.entries.forEach { entry ->
                        SoundChip(
                            label = stringResource(
                                when (entry) {
                                    SoundRoom.QUIET -> Res.string.sound_room_quiet
                                    SoundRoom.BOOTH -> Res.string.sound_room_booth
                                    SoundRoom.ROOM -> Res.string.sound_room_room
                                    SoundRoom.HALL -> Res.string.sound_room_hall
                                    SoundRoom.ARENA -> Res.string.sound_room_arena
                                },
                            ),
                            selected = room == entry,
                        ) {
                            haptics.play(Haptic.Select)
                            requestEffect(activeWith(nextRoom = entry)) {
                                PlayerSettings.setSoundRoom(entry)
                            }
                        }
                    }
                }

                if (PlayerPlatform.host.equalizerAvailable) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SoundControlShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable {
                                haptics.play(Haptic.Tap)
                                onDismiss()
                                PlayerPlatform.host.openEqualizer()
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.sound_equalizer),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "›",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White.copy(alpha = 0.45f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    pendingEffect?.let { apply ->
        AlertDialog(
            onDismissRequest = { pendingEffect = null },
            containerColor = MenuFrostDark,
            title = { Text(text = stringResource(Res.string.sound_bit_perfect_title), color = Color.White) },
            text = {
                Text(
                    text = stringResource(Res.string.sound_bit_perfect_message),
                    color = Color.White.copy(alpha = 0.78f),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        bitPerfectConfirmed = true
                        pendingEffect = null
                        apply()
                    },
                ) {
                    Text(text = stringResource(Res.string.sound_bit_perfect_continue), color = SoundAccentGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingEffect = null }) {
                    Text(text = stringResource(Res.string.cancel), color = Color.White.copy(alpha = 0.75f))
                }
            },
        )
    }
}

@Composable
private fun SoundSectionLabel(label: String, value: String?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.88f),
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.62f),
            )
        }
    }
}

@Composable
private fun SoundChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun SoundChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) Color.Black else Color.White.copy(alpha = 0.82f),
        modifier = Modifier
            .clip(SoundChipShape)
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun SoundTickLabels(labels: List<String>) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        labels.forEach { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.42f),
            )
        }
    }
}

@Composable
private fun SoundOffsetButton(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { this.contentDescription = contentDescription },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White.copy(alpha = if (enabled) 0.88f else 0.25f),
        )
    }
}

private fun speedToFraction(speed: Float): Float =
    (clampSoundSpeed(speed) - SOUND_SPEED_MIN) / (SOUND_SPEED_MAX - SOUND_SPEED_MIN)

private fun fractionToSpeed(fraction: Float): Float {
    val raw = SOUND_SPEED_MIN + fraction.coerceIn(0f, 1f) * (SOUND_SPEED_MAX - SOUND_SPEED_MIN)
    return clampSoundSpeed((raw / SOUND_SPEED_STEP).roundToInt() * SOUND_SPEED_STEP)
}

private fun pitchToFraction(semitones: Int): Float =
    (semitones.coerceIn(-SOUND_PITCH_SEMITONES, SOUND_PITCH_SEMITONES) + SOUND_PITCH_SEMITONES)
        .toFloat() / (SOUND_PITCH_SEMITONES * 2)

private fun fractionToPitch(fraction: Float): Int =
    (fraction.coerceIn(0f, 1f) * SOUND_PITCH_SEMITONES * 2).roundToInt() - SOUND_PITCH_SEMITONES

private fun offsetToFraction(offsetMs: Int): Float =
    (offsetMs - MIN_LYRICS_OFFSET_MS).toFloat() / (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS)

private fun fractionToOffset(fraction: Float): Int {
    val raw = MIN_LYRICS_OFFSET_MS +
        fraction.coerceIn(0f, 1f) * (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS)
    return (raw / LyricStepMs).roundToInt() * LyricStepMs
}

private fun formatSpeed(speed: Float): String =
    String.format(Locale.getDefault(), "%.2f×", clampSoundSpeed(speed))

private fun formatOffset(offsetMs: Int): String =
    String.format(Locale.getDefault(), "%+.1f s", offsetMs / 1_000f)
