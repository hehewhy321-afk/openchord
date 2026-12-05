package com.music.openchord.desktop.auth

import com.music.bitchord.data.TrackLog
import java.awt.GraphicsEnvironment
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javafx.application.Platform
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Lazy, headless-safe bootstrap for the OpenJFX toolkit and WebKit runtime.
 * Never throws when no GUI display or JavaFX native libraries exist (e.g. headless CI).
 */
object JavaFxRuntime {
    private const val TAG = "JavaFxRuntime"
    private const val STARTUP_TIMEOUT_SECONDS = 5L

    private val lock = Any()

    @Volatile
    private var cachedSupport: Boolean? = null

    @Volatile
    private var toolkitStarted: Boolean = false

    /**
     * Ensures the JavaFX toolkit is started once if the environment can host WebView, returning
     * `false` gracefully on headless hosts or when JavaFX/WebKit fails to initialize.
     */
    fun isSupported(): Boolean {
        cachedSupport?.let { return it }
        return synchronized(lock) {
            cachedSupport?.let { return it }
            val supported = runCatching { probeAndStartToolkit() }
                .onFailure { TrackLog.w(TAG, "JavaFX unavailable: ${it::class.simpleName}: ${it.message}") }
                .getOrDefault(false)
            cachedSupport = supported
            supported
        }
    }

    /** Executes [block] on the JavaFX Application Thread and suspends until it completes. */
    suspend fun <T> onFxThread(block: () -> T): T {
        if (!isSupported()) {
            throw IllegalStateException("JavaFX runtime is unavailable")
        }
        if (Platform.isFxApplicationThread()) {
            return block()
        }
        return suspendCancellableCoroutine { cont ->
            Platform.runLater {
                if (!cont.isActive) return@runLater
                try {
                    cont.resume(block())
                } catch (t: Throwable) {
                    cont.resumeWithException(t)
                }
            }
        }
    }

    private fun probeAndStartToolkit(): Boolean {
        if (GraphicsEnvironment.isHeadless()) {
            return false
        }
        val osName = System.getProperty("os.name").orEmpty()
        if (osName.contains("linux", ignoreCase = true)) {
            val hasDisplay = !System.getenv("DISPLAY").isNullOrBlank() ||
                !System.getenv("WAYLAND_DISPLAY").isNullOrBlank()
            if (!hasDisplay) {
                return false
            }
        }

        val latch = CountDownLatch(1)
        val startupError = AtomicReference<Throwable?>(null)
        val initTask = Runnable {
            try {
                // Keep the FX thread alive even after sign-in dialogs close.
                Platform.setImplicitExit(false)
            } catch (t: Throwable) {
                startupError.set(t)
            } finally {
                latch.countDown()
            }
        }

        try {
            Platform.startup(initTask)
        } catch (_: IllegalStateException) {
            // Toolkit already started earlier in this JVM.
            Platform.runLater(initTask)
        }

        if (!latch.await(STARTUP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            TrackLog.w(TAG, "JavaFX startup timed out after ${STARTUP_TIMEOUT_SECONDS}s")
            return false
        }
        startupError.get()?.let { err ->
            TrackLog.w(TAG, "JavaFX startup error: ${err::class.simpleName}: ${err.message}")
            return false
        }

        // Verify javafx-web classes can be linked cleanly.
        Class.forName("javafx.scene.web.WebEngine")
        toolkitStarted = true
        return true
    }

    /** Cleanly terminates the JavaFX toolkit thread if it was started during this session. */
    fun shutdownIfStarted() {
        if (!toolkitStarted) return
        toolkitStarted = false
        runCatching { Platform.exit() }
    }
}
