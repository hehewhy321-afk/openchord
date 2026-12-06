package com.music.openchord.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.music.bitchord.data.appearance.DeckLayoutId
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.components.LocalCoverCornerRadiusDp
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import com.music.openchord.desktop.platform.DesktopAppUiHost
import com.music.openchord.desktop.platform.DesktopPlayerHost
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopThemeMode
import com.music.openchord.desktop.ui.desktopColorScheme
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.SwingUtilities
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import org.jetbrains.skia.EncodedImageFormat
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopPlayerLayoutRenderTest {

    private lateinit var tempDir: Path
    private lateinit var settings: DesktopSettingsStore
    private lateinit var engine: MpvAudioEngine

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("openchord-desktop-layout-render")
        settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        engine = MpvAudioEngine(sessionFactory = { RenderFakeMpvSession() })
        AppUi.install(DesktopAppUiHost(settings, MutableStateFlow(emptySet())))
        PlayerPlatform.install(DesktopPlayerHost(settings = settings, engine = engine))
    }

    @After
    fun tearDown() {
        engine.shutdown()
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `all 16 non-classic desktop player layouts render cleanly across compact standard and wide sizes`() {
        val nonClassicLayouts = PlayerAppearanceLayout.entries.filter { it != PlayerAppearanceLayout.CLASSIC }
        assertEquals16(nonClassicLayouts.size)

        val windowSizes = listOf(
            960 to 640,
            1280 to 800,
            1600 to 960,
        )
        val screenshotDirProp = System.getenv("OPENCHORD_SCREENSHOT_DIR")?.takeIf { it.isNotBlank() }
        val screenshotDir = screenshotDirProp?.let { File(it).apply { mkdirs() } }

        val sampleSong = Song(
            videoId = "render-1",
            title = "Digital Love",
            artist = "Daft Punk",
            thumbnailUrl = null,
            durationText = "4:58",
            artistId = "UC_daft",
            albumId = "MPREb_discovery",
            albumName = "Discovery",
        )
        val sampleQueue = listOf(
            sampleSong,
            Song("render-2", "Aerodynamic", "Daft Punk", null, durationText = "3:27", albumName = "Discovery"),
            Song("render-3", "Harder, Better, Faster, Stronger", "Daft Punk", null, durationText = "3:44", albumName = "Discovery"),
        )
        val sampleLyrics = listOf(
            LyricLine(0L, "Last night I had a dream about you"),
            LyricLine(5_000L, "In this dream I'm dancing right beside you"),
            LyricLine(10_000L, "And it looked like everyone was having fun"),
            LyricLine(15_000L, "The kind of feeling I've waited so long"),
        )
        val position = PlaybackPosition().apply {
            report(positionMs = 82_000L, isPlaying = true)
        }

        val deckSignatureThemes = mapOf(
            PlayerAppearanceLayout.CLASSIC_WALKMAN to DeckLayoutId.CLASSIC.defaultSignatureThemeId,
            PlayerAppearanceLayout.DECK_SHELL to DeckLayoutId.DECK_SHELL.defaultSignatureThemeId,
            PlayerAppearanceLayout.SOUND_MAN_III to DeckLayoutId.SOUND_MAN_III.defaultSignatureThemeId,
            PlayerAppearanceLayout.FLOPPY_DECK to DeckLayoutId.FLOPPY_DECK.defaultSignatureThemeId,
            PlayerAppearanceLayout.REEL_DECK to DeckLayoutId.REEL_DECK.defaultSignatureThemeId,
            PlayerAppearanceLayout.BOOM_BOX to DeckLayoutId.BOOM_BOX.defaultSignatureThemeId,
            PlayerAppearanceLayout.COMPACT_DECK to DeckLayoutId.COMPACT_DECK.defaultSignatureThemeId,
            PlayerAppearanceLayout.VINYL_DECK to DeckLayoutId.VINYL_DECK.defaultSignatureThemeId,
            PlayerAppearanceLayout.HIFI_RACK to DeckLayoutId.HIFI_RACK.defaultSignatureThemeId,
        )

        val captureSet = setOf(
            Triple(PlayerAppearanceLayout.TURNTABLE, 1280, 800),
            Triple(PlayerAppearanceLayout.POSTER, 1280, 800),
            Triple(PlayerAppearanceLayout.TIMELINE, 1280, 800),
            Triple(PlayerAppearanceLayout.LYRICS_STAGE, 1280, 800),
            Triple(PlayerAppearanceLayout.BEDSIDE_CLOCK, 1280, 800),
            Triple(PlayerAppearanceLayout.BEDSIDE_TILES, 1280, 800),
            Triple(PlayerAppearanceLayout.IPOD_CLASSIC, 1280, 800),
            Triple(PlayerAppearanceLayout.VINYL_DECK, 960, 640),
            Triple(PlayerAppearanceLayout.BOOM_BOX, 1600, 960),
            Triple(PlayerAppearanceLayout.FLOPPY_DECK, 1280, 800),
            Triple(PlayerAppearanceLayout.HIFI_RACK, 1280, 800),
            Triple(PlayerAppearanceLayout.REEL_DECK, 1280, 800),
            Triple(PlayerAppearanceLayout.DECK_SHELL, 1280, 800),
            Triple(PlayerAppearanceLayout.COMPACT_DECK, 1280, 800),
            Triple(PlayerAppearanceLayout.SOUND_MAN_III, 1280, 800),
            Triple(PlayerAppearanceLayout.CLASSIC_WALKMAN, 1280, 800),
        )

        var defaultDesktopFlag: Boolean? = null
        val defaultCheckScene = ImageComposeScene(width = 400, height = 800, density = Density(1f)) {
            defaultDesktopFlag = LocalIsDesktopLayout.current
        }
        try {
            defaultCheckScene.render(nanoTime = 1_000_000L)
            assertFalse("LocalIsDesktopLayout must default to false for Android safety", defaultDesktopFlag ?: true)
        } finally {
            defaultCheckScene.close()
        }

        val testLifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this).apply {
                currentState = Lifecycle.State.RESUMED
            }
            override val lifecycle: Lifecycle get() = registry
        }

        for (layout in nonClassicLayouts) {
            settings.setDeckLayout(layout)
            deckSignatureThemes[layout]?.let { settings.setDeckThemeId(it) }
            for ((w, h) in windowSizes) {
                var renderError: Throwable? = null
                SwingUtilities.invokeAndWait {
                    val scene = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                        MaterialTheme(colorScheme = desktopColorScheme(DesktopThemeMode.DARK)) {
                            CompositionLocalProvider(
                                LocalLifecycleOwner provides testLifecycleOwner,
                                LocalIsDesktopLayout provides true,
                                LocalCoverCornerRadiusDp provides 12f,
                            ) {
                                NowPlayingScreen(
                                    song = sampleSong,
                                    isPlaying = true,
                                    isLoading = false,
                                    position = position,
                                    durationMs = 298_000L,
                                    audioVersionSwitching = false,
                                    qualityUpgraded = false,
                                    queue = sampleQueue,
                                    queueIndex = 0,
                                    hasPrevious = false,
                                    hasNext = true,
                                    repeatMode = 0,
                                    shuffleEnabled = false,
                                    autoplayEnabled = true,
                                    signedIn = true,
                                    accountName = "Desktop User",
                                    likeStatus = LikeStatus.LIKE,
                                    onToggleLike = {},
                                    onPlayPause = {},
                                    onNext = {},
                                    onPrevious = {},
                                    previousRestarts = { true },
                                    currentPlaybackSong = { sampleSong },
                                    onBlockedControl = {},
                                    onSeek = {},
                                    onSeekFraction = {},
                                    onToggleShuffle = {},
                                    onCycleRepeat = {},
                                    onToggleAutoplay = {},
                                    onJumpTo = {},
                                    onRemoveFromQueue = {},
                                    onMoveInQueue = { _, _ -> },
                                    onClearQueue = {},
                                    onOpenMenu = {},
                                    onOpenAlbum = {},
                                    onOpenArtist = { _, _ -> },
                                    onOpenPlaybackSource = {},
                                    onListenTogether = {},
                                    lyrics = sampleLyrics,
                                    lyricsSource = null,
                                    lyricsProviderStates = emptyMap(),
                                    onSelectLyricsProvider = {},
                                    lyricsUnavailable = false,
                                    lyricsOffsetOpen = false,
                                    onDismissLyricsOffset = {},
                                    windowWidth = w.dp,
                                    windowHeight = h.dp,
                                    menuOpen = { false },
                                    onRequestCollapse = {},
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    try {
                        scene.render(nanoTime = 1_000_000L)
                        val image = scene.render(nanoTime = 32_000_000L)
                        assertTrue("Expected ${w}x$h image for $layout", image.width == w && image.height == h)
                        val pngBytes = image.encodeToData(EncodedImageFormat.PNG)?.bytes
                        assertTrue("Expected encoded PNG bytes for $layout at ${w}x$h", pngBytes != null && pngBytes.size > 1000)
                        if (screenshotDir != null && Triple(layout, w, h) in captureSet) {
                            val outFile = File(screenshotDir, "desktop_layout_${layout.wireName}_${w}x$h.png")
                            outFile.writeBytes(pngBytes!!)
                        }
                    } catch (t: Throwable) {
                        renderError = t
                    } finally {
                        scene.close()
                    }
                }
                renderError?.let { throw it }
            }
        }
    }

    private fun assertEquals16(count: Int) {
        assertTrue("Expected 16 non-classic player layouts, got $count", count == 16)
    }

    private class RenderFakeMpvSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(extraBufferCapacity = 16)
        override val events = _events.asSharedFlow()
        override suspend fun sendCommand(vararg args: JsonElement): JsonElement = JsonNull
        override suspend fun observeProperty(id: Int, name: String) = Unit
        override fun close() = Unit
    }
}
