package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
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

    val bandCount = if (compact) 20 else 28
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
            secondaryColor = secondaryColor,
            modifier = clickModifier
                .fillMaxWidth()
                .height(if (compact) 26.dp else 44.dp),
        )
        AudioVisualizerStyle.LIQUID_WAVEFORM -> LiquidWaveformCanvas(
            frame = frame,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            modifier = clickModifier
                .fillMaxWidth()
                .height(if (compact) 28.dp else 46.dp),
        )
        AudioVisualizerStyle.CIRCULAR_VINYL -> CircularVinylPulseCanvas(
            frame = frame,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            modifier = clickModifier,
        )
        AudioVisualizerStyle.RETRO_LED_VU -> RetroLedVuVisualizer(
            frame = frame,
            accentColor = accentColor,
            compact = compact,
            modifier = clickModifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SpectrumBarsCanvas(
    frame: AudioSpectrumFrame,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val count = frame.bands.size
        if (count == 0 || size.width <= 0f || size.height <= 0f) return@Canvas
        val gap = (size.width / count) * 0.24f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val capHeight = 2.5.dp.toPx().coerceAtMost(size.height * 0.14f)
        val brush = Brush.verticalGradient(
            colors = listOf(accentColor, secondaryColor.copy(alpha = 0.72f)),
            startY = 0f,
            endY = size.height,
        )

        for (i in 0 until count) {
            val level = frame.bands[i].coerceIn(0f, 1f)
            val peak = frame.peaks.getOrElse(i) { level }.coerceIn(level, 1f)
            val x = i * (barWidth + gap)
            val barH = (level * (size.height - capHeight - 2f)).coerceAtLeast(2.dp.toPx())
            val top = size.height - barH

            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
            if (peak > 0.04f) {
                val capTop = (size.height - peak * (size.height - capHeight - 2f) - capHeight - 2f)
                    .coerceIn(0f, size.height - capHeight)
                drawRoundRect(
                    color = Color.White.copy(alpha = (0.45f + peak * 0.5f).coerceIn(0f, 1f)),
                    topLeft = Offset(x, capTop),
                    size = Size(barWidth, capHeight),
                    cornerRadius = CornerRadius(capHeight / 2f, capHeight / 2f),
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
        val midY = h / 2f
        val maxAmp = h * 0.44f
        val wave = frame.waveform
        val points = wave.size
        if (points < 4) return@Canvas

        // Background shimmer wave from FFT bands.
        val bandPath = Path()
        val bandCount = frame.bands.size.coerceAtLeast(2)
        val bandStep = w / (bandCount - 1)
        bandPath.moveTo(0f, h)
        for (i in 0 until bandCount) {
            val x = i * bandStep
            val env = sin(i.toFloat() / (bandCount - 1) * PI).toFloat()
            val y = midY - frame.bands[i].coerceIn(0f, 1f) * maxAmp * (0.45f + 0.55f * env)
            if (i == 0) {
                bandPath.lineTo(x, y)
            } else {
                val prevX = (i - 1) * bandStep
                val cx = (prevX + x) / 2f
                val prevEnv = sin((i - 1).toFloat() / (bandCount - 1) * PI).toFloat()
                val prevY = midY - frame.bands[i - 1].coerceIn(0f, 1f) * maxAmp * (0.45f + 0.55f * prevEnv)
                bandPath.cubicTo(cx, prevY, cx, y, x, y)
            }
        }
        bandPath.lineTo(w, h)
        bandPath.close()
        drawPath(
            path = bandPath,
            brush = Brush.verticalGradient(
                colors = listOf(secondaryColor.copy(alpha = 0.42f), Color.Transparent),
                startY = 0f,
                endY = h,
            ),
        )

        // Foreground time-domain liquid wave.
        val linePath = Path()
        val stepX = w / (points - 1)
        for (i in 0 until points) {
            val x = i * stepX
            val y = (midY - wave[i].coerceIn(-1f, 1f) * maxAmp * (0.75f + frame.bass * 0.35f))
                .coerceIn(2f, h - 2f)
            if (i == 0) {
                linePath.moveTo(x, y)
            } else {
                val prevX = (i - 1) * stepX
                val prevY = (midY - wave[i - 1].coerceIn(-1f, 1f) * maxAmp * (0.75f + frame.bass * 0.35f))
                    .coerceIn(2f, h - 2f)
                val cx = (prevX + x) / 2f
                linePath.cubicTo(cx, prevY, cx, y, x, y)
            }
        }
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(
                colors = listOf(secondaryColor, accentColor, Color.White.copy(alpha = 0.9f), accentColor, secondaryColor),
            ),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun CircularVinylPulseCanvas(
    frame: AudioSpectrumFrame,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val minDim = min(size.width, size.height)
        if (minDim <= 0f) return@Canvas

        val bassPulse = frame.bass.coerceIn(0f, 1f)
        val baseRadius = minDim * (0.41f + bassPulse * 0.025f)
        val maxSpoke = minDim * 0.095f

        // Soft bass halo ring.
        drawCircle(
            color = accentColor.copy(alpha = (0.14f + bassPulse * 0.24f).coerceIn(0f, 0.45f)),
            radius = baseRadius + bassPulse * 12.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 6.dp.toPx()),
        )

        // Subtle vinyl groove accent rings.
        drawCircle(
            color = Color.White.copy(alpha = 0.14f),
            radius = baseRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )

        val spokes = 48
        val bands = frame.bands
        for (i in 0 until spokes) {
            val angle = (i.toFloat() / spokes) * 2f * PI.toFloat() - (PI.toFloat() / 2f)
            val mirrored = if (i < spokes / 2) i else spokes - 1 - i
            val bandIdx = ((mirrored.toFloat() / (spokes / 2)) * (bands.size - 1)).toInt()
                .coerceIn(0, bands.lastIndex.coerceAtLeast(0))
            val energy = bands.getOrElse(bandIdx) { 0f }.coerceIn(0f, 1f)
            val len = 3.dp.toPx() + energy * maxSpoke

            val start = Offset(cx + cos(angle) * baseRadius, cy + sin(angle) * baseRadius)
            val end = Offset(cx + cos(angle) * (baseRadius + len), cy + sin(angle) * (baseRadius + len))
            drawLine(
                color = if (energy > 0.62f) Color.White.copy(alpha = 0.88f)
                else if (i % 2 == 0) accentColor.copy(alpha = 0.72f + energy * 0.28f)
                else secondaryColor.copy(alpha = 0.65f + energy * 0.3f),
                start = start,
                end = end,
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun RetroLedVuVisualizer(
    frame: AudioSpectrumFrame,
    accentColor: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val segCount = if (compact) 18 else 24
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
    ) {
        LedChannelRow(label = "L", level = frame.leftVu, peak = frame.leftPeakVu, segments = segCount, compact = compact)
        LedChannelRow(label = "R", level = frame.rightVu, peak = frame.rightPeakVu, segments = segCount, compact = compact)
        if (!compact) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("-48", "-24", "-12", "-6", "0 dB").forEach { tick ->
                    Text(
                        text = tick,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentColor.copy(alpha = 0.65f),
                    )
                }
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
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.8f),
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(if (compact) 6.dp else 9.dp),
        ) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val gap = 2.dp.toPx()
            val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(2f)
            val litCount = (level.coerceIn(0f, 1f) * segments).toInt()
            val peakIdx = (peak.coerceIn(0f, 1f) * segments).toInt().coerceIn(0, segments - 1)
            val radius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())

            for (i in 0 until segments) {
                val frac = i.toFloat() / segments.coerceAtLeast(1)
                val baseColor = when {
                    frac < 0.62f -> Color(0xFF28E07B) // Classic green
                    frac < 0.84f -> Color(0xFFFFC82E) // Warm amber
                    else -> Color(0xFFFF3B5C)         // Peak red
                }
                val isLit = i < litCount
                val isPeakHold = peak > 0.04f && i == peakIdx
                val drawColor = when {
                    isLit -> baseColor
                    isPeakHold -> baseColor.copy(alpha = 0.95f)
                    else -> baseColor.copy(alpha = 0.16f)
                }
                drawRoundRect(
                    color = drawColor,
                    topLeft = Offset(i * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = radius,
                )
            }
        }
    }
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
