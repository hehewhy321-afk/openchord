package com.music.openchord.desktop.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import com.sun.jna.Native
import java.awt.Canvas
import java.awt.Color
import javax.swing.SwingUtilities

/**
 * Heavyweight AWT [Canvas] surface hosted via Compose [SwingPanel] for `mpv --wid` video playback.
 *
 * Resolves the native OS window handle (`HWND` on Windows, X11 `Window` ID on Linux) once the
 * AWT peer is realized in [Canvas.addNotify] on the EDT, and clears/detaches before peer disposal
 * in [Canvas.removeNotify] and [DisposableEffect] to avoid invalid-handle crashes.
 *
 * Because a heavyweight [Canvas] paints above Compose/Skiko layers within its bounds, callers
 * must keep interactive overlays and controls outside [MpvVideoSurface]'s layout bounds.
 */
@Composable
fun MpvVideoSurface(
    engine: MpvAudioEngine,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.BLACK,
) {
    DisposableEffect(engine) {
        onDispose {
            engine.detachVideoSurface()
        }
    }

    SwingPanel(
        modifier = modifier,
        factory = {
            MpvCanvas(engine = engine).apply {
                background = backgroundColor
                isFocusable = false
                ignoreRepaint = true
            }
        },
        update = { canvas ->
            if (canvas.background != backgroundColor) {
                canvas.background = backgroundColor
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
    private val engine: MpvAudioEngine,
) : Canvas() {

    override fun addNotify() {
        super.addNotify()
        SwingUtilities.invokeLater {
            if (isDisplayable) {
                val wid = resolveCanvasWindowId(this)
                if (wid > 0L) {
                    engine.attachVideoSurface(wid)
                }
            }
        }
    }

    override fun removeNotify() {
        engine.detachVideoSurface()
        super.removeNotify()
    }
}
