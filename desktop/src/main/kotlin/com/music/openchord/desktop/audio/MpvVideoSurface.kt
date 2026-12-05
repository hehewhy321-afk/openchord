package com.music.openchord.desktop.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import com.sun.jna.Native
import java.awt.Canvas
import java.awt.Color
import java.awt.Graphics
import javax.swing.SwingUtilities

/**
 * Heavyweight AWT [Canvas] surface hosted via Compose [SwingPanel] for `mpv --wid` video playback.
 *
 * Paints solid [backgroundColor] cleanly to prevent Windows GDI white flashes prior to the
 * first decoded frame, resolves the OS handle (`HWND` on Windows, X11 `Window` ID on Linux)
 * once realized on the EDT, and detaches safely before disposal.
 *
 * Because a heavyweight [Canvas] paints above Compose/Skiko layers within its bounds, callers
 * must keep interactive overlays and controls outside [MpvVideoSurface]'s layout bounds.
 */
@Composable
fun MpvVideoSurface(
    engine: MpvAudioEngine,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.BLACK,
    videoController: MpvVideoController? = null,
) {
    DisposableEffect(engine, videoController) {
        onDispose {
            if (videoController != null) {
                videoController.detachVideoSurface()
            } else {
                engine.detachVideoSurface()
            }
        }
    }

    SwingPanel(
        modifier = modifier,
        background = androidx.compose.ui.graphics.Color(backgroundColor.red, backgroundColor.green, backgroundColor.blue, backgroundColor.alpha),
        factory = {
            MpvCanvas(
                onAttachWid = { wid ->
                    if (videoController != null) {
                        videoController.attachVideoSurface(wid)
                    } else {
                        engine.attachVideoSurface(wid)
                    }
                },
                onDetachWid = {
                    if (videoController != null) {
                        videoController.detachVideoSurface()
                    } else {
                        engine.detachVideoSurface()
                    }
                },
            ).apply {
                background = backgroundColor
                isFocusable = false
                ignoreRepaint = false
            }
        },
        update = { canvas ->
            if (canvas.background != backgroundColor) {
                canvas.background = backgroundColor
                canvas.repaint()
            }
        },
    )
}

/** Resolves the native window handle for a displayable AWT [Canvas], or `0L` if unavailable. */
internal fun resolveCanvasWindowId(canvas: Canvas): Long {
    if (!canvas.isDisplayable) return 0L
    return runCatching { Native.getComponentID(canvas) }.getOrDefault(0L)
}

private class MpvCanvas(
    private val onAttachWid: (Long) -> Unit,
    private val onDetachWid: () -> Unit,
) : Canvas() {

    override fun update(g: Graphics) {
        paint(g)
    }

    override fun paint(g: Graphics) {
        g.color = background ?: Color.BLACK
        g.fillRect(0, 0, width, height)
    }

    override fun addNotify() {
        super.addNotify()
        SwingUtilities.invokeLater {
            if (isDisplayable) {
                val wid = resolveCanvasWindowId(this)
                if (wid > 0L) {
                    onAttachWid(wid)
                }
            }
        }
    }

    override fun removeNotify() {
        onDetachWid()
        super.removeNotify()
    }
}
