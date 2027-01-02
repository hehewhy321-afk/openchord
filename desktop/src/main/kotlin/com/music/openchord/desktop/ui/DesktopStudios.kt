// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.openchord.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricMotionStyle
import com.music.bitchord.data.lyrics.LyricWord
import com.music.bitchord.data.lyrics.lyricMotionParticles
import com.music.bitchord.data.lyrics.lyricMotionWordColor
import com.music.bitchord.data.lyrics.sampleLyricMotion
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.openchord.desktop.os.DesktopFilePicker
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Point2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.BufferedOutputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class StudioRatio(val label: String, val w: Int, val h: Int) {
    SQUARE("1:1", 1080, 1080),
    PORTRAIT("4:5", 1080, 1350),
    STORY("9:16", 1080, 1920),
    WIDE("16:9", 1920, 1080),
    ;

    val aspect: Float get() = w.toFloat() / h.toFloat()
}

private enum class DesktopPosterCardStyle(val label: String) {
    FROSTED_GLASS("Frosted"),
    MINIMAL("Minimal"),
    VINYL_SLEEVE("Vinyl"),
    POLAROID("Polaroid"),
    NEON_EDGE("Neon"),
    COMPACT_PILL("Pill"),
}

private enum class DesktopPosterBackdrop(val label: String) {
    ALBUM_MESH("Mesh"),
    ALBUM_BLUR("Blur"),
    CUSTOM_PHOTO("Photo"),
    DARK_GLASS("Dark"),
    PURE_OLED("OLED"),
    SUNSET_AURORA("Aurora"),
}

private enum class DesktopPosterArrangement(val label: String) {
    HERO("Hero"),
    FANNED_STACK("Fan"),
    DIAGONAL_CASCADE("Cascade"),
    COLLAGE_GRID("Grid"),
    FLOATING_DUO("Duo"),
}

private data class CardPlacement(
    val offsetX: Float,
    val offsetY: Float,
    val scale: Float,
    val rotationDeg: Float,
)

private data class DesktopPosterConfig(
    val ratio: StudioRatio = StudioRatio.STORY,
    val cardStyle: DesktopPosterCardStyle = DesktopPosterCardStyle.FROSTED_GLASS,
    val backdrop: DesktopPosterBackdrop = DesktopPosterBackdrop.ALBUM_MESH,
    val arrangement: DesktopPosterArrangement = DesktopPosterArrangement.HERO,
    val blurAmount: Float = 0.45f,
    val dimAmount: Float = 0.28f,
    val glowIntensity: Float = 0.42f,
    val showWatermark: Boolean = true,
    val showArtist: Boolean = true,
    val headerText: String = "",
)

private enum class DesktopLyricCardStyle(val label: String) {
    FROSTED_GLASS("Frosted"),
    MINIMAL_FLOATING("Minimal"),
    CLASSIC_SLEEVE("Sleeve"),
    FULL_BLEED("Full"),
    CODE_EDITOR("Code"),
    EDITORIAL("Editorial"),
}

private enum class DesktopLyricBackdrop(val label: String) {
    ARTWORK_MESH("Mesh"),
    BLURRED_COVER("Blur"),
    DARK_GLASS("Dark"),
    PURE_OLED("OLED"),
    CUSTOM_PHOTO("Photo"),
}

private enum class DesktopLyricStudioTab(val label: String) {
    LYRICS("Lyrics"),
    CARDS("Cards"),
    BACKDROP("Backdrop"),
    EFFECTS("Effects"),
    EXPORT("Export"),
}

private fun studioPlacements(arrangement: DesktopPosterArrangement, count: Int): List<CardPlacement> {
    val n = count.coerceIn(1, 5)
    return List(n) { i ->
        val mid = (n - 1) / 2f
        val delta = i - mid
        when (arrangement) {
            DesktopPosterArrangement.HERO -> CardPlacement(
                offsetX = if (n == 1) 0f else delta * 0.14f,
                offsetY = if (i == 0) -0.02f else 0.06f * i,
                scale = if (i == 0) 1f else (0.86f - i * 0.05f).coerceAtLeast(0.65f),
                rotationDeg = if (n == 1) 0f else delta * 6f,
            )
            DesktopPosterArrangement.FANNED_STACK -> CardPlacement(
                offsetX = delta * 0.13f,
                offsetY = abs(delta) * 0.04f,
                scale = (1f - abs(delta) * 0.08f).coerceAtLeast(0.72f),
                rotationDeg = delta * 9f,
            )
            DesktopPosterArrangement.DIAGONAL_CASCADE -> CardPlacement(
                offsetX = delta * 0.12f,
                offsetY = delta * 0.13f,
                scale = 0.88f,
                rotationDeg = -5f + i * 3f,
            )
            DesktopPosterArrangement.COLLAGE_GRID -> {
                val cols = if (n <= 2) n else 2
                val rows = (n + cols - 1) / cols
                val col = i % cols
                val row = i / cols
                CardPlacement(
                    offsetX = (col - (cols - 1) / 2f) * 0.34f,
                    offsetY = (row - (rows - 1) / 2f) * 0.25f,
                    scale = if (n == 1) 1f else 0.62f,
                    rotationDeg = if (n == 1) 0f else ((i % 2) * 2 - 1) * 2.5f,
                )
            }
            DesktopPosterArrangement.FLOATING_DUO -> CardPlacement(
                offsetX = delta * 0.16f,
                offsetY = if (i % 2 == 0) -0.09f else 0.09f,
                scale = 0.82f,
                rotationDeg = if (i % 2 == 0) -4f else 4f,
            )
        }
    }
}

private suspend fun loadAwtImage(source: String?): BufferedImage? = withContext(Dispatchers.IO) {
    if (source.isNullOrBlank()) return@withContext null
    runCatching {
        val trimmed = source.trim()
        when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) ->
                URI(trimmed).toURL().openStream().use { ImageIO.read(it) }
            Files.isRegularFile(Path.of(trimmed)) ->
                ImageIO.read(Path.of(trimmed).toFile())
            else -> null
        }
    }.getOrNull()
}

private fun extractPaletteColors(image: BufferedImage?): Pair<AwtColor, AwtColor> {
    if (image == null) return AwtColor(0x3B, 0x33, 0x6A) to AwtColor(0x16, 0x4E, 0x63)
    val w = image.width.coerceAtLeast(1)
    val h = image.height.coerceAtLeast(1)
    var r1 = 0L; var g1 = 0L; var b1 = 0L; var c1 = 0L
    var r2 = 0L; var g2 = 0L; var b2 = 0L; var c2 = 0L
    val stepX = max(1, w / 16)
    val stepY = max(1, h / 16)
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val rgb = image.getRGB(x, y)
            val r = (rgb ushr 16) and 0xFF
            val g = (rgb ushr 8) and 0xFF
            val b = rgb and 0xFF
            if (y < h / 2) { r1 += r; g1 += g; b1 += b; c1++ } else { r2 += r; g2 += g; b2 += b; c2++ }
            x += stepX
        }
        y += stepY
    }
    val top = if (c1 > 0) AwtColor((r1 / c1).toInt(), (g1 / c1).toInt(), (b1 / c1).toInt()) else AwtColor(0x3B, 0x33, 0x6A)
    val bot = if (c2 > 0) AwtColor((r2 / c2).toInt(), (g2 / c2).toInt(), (b2 / c2).toInt()) else AwtColor(0x16, 0x4E, 0x63)
    return top to bot
}

private fun fastBlur(src: BufferedImage, radius: Int): BufferedImage {
    val factor = (radius.coerceIn(2, 32) / 3).coerceAtLeast(2)
    val sw = max(8, src.width / factor)
    val sh = max(8, src.height / factor)
    val small = BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB)
    small.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        drawImage(src, 0, 0, sw, sh, null)
        dispose()
    }
    val out = BufferedImage(src.width, src.height, BufferedImage.TYPE_INT_ARGB)
    out.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        drawImage(small, 0, 0, src.width, src.height, null)
        dispose()
    }
    return out
}

private fun drawCoverFit(g: Graphics2D, img: BufferedImage, x: Int, y: Int, w: Int, h: Int) {
    val iw = img.width.toDouble()
    val ih = img.height.toDouble()
    if (iw <= 0.0 || ih <= 0.0) return
    val scale = max(w / iw, h / ih)
    val dw = (iw * scale).roundToInt()
    val dh = (ih * scale).roundToInt()
    g.drawImage(img, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, null)
}

private fun drawStudioBackdrop(
    g: Graphics2D,
    w: Int,
    h: Int,
    primary: AwtColor,
    secondary: AwtColor,
    coverImg: BufferedImage?,
    customImg: BufferedImage?,
    mesh: Boolean,
    blurredCover: Boolean,
    darkGlass: Boolean,
    pureOled: Boolean,
    aurora: Boolean,
    blurAmount: Float,
    dimAmount: Float,
) {
    when {
        pureOled -> {
            g.color = AwtColor.BLACK
            g.fillRect(0, 0, w, h)
        }
        customImg != null -> {
            val base = if (blurAmount > 0.08f) fastBlur(customImg, (blurAmount * 28).roundToInt()) else customImg
            drawCoverFit(g, base, 0, 0, w, h)
        }
        blurredCover && coverImg != null -> {
            val base = fastBlur(coverImg, (10 + blurAmount * 24).roundToInt())
            drawCoverFit(g, base, 0, 0, w, h)
        }
        aurora -> {
            g.paint = GradientPaint(0f, 0f, AwtColor(0x1E, 0x1B, 0x4B), w.toFloat(), h.toFloat(), AwtColor(0x83, 0x18, 0x43))
            g.fillRect(0, 0, w, h)
            g.paint = RadialGradientPaint(
                Point2D.Float(w * 0.25f, h * 0.22f),
                max(w, h) * 0.65f,
                floatArrayOf(0f, 1f),
                arrayOf(AwtColor(0xF5, 0x9E, 0x0B, 145), AwtColor(0xF5, 0x9E, 0x0B, 0)),
            )
            g.fillRect(0, 0, w, h)
        }
        darkGlass -> {
            g.paint = GradientPaint(0f, 0f, AwtColor(0x14, 0x16, 0x1D), w.toFloat(), h.toFloat(), AwtColor(0x09, 0x0A, 0x0E))
            g.fillRect(0, 0, w, h)
            g.paint = RadialGradientPaint(
                Point2D.Float(w * 0.5f, h * 0.42f),
                max(w, h) * 0.6f,
                floatArrayOf(0f, 1f),
                arrayOf(AwtColor(primary.red, primary.green, primary.blue, 90), AwtColor(0, 0, 0, 0)),
            )
            g.fillRect(0, 0, w, h)
        }
        mesh -> {
            val darkerP = AwtColor(primary.red / 2, primary.green / 2, primary.blue / 2)
            val darkerS = AwtColor(secondary.red / 2, secondary.green / 2, secondary.blue / 2)
            g.paint = GradientPaint(0f, 0f, darkerP, w.toFloat(), h.toFloat(), darkerS)
            g.fillRect(0, 0, w, h)
            g.paint = RadialGradientPaint(
                Point2D.Float(w * 0.20f, h * 0.18f),
                max(w, h) * 0.68f,
                floatArrayOf(0f, 1f),
                arrayOf(AwtColor(primary.red, primary.green, primary.blue, 195), AwtColor(primary.red, primary.green, primary.blue, 0)),
            )
            g.fillRect(0, 0, w, h)
            g.paint = RadialGradientPaint(
                Point2D.Float(w * 0.82f, h * 0.78f),
                max(w, h) * 0.65f,
                floatArrayOf(0f, 1f),
                arrayOf(AwtColor(secondary.red, secondary.green, secondary.blue, 175), AwtColor(secondary.red, secondary.green, secondary.blue, 0)),
            )
            g.fillRect(0, 0, w, h)
        }
    }
    if (dimAmount > 0.01f && !pureOled) {
        g.color = AwtColor(0, 0, 0, (dimAmount.coerceIn(0f, 1f) * 245f).roundToInt().coerceIn(0, 245))
        g.fillRect(0, 0, w, h)
    }
}

private fun fitText(g: Graphics2D, text: String, maxWidth: Int): String {
    val fm = g.fontMetrics
    if (fm.stringWidth(text) <= maxWidth) return text
    var s = text
    while (s.length > 1 && fm.stringWidth("$s…") > maxWidth) {
        s = s.dropLast(1)
    }
    return "$s…"
}

private fun renderPosterBitmap(
    songs: List<Song>,
    covers: Map<String, BufferedImage?>,
    customBg: BufferedImage?,
    config: DesktopPosterConfig,
    width: Int,
    height: Int,
): BufferedImage {
    val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

    val heroCover = songs.firstOrNull()?.let { covers[it.videoId] }
    val (c1, c2) = extractPaletteColors(heroCover)
    drawStudioBackdrop(
        g = g, w = width, h = height, primary = c1, secondary = c2,
        coverImg = heroCover, customImg = customBg.takeIf { config.backdrop == DesktopPosterBackdrop.CUSTOM_PHOTO },
        mesh = config.backdrop == DesktopPosterBackdrop.ALBUM_MESH,
        blurredCover = config.backdrop == DesktopPosterBackdrop.ALBUM_BLUR,
        darkGlass = config.backdrop == DesktopPosterBackdrop.DARK_GLASS,
        pureOled = config.backdrop == DesktopPosterBackdrop.PURE_OLED,
        aurora = config.backdrop == DesktopPosterBackdrop.SUNSET_AURORA,
        blurAmount = config.blurAmount, dimAmount = config.dimAmount,
    )

    val minDim = min(width, height).toFloat()
    if (config.headerText.isNotBlank()) {
        g.font = Font("SansSerif", Font.BOLD, (minDim * 0.042f).roundToInt().coerceAtLeast(14))
        g.color = AwtColor(255, 255, 255, 232)
        val header = fitText(g, config.headerText.trim(), (width * 0.84f).roundToInt())
        val hw = g.fontMetrics.stringWidth(header)
        g.drawString(header, (width - hw) / 2f, height * 0.10f)
    }

    val placements = studioPlacements(config.arrangement, songs.size)
    val baseCardW = minDim * if (songs.size == 1) 0.66f else 0.50f
    val baseCardH = when (config.cardStyle) {
        DesktopPosterCardStyle.COMPACT_PILL -> baseCardW * 0.28f
        DesktopPosterCardStyle.POLAROID -> baseCardW * 1.24f
        else -> baseCardW * 1.18f
    }

    songs.forEachIndexed { idx, song ->
        val p = placements.getOrElse(idx) { CardPlacement(0f, 0f, 1f, 0f) }
        val prevTx: AffineTransform = g.transform
        val cx = width / 2.0 + p.offsetX * width
        val cy = height / 2.0 + p.offsetY * height
        g.translate(cx, cy)
        g.rotate(Math.toRadians(p.rotationDeg.toDouble()))
        g.scale(p.scale.toDouble(), p.scale.toDouble())

        val cw = baseCardW
        val ch = baseCardH
        val x0 = -cw / 2f
        val y0 = -ch / 2f
        val arc = cw * 0.09f

        // Soft shadow / glow
        if (config.glowIntensity > 0.05f) {
            val glowColor = if (config.cardStyle == DesktopPosterCardStyle.NEON_EDGE) {
                AwtColor(0x38, 0xBD, 0xF8, (config.glowIntensity * 120).roundToInt().coerceIn(0, 180))
            } else {
                AwtColor(0, 0, 0, (config.glowIntensity * 130).roundToInt().coerceIn(0, 180))
            }
            g.color = glowColor
            g.fill(RoundRectangle2D.Float(x0 - 6f, y0 + 8f, cw + 12f, ch + 8f, arc * 1.1f, arc * 1.1f))
        }

        val cardBg = when (config.cardStyle) {
            DesktopPosterCardStyle.POLAROID -> AwtColor(246, 245, 242, 248)
            DesktopPosterCardStyle.MINIMAL -> AwtColor(14, 15, 20, 0)
            DesktopPosterCardStyle.COMPACT_PILL -> AwtColor(20, 22, 30, 196)
            else -> AwtColor(22, 24, 34, 178)
        }
        if (cardBg.alpha > 0) {
            g.color = cardBg
            g.fill(RoundRectangle2D.Float(x0, y0, cw, ch, arc, arc))
        }
        val strokeColor = when (config.cardStyle) {
            DesktopPosterCardStyle.NEON_EDGE -> AwtColor(0x38, 0xBD, 0xF8, 220)
            DesktopPosterCardStyle.MINIMAL -> AwtColor(255, 255, 255, 0)
            DesktopPosterCardStyle.POLAROID -> AwtColor(0, 0, 0, 35)
            else -> AwtColor(255, 255, 255, 70)
        }
        if (strokeColor.alpha > 0) {
            g.stroke = BasicStroke(if (config.cardStyle == DesktopPosterCardStyle.NEON_EDGE) 3.5f else 1.8f)
            g.color = strokeColor
            g.draw(RoundRectangle2D.Float(x0, y0, cw, ch, arc, arc))
        }

        val cover = covers[song.videoId]
        val textInk = if (config.cardStyle == DesktopPosterCardStyle.POLAROID) AwtColor(20, 20, 24) else AwtColor.WHITE
        val subInk = if (config.cardStyle == DesktopPosterCardStyle.POLAROID) AwtColor(80, 82, 92) else AwtColor(255, 255, 255, 190)

        if (config.cardStyle == DesktopPosterCardStyle.COMPACT_PILL) {
            val artSize = (ch * 0.72f).roundToInt()
            val ax = (x0 + ch * 0.14f).roundToInt()
            val ay = (y0 + (ch - artSize) / 2f).roundToInt()
            val prevClip = g.clip
            g.clip(RoundRectangle2D.Float(ax.toFloat(), ay.toFloat(), artSize.toFloat(), artSize.toFloat(), 14f, 14f))
            if (cover != null) drawCoverFit(g, cover, ax, ay, artSize, artSize) else {
                g.color = AwtColor(c1.red, c1.green, c1.blue)
                g.fillRect(ax, ay, artSize, artSize)
            }
            g.clip = prevClip
            val tx = ax + artSize + ch * 0.18f
            val maxTw = (x0 + cw - tx - 14f).roundToInt().coerceAtLeast(24)
            g.font = Font("SansSerif", Font.BOLD, (ch * 0.25f).roundToInt().coerceAtLeast(11))
            g.color = textInk
            g.drawString(fitText(g, song.title, maxTw), tx, y0 + ch * 0.48f)
            if (config.showArtist) {
                g.font = Font("SansSerif", Font.PLAIN, (ch * 0.19f).roundToInt().coerceAtLeast(10))
                g.color = subInk
                g.drawString(fitText(g, song.artist, maxTw), tx, y0 + ch * 0.72f)
            }
        } else {
            val pad = cw * 0.065f
            val artSize = cw - pad * 2f
            val ax = x0 + pad
            val ay = y0 + pad
            if (config.cardStyle == DesktopPosterCardStyle.VINYL_SLEEVE) {
                val vx = ax + artSize * 0.22f
                g.color = AwtColor(12, 12, 14)
                g.fill(Ellipse2D.Float(vx, ay + artSize * 0.04f, artSize * 0.92f, artSize * 0.92f))
                g.color = AwtColor(c1.red, c1.green, c1.blue)
                g.fill(Ellipse2D.Float(vx + artSize * 0.30f, ay + artSize * 0.34f, artSize * 0.32f, artSize * 0.32f))
            }
            val prevClip = g.clip
            g.clip(RoundRectangle2D.Float(ax, ay, artSize, artSize, arc * 0.65f, arc * 0.65f))
            if (cover != null) {
                drawCoverFit(g, cover, ax.roundToInt(), ay.roundToInt(), artSize.roundToInt(), artSize.roundToInt())
            } else {
                g.paint = GradientPaint(ax, ay, c1, ax + artSize, ay + artSize, c2)
                g.fillRect(ax.roundToInt(), ay.roundToInt(), artSize.roundToInt(), artSize.roundToInt())
            }
            g.clip = prevClip

            val textY = ay + artSize + cw * 0.095f
            val maxTw = artSize.roundToInt().coerceAtLeast(24)
            g.font = Font("SansSerif", Font.BOLD, (cw * 0.068f).roundToInt().coerceAtLeast(11))
            g.color = textInk
            g.drawString(fitText(g, song.title, maxTw), ax, textY)
            if (config.showArtist) {
                g.font = Font("SansSerif", Font.PLAIN, (cw * 0.048f).roundToInt().coerceAtLeast(10))
                g.color = subInk
                g.drawString(fitText(g, song.artist, maxTw), ax, textY + cw * 0.068f)
            }
        }
        g.transform = prevTx
    }

    if (config.showWatermark) {
        g.font = Font("SansSerif", Font.BOLD, (minDim * 0.025f).roundToInt().coerceAtLeast(11))
        g.color = AwtColor(255, 255, 255, 175)
        val mark = "OpenChord"
        val mw = g.fontMetrics.stringWidth(mark)
        g.drawString(mark, (width - mw) / 2f, height - minDim * 0.045f)
    }

    g.dispose()
    return img
}

/**
 * Desktop **Poster Studio** dialog with live preview, multi-song fanned/grid arrangements,
 * custom photo backdrops, and high-resolution PNG export.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPosterStudioDialog(
    initialSong: Song,
    candidateSongs: List<Song>,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(DesktopPosterConfig()) }
    var selectedIds by remember { mutableStateOf(listOf(initialSong.videoId)) }
    var customBgPath by remember { mutableStateOf<String?>(null) }
    var customBgImage by remember { mutableStateOf<BufferedImage?>(null) }
    val covers = remember { mutableStateMapOf<String, BufferedImage?>() }
    var exporting by remember { mutableStateOf(false) }

    val selectedSongs = remember(selectedIds, candidateSongs, initialSong) {
        val byId = candidateSongs.associateBy { it.videoId }
        selectedIds.mapNotNull { byId[it] ?: initialSong.takeIf { s -> s.videoId == it } }.ifEmpty { listOf(initialSong) }
    }

    LaunchedEffect(selectedIds) {
        selectedSongs.forEach { song ->
            if (!covers.containsKey(song.videoId)) {
                covers[song.videoId] = loadAwtImage(song.thumbnailUrl)
            }
        }
    }
    LaunchedEffect(customBgPath) {
        customBgImage = customBgPath?.let { loadAwtImage(it) }
    }

    val previewBitmap by remember(selectedSongs, config, customBgImage, covers.size) {
        val scaleW = if (config.ratio.aspect >= 1f) 540 else (540 * config.ratio.aspect).roundToInt()
        val scaleH = if (config.ratio.aspect >= 1f) (540 / config.ratio.aspect).roundToInt() else 540
        mutableStateOf(
            renderPosterBitmap(
                songs = selectedSongs,
                covers = covers.toMap(),
                customBg = customBgImage,
                config = config,
                width = scaleW.coerceAtLeast(240),
                height = scaleH.coerceAtLeast(240),
            ).toComposeImageBitmap(),
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .fillMaxHeight(0.88f)
                .widthIn(max = 1120.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Poster Studio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Create shareable OpenChord music posters (up to 5 songs)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StudioRatio.entries.forEach { r ->
                        FilterChip(
                            selected = config.ratio == r,
                            onClick = { config = config.copy(ratio = r) },
                            label = { Text(r.label) },
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
                HorizontalDivider()

                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // Live preview pane
                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .background(Color(0xFF0A0B0F))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Image(
                            bitmap = previewBitmap,
                            contentDescription = "Poster preview",
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(config.ratio.aspect, matchHeightConstraintsFirst = config.ratio.aspect <= 1f)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }

                    // Controls pane
                    Column(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        OutlinedTextField(
                            value = config.headerText,
                            onValueChange = { config = config.copy(headerText = it.take(48)) },
                            label = { Text("Optional Header") },
                            placeholder = { Text("On repeat tonight") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Text("Card Style", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DesktopPosterCardStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = config.cardStyle == style,
                                    onClick = { config = config.copy(cardStyle = style) },
                                    label = { Text(style.label) },
                                )
                            }
                        }

                        Text("Arrangement", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DesktopPosterArrangement.entries.forEach { arr ->
                                FilterChip(
                                    selected = config.arrangement == arr,
                                    onClick = { config = config.copy(arrangement = arr) },
                                    label = { Text(arr.label) },
                                )
                            }
                        }

                        Text("Backdrop", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DesktopPosterBackdrop.entries.forEach { bg ->
                                FilterChip(
                                    selected = config.backdrop == bg,
                                    onClick = { config = config.copy(backdrop = bg) },
                                    label = { Text(bg.label) },
                                )
                            }
                        }
                        if (config.backdrop == DesktopPosterBackdrop.CUSTOM_PHOTO) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val path = withContext(Dispatchers.IO) {
                                            DesktopFilePicker.pickOpenFile(
                                                title = "Choose Backdrop Image",
                                                extensions = listOf("png", "jpg", "jpeg", "webp"),
                                            )
                                        }
                                        if (path != null) customBgPath = path.toAbsolutePath().toString()
                                    }
                                },
                            ) {
                                Text(if (customBgPath == null) "Pick Photo…" else "Change Photo…")
                            }
                        }

                        Text("Blur (${(config.blurAmount * 100).roundToInt()}%)", style = MaterialTheme.typography.labelLarge)
                        Slider(value = config.blurAmount, onValueChange = { config = config.copy(blurAmount = it) })
                        Text("Dim (${(config.dimAmount * 100).roundToInt()}%)", style = MaterialTheme.typography.labelLarge)
                        Slider(value = config.dimAmount, onValueChange = { config = config.copy(dimAmount = it) })
                        Text("Glow (${(config.glowIntensity * 100).roundToInt()}%)", style = MaterialTheme.typography.labelLarge)
                        Slider(value = config.glowIntensity, onValueChange = { config = config.copy(glowIntensity = it) })

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Show Artist")
                            Switch(checked = config.showArtist, onCheckedChange = { config = config.copy(showArtist = it) })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("OpenChord Watermark")
                            Switch(checked = config.showWatermark, onCheckedChange = { config = config.copy(showWatermark = it) })
                        }

                        Text("Songs (${selectedIds.size}/5)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            candidateSongs.take(12).forEach { song ->
                                val picked = song.videoId in selectedIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (picked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                            else Color.Transparent,
                                        )
                                        .clickable {
                                            selectedIds = when {
                                                picked && selectedIds.size > 1 -> selectedIds - song.videoId
                                                !picked && selectedIds.size < 5 -> selectedIds + song.videoId
                                                else -> selectedIds
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${song.title} — ${song.artist}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (picked) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = !exporting,
                        onClick = {
                            scope.launch {
                                val safeName = initialSong.title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(32).ifBlank { "poster" }
                                val dest = withContext(Dispatchers.IO) {
                                    DesktopFilePicker.pickSaveFile(
                                        title = "Save Poster PNG",
                                        defaultName = "openchord-$safeName.png",
                                        extensions = listOf("png"),
                                    )
                                } ?: return@launch
                                exporting = true
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val full = renderPosterBitmap(
                                            songs = selectedSongs,
                                            covers = covers.toMap(),
                                            customBg = customBgImage,
                                            config = config,
                                            width = config.ratio.w,
                                            height = config.ratio.h,
                                        )
                                        val outFile = if (dest.toString().endsWith(".png", true)) dest else Path.of("$dest.png")
                                        ImageIO.write(full, "png", outFile.toFile())
                                        outFile
                                    }
                                }
                                exporting = false
                                result.onSuccess { out ->
                                    onShowMessage("Poster saved to ${out.fileName}")
                                }.onFailure { err ->
                                    onShowMessage("Export failed: ${err.message ?: "unknown error"}")
                                }
                            }
                        },
                    ) {
                        if (exporting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Export PNG (${config.ratio.w}×${config.ratio.h})")
                    }
                }
            }
        }
    }
}

private fun syntheticWordsFor(line: LyricLine, nextStartMs: Long?): List<LyricWord> {
    if (line.words.isNotEmpty()) return line.words
    val parts = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return emptyList()
    val end = line.sungUntilMs ?: nextStartMs ?: (line.timeMs + (parts.size * 380L).coerceIn(1_600L, 4_800L))
    val span = (end - line.timeMs).coerceAtLeast(parts.size * 120L)
    val step = span / parts.size
    return parts.mapIndexed { idx, w ->
        val ws = line.timeMs + idx * step
        val we = if (idx == parts.lastIndex) line.timeMs + span else ws + step
        LyricWord(text = w, startMs = ws, endMs = we)
    }
}

private fun renderLyricVideoFrame(
    song: Song,
    pickedLines: List<LyricLine>,
    positionMs: Long,
    coverImg: BufferedImage?,
    customBg: BufferedImage?,
    aspect: StudioRatio,
    cardStyle: DesktopLyricCardStyle,
    backdrop: DesktopLyricBackdrop,
    motionStyle: LyricMotionStyle,
    motionStrength: Float,
    textGlow: Float,
    blurAmount: Float,
    dimAmount: Float,
    showHeaderPill: Boolean,
    showWatermark: Boolean,
    centered: Boolean,
    width: Int,
    height: Int,
): BufferedImage {
    val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

    val (c1, c2) = extractPaletteColors(coverImg)
    drawStudioBackdrop(
        g = g, w = width, h = height, primary = c1, secondary = c2,
        coverImg = coverImg, customImg = customBg.takeIf { backdrop == DesktopLyricBackdrop.CUSTOM_PHOTO },
        mesh = backdrop == DesktopLyricBackdrop.ARTWORK_MESH,
        blurredCover = backdrop == DesktopLyricBackdrop.BLURRED_COVER,
        darkGlass = backdrop == DesktopLyricBackdrop.DARK_GLASS,
        pureOled = backdrop == DesktopLyricBackdrop.PURE_OLED,
        aurora = false,
        blurAmount = blurAmount, dimAmount = dimAmount,
    )

    val minDim = min(width, height).toFloat()
    val cardPad = width * 0.08f
    val cardW = width - cardPad * 2f
    val cardH = height * (if (aspect == StudioRatio.WIDE) 0.72f else 0.62f)
    val cardX = cardPad
    val cardY = (height - cardH) / 2f

    if (cardStyle != DesktopLyricCardStyle.MINIMAL_FLOATING && cardStyle != DesktopLyricCardStyle.FULL_BLEED) {
        g.color = when (cardStyle) {
            DesktopLyricCardStyle.CODE_EDITOR -> AwtColor(0x16, 0x19, 0x22, 232)
            DesktopLyricCardStyle.EDITORIAL -> AwtColor(0x12, 0x10, 0x14, 198)
            else -> AwtColor(0x14, 0x16, 0x20, 172)
        }
        g.fill(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, minDim * 0.055f, minDim * 0.055f))
        g.stroke = BasicStroke(1.8f)
        g.color = AwtColor(255, 255, 255, 58)
        g.draw(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, minDim * 0.055f, minDim * 0.055f))
    }

    if (showHeaderPill) {
        val pillH = minDim * 0.078f
        val pillY = cardY + minDim * 0.036f
        val pillX = cardX + minDim * 0.036f
        val artS = (pillH * 0.78f).roundToInt()
        val prevClip = g.clip
        g.clip(RoundRectangle2D.Float(pillX, pillY, artS.toFloat(), artS.toFloat(), 10f, 10f))
        if (coverImg != null) drawCoverFit(g, coverImg, pillX.roundToInt(), pillY.roundToInt(), artS, artS) else {
            g.color = c1; g.fillRect(pillX.roundToInt(), pillY.roundToInt(), artS, artS)
        }
        g.clip = prevClip
        val tx = pillX + artS + minDim * 0.024f
        val maxTw = (cardX + cardW - tx - minDim * 0.04f).roundToInt().coerceAtLeast(40)
        g.font = Font("SansSerif", Font.BOLD, (minDim * 0.030f).roundToInt().coerceAtLeast(12))
        g.color = AwtColor.WHITE
        g.drawString(fitText(g, song.title, maxTw), tx, pillY + artS * 0.44f)
        g.font = Font("SansSerif", Font.PLAIN, (minDim * 0.022f).roundToInt().coerceAtLeast(10))
        g.color = AwtColor(255, 255, 255, 185)
        g.drawString(fitText(g, song.artist, maxTw), tx, pillY + artS * 0.80f)
    }

    val activeIdx = pickedLines.indexOfLast { positionMs >= it.timeMs }.coerceAtLeast(0)
    val fontPx = (minDim * 0.052f).roundToInt().coerceAtLeast(16)
    val fontFamily = if (motionStyle == LyricMotionStyle.CodeEditor || cardStyle == DesktopLyricCardStyle.CODE_EDITOR) {
        Font.MONOSPACED
    } else {
        Font.SANS_SERIF
    }
    g.font = Font(fontFamily, Font.BOLD, fontPx)
    val fm = g.fontMetrics
    val em = fontPx.toFloat()
    val areaLeft = cardX + minDim * 0.06f
    val areaWidth = cardW - minDim * 0.12f
    val lineGap = em * 1.48f
    val centerY = cardY + cardH * 0.56f

    val visibleRange = max(0, activeIdx - 2)..min(pickedLines.lastIndex, activeIdx + 2)
    for (idx in visibleRange) {
        val line = pickedLines.getOrNull(idx) ?: continue
        val rowOffset = (idx - activeIdx) * lineGap
        val baseY = centerY + rowOffset
        val isCurrent = idx == activeIdx
        val nextStart = pickedLines.getOrNull(idx + 1)?.timeMs
        val words = syntheticWordsFor(line, nextStart)
        val lineStart = words.firstOrNull()?.startMs ?: line.timeMs
        val lineEnd = words.lastOrNull()?.endMs ?: (line.timeMs + 3_000L)

        // Wrap words manually into visual rows so motion stays crisp on any aspect ratio
        val spaceW = fm.stringWidth(" ").toFloat()
        val rows = mutableListOf<MutableList<Int>>()
        var rowW = 0f
        var currentRow = mutableListOf<Int>()
        for (wi in words.indices) {
            val ww = fm.stringWidth(words[wi].text).toFloat()
            if (currentRow.isNotEmpty() && rowW + spaceW + ww > areaWidth) {
                rows += currentRow
                currentRow = mutableListOf(wi)
                rowW = ww
            } else {
                if (currentRow.isNotEmpty()) rowW += spaceW
                currentRow += wi
                rowW += ww
            }
        }
        if (currentRow.isNotEmpty()) rows += currentRow

        rows.forEachIndexed { rIdx, wordIndices ->
            val totalRowW = wordIndices.sumOf { fm.stringWidth(words[it].text) } + spaceW * (wordIndices.size - 1).coerceAtLeast(0)
            var cursorX = if (centered) areaLeft + (areaWidth - totalRowW) / 2f else areaLeft
            val rowY = baseY + (rIdx - (rows.size - 1) / 2f) * (em * 1.24f)

            for (wi in wordIndices) {
                val word = words[wi]
                val ww = fm.stringWidth(word.text).toFloat()
                val sample = if (isCurrent) {
                    sampleLyricMotion(
                        style = motionStyle,
                        wordIndex = wi,
                        wordStartMs = word.startMs,
                        wordEndMs = word.endMs,
                        lineStartMs = lineStart,
                        lineEndMs = lineEnd,
                        positionMs = positionMs.toFloat(),
                        strength = motionStrength,
                        wordCharCount = word.text.length,
                    )
                } else null

                val wordAlpha = when {
                    !isCurrent -> 0.34f
                    sample != null && motionStyle.isReveal -> if (positionMs >= word.startMs) 1f else 0.08f
                    sample != null -> sample.alpha.coerceIn(0.18f, 1f)
                    positionMs >= word.startMs -> 1f
                    else -> 0.42f
                }

                val wordText = if (isCurrent && motionStyle.isReveal && positionMs in word.startMs..word.endMs) {
                    val prog = ((positionMs - word.startMs).toFloat() / (word.endMs - word.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                    val chars = (word.text.length * prog).roundToInt().coerceIn(0, word.text.length)
                    word.text.take(chars)
                } else word.text

                val prevTx = g.transform
                val dx = (sample?.dxEm ?: 0f) * em
                val dy = (sample?.dyEm ?: 0f) * em
                val sx = (sample?.scaleX ?: 1f).toDouble()
                val sy = (sample?.scaleY ?: 1f).toDouble()
                val rot = Math.toRadians((sample?.rotationDeg ?: 0f).toDouble())
                val cx = cursorX + ww / 2f + dx
                val cy = rowY - em * 0.3f + dy
                g.translate(cx.toDouble(), cy.toDouble())
                g.rotate(rot)
                g.scale(sx, sy)
                g.translate(-(cursorX + ww / 2f).toDouble(), -(rowY - em * 0.3f).toDouble())

                val baseColor = when {
                    isCurrent && motionStyle == LyricMotionStyle.WordColor -> AwtColor(lyricMotionWordColor(wi), false)
                    isCurrent && sample?.colorArgb != null -> AwtColor(sample.colorArgb!!, false)
                    else -> AwtColor.WHITE
                }

                if (isCurrent && positionMs >= word.startMs && textGlow > 0.05f) {
                    g.color = AwtColor(baseColor.red, baseColor.green, baseColor.blue, (textGlow * 85).roundToInt().coerceIn(0, 120))
                    g.drawString(wordText, cursorX, rowY + 2f)
                }

                g.color = AwtColor(baseColor.red, baseColor.green, baseColor.blue, (wordAlpha * 255).roundToInt().coerceIn(0, 255))
                g.drawString(wordText, cursorX, rowY)

                if (isCurrent && sample != null && sample.underline > 0.02f) {
                    g.stroke = BasicStroke((em * 0.08f).coerceAtLeast(2f))
                    g.color = AwtColor(255, 255, 255, 230)
                    g.drawLine(cursorX.roundToInt(), (rowY + em * 0.14f).roundToInt(), (cursorX + ww * sample.underline).roundToInt(), (rowY + em * 0.14f).roundToInt())
                }

                if (isCurrent && motionStyle == LyricMotionStyle.Particles && positionMs in word.startMs..word.endMs) {
                    val sparks = lyricMotionParticles(wi, positionMs.toFloat(), count = 6)
                    for (sp in sparks) {
                        val px = cursorX + ww * 0.5f + sp.dxEm * em
                        val py = rowY - em * 0.4f + sp.dyEm * em
                        val r = (sp.radiusEm * em).coerceAtLeast(1.5f)
                        g.color = AwtColor(255, 255, 255, (sp.alpha * 220).roundToInt().coerceIn(0, 255))
                        g.fill(Ellipse2D.Float(px - r, py - r, r * 2f, r * 2f))
                    }
                }

                g.transform = prevTx
                cursorX += ww + spaceW
            }
        }
    }

    if (showWatermark) {
        g.font = Font("SansSerif", Font.BOLD, (minDim * 0.024f).roundToInt().coerceAtLeast(11))
        g.color = AwtColor(255, 255, 255, 175)
        val mark = "OpenChord"
        g.drawString(mark, (width - g.fontMetrics.stringWidth(mark)) / 2f, height - minDim * 0.04f)
    }

    g.dispose()
    return img
}

private fun isFfmpegAvailable(): Boolean = runCatching {
    val p = ProcessBuilder("ffmpeg", "-version").redirectErrorStream(true).start()
    p.waitFor(3, TimeUnit.SECONDS) && p.exitValue() == 0
}.getOrDefault(false)

/**
 * Desktop **Lyric Video Studio** dialog with live 60fps word-by-word motion preview across
 * all 18 [LyricMotionStyle] presets, line picker, timing offset, and MP4 export via `ffmpeg`
 * (gracefully falling back to PNG card export when `ffmpeg` isn't installed).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopLyricVideoStudioDialog(
    song: Song,
    lines: List<LyricLine>,
    initialMotionStyle: LyricMotionStyle,
    initialOffsetMs: Int,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val effectiveLines = remember(lines, song) {
        val raw = lines.filter { it.text.isNotBlank() }.ifEmpty {
            listOf(
                LyricLine(timeMs = 0L, text = song.title),
                LyricLine(timeMs = 3_200L, text = song.artist),
            )
        }
        val unsynced = raw.size > 1 && raw.map { it.timeMs }.distinct().size <= 1
        val songMs = song.durationMillis().takeIf { it > 0L } ?: 0L
        if (unsynced) {
            val weights = raw.map { it.text.trim().length.coerceAtLeast(4).toLong() + 8L }
            val totalWeight = weights.sum().coerceAtLeast(1L)
            val totalMs = if (songMs > raw.size * 1_500L) {
                (songMs * 0.90).toLong().coerceAtLeast(raw.size * 1_500L)
            } else {
                raw.sumOf { (1_600L + it.text.trim().length * 70L).coerceIn(2_400L, 6_500L) }
            }
            val leadIn = if (songMs > totalMs) (songMs - totalMs) / 3L else 0L
            var cursor = leadIn
            raw.mapIndexed { idx, line ->
                val span = if (idx == raw.lastIndex) {
                    (leadIn + totalMs - cursor).coerceAtLeast(1_500L)
                } else {
                    ((totalMs * weights[idx]) / totalWeight).coerceAtLeast(1_500L)
                }
                val start = cursor
                cursor += span
                line.copy(timeMs = start, sungUntilMs = start + span)
            }
        } else {
            val sorted = raw.sortedBy { it.timeMs }
            sorted.mapIndexed { idx, line ->
                val wordEnd = line.words.lastOrNull()?.endMs?.takeIf { it > line.timeMs }
                val sungEnd = line.sungUntilMs?.takeIf { it > line.timeMs }
                if (wordEnd != null || sungEnd != null) {
                    line
                } else {
                    val nextStart = sorted.getOrNull(idx + 1)?.timeMs?.takeIf { it > line.timeMs }
                    val estEnd = line.timeMs + (1_600L + line.text.trim().length * 70L).coerceIn(2_400L, 6_500L)
                    val end = when {
                        nextStart != null -> nextStart
                        songMs > line.timeMs -> minOf(estEnd, songMs)
                        else -> estEnd
                    }
                    line.copy(sungUntilMs = max(line.timeMs + 1_200L, end))
                }
            }
        }
    }
    var selectedIndices by remember(effectiveLines) {
        mutableStateOf((0 until min(4, effectiveLines.size)).toSet())
    }
    var activeTab by remember { mutableStateOf(DesktopLyricStudioTab.LYRICS) }
    var aspect by remember { mutableStateOf(StudioRatio.STORY) }
    var cardStyle by remember { mutableStateOf(DesktopLyricCardStyle.FROSTED_GLASS) }
    var backdrop by remember { mutableStateOf(DesktopLyricBackdrop.ARTWORK_MESH) }
    var motionStyle by remember { mutableStateOf(initialMotionStyle) }
    var offsetMs by remember { mutableIntStateOf(initialOffsetMs) }
    var motionStrength by remember { mutableFloatStateOf(1f) }
    var textGlow by remember { mutableFloatStateOf(0.45f) }
    var blurAmount by remember { mutableFloatStateOf(0.50f) }
    var dimAmount by remember { mutableFloatStateOf(0.30f) }
    var showHeaderPill by remember { mutableStateOf(true) }
    var showWatermark by remember { mutableStateOf(true) }
    var centered by remember { mutableStateOf(true) }
    var customBgPath by remember { mutableStateOf<String?>(null) }
    var customBgImage by remember { mutableStateOf<BufferedImage?>(null) }
    var coverImage by remember { mutableStateOf<BufferedImage?>(null) }
    var playing by remember { mutableStateOf(true) }
    var exportProgress by remember { mutableStateOf<Float?>(null) }
    var ffmpegAvailable by remember { mutableStateOf(false) }

    LaunchedEffect(song.thumbnailUrl) {
        coverImage = loadAwtImage(song.thumbnailUrl)
        ffmpegAvailable = withContext(Dispatchers.IO) { isFfmpegAvailable() }
    }
    LaunchedEffect(customBgPath) {
        customBgImage = customBgPath?.let { loadAwtImage(it) }
    }

    val pickedLines = remember(effectiveLines, selectedIndices) {
        effectiveLines.filterIndexed { i, _ -> i in selectedIndices }.ifEmpty { listOf(effectiveLines.first()) }
    }
    val clipStartMs = pickedLines.first().timeMs
    val clipEndMs = run {
        val lastIdx = selectedIndices.filter { it in effectiveLines.indices }.maxOrNull() ?: 0
        val last = effectiveLines[lastIdx]
        val wordEnd = last.words.lastOrNull()?.endMs?.takeIf { it > last.timeMs }
        val sungEnd = last.sungUntilMs?.takeIf { it > last.timeMs }
        val nextStart = effectiveLines.getOrNull(lastIdx + 1)?.timeMs?.takeIf { it > last.timeMs }
        val estEnd = last.timeMs + (1_600L + last.text.trim().length * 70L).coerceIn(2_400L, 6_500L)
        val rawEnd = wordEnd ?: sungEnd ?: nextStart ?: estEnd
        max(clipStartMs + 1_500L, rawEnd)
    }
    val clipDurationMs = (clipEndMs - clipStartMs).coerceAtLeast(1_500L)
    var playheadMs by remember(clipStartMs) { mutableLongStateOf(clipStartMs) }

    LaunchedEffect(playing, clipStartMs, clipEndMs) {
        if (!playing) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = (ns - lastNs) / 1_000_000L
                    val next = playheadMs + dt
                    playheadMs = if (next > clipEndMs) clipStartMs else next
                }
                lastNs = ns
            }
        }
    }

    val previewBitmap = remember(
        song, pickedLines, playheadMs, offsetMs, coverImage, customBgImage,
        aspect, cardStyle, backdrop, motionStyle, motionStrength, textGlow,
        blurAmount, dimAmount, showHeaderPill, showWatermark, centered,
    ) {
        val pw = if (aspect.aspect >= 1f) 480 else (480 * aspect.aspect).roundToInt()
        val ph = if (aspect.aspect >= 1f) (480 / aspect.aspect).roundToInt() else 480
        renderLyricVideoFrame(
            song = song,
            pickedLines = pickedLines,
            positionMs = playheadMs + offsetMs,
            coverImg = coverImage,
            customBg = customBgImage,
            aspect = aspect,
            cardStyle = cardStyle,
            backdrop = backdrop,
            motionStyle = motionStyle,
            motionStrength = motionStrength,
            textGlow = textGlow,
            blurAmount = blurAmount,
            dimAmount = dimAmount,
            showHeaderPill = showHeaderPill,
            showWatermark = showWatermark,
            centered = centered,
            width = pw.coerceAtLeast(220),
            height = ph.coerceAtLeast(220),
        ).toComposeImageBitmap()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.90f)
                .widthIn(max = 1180.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lyric Video Studio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "${song.title} · ${motionStyle.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    StudioRatio.entries.forEach { r ->
                        FilterChip(
                            selected = aspect == r,
                            onClick = { aspect = r },
                            label = { Text(r.label) },
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
                HorizontalDivider()

                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // Left live 60fps preview + transport
                    Column(
                        modifier = Modifier
                            .weight(1.08f)
                            .fillMaxHeight()
                            .background(Color(0xFF0A0B0F))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.foundation.Image(
                                bitmap = previewBitmap,
                                contentDescription = "Lyric video preview",
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .aspectRatio(aspect.aspect, matchHeightConstraintsFirst = aspect.aspect <= 1f)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(0.92f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            IconButton(onClick = { playing = !playing }) {
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = Color.White,
                                )
                            }
                            Slider(
                                value = ((playheadMs - clipStartMs).toFloat() / clipDurationMs).coerceIn(0f, 1f),
                                onValueChange = { frac ->
                                    playing = false
                                    playheadMs = clipStartMs + (frac * clipDurationMs).toLong()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${((playheadMs - clipStartMs) / 1000.0).let { "%.1f".format(it) }}s / ${(clipDurationMs / 1000.0).let { "%.1f".format(it) }}s",
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    // Right 5-tab editor
                    Column(modifier = Modifier.weight(0.92f).fillMaxHeight()) {
                        TabRow(selectedTabIndex = activeTab.ordinal) {
                            DesktopLyricStudioTab.entries.forEach { tab ->
                                Tab(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    text = { Text(tab.label, maxLines = 1) },
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(18.dp),
                        ) {
                            when (activeTab) {
                                DesktopLyricStudioTab.LYRICS -> {
                                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("${selectedIndices.size} line(s) picked", style = MaterialTheme.typography.titleSmall)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                TextButton(onClick = { selectedIndices = effectiveLines.indices.toSet() }) {
                                                    Text("Select all")
                                                }
                                                TextButton(onClick = { selectedIndices = setOf(0) }) {
                                                    Text("Clear")
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text("Offset", style = MaterialTheme.typography.labelLarge)
                                            IconButton(onClick = { offsetMs = (offsetMs - 100).coerceIn(-3000, 3000) }) {
                                                Icon(Icons.Rounded.Remove, contentDescription = "Earlier")
                                            }
                                            Slider(
                                                value = offsetMs.toFloat(),
                                                onValueChange = { offsetMs = it.roundToInt() },
                                                valueRange = -3000f..3000f,
                                                modifier = Modifier.weight(1f),
                                            )
                                            IconButton(onClick = { offsetMs = (offsetMs + 100).coerceIn(-3000, 3000) }) {
                                                Icon(Icons.Rounded.Add, contentDescription = "Later")
                                            }
                                            Text("${offsetMs}ms", style = MaterialTheme.typography.labelSmall)
                                        }
                                        LazyColumn(
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            itemsIndexed(effectiveLines) { index, line ->
                                                val chosen = index in selectedIndices
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            if (chosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                            else Color.Transparent,
                                                        )
                                                        .clickable {
                                                            selectedIndices = if (chosen && selectedIndices.size > 1) {
                                                                selectedIndices - index
                                                            } else {
                                                                selectedIndices + index
                                                            }
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = line.text,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 2,
                                                    )
                                                    if (chosen) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                DesktopLyricStudioTab.CARDS -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text("Card Style", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            DesktopLyricCardStyle.entries.forEach { st ->
                                                FilterChip(
                                                    selected = cardStyle == st,
                                                    onClick = { cardStyle = st },
                                                    label = { Text(st.label) },
                                                )
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Song Header Pill")
                                            Switch(checked = showHeaderPill, onCheckedChange = { showHeaderPill = it })
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Center Align Lyrics")
                                            Switch(checked = centered, onCheckedChange = { centered = it })
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("OpenChord Watermark")
                                            Switch(checked = showWatermark, onCheckedChange = { showWatermark = it })
                                        }
                                    }
                                }

                                DesktopLyricStudioTab.BACKDROP -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text("Backdrop Style", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            DesktopLyricBackdrop.entries.forEach { bg ->
                                                FilterChip(
                                                    selected = backdrop == bg,
                                                    onClick = { backdrop = bg },
                                                    label = { Text(bg.label) },
                                                )
                                            }
                                        }
                                        if (backdrop == DesktopLyricBackdrop.CUSTOM_PHOTO) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        val path = withContext(Dispatchers.IO) {
                                                            DesktopFilePicker.pickOpenFile(
                                                                title = "Choose Backdrop Image",
                                                                extensions = listOf("png", "jpg", "jpeg", "webp"),
                                                            )
                                                        }
                                                        if (path != null) customBgPath = path.toAbsolutePath().toString()
                                                    }
                                                },
                                            ) {
                                                Text(if (customBgPath == null) "Pick Photo…" else "Change Photo…")
                                            }
                                        }
                                        Text("Blur (${(blurAmount * 100).roundToInt()}%)", style = MaterialTheme.typography.labelLarge)
                                        Slider(value = blurAmount, onValueChange = { blurAmount = it })
                                        Text("Dim (${(dimAmount * 100).roundToInt()}%)", style = MaterialTheme.typography.labelLarge)
                                        Slider(value = dimAmount, onValueChange = { dimAmount = it })
                                    }
                                }

                                DesktopLyricStudioTab.EFFECTS -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text("Motion Style (18)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            LyricMotionStyle.entries.forEach { st ->
                                                FilterChip(
                                                    selected = motionStyle == st,
                                                    onClick = { motionStyle = st },
                                                    label = { Text(st.displayName) },
                                                )
                                            }
                                        }
                                        Text("Motion Strength (${"%.1f".format(motionStrength)}×)", style = MaterialTheme.typography.labelLarge)
                                        Slider(value = motionStrength, onValueChange = { motionStrength = it }, valueRange = 0.2f..1.8f)
                                        Text("Text Glow (${(textGlow * 100).roundToInt()}%)", style = MaterialTheme.typography.labelLarge)
                                        Slider(value = textGlow, onValueChange = { textGlow = it })
                                    }
                                }

                                DesktopLyricStudioTab.EXPORT -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = if (ffmpegAvailable) {
                                                "Ready to export H.264 MP4 via ffmpeg (${aspect.w}×${aspect.h}, 30 fps)."
                                            } else {
                                                "ffmpeg was not found on PATH. You can export the current frame as a crisp PNG card now, or install ffmpeg for MP4 video export."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        exportProgress?.let { p ->
                                            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                                            Text("${(p * 100).roundToInt()}% rendered", style = MaterialTheme.typography.labelMedium)
                                        }
                                        Button(
                                            enabled = exportProgress == null,
                                            onClick = {
                                                scope.launch {
                                                    val safe = song.title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(28).ifBlank { "lyric" }
                                                    if (ffmpegAvailable) {
                                                        val dest = withContext(Dispatchers.IO) {
                                                            DesktopFilePicker.pickSaveFile(
                                                                title = "Export Lyric Video MP4",
                                                                defaultName = "openchord-$safe.mp4",
                                                                extensions = listOf("mp4"),
                                                            )
                                                        } ?: return@launch
                                                        val outFile = if (dest.toString().endsWith(".mp4", true)) dest else Path.of("$dest.mp4")
                                                        exportProgress = 0.01f
                                                        val result = withContext(Dispatchers.IO) {
                                                            runCatching {
                                                                val outW = if (aspect.w % 2 == 0) aspect.w else aspect.w - 1
                                                                val outH = if (aspect.h % 2 == 0) aspect.h else aspect.h - 1
                                                                val fps = 30
                                                                val totalFrames = ((clipDurationMs / 1000.0) * fps).roundToInt().coerceIn(30, 9_000)
                                                                val proc = ProcessBuilder(
                                                                    "ffmpeg", "-y",
                                                                    "-f", "rawvideo", "-pix_fmt", "bgra",
                                                                    "-s", "${outW}x${outH}",
                                                                    "-r", "$fps",
                                                                    "-i", "-",
                                                                    "-c:v", "libx264",
                                                                    "-pix_fmt", "yuv420p",
                                                                    "-movflags", "+faststart",
                                                                    outFile.toAbsolutePath().toString(),
                                                                ).redirectErrorStream(true).start()
                                                                BufferedOutputStream(proc.outputStream).use { out ->
                                                                    val rowBytes = ByteArray(outW * 4)
                                                                    for (f in 0 until totalFrames) {
                                                                        val tMs = clipStartMs + (f * 1000L / fps) + offsetMs
                                                                        val frame = renderLyricVideoFrame(
                                                                            song = song,
                                                                            pickedLines = pickedLines,
                                                                            positionMs = tMs,
                                                                            coverImg = coverImage,
                                                                            customBg = customBgImage,
                                                                            aspect = aspect,
                                                                            cardStyle = cardStyle,
                                                                            backdrop = backdrop,
                                                                            motionStyle = motionStyle,
                                                                            motionStrength = motionStrength,
                                                                            textGlow = textGlow,
                                                                            blurAmount = blurAmount,
                                                                            dimAmount = dimAmount,
                                                                            showHeaderPill = showHeaderPill,
                                                                            showWatermark = showWatermark,
                                                                            centered = centered,
                                                                            width = outW,
                                                                            height = outH,
                                                                        )
                                                                        for (y in 0 until outH) {
                                                                            val px = frame.getRGB(0, y, outW, 1, null, 0, outW)
                                                                            var o = 0
                                                                            for (x in 0 until outW) {
                                                                                val argb = px[x]
                                                                                rowBytes[o++] = (argb and 0xFF).toByte()
                                                                                rowBytes[o++] = ((argb ushr 8) and 0xFF).toByte()
                                                                                rowBytes[o++] = ((argb ushr 16) and 0xFF).toByte()
                                                                                rowBytes[o++] = ((argb ushr 24) and 0xFF).toByte()
                                                                            }
                                                                            out.write(rowBytes)
                                                                        }
                                                                        if (f % 3 == 0 || f == totalFrames - 1) {
                                                                            exportProgress = (f + 1).toFloat() / totalFrames
                                                                        }
                                                                    }
                                                                    out.flush()
                                                                }
                                                                val exit = proc.waitFor()
                                                                check(exit == 0) { "ffmpeg exited with code $exit" }
                                                                outFile
                                                            }
                                                        }
                                                        exportProgress = null
                                                        result.onSuccess { onShowMessage("Lyric video saved to ${it.fileName}") }
                                                            .onFailure { onShowMessage("MP4 export failed: ${it.message}") }
                                                    } else {
                                                        val dest = withContext(Dispatchers.IO) {
                                                            DesktopFilePicker.pickSaveFile(
                                                                title = "Export Lyric Card PNG",
                                                                defaultName = "openchord-$safe.png",
                                                                extensions = listOf("png"),
                                                            )
                                                        } ?: return@launch
                                                        val outFile = if (dest.toString().endsWith(".png", true)) dest else Path.of("$dest.png")
                                                        withContext(Dispatchers.IO) {
                                                            val frame = renderLyricVideoFrame(
                                                                song = song,
                                                                pickedLines = pickedLines,
                                                                positionMs = playheadMs + offsetMs,
                                                                coverImg = coverImage,
                                                                customBg = customBgImage,
                                                                aspect = aspect,
                                                                cardStyle = cardStyle,
                                                                backdrop = backdrop,
                                                                motionStyle = motionStyle,
                                                                motionStrength = motionStrength,
                                                                textGlow = textGlow,
                                                                blurAmount = blurAmount,
                                                                dimAmount = dimAmount,
                                                                showHeaderPill = showHeaderPill,
                                                                showWatermark = showWatermark,
                                                                centered = centered,
                                                                width = aspect.w,
                                                                height = aspect.h,
                                                            )
                                                            ImageIO.write(frame, "png", outFile.toFile())
                                                        }
                                                        onShowMessage("Lyric card saved to ${outFile.fileName}")
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (ffmpegAvailable) "Export MP4 Video" else "Export Lyric Card PNG")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
