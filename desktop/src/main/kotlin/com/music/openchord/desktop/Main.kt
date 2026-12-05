package com.music.openchord.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.player.PlayerBack
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.auth.DesktopAuthStore
import com.music.openchord.desktop.os.OpenChordTray
import com.music.openchord.desktop.os.PlatformMediaKeysBridge
import com.music.openchord.desktop.os.TrayController
import com.music.openchord.desktop.platform.DesktopAppUiHost
import com.music.openchord.desktop.platform.DesktopDownloadsManager
import com.music.openchord.desktop.platform.DesktopImageLoader
import com.music.openchord.desktop.platform.DesktopLikesStore
import com.music.openchord.desktop.platform.DesktopListeningStats
import com.music.openchord.desktop.platform.DesktopPaths
import com.music.openchord.desktop.platform.DesktopPlayerHost
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopStreamHooks
import com.music.openchord.desktop.platform.DesktopThemeMode
import com.music.openchord.desktop.ui.DesktopShell
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference

private interface DwmapiBridge : Library {
    fun DwmSetWindowAttribute(
        hwnd: WinDef.HWND,
        dwAttribute: Int,
        pvAttribute: IntByReference,
        cbAttribute: Int,
    ): Int
}

private fun applyWindowsDarkTitleBar(window: java.awt.Window, isDark: Boolean) {
    if (!System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)) return
    runCatching {
        val ptr = Native.getComponentPointer(window) ?: return
        val hwnd = WinDef.HWND(ptr)
        val dwmapi = Native.load("dwmapi", DwmapiBridge::class.java)
        val flag = IntByReference(if (isDark) 1 else 0)
        // Win 11 / Win 10 20H1+ uses attribute 20; older Win 10 builds use attribute 19.
        val hr = dwmapi.DwmSetWindowAttribute(hwnd, 20, flag, 4)
        if (hr != 0) {
            dwmapi.DwmSetWindowAttribute(hwnd, 19, flag, 4)
        }
    }
}

fun main() {
    System.setProperty("sun.awt.noerasebackground", "true")
    val dirs = DesktopPaths.current().ensureCreated()
    val settings = DesktopSettingsStore(dirs.settingsFile())
    val authStore = DesktopAuthStore(dirs.configDir.resolve("auth.json"))
    authStore.applyToInnertube()
    DesktopStreamHooks.install(dirs = dirs, settings = settings)
    DesktopImageLoader.install(cacheDir = dirs.cacheDir)
    LyricsTranslation.cacheDir = dirs.cacheDir.toFile()

    val likesStore = DesktopLikesStore(dirs.dataDir.resolve("likes.json"))
    val downloadsDir = dirs.dataDir.resolve("downloads")
    val downloadsManager = DesktopDownloadsManager(
        downloadsDir = downloadsDir,
        indexFile = downloadsDir.resolve("index.json"),
    )
    val listeningStats = DesktopListeningStats(dirs.dataDir.resolve("listening"))
    val mediaKeysBridge = PlatformMediaKeysBridge.create()

    val engine = MpvAudioEngine(
        dataDir = dirs.dataDir,
        overridePath = { settings.mpvPathOverride.value },
    )
    val viewModel = DesktopViewModel(
        settings = settings,
        engine = engine,
        authStore = authStore,
        likesStore = likesStore,
        downloadsManager = downloadsManager,
        listeningStats = listeningStats,
        mediaKeysBridge = mediaKeysBridge,
    )

    AppUi.install(
        DesktopAppUiHost(
            settings = settings,
            downloadedIdsFlow = downloadsManager.downloadedIds,
        ),
    )
    PlayerPlatform.install(
        DesktopPlayerHost(
            settings = settings,
            engine = engine,
            onBannerMessage = viewModel::showMessage,
            party = viewModel.party,
            videoModeEnabled = viewModel.videoModeEnabled,
            videoController = viewModel.videoController,
        ),
    )

    application {
        val windowState = rememberWindowState(width = 1180.dp, height = 780.dp)
        val windowIcon = remember { DesktopAppIcon.windowPainter() }
        val searchFocusRequester = remember { FocusRequester() }
        var searchFocusRequestCount by remember { mutableIntStateOf(0) }
        var isTextInputFocused by remember { mutableStateOf(false) }
        var windowVisible by remember { mutableStateOf(true) }

        val minimizeToTray by settings.minimizeToTray.collectAsState()
        val minimalPlayerMode by settings.minimalPlayerMode.collectAsState()
        val themeMode by settings.themeMode.collectAsState()
        val systemDark = isSystemInDarkTheme()
        val useDarkTitleBar = when (themeMode) {
            DesktopThemeMode.DARK -> true
            DesktopThemeMode.LIGHT -> false
            DesktopThemeMode.SYSTEM -> systemDark
        }
        var preMinimalPlacement by remember { mutableStateOf(WindowPlacement.Floating) }
        LaunchedEffect(minimalPlayerMode) {
            if (minimalPlayerMode) {
                if (windowState.placement != WindowPlacement.Fullscreen) {
                    preMinimalPlacement = windowState.placement
                    windowState.placement = WindowPlacement.Fullscreen
                }
            } else if (windowState.placement == WindowPlacement.Fullscreen) {
                windowState.placement = preMinimalPlacement
            }
        }
        val playbackState by viewModel.playbackState.collectAsState()
        val currentSong by viewModel.currentSong.collectAsState()

        val desktopLifecycleOwner = remember {
            object : LifecycleOwner {
                val registry = LifecycleRegistry(this).apply {
                    currentState = Lifecycle.State.CREATED
                }
                override val lifecycle: Lifecycle get() = registry
            }
        }
        LaunchedEffect(windowVisible, windowState.isMinimized) {
            desktopLifecycleOwner.registry.currentState =
                if (windowVisible && !windowState.isMinimized) Lifecycle.State.RESUMED else Lifecycle.State.STARTED
        }
        DisposableEffect(Unit) {
            onDispose {
                desktopLifecycleOwner.registry.currentState = Lifecycle.State.DESTROYED
                viewModel.close()
                engine.shutdown()
            }
        }

        val shutdownAndExit = {
            viewModel.close()
            engine.shutdown()
            exitApplication()
        }

        OpenChordTray(
            isPlaying = playbackState.isPlaying,
            currentTrackTitle = currentSong?.title,
            onPlayPause = viewModel::togglePlayPause,
            onNext = viewModel::next,
            onPrevious = viewModel::previous,
            onShowWindow = {
                windowVisible = true
                windowState.isMinimized = false
            },
            onQuit = shutdownAndExit,
        )

        Window(
            visible = windowVisible,
            onCloseRequest = {
                if (minimizeToTray && TrayController.isSupported()) {
                    windowVisible = false
                } else {
                    shutdownAndExit()
                }
            },
            state = windowState,
            title = DesktopAppInfo.APP_NAME,
            icon = windowIcon,
            onPreviewKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when {
                        event.key == Key.Escape -> {
                            when {
                                PlayerBack.dispatch() -> true
                                viewModel.listenTogetherDialogOpen.value -> {
                                    viewModel.closeListenTogether()
                                    true
                                }
                                viewModel.appearanceOpen.value -> {
                                    viewModel.closeAppearance()
                                    true
                                }
                                viewModel.signInOpen.value -> {
                                    viewModel.closeSignIn()
                                    true
                                }
                                settings.minimalPlayerMode.value -> {
                                    settings.setMinimalPlayerMode(false)
                                    true
                                }
                                viewModel.playerExpanded.value -> {
                                    viewModel.collapsePlayer()
                                    true
                                }
                                else -> viewModel.popDetail()
                            }
                        }
                        event.key == Key.F11 ||
                            ((event.isCtrlPressed || event.isMetaPressed) &&
                                event.isShiftPressed &&
                                event.key == Key.M) -> {
                            settings.setMinimalPlayerMode(!settings.minimalPlayerMode.value)
                            true
                        }
                        (event.isCtrlPressed || event.isMetaPressed) &&
                            (event.key == Key.K || event.key == Key.F) -> {
                            viewModel.collapsePlayer()
                            viewModel.clearDetail()
                            viewModel.selectTab(DesktopTab.HOME)
                            searchFocusRequestCount += 1
                            true
                        }
                        event.key == Key.Spacebar &&
                            !isTextInputFocused &&
                            !event.isCtrlPressed &&
                            !event.isMetaPressed &&
                            !event.isAltPressed -> {
                            viewModel.togglePlayPause()
                            true
                        }
                        else -> false
                    }
                }
            },
        ) {
            LaunchedEffect(window, useDarkTitleBar, minimalPlayerMode) {
                window.minimumSize = java.awt.Dimension(820, 560)
                applyWindowsDarkTitleBar(window, isDark = useDarkTitleBar)
            }
            CompositionLocalProvider(LocalLifecycleOwner provides desktopLifecycleOwner) {
                val focusManager = LocalFocusManager.current
                DesktopShell(
                    viewModel = viewModel,
                    searchFocusRequester = searchFocusRequester,
                    searchFocusRequestCount = searchFocusRequestCount,
                    onTextInputFocusChanged = { focused ->
                        isTextInputFocused = focused
                        if (!focused && viewModel.activeTab.value == DesktopTab.HOME) {
                            focusManager.clearFocus(force = true)
                        }
                    },
                )
            }
        }
    }
}
