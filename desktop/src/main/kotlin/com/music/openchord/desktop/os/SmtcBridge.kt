package com.music.openchord.desktop.os

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.awt.GraphicsEnvironment
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Windows global media key bridge using Win32 `RegisterHotKey` over JNA.
 *
 * Runs a dedicated Win32 message-pump thread when started on a non-headless Windows desktop
 * and cleanly unregisters hotkeys + posts `WM_QUIT` on [close].
 */
class SmtcBridge(
    private val osName: String = System.getProperty("os.name").orEmpty(),
    private val isHeadless: () -> Boolean = { GraphicsEnvironment.isHeadless() },
) : MediaKeysBridge {

    private val running = AtomicBoolean(false)
    private val messageThreadId = AtomicInteger(0)

    @Volatile
    private var callbacks: MediaTransportCallbacks? = null

    @Volatile
    private var pumpThread: Thread? = null

    override fun start(callbacks: MediaTransportCallbacks) {
        if (!osName.contains("windows", ignoreCase = true) || isHeadless()) {
            return
        }
        this.callbacks = callbacks
        if (!running.compareAndSet(false, true)) {
            return
        }

        val thread = Thread(
            { runMessagePump() },
            "openchord-win-media-keys",
        ).apply {
            isDaemon = true
        }
        pumpThread = thread
        try {
            thread.start()
        } catch (_: Throwable) {
            running.set(false)
            pumpThread = null
        }
    }

    override fun updateNowPlaying(
        title: String,
        artist: String,
        album: String?,
        artUrl: String?,
        trackId: String,
        durationUs: Long,
        isPlaying: Boolean,
    ) {
        // Hardware hotkey registration does not require metadata pushes.
    }

    override fun updatePosition(positionUs: Long) {
        // Hardware hotkey registration does not track playback position.
    }

    override fun close() {
        running.set(false)
        val tid = messageThreadId.getAndSet(0)
        if (tid != 0) {
            runCatching {
                User32.INSTANCE.PostThreadMessage(
                    tid,
                    WinUser.WM_QUIT,
                    WinDef.WPARAM(0),
                    WinDef.LPARAM(0),
                )
            }
        }
        val thread = pumpThread
        pumpThread = null
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(500) }
        }
        callbacks = null
    }

    private fun runMessagePump() {
        val registeredIds = mutableListOf<Int>()
        try {
            val user32 = User32.INSTANCE
            val msg = WinUser.MSG()
            // Force Win32 to allocate this thread's message queue before publishing tid.
            user32.PeekMessage(msg, null, 0, 0, 0)
            val tid = Kernel32.INSTANCE.GetCurrentThreadId()
            messageThreadId.set(tid)

            for ((id, vk) in HOTKEY_BINDINGS) {
                val registered = runCatching { user32.RegisterHotKey(null, id, 0, vk) }.getOrDefault(false)
                if (registered) {
                    registeredIds += id
                }
            }

            if (!running.get()) {
                return
            }

            while (running.get()) {
                val result = user32.GetMessage(msg, null, 0, 0)
                if (result <= 0) {
                    break
                }
                if (msg.message == WinUser.WM_HOTKEY) {
                    val activeCallbacks = callbacks ?: continue
                    dispatchHotkey(msg.wParam.toInt(), activeCallbacks)
                }
            }
        } catch (_: Throwable) {
            // Gracefully degrade when Win32 User32 / desktop session is unavailable.
        } finally {
            for (id in registeredIds) {
                runCatching { User32.INSTANCE.UnregisterHotKey(null, id) }
            }
            messageThreadId.set(0)
            running.set(false)
        }
    }

    companion object {
        const val HOTKEY_PLAY_PAUSE: Int = 1
        const val HOTKEY_NEXT: Int = 2
        const val HOTKEY_PREV: Int = 3
        const val HOTKEY_STOP: Int = 4

        private const val VK_MEDIA_NEXT_TRACK: Int = 0xB0
        private const val VK_MEDIA_PREV_TRACK: Int = 0xB1
        private const val VK_MEDIA_STOP: Int = 0xB2
        private const val VK_MEDIA_PLAY_PAUSE: Int = 0xB3

        private val HOTKEY_BINDINGS = listOf(
            HOTKEY_PLAY_PAUSE to VK_MEDIA_PLAY_PAUSE,
            HOTKEY_NEXT to VK_MEDIA_NEXT_TRACK,
            HOTKEY_PREV to VK_MEDIA_PREV_TRACK,
            HOTKEY_STOP to VK_MEDIA_STOP,
        )

        /** Dispatches a Win32 hotkey [hotkeyId] to the matching [callbacks] transport action. */
        internal fun dispatchHotkey(hotkeyId: Int, callbacks: MediaTransportCallbacks): Boolean =
            when (hotkeyId) {
                HOTKEY_PLAY_PAUSE -> {
                    callbacks.onPlayPause()
                    true
                }
                HOTKEY_NEXT -> {
                    callbacks.onNext()
                    true
                }
                HOTKEY_PREV -> {
                    callbacks.onPrevious()
                    true
                }
                HOTKEY_STOP -> {
                    callbacks.onStop()
                    true
                }
                else -> false
            }
    }
}
