package com.music.openchord.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image as SkiaImage
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

/**
 * Loads the bundled OpenChord brand icon (`openchord-logo.png`, sourced from root `Logo.png`)
 * for desktop windows, system tray, and in-app navigation branding.
 */
object DesktopAppIcon {
    const val RESOURCE_PATH: String = "/openchord-logo.png"

    private val cachedBitmap: ImageBitmap? by lazy { loadBitmapResource() }
    private val cachedTrayPainters = ConcurrentHashMap<Int, Painter>()

    /** Loads the full-resolution bundled [ImageBitmap], or `null` if unavailable. */
    fun bitmap(): ImageBitmap? = cachedBitmap

    /** Returns a Compose [Painter] for window decorations, taskbar icons, and UI headers. */
    fun windowPainter(): Painter? = cachedBitmap?.let(::BitmapPainter)

    /** Returns a cached scaled square [Painter] of [sizePx] (e.g. `32` for OS tray icons). */
    fun scaledTrayPainter(sizePx: Int = 32): Painter? {
        cachedTrayPainters[sizePx]?.let { return it }
        val bytes = readResourceBytes() ?: return null
        val decoded = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull() ?: return null
        val target = BufferedImage(sizePx, sizePx, BufferedImage.TYPE_INT_ARGB)
        val g2 = target.createGraphics()
        try {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED)
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.drawImage(decoded, 0, 0, sizePx, sizePx, null)
        } finally {
            g2.dispose()
        }
        return BitmapPainter(target.toComposeImageBitmap()).also {
            cachedTrayPainters.putIfAbsent(sizePx, it)
        }
    }

    private fun readResourceBytes(): ByteArray? =
        DesktopAppIcon::class.java.getResourceAsStream(RESOURCE_PATH)?.use { it.readBytes() }

    private fun loadBitmapResource(): ImageBitmap? {
        val bytes = readResourceBytes() ?: return null
        return runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
    }
}
