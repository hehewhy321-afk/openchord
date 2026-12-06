// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.floating

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.PointF
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.player.FloatingLyricsPill
import com.music.bitchord.ui.player.FloatingLyricsPreferences
import com.music.bitchord.ui.player.FloatingPillMetrics
import com.music.bitchord.ui.player.shouldShowFloatingLyrics
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pure-Kotlin state rules for [FloatingLyricsOverlayController] so visibility, drag locking,
 * and edge snapping are covered directly in JVM unit tests.
 */
internal object FloatingLyricsOverlayPolicy {
    fun shouldShow(
        preferences: FloatingLyricsPreferences,
        appVisible: Boolean,
        hasSong: Boolean,
        dismissed: Boolean,
        canDrawOverlays: Boolean,
        screenOn: Boolean,
    ): Boolean = shouldShowFloatingLyrics(
        enabled = preferences.enabled,
        autoShowOnMinimize = preferences.autoShowOnMinimize,
        isAppMinimizedOrBackgrounded = !appVisible,
        hasSong = hasSong,
        dismissed = dismissed,
        canDrawOverlay = canDrawOverlays,
        screenOn = screenOn,
    )

    fun canStartDrag(locked: Boolean): Boolean = !locked

    fun shouldDockEnd(
        coverCenterX: Float,
        velocityX: Float,
        screenWidthPx: Int,
        flingCarrySec: Float = 0.14f,
    ): Boolean = (coverCenterX + velocityX * flingCarrySec) > (screenWidthPx / 2f)
}

/**
 * Hosts the Mochy-style Floating Lyrics `TYPE_APPLICATION_OVERLAY` window inside [PlaybackService].
 */
class FloatingLyricsOverlayController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val positionProvider: () -> Long,
    private val durationProvider: () -> Long,
) {
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private val appVisible = MutableStateFlow(isProcessStarted())
    private val screenOn = MutableStateFlow(powerManager?.isInteractive != false)
    private val dismissed = MutableStateFlow(false)
    private val currentSong = MutableStateFlow<Song?>(null)
    private val currentLyrics = MutableStateFlow<List<LyricLine>?>(null)
    private val translatedLyrics = MutableStateFlow<List<LyricLine>?>(null)
    private val activePlayer = MutableStateFlow<Player?>(null)

    private val playbackPosition = PlaybackPosition()
    private var isPlayingState by mutableStateOf(false)
    private var durationMsState by mutableStateOf(0L)
    private var dockEndState by mutableStateOf(true)
    private var tuckedState by mutableStateOf(false)
    private var liftedState by mutableStateOf(false)
    private var expandedState by mutableStateOf(false)

    private var gateJob: Job? = null
    private var tickerJob: Job? = null
    private var translationJob: Job? = null
    private var overlayWindow: OverlayWindow? = null
    private var screenReceiverRegistered = false
    private var observedPlayer: Player? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            isPlayingState = isPlaying
            syncPlaybackReading()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            playbackPosition.seeks += 1
            syncPlaybackReading()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            syncPlaybackReading()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> screenOn.value = false
                Intent.ACTION_SCREEN_ON -> screenOn.value = true
            }
        }
    }

    private val visibilityObserver = LifecycleEventObserver { _, _ ->
        val visible = isProcessStarted()
        appVisible.value = visible
        if (visible) dismissed.value = false
    }

    fun start() {
        if (gateJob != null) return
        screenOn.value = powerManager?.isInteractive != false
        appVisible.value = isProcessStarted()

        if (!screenReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            ContextCompat.registerReceiver(context, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            screenReceiverRegistered = true
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(visibilityObserver)

        gateJob = scope.launch(Dispatchers.Main.immediate) {
            launch {
                AppSettings.floatingLyricsPreferences.collect { prefs ->
                    overlayWindow?.updatePreferences(prefs)
                    if (prefs.locked && tuckedState) {
                        tuckedState = false
                        liftedState = false
                    }
                }
            }
            combine(
                AppSettings.floatingLyricsPreferences,
                appVisible,
                dismissed,
                currentSong,
                screenOn,
            ) { prefs, visible, gone, song, interactive ->
                FloatingLyricsOverlayPolicy.shouldShow(
                    preferences = prefs,
                    appVisible = visible,
                    hasSong = song != null,
                    dismissed = gone,
                    canDrawOverlays = FloatingLyricsPermission.canDrawOverlays(context),
                    screenOn = interactive,
                )
            }
                .distinctUntilChanged()
                .collect { show ->
                    if (show) openOverlay() else closeOverlay()
                }
        }
    }

    fun stop() {
        if (screenReceiverRegistered) {
            runCatching { context.unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        ProcessLifecycleOwner.get().lifecycle.removeObserver(visibilityObserver)
        gateJob?.cancel()
        gateJob = null
        detachPlayerListener()
        closeOverlay()
    }

    fun updatePlayer(player: Player?) {
        activePlayer.value = player
        if (observedPlayer !== player) {
            detachPlayerListener()
            observedPlayer = player
            player?.addListener(playerListener)
        }
        syncPlaybackReading()
    }

    fun updateSong(song: Song?) {
        val changed = currentSong.value?.videoId != song?.videoId
        currentSong.value = song
        if (changed) {
            currentLyrics.value = null
            translatedLyrics.value = null
            translationJob?.cancel()
            playbackPosition.seeks += 1
        }
        syncPlaybackReading()
    }

    fun updateLyrics(songId: String?, lines: List<LyricLine>?) {
        if (songId != null && currentSong.value?.videoId != songId) return
        currentLyrics.value = lines
        refreshTranslation(songId, lines)
    }

    private fun refreshTranslation(songId: String?, lines: List<LyricLine>?) {
        translationJob?.cancel()
        val lang = AppSettings.translationLanguage.value.trim()
        if (songId.isNullOrBlank() || lines.isNullOrEmpty() || lang.isBlank()) {
            translatedLyrics.value = null
            return
        }
        translationJob = scope.launch(Dispatchers.IO) {
            val result = runCatching { LyricsTranslation.translate(songId, lines, lang) }.getOrNull()
            if (currentSong.value?.videoId == songId) {
                translatedLyrics.value = (result as? LyricsTranslation.Result.Translated)?.lines
            }
        }
    }

    private fun detachPlayerListener() {
        observedPlayer?.removeListener(playerListener)
        observedPlayer = null
    }

    private fun syncPlaybackReading() {
        val player = activePlayer.value
        val playing = player?.isPlaying == true
        isPlayingState = playing
        val dur = durationProvider().coerceAtLeast(0L)
        durationMsState = dur
        playbackPosition.report(
            positionMs = positionProvider().coerceAtLeast(0L),
            isPlaying = playing,
        )
    }

    private fun openOverlay() {
        if (overlayWindow != null) return
        if (!FloatingLyricsPermission.canDrawOverlays(context)) return

        val prefs = AppSettings.floatingLyricsPreferences.value
        val win = OverlayWindow(
            context = context,
            initialPrefs = prefs,
            savedX = AppSettings.floatingLyricsX.value,
            savedY = AppSettings.floatingLyricsY.value,
            onDocked = { dockEndState = it },
            onDragStarted = {
                expandedState = false
                tuckedState = true
                liftedState = true
            },
            onSettling = {
                tuckedState = false
                liftedState = false
            },
            onMoved = { x, y -> AppSettings.setFloatingLyricsPosition(x, y) },
            onDropped = { drop ->
                dismissed.value = true
                if (drop == PillDrop.NEVER) {
                    AppSettings.setFloatingLyricsEnabled(false)
                    Toast.makeText(context, R.string.floating_lyrics_turned_off, Toast.LENGTH_LONG).show()
                }
            },
            onTouchedOutside = { expandedState = false },
        )

        val shown = win.show {
            OverlayPillContent(win)
        }
        if (!shown) return
        overlayWindow = win
        startPositionTicker()
    }

    private fun closeOverlay() {
        tickerJob?.cancel()
        tickerJob = null
        overlayWindow?.remove()
        overlayWindow = null
        expandedState = false
        tuckedState = false
        liftedState = false
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                syncPlaybackReading()
                delay(if (isPlayingState) 250L else 600L)
            }
        }
    }

    @Composable
    private fun OverlayPillContent(window: OverlayWindow) {
        val prefs by AppSettings.floatingLyricsPreferences.collectAsStateWithSafeDefault()
        val song = currentSong.value ?: return
        val lyrics = currentLyrics.value
        val secondary = translatedLyrics.value
        val offsetMs by AppSettings.lyricsOffsetMs.collectAsStateWithSafeDefault()

        // Keep window dimensions synchronized with preferences and expanded state.
        window.resizeFor(prefs, expandedState, tuckedState)

        FloatingLyricsPill(
            songTitle = song.title,
            songArtist = song.artist,
            thumbnailUrl = song.thumbnailUrl,
            isPlaying = isPlayingState,
            durationMs = durationMsState,
            playbackPosition = playbackPosition,
            lyrics = lyrics,
            secondaryLyrics = secondary,
            lyricsOffsetMs = offsetMs,
            preferences = prefs,
            dockEnd = dockEndState,
            tucked = tuckedState,
            lifted = liftedState,
            expanded = expandedState,
            onExpandedChange = { next ->
                expandedState = next
                window.resizeFor(prefs, next, tuckedState)
            },
            onPrevious = { activePlayer.value?.seekToPrevious() },
            onPlayPause = {
                val p = activePlayer.value ?: return@FloatingLyricsPill
                if (p.isPlaying) p.pause() else p.play()
                syncPlaybackReading()
            },
            onNext = { activePlayer.value?.seekToNext() },
            onSeekTo = { targetMs ->
                activePlayer.value?.seekTo(targetMs)
                playbackPosition.seeks += 1
                syncPlaybackReading()
            },
            onToggleLock = { AppSettings.setFloatingLyricsLocked(!prefs.locked) },
            onRestoreApp = {
                expandedState = false
                val intent = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                runCatching { context.startActivity(intent) }
            },
            onClose = { dismissed.value = true },
        )
    }

    private fun isProcessStarted(): Boolean =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private class OverlayWindow(
        private val context: Context,
        initialPrefs: FloatingLyricsPreferences,
        savedX: Int?,
        savedY: Int?,
        private val onDocked: (Boolean) -> Unit,
        private val onDragStarted: () -> Unit,
        private val onSettling: () -> Unit,
        private val onMoved: (Int, Int) -> Unit,
        private val onDropped: (PillDrop) -> Unit,
        private val onTouchedOutside: () -> Unit,
    ) {
        private val windowManager = context.getSystemService(WindowManager::class.java)
        private val density = context.resources.displayMetrics.density
        private val owner = OverlayOwner()
        private val root = DragFrame()
        private val compose = ComposeView(context)
        private val flight = FloatingLyricsFlight { x, y -> moveCover(x, y) }

        private var prefs = initialPrefs.clamped()
        private val margin = px(FloatingPillMetrics.ShadowMargin)
        private val cover = px(FloatingPillMetrics.CoverSize)
        private val targets = FloatingLyricsDropTargets(context, cover)

        private var frameWidth = px(FloatingPillMetrics.collapsedWidth(prefs))
        private var frameHeight = px(FloatingPillMetrics.expandedHeight(prefs, controlsExpanded = false))
        private var coverX = 0f
        private var coverY = 0f
        private var dockEnd = true
        private var roaming = false
        private var landing = false
        private var leaving = false
        private var removed = false
        private var vanishingTo: PillDrop? = null
        private val vanishAnyway = Runnable { finishVanish() }

        private val params = WindowManager.LayoutParams(
            frameWidth,
            frameHeight,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
            title = "Floating lyrics"
            noMoveAnimation()
        }

        init {
            val screen = screenSize()
            dockEnd = savedX?.let { it + frameWidth / 2 > screen.x / 2 } ?: true
            coverX = restX(dockEnd)
            coverY = clampY((savedY ?: (screen.y / 6)) + margin.toFloat(), frameHeight)
            place(apply = false)
        }

        fun show(content: @Composable () -> Unit): Boolean {
            onDocked(dockEnd)
            root.setViewTreeLifecycleOwner(owner)
            root.setViewTreeSavedStateRegistryOwner(owner)
            compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            compose.setContent(content)
            root.addView(targets.view, targets.layoutParams(0))
            root.addView(compose, FrameLayout.LayoutParams(frameWidth, frameHeight, Gravity.TOP or Gravity.START))
            owner.start()
            return runCatching { windowManager.addView(root, params) }
                .onFailure { owner.destroy() }
                .isSuccess
        }

        fun updatePreferences(next: FloatingLyricsPreferences) {
            prefs = next.clamped()
        }

        fun resizeFor(nextPrefs: FloatingLyricsPreferences, expanded: Boolean, tucked: Boolean) {
            prefs = nextPrefs.clamped()
            val targetW = if (tucked) {
                px(FloatingPillMetrics.ShadowMargin * 2 + FloatingPillMetrics.CoverSize)
            } else {
                px(FloatingPillMetrics.collapsedWidth(prefs))
            }
            val targetH = px(FloatingPillMetrics.expandedHeight(prefs, controlsExpanded = expanded && !tucked))
            if (targetW != frameWidth || targetH != frameHeight) {
                frameWidth = targetW
                frameHeight = targetH
                coverY = clampY(coverY, frameHeight)
                place()
            }
        }

        fun remove() {
            if (removed) return
            removed = true
            leaving = true
            landing = false
            vanishingTo = null
            root.removeCallbacks(vanishAnyway)
            flight.stop()
            targets.hideNow()
            root.release()
            compose.animate().cancel()
            owner.destroy()
            root.visibility = View.INVISIBLE
            Choreographer.getInstance().postFrameCallback {
                root.post { runCatching { windowManager.removeView(root) } }
            }
        }

        private fun moveCover(x: Float, y: Float) {
            coverX = x
            coverY = y
            place()
        }

        private fun place(apply: Boolean = true) {
            val left = if (dockEnd && prefs.showThumbnail) {
                coverX + cover + margin - frameWidth
            } else {
                coverX - margin
            }
            val top = coverY - margin
            val lp = compose.layoutParams
            if (lp != null && (lp.width != frameWidth || lp.height != frameHeight)) {
                lp.width = frameWidth
                lp.height = frameHeight
                compose.layoutParams = lp
            }
            if (roaming) {
                compose.translationX = left
                compose.translationY = top
                return
            }
            compose.translationX = 0f
            compose.translationY = 0f
            params.width = frameWidth
            params.height = frameHeight
            params.x = left.roundToInt()
            params.y = top.roundToInt()
            if (apply && root.isAttachedToWindow) {
                runCatching { windowManager.updateViewLayout(root, params) }
            }
        }

        private fun roam() {
            if (roaming) return
            roaming = true
            val screen = screenSize()
            params.x = 0
            params.y = 0
            params.width = screen.x
            params.height = screen.y
            place()
            if (root.isAttachedToWindow) {
                runCatching { windowManager.updateViewLayout(root, params) }
            }
        }

        private fun land() {
            if (!roaming) return
            roaming = false
            targets.hideNow()
            place()
        }

        private fun settle(velocityX: Float, velocityY: Float) {
            val screen = screenSize()
            val end = FloatingLyricsOverlayPolicy.shouldDockEnd(
                coverCenterX = coverX + cover / 2f,
                velocityX = velocityX,
                screenWidthPx = screen.x,
            )
            if (end != dockEnd) {
                dockEnd = end
                onDocked(end)
            }
            val goalY = clampY(coverY + velocityY * FLING_CARRY_SEC, frameHeight)
            val goalX = restX(end)
            landing = true
            flight.flyTo(
                fromX = coverX,
                fromY = coverY,
                toX = goalX,
                toY = goalY,
                spring = LAND_SPRING,
                velocityX = velocityX,
                velocityY = velocityY,
                wallX = goalX + if (end) px(EDGE_GIVE) else -px(EDGE_GIVE),
                onHit = { onSettling() },
                onLanded = {
                    landing = false
                    onSettling()
                    savePosition()
                    land()
                },
            )
        }

        private fun vanish(drop: PillDrop) {
            leaving = true
            vanishingTo = drop
            targets.swallow(drop)
            targets.centerOf(drop)?.let { center ->
                flight.flyTo(coverX, coverY, center.x - cover / 2f, center.y - cover / 2f, VANISH_SPRING)
            }
            compose.pivotX = if (dockEnd && prefs.showThumbnail) frameWidth - margin - cover / 2f else margin + cover / 2f
            compose.pivotY = margin + cover / 2f
            compose.animate()
                .scaleX(0.2f)
                .scaleY(0.2f)
                .alpha(0f)
                .setDuration(VANISH_MS)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction { targets.hide(::finishVanish) }
                .start()
            root.postDelayed(vanishAnyway, VANISH_GIVE_UP_MS)
        }

        private fun finishVanish() {
            val drop = vanishingTo ?: return
            vanishingTo = null
            root.removeCallbacks(vanishAnyway)
            targets.hideNow()
            onDropped(drop)
        }

        private fun savePosition() {
            val x = if (dockEnd && prefs.showThumbnail) {
                coverX + cover + margin - frameWidth
            } else {
                coverX - margin
            }
            onMoved(x.roundToInt(), (coverY - margin).roundToInt())
        }

        private fun restX(end: Boolean): Float = if (prefs.showThumbnail) {
            if (end) (screenSize().x - px(EDGE_GAP) - cover).toFloat() else px(EDGE_GAP).toFloat()
        } else {
            if (end) (screenSize().x - px(EDGE_GAP) - (frameWidth - margin * 2)).toFloat() else px(EDGE_GAP).toFloat()
        }

        private fun clampY(y: Float, height: Int): Float {
            val bars = systemBars()
            val top = (bars.top + px(BAR_GAP)).toFloat()
            val bottom = (screenSize().y - bars.bottom - px(BAR_GAP) - (height - margin * 2)).toFloat()
            return if (bottom < top) top else y.coerceIn(top, bottom)
        }

        private fun screenSize(): Point = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            Point().also {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.getRealSize(it)
            }
        }

        private class Bars(val top: Int, val bottom: Int)

        @SuppressLint("DiscouragedApi", "InternalInsetResource")
        private fun systemBars(): Bars {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val insets = windowManager.currentWindowMetrics.windowInsets
                    .getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                return Bars(insets.top, insets.bottom)
            }
            val resources = context.resources
            val status = resources.getIdentifier("status_bar_height", "dimen", "android")
            val navigation = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            return Bars(
                top = if (status > 0) resources.getDimensionPixelSize(status) else px(24.dp),
                bottom = if (navigation > 0) resources.getDimensionPixelSize(navigation) else 0,
            )
        }

        private fun px(value: Dp): Int = (value.value * density).roundToInt()

        private fun onPillBounds(x: Float, y: Float): Boolean {
            val left = compose.translationX
            val top = compose.translationY
            return x >= left && x <= left + frameWidth && y >= top && y <= top + frameHeight
        }

        private inner class DragFrame : FrameLayout(context) {
            private val slop = ViewConfiguration.get(context).scaledTouchSlop
            private val maxFling = MAX_FLING_DP_PER_SEC * density
            private var tracker: VelocityTracker? = null
            private var downX = 0f
            private var downY = 0f
            private var fromX = 0f
            private var fromY = 0f
            private var magnet: PillDrop? = null
            private var ignoring = false
            var dragging = false
                private set

            init {
                clipChildren = false
            }

            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_OUTSIDE -> {
                        onTouchedOutside()
                        return false
                    }
                    MotionEvent.ACTION_DOWN -> {
                        onScreen(event)
                        ignoring = leaving || (roaming && !dragging && !onPillBounds(event.x, event.y))
                        if (ignoring) return false
                        downX = event.rawX
                        downY = event.rawY
                        dragging = false
                        magnet = null
                        tracker?.recycle()
                        tracker = VelocityTracker.obtain()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (FloatingLyricsOverlayPolicy.canStartDrag(prefs.locked) &&
                            !ignoring &&
                            !dragging &&
                            hypot(event.rawX - downX, event.rawY - downY) > slop
                        ) {
                            startDrag(event)
                        }
                    }
                }
                if (ignoring) return false
                onScreen(event)
                track(event)
                if (!dragging) {
                    val handled = super.dispatchTouchEvent(event)
                    val lifted = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
                    if (lifted && !flight.running && !landing) land()
                    return handled
                }
                when (event.actionMasked) {
                    MotionEvent.ACTION_MOVE -> drag(fromX + event.rawX - downX, fromY + event.rawY - downY)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drop(event.actionMasked == MotionEvent.ACTION_UP)
                }
                return true
            }

            private fun onScreen(event: MotionEvent) {
                if (roaming) event.offsetLocation(event.rawX - event.x, event.rawY - event.y)
            }

            private fun track(event: MotionEvent) {
                val copy = MotionEvent.obtain(event)
                copy.setLocation(event.rawX, event.rawY)
                tracker?.addMovement(copy)
                copy.recycle()
            }

            private fun startDrag(event: MotionEvent) {
                dragging = true
                flight.stop()
                fromX = coverX
                fromY = coverY
                downX = event.rawX
                downY = event.rawY
                val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                landing = false
                onDragStarted()
                roam()
                targets.show(systemBars().bottom)
            }

            private fun drag(freeX: Float, freeY: Float) {
                val over = targets.hover(freeX + cover / 2f, freeY + cover / 2f)
                when {
                    over != null -> if (over != magnet) {
                        magnet = over
                        targets.restSpot(over)?.let { spot ->
                            flight.flyTo(coverX, coverY, spot.x, spot.y, MAGNET_SPRING)
                        }
                    }
                    magnet != null -> {
                        magnet = null
                        flight.flyTo(coverX, coverY, freeX, freeY, CATCH_UP_SPRING)
                    }
                    flight.running -> flight.retarget(freeX, freeY)
                    else -> moveCover(freeX, freeY)
                }
            }

            private fun drop(released: Boolean) {
                dragging = false
                val speed = tracker?.let {
                    it.computeCurrentVelocity(1_000, maxFling)
                    PointF(it.xVelocity, it.yVelocity)
                } ?: PointF()
                tracker?.recycle()
                tracker = null
                val drop = magnet.takeIf { released }
                magnet = null
                flight.stop()
                if (drop != null) {
                    vanish(drop)
                    return
                }
                targets.hide()
                settle(speed.x, speed.y)
            }

            fun release() {
                tracker?.recycle()
                tracker = null
            }

            override fun onConfigurationChanged(newConfig: Configuration?) {
                super.onConfigurationChanged(newConfig)
                if (dragging || leaving) return
                flight.stop()
                land()
                coverX = restX(dockEnd)
                coverY = clampY(coverY, frameHeight)
                place()
            }
        }
    }

    private companion object {
        val EDGE_GAP = 8.dp
        val BAR_GAP = 6.dp
        val EDGE_GIVE = 5.dp
        const val PRIVATE_FLAG_NO_MOVE_ANIMATION = 0x00000040
        const val FLING_CARRY_SEC = 0.14f
        const val MAX_FLING_DP_PER_SEC = 1_800f
        val LAND_SPRING = FlightSpring(stiffness = 420f, dampingRatio = 0.74f)
        val MAGNET_SPRING = FlightSpring(stiffness = 900f, dampingRatio = 0.72f)
        val CATCH_UP_SPRING = FlightSpring(stiffness = 1_400f, dampingRatio = 1f)
        val VANISH_SPRING = FlightSpring(stiffness = 1_100f, dampingRatio = 1f)
        const val VANISH_MS = 220L
        const val VANISH_GIVE_UP_MS = 900L

        fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        fun WindowManager.LayoutParams.noMoveAnimation() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                setCanPlayMoveAnimation(false)
                return
            }
            runCatching {
                val flags = WindowManager.LayoutParams::class.java.getField("privateFlags")
                flags.setInt(this, flags.getInt(this) or PRIVATE_FLAG_NO_MOVE_ANIMATION)
            }
        }
    }
}

@Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateWithSafeDefault(): androidx.compose.runtime.State<T> {
    val state = androidx.compose.runtime.remember(this) { mutableStateOf(value) }
    androidx.compose.runtime.LaunchedEffect(this) {
        collect { state.value = it }
    }
    return state
}

private class OverlayOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    fun start() {
        if (registry.currentState != Lifecycle.State.INITIALIZED) return
        savedState.performAttach()
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        if (registry.currentState == Lifecycle.State.INITIALIZED || registry.currentState == Lifecycle.State.DESTROYED) return
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
