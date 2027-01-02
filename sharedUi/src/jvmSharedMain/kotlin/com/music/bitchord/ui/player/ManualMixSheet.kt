// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.playback.smart.ManualEqMode
import com.music.bitchord.playback.smart.ManualEffectMode
import com.music.bitchord.playback.smart.ManualMixPreset
import com.music.bitchord.playback.smart.ManualMixRecipe
import com.music.bitchord.playback.smart.ManualMixStore
import com.music.bitchord.playback.smart.ManualVolumeCurve
import com.music.bitchord.playback.smart.recipeForPreset
import kotlin.math.abs
import kotlin.math.sin

/**
 * Spotify-style Manual AutoMix Studio sheet (matching Image 4):
 * - Dual stacked waveforms with color-coded Volume, EQ, and Effects transition curves
 * - Play/preview cursor & `4 bars ▾` pill selector
 * - Incoming track BPM / Camelot key row
 * - 3-column customization card (`Volume | EQ | Effects`)
 * - Bottom preset chips (`Auto | Fade | Rise | Blend | Drop | Overlap`) + Apply / Reset
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualMixSheet(
    outSong: Song,
    inSong: Song,
    outBpm: Double = 128.0,
    inBpm: Double = 130.0,
    camelotKey: String = "5A",
    onApplied: (ManualMixRecipe) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var recipe by remember(outSong.videoId, inSong.videoId) {
        mutableStateOf(
            ManualMixStore.recipeFor(outSong.videoId, inSong.videoId)
                ?: recipeForPreset(outSong.videoId, inSong.videoId, ManualMixPreset.RISE, bars = 4),
        )
    }
    var previewPlaying by remember { mutableStateOf(true) }
    var cursor by remember { mutableFloatStateOf(0.2f) }
    var barsMenuOpen by remember { mutableStateOf(false) }
    var volumeMenuOpen by remember { mutableStateOf(false) }
    var eqMenuOpen by remember { mutableStateOf(false) }
    var fxMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(previewPlaying, recipe.bars) {
        if (!previewPlaying) return@LaunchedEffect
        var lastNs = -1L
        val cycleSec = (recipe.bars.coerceIn(1, 16) * 1.1f).coerceIn(2.5f, 10f)
        while (true) {
            withFrameNanos { ns ->
                if (lastNs > 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    cursor = (cursor + dt / cycleSec) % 1f
                }
                lastNs = ns
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF141418),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Manual Mix",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${outSong.title} → ${inSong.title}",
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = {
                    ManualMixStore.remove(outSong.videoId, inSong.videoId)
                    recipe = recipeForPreset(outSong.videoId, inSong.videoId, ManualMixPreset.AUTO, bars = 4)
                }) {
                    Text("Reset", color = Color.White.copy(alpha = 0.72f))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Dual stacked waveforms + color-coded Volume (blue), EQ (yellow), Filter (pink) curves
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0B0B0F))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 16.dp)) {
                    val w = size.width
                    val h = size.height
                    val topCenter = h * 0.27f
                    val botCenter = h * 0.73f
                    val maxAmp = h * 0.21f
                    val barCount = 52
                    val barGap = w / barCount

                    // Subtle grid lines per bar
                    for (b in 1..3) {
                        val gx = w * (b / 4f)
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1.5f)
                    }

                    // Top waveform (outgoing track)
                    for (i in 0 until barCount) {
                        val t = i.toFloat() / barCount
                        val env = (1f - t * 0.45f).coerceIn(0.2f, 1f)
                        val wave = (0.35f + 0.65f * abs(sin(i * 0.85f + outSong.videoId.hashCode()))) * env
                        val x = i * barGap + barGap / 2f
                        drawLine(
                            color = Color.White.copy(alpha = if (t < cursor) 0.34f else 0.72f),
                            start = Offset(x, topCenter - wave * maxAmp),
                            end = Offset(x, topCenter + wave * maxAmp),
                            strokeWidth = (barGap * 0.52f).coerceAtLeast(2f),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Bottom waveform (incoming track)
                    for (i in 0 until barCount) {
                        val t = i.toFloat() / barCount
                        val env = (0.25f + t * 0.75f).coerceIn(0.2f, 1f)
                        val wave = (0.30f + 0.70f * abs(sin(i * 0.92f + inSong.videoId.hashCode()))) * env
                        val x = i * barGap + barGap / 2f
                        drawLine(
                            color = Color.White.copy(alpha = if (t < cursor) 0.88f else 0.38f),
                            start = Offset(x, botCenter - wave * maxAmp),
                            end = Offset(x, botCenter + wave * maxAmp),
                            strokeWidth = (barGap * 0.52f).coerceAtLeast(2f),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Volume curve (Sky Blue)
                    val volPath = Path().apply {
                        moveTo(0f, h * 0.92f)
                        when (recipe.volumeCurve) {
                            ManualVolumeCurve.OVERLAP -> {
                                cubicTo(w * 0.25f, h * 0.90f, w * 0.35f, h * 0.14f, w, h * 0.14f)
                            }
                            ManualVolumeCurve.SMOOTH -> {
                                cubicTo(w * 0.35f, h * 0.85f, w * 0.65f, h * 0.20f, w, h * 0.14f)
                            }
                            ManualVolumeCurve.SHARP -> {
                                lineTo(w * 0.45f, h * 0.85f)
                                lineTo(w * 0.55f, h * 0.14f)
                                lineTo(w, h * 0.14f)
                            }
                            ManualVolumeCurve.CUT -> {
                                lineTo(w * 0.49f, h * 0.90f)
                                lineTo(w * 0.51f, h * 0.14f)
                                lineTo(w, h * 0.14f)
                            }
                        }
                    }
                    drawPath(volPath, color = Color(0xFF38BDF8), style = Stroke(width = 3.5f, cap = StrokeCap.Round))

                    // EQ curve (Warm Yellow)
                    if (recipe.eqMode != ManualEqMode.NONE) {
                        val swapAt = when (recipe.eqMode) {
                            ManualEqMode.EARLY_BASS_SWAP -> 0.28f
                            ManualEqMode.MID_BASS_SWAP -> 0.52f
                            ManualEqMode.END_BASS_SWAP -> 0.78f
                            ManualEqMode.NONE -> 0.5f
                        }
                        val eqPath = Path().apply {
                            moveTo(0f, h * 0.88f)
                            lineTo(w * (swapAt - 0.08f).coerceAtLeast(0.05f), h * 0.88f)
                            lineTo(w * (swapAt + 0.08f).coerceAtMost(0.95f), h * 0.22f)
                            lineTo(w, h * 0.22f)
                        }
                        drawPath(eqPath, color = Color(0xFFFACC15), style = Stroke(width = 3f, cap = StrokeCap.Round))
                    }

                    // Effects curve (Pink/Magenta)
                    if (recipe.effectMode != ManualEffectMode.NONE) {
                        val fxPath = Path().apply {
                            moveTo(0f, h * 0.18f)
                            cubicTo(w * 0.30f, h * 0.22f, w * 0.45f, h * 0.82f, w, h * 0.78f)
                        }
                        drawPath(fxPath, color = Color(0xFFF472B6), style = Stroke(width = 3f, cap = StrokeCap.Round))
                    }

                    // Live preview cursor line
                    val cx = w * cursor
                    drawLine(Color.White, Offset(cx, 0f), Offset(cx, h), strokeWidth = 3f)
                }

                // Play/pause preview center pill
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                        .clickable { previewPlaying = !previewPlaying },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (previewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (previewPlaying) "Pause preview" else "Play preview",
                        tint = Color.White,
                    )
                }

                // `4 bars ▾` pill selector at bottom center
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF23232A))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable { barsMenuOpen = true }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${recipe.bars} bars", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = barsMenuOpen, onDismissRequest = { barsMenuOpen = false }) {
                        listOf(2, 4, 8, 16).forEach { bars ->
                            DropdownMenuItem(
                                text = { Text("$bars bars") },
                                onClick = {
                                    recipe = recipe.copy(bars = bars)
                                    barsMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Incoming track row with BPM & Camelot key badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = inSong.artworkAt(180) ?: inSong.thumbnailUrl,
                    contentDescription = inSong.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(inSong.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(inSong.artist, color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${inBpm.toInt()} bpm", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFDBA74).copy(alpha = 0.24f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(camelotKey, color = Color(0xFFFDBA74), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3-column customization card: Volume | EQ | Effects
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1F1F26))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                MixDropdownColumn(
                    label = "Volume",
                    labelColor = Color(0xFF38BDF8),
                    value = recipe.volumeCurve.label,
                    expanded = volumeMenuOpen,
                    onOpen = { volumeMenuOpen = true },
                    onDismiss = { volumeMenuOpen = false },
                    options = ManualVolumeCurve.entries.map { it.label },
                    onPick = { idx -> recipe = recipe.copy(volumeCurve = ManualVolumeCurve.entries[idx]) },
                    modifier = Modifier.weight(1f),
                )
                MixDropdownColumn(
                    label = "EQ",
                    labelColor = Color(0xFFFACC15),
                    value = recipe.eqMode.label,
                    expanded = eqMenuOpen,
                    onOpen = { eqMenuOpen = true },
                    onDismiss = { eqMenuOpen = false },
                    options = ManualEqMode.entries.map { it.label },
                    onPick = { idx -> recipe = recipe.copy(eqMode = ManualEqMode.entries[idx]) },
                    modifier = Modifier.weight(1f),
                )
                MixDropdownColumn(
                    label = "Effects",
                    labelColor = Color(0xFFF472B6),
                    value = recipe.effectMode.label,
                    expanded = fxMenuOpen,
                    onOpen = { fxMenuOpen = true },
                    onDismiss = { fxMenuOpen = false },
                    options = ManualEffectMode.entries.map { it.label },
                    onPick = { idx -> recipe = recipe.copy(effectMode = ManualEffectMode.entries[idx]) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Preset pills matching Image 4 bottom bar
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ManualMixPreset.entries.forEach { preset ->
                    val selected = recipe.preset == preset
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Color.White else Color(0xFF23232A))
                            .clickable {
                                recipe = recipeForPreset(outSong.videoId, inSong.videoId, preset, recipe.bars)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (preset == ManualMixPreset.AUTO) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (selected) Color.Black else Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = preset.label,
                            color = if (selected) Color.Black else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 14.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    ManualMixStore.save(recipe)
                    onApplied(recipe)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = CircleShape,
            ) {
                Text("Save Transition Mix", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun MixDropdownColumn(
    label: String,
    labelColor: Color,
    value: String,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    options: List<String>,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = labelColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                color = Color.White,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            options.forEachIndexed { idx, opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = {
                        onPick(idx)
                        onDismiss()
                    },
                )
            }
        }
    }
}
