// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.openchord.desktop.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.ui.player.FloatingLyricsPill
import com.music.bitchord.ui.player.FloatingLyricsPreferences
import com.music.bitchord.ui.player.FloatingPillMetrics
import com.music.bitchord.ui.player.shouldShowFloatingLyrics
import com.music.openchord.desktop.DesktopViewModel
import java.awt.MouseInfo
import java.awt.Toolkit
import kotlin.math.roundToInt

/** Pure rules behind [DesktopFloatingLyricsWindow], kept free of Compose so they are unit-testable. */
object DesktopFloatingLyricsPolicy {
    /** The main window counts as "minimized" when iconified or hidden to the tray. */
    fun isMainWindowHidden(windowVisible: Boolean, minimized: Boolean): Boolean = !windowVisible || minimized

    fun shouldShow(
        preferences: FloatingLyricsPreferences,
        mainWindowVisible: Boolean,
        mainWindowMinimized: Boolean,
        hasSong: Boolean,
        dismissed: Boolean,
    ): Boolean = shouldShowFloatingLyrics(
        enabled = preferences.enabled,
        autoShowOnMinimize = preferences.autoShowOnMinimize,
        isAppMinimizedOrBackgrounded = isMainWindowHidden(mainWindowVisible, mainWindowMinimized),
        hasSong = hasSong,
        dismissed = dismissed,
    )

    /** A dismissed pill comes back the next time the main window is restored. */
    fun shouldResetDismissed(mainWindowVisible: Boolean, mainWindowMinimized: Boolean): Boolean =
        !isMainWindowHidden(mainWindowVisible, mainWindowMinimized)

    /**
     * Where a drag moves the window: the start position plus the pointer's travel on screen,
     * clamped so the window stays reachable. Locked pills never move.
     */
    fun dragTo(
        startX: Int,
        startY: Int,
        pointerDeltaX: Int,
        pointerDeltaY: Int,
        locked: Boolean,
        windowWidth: Int,
        windowHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Pair<Int, Int> {
        if (locked) return startX to startY
        return clampToScreen(
            x = startX + pointerDeltaX,
            y = startY + pointerDeltaY,
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
        )
    }

    fun clampToScreen(
        x: Int,
        y: Int,
        windowWidth: Int,
        windowHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Pair<Int, Int> {
        val maxX = (screenWidth - windowWidth).coerceAtLeast(0)
        val maxY = (screenHeight - windowHeight).coerceAtLeast(0)
        return x.coerceIn(0, maxX) to y.coerceIn(0, maxY)
    }

    /** First-run spot: upper right of the screen, clear of the edge. */
    fun defaultPosition(windowWidth: Int, screenWidth: Int, screenHeight: Int): Pair<Int, Int> =
        (screenWidth - windowWidth - 24).coerceAtLeast(0) to (screenHeight / 6).coerceAtLeast(0)
}

/**
 * The desktop Floating Lyrics window: undecorated, transparent, always on top and never focused,
 * hosting the shared Mochy-style [FloatingLyricsPill]. Dragging moves the window unless locked;
 * double-click or the restore button brings the main window back.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopFloatingLyricsWindow(
    viewModel: DesktopViewModel,
    mainWindowVisible: Boolean,
    mainWindowMinimized: Boolean,
    onRestoreMainWindow: () -> Unit,
) {
    val settings = viewModel.settings
    val prefs by settings.floatingLyricsPreferences.collectAsState()
    val currentSong by viewModel.currentSong.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val lyrics by viewModel.lyrics.collectAsState()
    val lyricsOffsetMs by settings.lyricsOffsetMs.collectAsState()
    val translationLanguage by settings.translationLanguage.collectAsState()

    var dismissed by remember { mutableStateOf(false) }
    LaunchedEffect(mainWindowVisible, mainWindowMinimized) {
        if (DesktopFloatingLyricsPolicy.shouldResetDismissed(mainWindowVisible, mainWindowMinimized)) {
            dismissed = false
        }
    }
    LaunchedEffect(prefs.enabled) {
        if (prefs.enabled) dismissed = false
    }

    val show = DesktopFloatingLyricsPolicy.shouldShow(
        preferences = prefs,
        mainWindowVisible = mainWindowVisible,
        mainWindowMinimized = mainWindowMinimized,
        hasSong = currentSong != null,
        dismissed = dismissed,
    )
    val song = currentSong
    if (!show || song == null) return

    var translatedLyrics by remember(song.videoId, lyrics, translationLanguage) {
        mutableStateOf<List<LyricLine>?>(null)
    }
    LaunchedEffect(song.videoId, lyrics, translationLanguage) {
        val lang = translationLanguage.trim()
        val source = lyrics
        if (lang.isBlank() || source.isNullOrEmpty()) {
            translatedLyrics = null
            return@LaunchedEffect
        }
        val result = runCatching { LyricsTranslation.translate(song.videoId, source, lang) }.getOrNull()
        translatedLyrics = (result as? LyricsTranslation.Result.Translated)?.lines
    }

    var expanded by remember { mutableStateOf(false) }
    var hovered by remember { mutableStateOf(false) }

    val width = FloatingPillMetrics.collapsedWidth(prefs)
    val height = FloatingPillMetrics.expandedHeight(prefs, controlsExpanded = expanded)
    val screen = remember { runCatching { Toolkit.getDefaultToolkit().screenSize }.getOrNull() }
    val screenW = screen?.width ?: 1920
    val screenH = screen?.height ?: 1080

    val initial = remember {
        val savedX = settings.floatingLyricsX.value
        val savedY = settings.floatingLyricsY.value
        if (savedX != null && savedY != null) {
            DesktopFloatingLyricsPolicy.clampToScreen(
                savedX, savedY, width.value.roundToInt(), height.value.roundToInt(), screenW, screenH,
            )
        } else {
            DesktopFloatingLyricsPolicy.defaultPosition(width.value.roundToInt(), screenW, screenH)
        }
    }
    val windowState = rememberWindowState(
        placement = WindowPlacement.Floating,
        position = WindowPosition.Absolute(initial.first.dp, initial.second.dp),
        size = DpSize(width, height),
    )
    LaunchedEffect(width, height) {
        windowState.size = DpSize(width, height)
    }

    val latestPrefs by rememberUpdatedState(prefs)

    Window(
        onCloseRequest = { dismissed = true },
        state = windowState,
        title = "OpenChord Floating Lyrics",
        undecorated = true,
        transparent = true,
        alwaysOnTop = true,
        focusable = false,
        resizable = false,
    ) {
        LaunchedEffect(window) {
            runCatching { window.background = java.awt.Color(0, 0, 0, 0) }
        }
        Box(
            modifier = Modifier
                .wrapContentSize()
                .onPointerEvent(PointerEventType.Enter) {
                    hovered = true
                    if (latestPrefs.showControls) expanded = true
                }
                .onPointerEvent(PointerEventType.Exit) { hovered = false }
                .pointerInput(Unit) {
                    var startWindowX = 0
                    var startWindowY = 0
                    var startMouseX = 0
                    var startMouseY = 0
                    detectDragGestures(
                        onDragStart = {
                            val pos = windowState.position
                            startWindowX = pos.x.value.roundToInt()
                            startWindowY = pos.y.value.roundToInt()
                            val mouse = runCatching { MouseInfo.getPointerInfo().location }.getOrNull()
                            startMouseX = mouse?.x ?: 0
                            startMouseY = mouse?.y ?: 0
                        },
                        onDragEnd = {
                            if (!latestPrefs.locked) {
                                val pos = windowState.position
                                settings.setFloatingLyricsPosition(
                                    pos.x.value.roundToInt(),
                                    pos.y.value.roundToInt(),
                                )
                            }
                        },
                    ) { change, _ ->
                        if (latestPrefs.locked) return@detectDragGestures
                        change.consume()
                        val mouse = runCatching { MouseInfo.getPointerInfo().location }.getOrNull() ?: return@detectDragGestures
                        val size = windowState.size
                        val (nx, ny) = DesktopFloatingLyricsPolicy.dragTo(
                            startX = startWindowX,
                            startY = startWindowY,
                            pointerDeltaX = mouse.x - startMouseX,
                            pointerDeltaY = mouse.y - startMouseY,
                            locked = latestPrefs.locked,
                            windowWidth = size.width.value.roundToInt(),
                            windowHeight = size.height.value.roundToInt(),
                            screenWidth = screenW,
                            screenHeight = screenH,
                        )
                        windowState.position = WindowPosition.Absolute(nx.dp, ny.dp)
                    }
                },
        ) {
            FloatingLyricsPill(
                songTitle = song.title,
                songArtist = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                isPlaying = playbackState.isPlaying,
                durationMs = playbackState.durationMs,
                playbackPosition = viewModel.playbackPosition,
                lyrics = lyrics,
                secondaryLyrics = translatedLyrics,
                preferences = prefs,
                lyricsOffsetMs = lyricsOffsetMs,
                expanded = expanded,
                isHovered = hovered,
                onExpandedChange = { expanded = it },
                onPrevious = viewModel::previous,
                onPlayPause = viewModel::togglePlayPause,
                onNext = viewModel::next,
                onSeekTo = viewModel::seekToMs,
                onToggleLock = { settings.setFloatingLyricsLocked(!prefs.locked) },
                onRestoreApp = {
                    expanded = false
                    onRestoreMainWindow()
                },
                onClose = { dismissed = true },
            )
        }
    }
}
