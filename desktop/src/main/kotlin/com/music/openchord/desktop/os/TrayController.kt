package com.music.openchord.desktop.os

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Tray
import com.music.openchord.desktop.DesktopAppIcon
import com.music.openchord.desktop.DesktopAppInfo
import java.awt.Color
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage

/**
 * Headless-safe system tray integration for OpenChord Desktop.
 */
object TrayController {

    /**
     * Returns `true` only when a graphical desktop environment and OS system tray are available.
     */
    fun isSupported(
        headless: Boolean = GraphicsEnvironment.isHeadless(),
        systemTraySupported: () -> Boolean = { SystemTray.isSupported() },
    ): Boolean {
        if (headless) return false
        return runCatching { systemTraySupported() }.getOrDefault(false)
    }

    /** Formats the tray tooltip for [currentTrackTitle]. */
    fun buildTooltip(currentTrackTitle: String?): String =
        currentTrackTitle
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { "${DesktopAppInfo.APP_NAME} — $it" }
            ?: DesktopAppInfo.APP_NAME

    /** Returns the Play/Pause tray menu label for [isPlaying]. */
    fun playPauseLabel(isPlaying: Boolean): String = if (isPlaying) "Pause" else "Play"

    /** Returns the 32x32 OpenChord icon for the OS system tray (from `Logo.png`, with fallback badge). */
    fun createTrayIconPainter(): Painter {
        DesktopAppIcon.scaledTrayPainter(32)?.let { return it }
        val size = 32
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g2 = image.createGraphics()
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = Color(0x12, 0x14, 0x1A, 0xFF)
            g2.fill(RoundRectangle2D.Float(1f, 1f, 30f, 30f, 8f, 8f))

            g2.color = Color(0xFF, 0x4D, 0x67, 0xFF)
            val barHeights = floatArrayOf(10f, 18f, 14f)
            val barXs = floatArrayOf(8f, 14.5f, 21f)
            for (i in barHeights.indices) {
                val h = barHeights[i]
                val top = (size - h) / 2f
                g2.fill(RoundRectangle2D.Float(barXs[i], top, 3.2f, h, 1.6f, 1.6f))
            }
        } finally {
            g2.dispose()
        }
        return BitmapPainter(image.toComposeImageBitmap())
    }
}

/**
 * Mounts the OpenChord system tray icon and transport menu when [TrayController.isSupported] is `true`.
 */
@Composable
fun ApplicationScope.OpenChordTray(
    isPlaying: Boolean,
    currentTrackTitle: String?,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShowWindow: () -> Unit,
    onQuit: () -> Unit,
) {
    if (!TrayController.isSupported()) {
        return
    }

    val icon = remember { TrayController.createTrayIconPainter() }
    val tooltip = TrayController.buildTooltip(currentTrackTitle)
    val playPauseText = TrayController.playPauseLabel(isPlaying)

    Tray(
        icon = icon,
        tooltip = tooltip,
        onAction = onShowWindow,
        menu = {
            Item(playPauseText, onClick = onPlayPause)
            Item("Next", onClick = onNext)
            Item("Previous", onClick = onPrevious)
            Separator()
            Item("Show OpenChord", onClick = onShowWindow)
            Item("Quit", onClick = onQuit)
        },
    )
}
