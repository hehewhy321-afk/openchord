package com.music.openchord.desktop.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.music.openchord.desktop.platform.DesktopBorderEffect
import com.music.openchord.desktop.platform.DesktopThemeMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val DesktopDarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    secondary = Color(0xFFFA2D48),
    onSecondary = Color.White,
    background = Color(0xFF0A0A0C),
    onBackground = Color.White,
    surface = Color(0xFF111114),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C21),
    onSurfaceVariant = Color(0xFF9A9AA3),
    outline = Color(0xFF2C2C32),
    error = Color(0xFFFF5A5F),
    onError = Color.White,
)

val DesktopLightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF111114),
    onPrimary = Color.White,
    secondary = Color(0xFFE01E3A),
    onSecondary = Color.White,
    background = Color(0xFFF6F6F9),
    onBackground = Color(0xFF111114),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFEAEAEF),
    onSurfaceVariant = Color(0xFF5A5A64),
    outline = Color(0xFFD2D2DA),
    error = Color(0xFFD92D38),
    onError = Color.White,
)

/**
 * Resolves the Desktop Material3 [ColorScheme] for the requested [themeMode].
 */
@Composable
fun desktopColorScheme(
    themeMode: DesktopThemeMode,
    isSystemDark: Boolean = isSystemInDarkTheme(),
): ColorScheme = when (themeMode) {
    DesktopThemeMode.DARK -> DesktopDarkColorScheme
    DesktopThemeMode.LIGHT -> DesktopLightColorScheme
    DesktopThemeMode.SYSTEM -> if (isSystemDark) DesktopDarkColorScheme else DesktopLightColorScheme
}

/**
 * Non-interactive animated perimeter lighting overlay supporting Neon Glow,
 * Prism rainbow flow, Breathing halo, Aurora edge, and Music-Sync reactive pulsing.
 */
@Composable
fun DesktopBorderLightOverlay(
    effect: DesktopBorderEffect,
    intensity: Float,
    thicknessDp: Float,
    syncEnergy: Float = 0.5f,
    customColorArgb: Int? = null,
    isPlaying: Boolean = true,
    cornerRadiusDp: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val clampedIntensity = intensity.coerceIn(0f, 1f)
    if (effect == DesktopBorderEffect.NONE || clampedIntensity <= 0.01f) return

    val baseAccent = customColorArgb?.let(::Color) ?: MaterialTheme.colorScheme.secondary
    val clampedThicknessDp = thicknessDp.coerceIn(2f, 14f)
    val clampedEnergy = syncEnergy.coerceIn(0f, 1f)

    val transition = rememberInfiniteTransition(label = "desktop_border_lights")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (effect) {
                    DesktopBorderEffect.PRISM_FLOW -> 5200
                    DesktopBorderEffect.AURORA_EDGE -> 6800
                    DesktopBorderEffect.BREATHING -> 3600
                    DesktopBorderEffect.MUSIC_SYNC -> if (isPlaying) 1400 else 3200
                    DesktopBorderEffect.NEON_GLOW -> 2800
                    DesktopBorderEffect.NONE -> 4000
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "border_phase",
    )

    val wave = 0.5f + 0.5f * sin(phase * 2f * PI.toFloat())
    val activePlayBoost = if (isPlaying) 1f else 0.45f

    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val strokePx = clampedThicknessDp.dp.toPx()
        val cornerPx = cornerRadiusDp.dp.toPx().coerceAtLeast(0f)
        val center = Offset(size.width / 2f, size.height / 2f)

        val brush = when (effect) {
            DesktopBorderEffect.NONE -> return@Canvas
            DesktopBorderEffect.NEON_GLOW -> {
                val secondary = shiftHueColor(baseAccent, 36f)
                val pulse = 0.8f + 0.2f * wave * activePlayBoost
                Brush.linearGradient(
                    colors = listOf(
                        baseAccent.copy(alpha = clampedIntensity * pulse),
                        secondary.copy(alpha = clampedIntensity * 0.9f * pulse),
                        baseAccent.copy(alpha = clampedIntensity * pulse),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                )
            }

            DesktopBorderEffect.PRISM_FLOW -> {
                val angle = phase * 2f * PI.toFloat()
                val radius = maxOf(size.width, size.height) * 0.7f
                val start = Offset(
                    center.x + cos(angle) * radius,
                    center.y + sin(angle) * radius,
                )
                val end = Offset(
                    center.x - cos(angle) * radius,
                    center.y - sin(angle) * radius,
                )
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFF3B5C).copy(alpha = clampedIntensity),
                        Color(0xFFFFB800).copy(alpha = clampedIntensity),
                        Color(0xFF28E07B).copy(alpha = clampedIntensity),
                        Color(0xFF00D4FF).copy(alpha = clampedIntensity),
                        Color(0xFF8E63F5).copy(alpha = clampedIntensity),
                        Color(0xFFFF3B5C).copy(alpha = clampedIntensity),
                    ),
                    start = start,
                    end = end,
                )
            }

            DesktopBorderEffect.BREATHING -> {
                val breathAlpha = (0.28f + 0.72f * wave) * clampedIntensity
                val halo = shiftHueColor(baseAccent, 18f)
                Brush.linearGradient(
                    colors = listOf(
                        baseAccent.copy(alpha = breathAlpha),
                        halo.copy(alpha = breathAlpha * 0.85f),
                        baseAccent.copy(alpha = breathAlpha),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                )
            }

            DesktopBorderEffect.MUSIC_SYNC -> {
                val reactive = (0.25f + 0.75f * clampedEnergy * activePlayBoost) * (0.75f + 0.25f * wave)
                val syncAlpha = (clampedIntensity * reactive).coerceIn(0.08f, 1f)
                val complementary = shiftHueColor(baseAccent, 48f)
                val coolShift = shiftHueColor(baseAccent, -42f)
                Brush.linearGradient(
                    colors = listOf(
                        baseAccent.copy(alpha = syncAlpha),
                        complementary.copy(alpha = syncAlpha),
                        coolShift.copy(alpha = syncAlpha),
                        baseAccent.copy(alpha = syncAlpha),
                    ),
                    start = Offset(0f, size.height * wave),
                    end = Offset(size.width, size.height * (1f - wave)),
                )
            }

            DesktopBorderEffect.AURORA_EDGE -> {
                val shift = phase * size.width
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF14F195).copy(alpha = clampedIntensity * 0.92f),
                        Color(0xFF00D2FF).copy(alpha = clampedIntensity * 0.92f),
                        Color(0xFF9945FF).copy(alpha = clampedIntensity * 0.88f),
                        Color(0xFF14F195).copy(alpha = clampedIntensity * 0.92f),
                    ),
                    start = Offset(shift - size.width * 0.5f, 0f),
                    end = Offset(shift + size.width * 0.5f, size.height),
                )
            }
        }

        val dynamicScale = when (effect) {
            DesktopBorderEffect.MUSIC_SYNC -> 0.85f + 0.55f * clampedEnergy * activePlayBoost
            DesktopBorderEffect.BREATHING -> 0.85f + 0.30f * wave
            else -> 1f
        }
        val coreWidth = strokePx * dynamicScale

        // Outer soft halo
        val outerStroke = (coreWidth * 2.4f).coerceAtMost(size.minDimension * 0.15f)
        drawRoundRect(
            brush = brush,
            topLeft = Offset(outerStroke * 0.25f, outerStroke * 0.25f),
            size = Size(
                (size.width - outerStroke * 0.5f).coerceAtLeast(1f),
                (size.height - outerStroke * 0.5f).coerceAtLeast(1f),
            ),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            alpha = 0.28f * clampedIntensity,
            style = Stroke(width = outerStroke),
        )

        // Crisp inner perimeter edge
        val inset = coreWidth * 0.5f
        drawRoundRect(
            brush = brush,
            topLeft = Offset(inset, inset),
            size = Size(
                (size.width - coreWidth).coerceAtLeast(1f),
                (size.height - coreWidth).coerceAtLeast(1f),
            ),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = coreWidth),
        )
    }
}

private fun shiftHueColor(color: Color, degrees: Float): Color {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    var hue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    if (hue < 0f) hue += 360f
    val shiftedHue = ((hue + degrees) % 360f + 360f) % 360f
    val sat = if (max == 0f) 0f else delta / max
    val value = max

    val c = value * sat
    val x = c * (1f - kotlin.math.abs((shiftedHue / 60f) % 2f - 1f))
    val m = value - c
    val (r1, g1, b1) = when {
        shiftedHue < 60f -> Triple(c, x, 0f)
        shiftedHue < 120f -> Triple(x, c, 0f)
        shiftedHue < 180f -> Triple(0f, c, x)
        shiftedHue < 240f -> Triple(0f, x, c)
        shiftedHue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = color.alpha,
    )
}
