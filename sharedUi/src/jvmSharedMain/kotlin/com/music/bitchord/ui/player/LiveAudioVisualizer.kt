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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.appearance.AudioVisualizerStyle
import com.music.bitchord.playback.audiolab.AudioSpectrumFrame
import com.music.bitchord.playback.audiolab.AudioTap
import com.music.bitchord.playback.audiolab.LiveAudioSpectrumAnalyzer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val NeonCyan = Color(0xFF38F2FF)
private val NeonViolet = Color(0xFFA855F7)
private val NeonCoral = Color(0xFFFF4D7D)
private val NeonGold = Color(0xFFFFC857)

/**
 * Subscribes to [AudioTap] only while [enabled] is true so steady-state playback
 * pays zero DSP tap overhead when the visualizer is off.
 */
@Composable
fun rememberLiveAudioSpectrum(
    isPlaying: Boolean,
    enabled: Boolean,
    bandCount: Int = 28,
): State<AudioSpectrumFrame> {
    val analyzer = remember(bandCount) { LiveAudioSpectrumAnalyzer(bandCount = bandCount) }
    val state = remember { mutableStateOf(AudioSpectrumFrame.empty(bandCount = bandCount)) }

    DisposableEffect(enabled) {
        if (enabled) {
            AudioTap.listen()
        }
        onDispose {
            if (enabled) {
                AudioTap.stopListening()
            }
        }
    }

    LaunchedEffect(enabled, isPlaying, analyzer) {
        if (!enabled) {
            state.value = AudioSpectrumFrame.empty(bandCount = bandCount)
            return@LaunchedEffect
        }
        while (isActive) {
            val frame = analyzer.update(isPlaying = isPlaying)
            state.value = frame
            delay(if (isPlaying || frame.isActive) 33L else 120L)
        }
    }

    return state
}

/**
 * Renders the selected real-time audio visualizer style driven directly by
 * [LiveAudioSpectrumAnalyzer] (Android Float32 DSP PCM or Desktop mpv astats).
 */
@Composable
fun LiveAudioVisualizer(
    style: AudioVisualizerStyle,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    secondaryColor: Color = accentColor.copy(alpha = 0.55f),
    compact: Boolean = false,
    onTap: (() -> Unit)? = null,
) {
    if (style == AudioVisualizerStyle.OFF) return

    val bandCount = if (compact) 24 else 32
    val frame by rememberLiveAudioSpectrum(
        isPlaying = isPlaying,
        enabled = true,
        bandCount = bandCount,
    )

    val clickModifier = if (onTap != null) {
        modifier.clickable(onClick = onTap)
    } else {
        modifier
    }

    when (style) {
        AudioVisualizerStyle.OFF -> Unit
        AudioVisualizerStyle.SPECTRUM_BARS -> SpectrumBarsCanvas(
            frame = frame,
            accentColor = accentColor,
            compact = compact,
            modifier = clickModifier
                .fillMaxWidth()
                .height(if (compact) 38.dp else 56.dp),
        )
        AudioVisualizerStyle.LIQUID_WAVEFORM -> LiquidWaveformCanvas(
            frame = frame,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            modifier = clickModifier
                .fillMaxWidth()
                .height(if (compact) 40.dp else 58.dp),
        )
        AudioVisualizerStyle.CIRCULAR_VINYL -> CircularVinylPulseCanvas(
            frame = frame,
            accentColor = accentColor,
            modifier = clickModifier,
        )
        AudioVisualizerStyle.RETRO_LED_VU -> RetroLedVuVisualizer(
            frame = frame,
            compact = compact,
            modifier = clickModifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SpectrumBarsCanvas(
    frame: AudioSpectrumFrame,
    accentColor: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val count = frame.bands.size
        if (count == 0 || size.width <= 0f || size.height <= 0f) return@Canvas
        val baselineY = size.height * 0.78f
        val maxUp = baselineY - 4.dp.toPx()
        val maxReflect = size.height - baselineY
        val gap = (size.width / count) * 0.28f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.5f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val capH = 2.6.dp.toPx()

        // Subtle luminous horizon line.
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, NeonCyan.copy(alpha = 0.25f), NeonCoral.copy(alpha = 0.3f), Color.Transparent),
            ),
            start = Offset(0f, baselineY),
            end = Offset(size.width, baselineY),
            strokeWidth = 1.dp.toPx(),
        )

        for (i in 0 until count) {
            val frac = i.toFloat() / (count - 1).coerceAtLeast(1)
            val barColor = spectrumColorAt(frac)
            val level = frame.bands[i].coerceIn(0f, 1f)
            val peak = frame.peaks.getOrElse(i) { level }.coerceIn(level, 1f)
            val x = i * (barWidth + gap)
            val barH = (level * maxUp).coerceAtLeast(2.5.dp.toPx())
            val top = baselineY - barH

            // Soft outer neon halo behind active bars.
            if (level > 0.14f) {
                drawRoundRect(
                    color = barColor.copy(alpha = (level * 0.28f).coerceIn(0f, 0.32f)),
                    topLeft = Offset(x - 1.5.dp.toPx(), (top - 2.dp.toPx()).coerceAtLeast(0f)),
                    size = Size(barWidth + 3.dp.toPx(), barH + 2.dp.toPx()),
                    cornerRadius = radius,
                )
            }

            // Crisp luminous gradient bar.
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.92f), barColor, barColor.copy(alpha = 0.55f)),
                    startY = top,
                    endY = baselineY,
                ),
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = radius,
            )

            // Mirrored glass reflection below horizon.
            val reflectH = (barH * 0.28f).coerceAtMost(maxReflect)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(barColor.copy(alpha = 0.30f), Color.Transparent),
                    startY = baselineY,
                    endY = baselineY + reflectH,
                ),
                topLeft = Offset(x, baselineY + 1.dp.toPx()),
                size = Size(barWidth, reflectH),
                cornerRadius = radius,
            )

            // Floating glowing peak-hold cap.
            if (peak > 0.06f) {
                val capTop = (baselineY - peak * maxUp - capH - 2.dp.toPx()).coerceAtLeast(0f)
                drawRoundRect(
                    color = if (peak > 0.72f) NeonGold else accentColor.copy(alpha = 0.95f),
                    topLeft = Offset(x, capTop),
                    size = Size(barWidth, capH),
                    cornerRadius = CornerRadius(capH / 2f, capH / 2f),
                )
            }
        }
    }
}

@Composable
private fun LiquidWaveformCanvas(
    frame: AudioSpectrumFrame,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val midY = h * 0.52f
        val maxAmp = h * 0.44f
        val wave = frame.waveform
        val points = wave.size
        if (points < 4) return@Canvas

        // Layer 1: Aurora spectral silk fill (symmetric upper + subtle lower mirror).
        val bandCount = frame.bands.size.coerceAtLeast(2)
        val bandStep = w / (bandCount - 1)
        val upperSilk = Path().apply {
            moveTo(0f, midY)
            for (i in 0 until bandCount) {
                val x = i * bandStep
                val env = sin(i.toFloat() / (bandCount - 1) * PI).toFloat()
                val y = midY - frame.bands[i].coerceIn(0f, 1f) * maxAmp * (0.35f + 0.65f * env)
                if (i == 0) {
                    lineTo(x, y)
                } else {
                    val prevX = (i - 1) * bandStep
                    val prevEnv = sin((i - 1).toFloat() / (bandCount - 1) * PI).toFloat()
                    val prevY = midY - frame.bands[i - 1].coerceIn(0f, 1f) * maxAmp * (0.35f + 0.65f * prevEnv)
                    val cx = (prevX + x) / 2f
                    cubicTo(cx, prevY, cx, y, x, y)
                }
            }
            lineTo(w, midY)
            close()
        }
        drawPath(
            path = upperSilk,
            brush = Brush.horizontalGradient(
                listOf(
                    NeonCyan.copy(alpha = 0.34f),
                    NeonViolet.copy(alpha = 0.44f),
                    NeonCoral.copy(alpha = 0.42f),
                    NeonGold.copy(alpha = 0.30f),
                ),
            ),
        )

        val lowerSilk = Path().apply {
            moveTo(0f, midY)
            for (i in 0 until bandCount) {
                val x = i * bandStep
                val env = sin(i.toFloat() / (bandCount - 1) * PI).toFloat()
                val y = midY + frame.bands[i].coerceIn(0f, 1f) * maxAmp * 0.45f * (0.35f + 0.65f * env)
                if (i == 0) {
                    lineTo(x, y)
                } else {
                    val prevX = (i - 1) * bandStep
                    val prevEnv = sin((i - 1).toFloat() / (bandCount - 1) * PI).toFloat()
                    val prevY = midY + frame.bands[i - 1].coerceIn(0f, 1f) * maxAmp * 0.45f * (0.35f + 0.65f * prevEnv)
                    val cx = (prevX + x) / 2f
                    cubicTo(cx, prevY, cx, y, x, y)
                }
            }
            lineTo(w, midY)
            close()
        }
        drawPath(
            path = lowerSilk,
            brush = Brush.horizontalGradient(
                listOf(
                    NeonCyan.copy(alpha = 0.16f),
                    NeonViolet.copy(alpha = 0.22f),
                    NeonCoral.copy(alpha = 0.20f),
                    secondaryColor.copy(alpha = 0.14f),
                ),
            ),
        )

        // Layer 2: Glowing real-time PCM wave crest (bloom pass + crisp core pass).
        val linePath = Path()
        val stepX = w / (points - 1)
        val gain = 0.85f + frame.bass * 0.42f
        for (i in 0 until points) {
            val x = i * stepX
            val env = sin(i.toFloat() / (points - 1) * PI).toFloat()
            val y = (midY - wave[i].coerceIn(-1f, 1f) * maxAmp * gain * (0.35f + 0.65f * env))
                .coerceIn(3f, h - 3f)
            if (i == 0) {
                linePath.moveTo(x, y)
            } else {
                val prevX = (i - 1) * stepX
                val prevEnv = sin((i - 1).toFloat() / (points - 1) * PI).toFloat()
                val prevY = (midY - wave[i - 1].coerceIn(-1f, 1f) * maxAmp * gain * (0.35f + 0.65f * prevEnv))
                    .coerceIn(3f, h - 3f)
                val cx = (prevX + x) / 2f
                linePath.cubicTo(cx, prevY, cx, y, x, y)
            }
        }
        val waveBrush = Brush.horizontalGradient(
            listOf(NeonCyan, NeonViolet, NeonCoral, NeonGold, accentColor),
        )
        drawPath(
            path = linePath,
            brush = waveBrush,
            alpha = 0.36f,
            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(
                listOf(NeonCyan, Color.White.copy(alpha = 0.96f), NeonCoral, NeonGold),
            ),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun CircularVinylPulseCanvas(
    frame: AudioSpectrumFrame,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val minDim = min(size.width, size.height)
        if (minDim <= 0f) return@Canvas

        val bassPulse = frame.bass.coerceIn(0f, 1f)
        val baseRadius = minDim * (0.43f + bassPulse * 0.02f)
        val maxPetal = minDim * 0.075f
        val sweepBrush = Brush.sweepGradient(
            colors = listOf(NeonCyan, NeonViolet, NeonCoral, NeonGold, NeonCyan),
            center = Offset(cx, cy),
        )

        // Outer breathing aurora glow ring.
        drawCircle(
            brush = sweepBrush,
            radius = baseRadius + bassPulse * 10.dp.toPx(),
            center = Offset(cx, cy),
            alpha = (0.16f + bassPulse * 0.24f).coerceIn(0f, 0.42f),
            style = Stroke(width = 10.dp.toPx()),
        )

        // Smooth closed radial frequency wave ring (continuous aurora loop).
        val points = 64
        val bands = frame.bands
        val ringPath = Path()
        for (i in 0..points) {
            val idx = i % points
            val angle = (idx.toFloat() / points) * 2f * PI.toFloat() - (PI.toFloat() / 2f)
            val mirrored = if (idx < points / 2) idx else points - idx
            val bandIdx = ((mirrored.toFloat() / (points / 2)) * (bands.size - 1)).toInt()
                .coerceIn(0, bands.lastIndex.coerceAtLeast(0))
            val energy = bands.getOrElse(bandIdx) { 0f }.coerceIn(0f, 1f)
            val r = baseRadius + energy * maxPetal
            val px = cx + cos(angle) * r
            val py = cy + sin(angle) * r
            if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
        }
        ringPath.close()

        drawPath(
            path = ringPath,
            brush = sweepBrush,
            alpha = 0.35f,
            style = Stroke(width = 7.dp.toPx()),
        )
        drawPath(
            path = ringPath,
            brush = sweepBrush,
            alpha = 0.92f,
            style = Stroke(width = 2.4.dp.toPx()),
        )

        // Crisp inner hairline ring.
        drawCircle(
            color = accentColor.copy(alpha = 0.30f),
            radius = baseRadius - 3.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
private fun RetroLedVuVisualizer(
    frame: AudioSpectrumFrame,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val segCount = if (compact) 20 else 26
    val bezelShape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(bezelShape)
            .background(Color.Black.copy(alpha = 0.32f))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), bezelShape)
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
    ) {
        LedChannelRow(label = "L", level = frame.leftVu, peak = frame.leftPeakVu, segments = segCount, compact = compact)
        LedChannelRow(label = "R", level = frame.rightVu, peak = frame.rightPeakVu, segments = segCount, compact = compact)
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("-48", "-24", "-12", "-6", "0 dB").forEach { tick ->
                Text(
                    text = tick,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (tick == "0 dB") Color(0xFFFF5C75) else Color.White.copy(alpha = 0.50f),
                )
            }
        }
    }
}

@Composable
private fun LedChannelRow(
    label: String,
    level: Float,
    peak: Float,
    segments: Int,
    compact: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            fontSize = if (compact) 9.sp else 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White.copy(alpha = 0.82f),
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(if (compact) 7.dp else 10.dp),
        ) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val gap = 2.2.dp.toPx()
            val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(2f)
            val litCount = (level.coerceIn(0f, 1f) * segments).toInt()
            val peakIdx = (peak.coerceIn(0f, 1f) * segments).toInt().coerceIn(0, segments - 1)
            val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())

            for (i in 0 until segments) {
                val frac = i.toFloat() / segments.coerceAtLeast(1)
                val baseColor = when {
                    frac < 0.60f -> Color(0xFF28E883)
                    frac < 0.82f -> Color(0xFFFFCA3A)
                    else -> Color(0xFFFF3B62)
                }
                val isLit = i < litCount
                val isPeakHold = peak > 0.04f && i == peakIdx
                val left = i * (segW + gap)

                if (isLit || isPeakHold) {
                    drawRoundRect(
                        color = baseColor.copy(alpha = 0.34f),
                        topLeft = Offset(left - 1.dp.toPx(), -1.dp.toPx()),
                        size = Size(segW + 2.dp.toPx(), size.height + 2.dp.toPx()),
                        cornerRadius = radius,
                    )
                }
                drawRoundRect(
                    color = when {
                        isLit -> baseColor
                        isPeakHold -> Color.White.copy(alpha = 0.92f)
                        else -> baseColor.copy(alpha = 0.14f)
                    },
                    topLeft = Offset(left, 0f),
                    size = Size(segW, size.height),
                    cornerRadius = radius,
                )
            }
        }
    }
}

private fun spectrumColorAt(fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return when {
        t < 0.38f -> lerpColor(NeonCyan, NeonViolet, t / 0.38f)
        t < 0.76f -> lerpColor(NeonViolet, NeonCoral, (t - 0.38f) / 0.38f)
        else -> lerpColor(NeonCoral, NeonGold, (t - 0.76f) / 0.24f)
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = a.alpha + (b.alpha - a.alpha) * f,
    )
}

/** Cycles to the next visualizer style when the user taps the visualizer strip. */
fun AudioVisualizerStyle.nextStyle(): AudioVisualizerStyle {
    val activeStyles = listOf(
        AudioVisualizerStyle.SPECTRUM_BARS,
        AudioVisualizerStyle.LIQUID_WAVEFORM,
        AudioVisualizerStyle.CIRCULAR_VINYL,
        AudioVisualizerStyle.RETRO_LED_VU,
    )
    val idx = activeStyles.indexOf(this)
    return if (idx < 0) activeStyles.first() else activeStyles[(idx + 1) % activeStyles.size]
}

/** Horizontal selector row for picking [AudioVisualizerStyle] in settings or appearance panels. */
@Composable
fun VisualizerStyleSelectorRow(
    selected: AudioVisualizerStyle,
    onSelect: (AudioVisualizerStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AudioVisualizerStyle.entries.forEach { style ->
                FilterChip(
                    selected = selected == style,
                    onClick = { onSelect(style) },
                    label = {
                        Text(
                            text = style.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                )
            }
        }
    }
}
