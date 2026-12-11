package com.music.openchord.desktop.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
 * Paints solid [backgroundColor] cleanly before attachment to prevent Windows GDI white flashes
 * prior to the first decoded frame, suppresses continuous AWT repaints once `mpv --wid` owns the
 * HWND swapchain, resolves the OS handle (`HWND` on Windows, X11 `Window` ID on Linux) once
 * realized on the EDT, and detaches safely before disposal.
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
    val currentEngine by rememberUpdatedState(engine)
    val currentController by rememberUpdatedState(videoController)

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
        background = androidx.compose.ui.graphics.Color(
            backgroundColor.red,
            backgroundColor.green,
            backgroundColor.blue,
            backgroundColor.alpha,
        ),
        factory = {
            System.setProperty("sun.awt.noerasebackground", "true")
            MpvCanvas(
                onAttachWid = { wid ->
                    val controller = currentController
                    if (controller != null) {
                        controller.attachVideoSurface(wid)
                    } else {
                        currentEngine.attachVideoSurface(wid)
                    }
                },
                onDetachWid = {
                    val controller = currentController
                    if (controller != null) {
                        controller.detachVideoSurface()
                    } else {
                        currentEngine.detachVideoSurface()
                    }
                },
            ).apply {
                background = backgroundColor
                isFocusable = false
                ignoreRepaint = true
            }
        },
        update = { canvas ->
            if (canvas.background != backgroundColor) {
                canvas.background = backgroundColor
                if (!canvas.hasAttachedWid()) {
                    canvas.repaint()
                }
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

    @Volatile
    private var attachedWid: Long = 0L

    fun hasAttachedWid(): Boolean = attachedWid > 0L

    override fun update(g: Graphics) {
        if (!hasAttachedWid()) {
            paint(g)
        }
    }

    override fun paint(g: Graphics) {
        if (!hasAttachedWid()) {
            g.color = background ?: Color.BLACK
            g.fillRect(0, 0, width, height)
        }
    }

    override fun addNotify() {
        super.addNotify()
        SwingUtilities.invokeLater {
            if (isDisplayable) {
                val wid = resolveCanvasWindowId(this)
                if (wid > 0L && wid != attachedWid) {
                    attachedWid = wid
                    onAttachWid(wid)
                }
            }
        }
    }

    override fun removeNotify() {
        attachedWid = 0L
        onDetachWid()
        super.removeNotify()
    }
}
