package com.music.openchord.desktop

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.appearance.LyricsWordAnimation
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import com.music.openchord.desktop.auth.DesktopAccountSession
import com.music.openchord.desktop.auth.DesktopAuthStore
import com.music.openchord.desktop.media.DesktopLyricsController
import com.music.openchord.desktop.media.LyricsFetchOutcome
import com.music.openchord.desktop.platform.DesktopLyricsPreset
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.ui.filterVisibleHomeState
import com.music.openchord.desktop.ui.mapDesktopLyricsPresetToWordAnimation
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopNavigationAndPlayerTest {

    private lateinit var tempDir: Path
    private lateinit var settings: DesktopSettingsStore

    @Before
    fun setUp() {
        LikeState.clear()
        Innertube.selectChannel(null, null, null)
        Innertube.cookie = null
        tempDir = Files.createTempDirectory("openchord-nav-player-test")
        settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
    }

    @After
    fun tearDown() {
        LikeState.clear()
        Innertube.selectChannel(null, null, null)
        Innertube.cookie = null
        tempDir.toFile().deleteRecursively()
    }

    @Test(timeout = 15_000L)
    fun `detail back-stack supports Album Playlist Mix and Artist with loadMore and pop`(): Unit = runBlocking {
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val albumSong1 = Song("alb-1", "Intro", "Daft Punk", null)
        val albumSong2 = Song("alb-2", "Aerodynamic", "Daft Punk", null)
        val artistSong1 = Song("art-1", "One More Time", "Daft Punk", null)

        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            fetchBrowseSongs = { browseId ->
                when (browseId) {
                    "MPREb_discovery" -> Result.success(
                        YtMusicRepository.SongPage(
                            songs = listOf(albumSong1),
                            continuation = "alb-next",
                            header = InnertubeParser.BrowseHeader(
                                title = "Discovery",
                                subtitle = "Album · Daft Punk · 2001",
                                thumbnailUrl = "https://img/discovery.jpg",
                            ),
                        ),
                    )
                    "VLPL_mix" -> Result.success(
                        YtMusicRepository.SongPage(
                            songs = listOf(Song("mix-1", "Mix Track", "Artist", null)),
                            continuation = null,
                        ),
                    )
                    else -> Result.failure(IllegalArgumentException("Unknown browseId $browseId"))
                }
            },
            fetchMoreSongs = { token ->
                assertEquals("alb-next", token)
                Result.success(
                    YtMusicRepository.SongPage(
                        songs = listOf(albumSong2),
                        continuation = null,
                    ),
                )
            },
            fetchArtistPage = { browseId ->
                assertEquals("UC_daft", browseId)
                Result.success(
                    ArtistPage(
                        songs = listOf(artistSong1),
                        moreSongsBrowseId = null,
                        sections = listOf(
                            HomeShelf(
                                title = "Albums",
                                items = listOf(ShelfItem("Discovery", "2001", null, null, "MPREb_discovery")),
                            ),
                        ),
                        thumbnailUrl = "https://img/daft.jpg",
                        name = "Daft Punk",
                        subscriberCountText = "5M subscribers",
                    ),
                )
            },
            autoLoadHome = false,
        )
        try {
            assertTrue(vm.detailStack.value.isEmpty())

            vm.openBrowse("MPREb_discovery", "Discovery", "Daft Punk", null, BrowseType.ALBUM)
            withTimeout(5_000) {
                vm.detailStack.first { it.lastOrNull()?.songs is UiState.Success }
            }
            val albumPage = vm.detailStack.value.last()
            assertEquals(BrowseType.ALBUM, albumPage.type)
            assertEquals("Album · Daft Punk · 2001", albumPage.subtitle)
            assertEquals("https://img/discovery.jpg", albumPage.thumbnailUrl)
            assertEquals(listOf("alb-1"), (albumPage.songs as UiState.Success).data.map { it.videoId })
            assertEquals("https://img/discovery.jpg", albumPage.songs.data.first().thumbnailUrl)
            assertEquals("alb-next", albumPage.continuation)

            vm.loadMoreDetail()
            withTimeout(5_000) {
                vm.detailStack.first { stack ->
                    val songs = (stack.lastOrNull()?.songs as? UiState.Success)?.data
                    songs?.size == 2
                }
            }
            assertEquals(
                listOf("alb-1", "alb-2"),
                (vm.detailStack.value.last().songs as UiState.Success).data.map { it.videoId },
            )
            assertNull(vm.detailStack.value.last().continuation)

            vm.openBrowse("UC_daft", "Daft Punk", null, null, BrowseType.ARTIST)
            withTimeout(5_000) {
                vm.detailStack.first { it.size == 2 && it.last().songs is UiState.Success }
            }
            val artistPage = vm.detailStack.value.last()
            assertEquals(BrowseType.ARTIST, artistPage.type)
            assertEquals(1, artistPage.sections.size)

            vm.openBrowse("VLPL_mix", "My Supermix", "Mix", null, BrowseType.PLAYLIST)
            withTimeout(5_000) {
                vm.detailStack.first { it.size == 3 && it.last().songs is UiState.Success }
            }

            assertTrue(vm.popDetail())
            assertEquals("UC_daft", vm.detailStack.value.last().browseId)
            assertTrue(vm.popDetail())
            assertEquals("MPREb_discovery", vm.detailStack.value.last().browseId)
            assertTrue(vm.popDetail())
            assertTrue(vm.detailStack.value.isEmpty())
            assertFalse(vm.popDetail())
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `tab switching loads EXPLORE MIXES LIBRARY and LOCAL folders cleanly`(): Unit = runBlocking {
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val authStore = DesktopAuthStore(tempDir.resolve("auth.json"))
        authStore.saveAndActivate(
            DesktopAccountSession(
                accountId = "acc-1",
                name = "Test User",
                cookie = "SID=a; SAPISID=b",
            ),
        )
        val localDir = Files.createDirectories(tempDir.resolve("music"))
        Files.writeString(localDir.resolve("Boards of Canada - Roygbiv.flac"), "audio")

        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            authStore = authStore,
            fetchExplore = {
                Result.success(
                    listOf(
                        MoodGenreSection(
                            title = "Moods & moments",
                            items = listOf(MoodGenre("Chill", "FEmusic_mood_chill", "params_chill")),
                        ),
                    ),
                )
            },
            fetchMixes = {
                Result.success(
                    listOf(
                        KeyedMix(
                            item = ShelfItem("My Supermix", "For you", null, null, "VL_supermix"),
                            englishTitle = "My Supermix",
                        ),
                    ),
                )
            },
            fetchLibrary = {
                Result.success(
                    LibraryPage(
                        likedSongs = listOf(Song("lk-1", "Liked Track", "Artist", null)),
                        librarySongs = emptyList(),
                        shelves = listOf(
                            HomeShelf("Playlists", listOf(ShelfItem("Roadtrip", "10 songs", null, null, "VL_road"))),
                        ),
                    ),
                )
            },
            fetchLibraryPlaylists = {
                Result.success(listOf(ShelfItem("Roadtrip", "10 songs", null, null, "VL_road")))
            },
            fetchAccount = {
                Result.success(Account("Test User", "test@example.com", null))
            },
            autoLoadHome = false,
        )
        try {
            vm.selectTab(DesktopTab.EXPLORE)
            assertEquals(DesktopTab.EXPLORE, vm.activeTab.value)
            withTimeout(5_000) {
                vm.exploreState.first { it is UiState.Success }
            }
            assertEquals("Chill", (vm.exploreState.value as UiState.Success).data.first().items.first().title)

            vm.selectTab(DesktopTab.MIXES)
            assertEquals(DesktopTab.MIXES, vm.activeTab.value)
            withTimeout(5_000) {
                vm.mixesState.first { it is UiState.Success }
            }
            assertEquals("My Supermix", (vm.mixesState.value as UiState.Success).data.first().item.title)

            vm.selectTab(DesktopTab.LIBRARY)
            assertEquals(DesktopTab.LIBRARY, vm.activeTab.value)
            withTimeout(5_000) {
                vm.libraryState.first { it is UiState.Success }
            }
            assertEquals("Roadtrip", (vm.libraryState.value as UiState.Success).data.shelves.first().items.first().title)

            vm.selectTab(DesktopTab.LOCAL)
            assertEquals(DesktopTab.LOCAL, vm.activeTab.value)
            vm.addLocalFolder(localDir.toString())
            withTimeout(5_000) {
                vm.localSongs.first { it.size == 1 }
            }
            val scanned = vm.localSongs.value.single()
            assertEquals("Boards of Canada", scanned.artist)
            assertEquals("Roygbiv", scanned.title)

            val reloadedSettings = DesktopSettingsStore(tempDir.resolve("settings.json"))
            assertEquals(listOf(localDir.toString()), reloadedSettings.localFolders.value)

            vm.removeLocalFolder(localDir.toString())
            withTimeout(5_000) {
                vm.localSongs.first { it.isEmpty() }
            }
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `player expansion dialogs queue edits and lyrics controller integrate cleanly`(): Unit = runBlocking {
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })
        val tracks = listOf(
            Song("q1", "First", "Artist", null),
            Song("q2", "Second", "Artist", null),
            Song("q3", "Third", "Artist", null),
        )
        val lyricsController = DesktopLyricsController(
            settings = settings,
            fetchFromProviders = { req ->
                req.onSourceStarted(LyricsSource.LRCLIB)
                val res = LyricsRepository.Result(
                    source = LyricsSource.LRCLIB,
                    lines = listOf(LyricLine(0L, "Lyrics for ${req.song.title}")),
                )
                req.onSourceResult(LyricsSource.LRCLIB, res)
                LyricsFetchOutcome(
                    selected = res,
                    providerResults = mapOf(
                        LyricsSource.LRCLIB to res,
                        LyricsSource.GENIUS to LyricsRepository.Result(
                            source = LyricsSource.GENIUS,
                            lines = listOf(LyricLine(0L, "Genius ${req.song.title}")),
                        ),
                    ),
                )
            },
        )
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            lyricsController = lyricsController,
            resolveStream = { song -> ResolvedStream("https://stream.example/${song.videoId}") },
            autoLoadHome = false,
        )
        try {
            // Cannot expand player when nothing is playing
            vm.expandPlayer()
            assertFalse(vm.playerExpanded.value)

            vm.openSignIn()
            assertTrue(vm.signInOpen.value)
            vm.closeSignIn()
            assertFalse(vm.signInOpen.value)

            vm.openAppearance()
            assertTrue(vm.appearanceOpen.value)
            vm.closeAppearance()
            assertFalse(vm.appearanceOpen.value)

            vm.playQueue(tracks, startIndex = 0)
            withTimeout(5_000) {
                vm.lyrics.first { it?.firstOrNull()?.text == "Lyrics for First" }
            }

            vm.expandPlayer()
            assertTrue(vm.playerExpanded.value)
            vm.collapsePlayer()
            assertFalse(vm.playerExpanded.value)

            vm.selectLyricsProvider(LyricsSource.GENIUS)
            withTimeout(5_000) {
                vm.lyrics.first { it?.firstOrNull()?.text == "Genius First" }
            }

            // Move item 2 ("q3") to index 0 while index 0 ("q1") is playing -> currentIndex becomes 1
            vm.moveQueueItem(2, 0)
            assertEquals(listOf("q3", "q1", "q2"), vm.queue.value.map { it.videoId })
            assertEquals(1, vm.currentIndex.value)
            assertEquals("q1", vm.currentSong.value?.videoId)

            // Jump to index 2 ("q2")
            vm.jumpToQueueIndex(2)
            assertEquals(2, vm.currentIndex.value)
            assertEquals("q2", vm.currentSong.value?.videoId)
            withTimeout(5_000) {
                vm.lyrics.first { it?.firstOrNull()?.text == "Lyrics for Second" }
            }

            // Remove non-current item 0 ("q3") -> currentIndex shifts to 1
            vm.removeQueueItem(0)
            assertEquals(listOf("q1", "q2"), vm.queue.value.map { it.videoId })
            assertEquals(1, vm.currentIndex.value)
            assertEquals("q2", vm.currentSong.value?.videoId)

            // Remove current item 1 ("q2") -> shifts back to "q1" at index 0
            vm.removeQueueItem(1)
            assertEquals(listOf("q1"), vm.queue.value.map { it.videoId })
            assertEquals(0, vm.currentIndex.value)
            assertEquals("q1", vm.currentSong.value?.videoId)

            vm.expandPlayer()
            assertTrue(vm.playerExpanded.value)
            vm.clearQueue()
            assertTrue(vm.queue.value.isEmpty())
            assertEquals(-1, vm.currentIndex.value)
            assertNull(vm.currentSong.value)
            assertFalse(vm.playerExpanded.value)
            assertNull(vm.lyrics.value)
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `signed-in reload updates account Mixes Library and Home feeds and signOut clears session`(): Unit = runBlocking {
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val authStore = DesktopAuthStore(tempDir.resolve("auth.json"))
        var homeLoads = 0
        var mixesLoads = 0
        var libraryLoads = 0

        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            authStore = authStore,
            fetchHome = {
                homeLoads += 1
                val title = if (Innertube.cookie != null) "Personalized Home" else "Guest Home"
                Result.success(HomeFeed(listOf(HomeShelf(title, listOf(ShelfItem("Track", "Art", null, "v1", null)))), null))
            },
            fetchMixes = {
                mixesLoads += 1
                Result.success(listOf(KeyedMix(ShelfItem("Discover Mix", "For you", null, null, "VL_disc"), "Discover Mix")))
            },
            fetchLibrary = {
                libraryLoads += 1
                Result.success(LibraryPage(emptyList(), emptyList(), listOf(HomeShelf("Albums", emptyList()))))
            },
            fetchLibraryPlaylists = {
                Result.success(listOf(ShelfItem("Saved PL", "5 tracks", null, null, "VL_saved")))
            },
            fetchAccount = {
                Result.success(Account("Alice", "alice@example.com", "https://img/alice.jpg"))
            },
            ensureSessionScope = {},
            fetchHomeRecents = { Result.success(null) },
            fetchHomeSupplement = { Result.success(emptyList()) },
            buildTopPicksFn = { _, _ -> emptyList() },
            autoLoadHome = false,
        )
        try {
            assertFalse(vm.signedIn.value)
            vm.openSignIn()
            vm.completeSignIn("SID=abc; SAPISID=secret123")

            withTimeout(5_000) {
                vm.account.first { it?.name == "Alice" }
                vm.homeState.first { (it as? UiState.Success)?.data?.firstOrNull()?.title == "Personalized Home" }
                vm.mixesState.first { it is UiState.Success }
                vm.libraryState.first { it is UiState.Success }
                vm.libraryPlaylists.first { it.size == 1 }
            }
            assertFalse(vm.signInOpen.value)
            assertTrue(vm.signedIn.value)
            assertEquals("SID=abc; SAPISID=secret123", Innertube.cookie)
            assertTrue(homeLoads >= 1)
            assertTrue(mixesLoads >= 1)
            assertTrue(libraryLoads >= 1)
            assertEquals(1, vm.libraryPlaylists.value.size)

            vm.signOut()
            assertFalse(vm.signedIn.value)
            assertNull(vm.account.value)
            assertNull(Innertube.cookie)
            assertTrue(vm.libraryPlaylists.value.isEmpty())
            withTimeout(5_000) {
                vm.homeState.first { (it as? UiState.Success)?.data?.firstOrNull()?.title == "Guest Home" }
            }
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test
    fun `shell helpers map lyrics presets and filter home shelves per visibility flags`() {
        assertEquals(LyricsWordAnimation.SPRING_BUMP, mapDesktopLyricsPresetToWordAnimation(DesktopLyricsPreset.SPRING_BUMP))
        assertEquals(LyricsWordAnimation.KINETIC_WAVE, mapDesktopLyricsPresetToWordAnimation(DesktopLyricsPreset.KINETIC_WAVE))
        assertEquals(LyricsWordAnimation.KARAOKE_POP, mapDesktopLyricsPresetToWordAnimation(DesktopLyricsPreset.KARAOKE_POP))
        assertEquals(LyricsWordAnimation.KARAOKE_POP, mapDesktopLyricsPresetToWordAnimation(DesktopLyricsPreset.WORD_BY_WORD))
        assertEquals(LyricsWordAnimation.GLASS_FLOAT, mapDesktopLyricsPresetToWordAnimation(DesktopLyricsPreset.GLASS_FLOAT))
        assertEquals(LyricsWordAnimation.SPRING_BUMP, mapDesktopLyricsPresetToWordAnimation(DesktopLyricsPreset.AUTO))
        assertEquals(LyricsWordAnimation.DEFAULT, mapDesktopLyricsPresetToWordAnimation(DesktopLyricsPreset.PLAIN))

        val recents = HomeShelf(YtMusicRepository.RECENT_TITLE, listOf(ShelfItem("Recent", "Art", null, "r1", null)))
        val videos = HomeShelf(
            "Music videos",
            listOf(ShelfItem("Clip", "Art", null, "v1", null, isVideo = true)),
            layout = ShelfLayout.VIDEO,
        )
        val topPicks = HomeShelf("Top Picks", listOf(ShelfItem("Pick", "Art", null, "p1", null)))
        val moods = HomeShelf("Moods and genres", listOf(ShelfItem("Chill", "", null, null, "FEmood")))
        val quickPicks = HomeShelf("Quick picks", listOf(ShelfItem("Song", "Art", null, "s1", null)))

        val state = UiState.Success(listOf(recents, videos, topPicks, moods, quickPicks))
        val filtered = filterVisibleHomeState(
            state = state,
            hideRecents = true,
            hideHomeVideos = true,
            hideTopPicks = true,
            hideHomeMoods = true,
        ) as UiState.Success

        assertEquals(listOf("Quick picks"), filtered.data.map { it.title })
    }

    private class FakeMpvIpcSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(
            replay = 0,
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        val loadUrls = CopyOnWriteArrayList<String>()

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            val cmd = args.firstOrNull()?.jsonPrimitive?.content
            if (cmd == "loadfile" && args.size > 1) {
                loadUrls.add(args[1].jsonPrimitive.content)
            }
            return JsonNull
        }

        override suspend fun observeProperty(id: Int, name: String) = Unit

        suspend fun emitEvent(event: MpvEvent) {
            withTimeout(5_000) {
                _events.subscriptionCount.first { it > 0 }
            }
            _events.emit(event)
        }

        override fun close() = Unit
    }
}
