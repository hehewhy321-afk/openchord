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
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.player.PlayerBack
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.auth.DesktopAuthStore
import com.music.openchord.desktop.auth.JavaFxRuntime
import com.music.openchord.desktop.os.DesktopInstanceLock
import com.music.openchord.desktop.os.OpenChordTray
import com.music.openchord.desktop.os.PlatformMediaKeysBridge
import com.music.openchord.desktop.os.TrayController
import com.music.openchord.desktop.platform.DesktopAppUiHost
import com.music.openchord.desktop.platform.DesktopDownloadsManager
import com.music.openchord.desktop.platform.DesktopImageLoader
import com.music.openchord.desktop.platform.DesktopLikesStore
import com.music.openchord.desktop.platform.DesktopListeningStats
import com.music.openchord.desktop.platform.DesktopLocalPlaylistStore
import com.music.openchord.desktop.platform.DesktopPaths
import com.music.openchord.desktop.platform.DesktopPlayerHost
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopStreamHooks
import com.music.openchord.desktop.platform.DesktopThemeMode
import com.music.openchord.desktop.ui.DesktopFloatingLyricsWindow
import com.music.openchord.desktop.ui.DesktopShell
import com.music.openchord.desktop.DesktopTab
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private interface DwmapiBridge : Library {
    fun DwmSetWindowAttribute(
        hwnd: WinDef.HWND,
        dwAttribute: Int,
        pvAttribute: IntByReference,
        cbAttribute: Int,
    ): Int
}

private val cachedDwmapi: DwmapiBridge? by lazy {
    if (!System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)) null
    else runCatching { Native.load("dwmapi", DwmapiBridge::class.java) }.getOrNull()
}

private fun applyWindowsDarkTitleBar(window: java.awt.Window, isDark: Boolean) {
    val dwmapi = cachedDwmapi ?: return
    if (!window.isDisplayable) return
    runCatching {
        val ptr = Native.getComponentPointer(window) ?: return
        val hwnd = WinDef.HWND(ptr)
        val flag = IntByReference(if (isDark) 1 else 0)
        // Win 11 / Win 10 20H1+ uses attribute 20; older Win 10 builds use attribute 19.
        val hr = dwmapi.DwmSetWindowAttribute(hwnd, 20, flag, 4)
        if (hr != 0) {
            dwmapi.DwmSetWindowAttribute(hwnd, 19, flag, 4)
        }
    }
}

private fun appendCrashLog(dataDir: Path, threadName: String, error: Throwable) {
    runCatching {
        val logFile = dataDir.resolve("crash.log")
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        val entry = "=== ${Instant.now()} [$threadName] ===\n$sw\n"
        Files.writeString(
            logFile,
            entry,
            StandardOpenOption.CREATE,
            StandardOpenOption.APPEND,
        )
    }
}

fun main() {
    System.setProperty("sun.awt.noerasebackground", "true")
    val dirs = DesktopPaths.current().ensureCreated()
    val instanceLock = DesktopInstanceLock.tryAcquire(dirs.dataDir)
        ?: return

    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        appendCrashLog(dirs.dataDir, thread.name, throwable)
        previousHandler?.uncaughtException(thread, throwable)
    }

    val settings = DesktopSettingsStore(dirs.settingsFile())
    DesktopImageLoader.install(cacheDir = dirs.cacheDir)
    LyricsTranslation.cacheDir = dirs.cacheDir.toFile()
    com.music.bitchord.playback.smart.ManualMixStore.attachFile(dirs.dataDir.resolve("manual_mixes.json").toFile())

    val authStore = DesktopAuthStore(dirs.configDir.resolve("auth.json"), deferLoad = true)
    val likesStore = DesktopLikesStore(
        file = dirs.dataDir.resolve("likes.json"),
        seedLikeStateOnInit = false,
        deferLoad = true,
    )
    val downloadsDir = dirs.dataDir.resolve("downloads")
    val downloadsManager = DesktopDownloadsManager(
        downloadsDir = downloadsDir,
        indexFile = downloadsDir.resolve("index.json"),
        deferLoad = true,
    )
    val listeningStats = DesktopListeningStats(dirs.dataDir.resolve("listening"), deferLoad = true)
    val localPlaylistStore = DesktopLocalPlaylistStore(
        file = dirs.dataDir.resolve("local_playlists.json"),
        deferLoad = true,
    )

    val engine = MpvAudioEngine(
        dataDir = dirs.dataDir,
        overridePath = { settings.mpvPathOverride.value },
    )
    val viewModel = DesktopViewModel(
        settings = settings,
        engine = engine,
        autoLoadHome = false,
        authStore = authStore,
        sourceManager = com.music.openchord.desktop.platform.DesktopSourceRuntime.attach(settings, deferLoad = true),
        likesStore = likesStore,
        downloadsManager = downloadsManager,
        listeningStats = listeningStats,
        localPlaylistStore = localPlaylistStore,
        checkUpdatesOnStartup = false,
        deferredStartupDelayMs = 150L,
        mediaKeysBridgeFactory = PlatformMediaKeysBridge::create,
        enableConnectDiscovery = true,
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
            partyReactions = viewModel.listenTogetherClient.reactions,
            onSendPartyReaction = viewModel::sendPartyReaction,
            onTogglePartyQueueVote = viewModel::togglePartyQueueVote,
            onPublishPartyKaraokeSync = viewModel::publishPartyKaraokeSync,
            videoModeEnabled = viewModel.videoModeEnabled,
            videoController = viewModel.videoController,
            onSelectVersion = { wantVideo ->
                val current = viewModel.currentSong.value
                if (current != null) {
                    if (current.isVideo != wantVideo) {
                        viewModel.toggleAudioVideoVersion(current)
                    } else if (wantVideo != viewModel.videoModeEnabled.value) {
                        viewModel.toggleVideoMode()
                    }
                }
            },
            onOpenEqualizer = {
                viewModel.collapsePlayer()
                viewModel.clearDetail()
                viewModel.selectTab(DesktopTab.SETTINGS)
            },
            versionSwitchPending = viewModel.versionSwitchPending,
            versionSwitchTargetVideo = viewModel.versionSwitchTargetVideo,
            downloadedIds = downloadsManager.downloadedIds,
            downloadProgress = downloadsManager.activeProgress,
            onToggleDownload = { song ->
                when {
                    song.localPath != null || song.videoId.startsWith("local:") -> Unit
                    downloadsManager.activeProgress.value[song.videoId] != null -> viewModel.cancelDownload(song.videoId)
                    song.videoId in downloadsManager.downloadedIds.value -> viewModel.removeDownload(song.videoId)
                    else -> viewModel.downloadSong(song)
                }
            },
        ),
    )

    application {
        val windowState = rememberWindowState(width = 1180.dp, height = 780.dp)
        val windowIcon = remember { DesktopAppIcon.windowPainter() }
        val searchFocusRequester = remember { FocusRequester() }
        var searchFocusRequestCount by remember { mutableIntStateOf(0) }
        var isTextInputFocused by remember { mutableStateOf(false) }
        var windowVisible by remember { mutableStateOf(true) }
        var trayReady by remember { mutableStateOf(false) }
        var mainAwtWindow by remember { mutableStateOf<java.awt.Window?>(null) }
        val shutdownStarted = remember { AtomicBoolean(false) }

        val restoreAndFocusWindow = {
            windowVisible = true
            windowState.isMinimized = false
            SwingUtilities.invokeLater {
                mainAwtWindow?.let { win ->
                    (win as? java.awt.Frame)?.let { frame ->
                        if ((frame.extendedState and java.awt.Frame.ICONIFIED) != 0) {
                            frame.extendedState = frame.extendedState and java.awt.Frame.ICONIFIED.inv()
                        }
                    }
                    if (!win.isVisible) {
                        win.isVisible = true
                    }
                    win.toFront()
                    win.requestFocus()
                }
            }
        }

        LaunchedEffect(Unit) {
            instanceLock.setFocusHandler {
                SwingUtilities.invokeLater {
                    restoreAndFocusWindow()
                }
            }
            launch(Dispatchers.IO) {
                authStore.hydrate()
                DesktopStreamHooks.install(dirs = dirs, settings = settings)
                authStore.applyToInnertube()
                runCatching { Innertube.ensureSessionScope() }
                viewModel.loadHome()
                likesStore.hydrate(seedLikeState = true)
                downloadsManager.hydrate()
                listeningStats.hydrate()
                localPlaylistStore.hydrate()
                viewModel.runPostFrameAccountRefreshAndScan(checkUpdates = true)
            }
            launch(Dispatchers.IO) {
                TrayController.createTrayIconPainter()
                withContext(Dispatchers.Main) {
                    trayReady = true
                }
            }
        }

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
            val active = windowVisible && !windowState.isMinimized
            desktopLifecycleOwner.registry.currentState =
                if (active) Lifecycle.State.RESUMED else Lifecycle.State.STARTED
            if (active) {
                viewModel.onWindowForegrounded()
            }
        }
        val performShutdown = {
            if (shutdownStarted.compareAndSet(false, true)) {
                runCatching { instanceLock.close() }
                runCatching { viewModel.close() }
                runCatching { engine.shutdown() }
                JavaFxRuntime.shutdownIfStarted()
            }
        }
        DisposableEffect(Unit) {
            onDispose {
                desktopLifecycleOwner.registry.currentState = Lifecycle.State.DESTROYED
                performShutdown()
            }
        }

        val shutdownAndExit = {
            windowVisible = false
            val worker = thread(isDaemon = true, name = "openchord-shutdown") {
                performShutdown()
            }
            runCatching { worker.join(2_000L) }
            thread(isDaemon = true, name = "openchord-exit-failsafe") {
                runCatching { Thread.sleep(2_500L) }
                exitProcess(0)
            }
            exitApplication()
        }

        if (trayReady) {
            OpenChordTray(
                isPlaying = playbackState.isPlaying,
                currentTrackTitle = currentSong?.title,
                onPlayPause = viewModel::togglePlayPause,
                onNext = viewModel::next,
                onPrevious = viewModel::previous,
                onShowWindow = restoreAndFocusWindow,
                onQuit = shutdownAndExit,
            )
        }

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
            LaunchedEffect(window, windowVisible, useDarkTitleBar, minimalPlayerMode) {
                mainAwtWindow = window
                window.minimumSize = java.awt.Dimension(820, 560)
                if (windowVisible) {
                    applyWindowsDarkTitleBar(window, isDark = useDarkTitleBar)
                }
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

        DesktopFloatingLyricsWindow(
            viewModel = viewModel,
            mainWindowVisible = windowVisible,
            mainWindowMinimized = windowState.isMinimized,
            onRestoreMainWindow = restoreAndFocusWindow,
        )
    }
}
