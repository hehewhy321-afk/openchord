package com.music.openchord.desktop

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.player.RepeatModes
import com.music.openchord.desktop.audio.MissingMpvException
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import com.music.openchord.desktop.auth.DesktopAccountSession
import com.music.openchord.desktop.auth.DesktopAuthStore
import com.music.openchord.desktop.platform.DesktopLikesStore
import com.music.openchord.desktop.platform.DesktopLocalPlaylist
import com.music.openchord.desktop.platform.DesktopLocalPlaylistStore
import com.music.openchord.desktop.platform.DesktopSettingsStore
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopViewModelTest {

    private lateinit var tempSettingsFile: java.nio.file.Path
    private lateinit var settings: DesktopSettingsStore

    @Before
    fun setUp() {
        LikeState.clear()
        tempSettingsFile = Files.createTempFile("openchord-vm-test", ".json")
        settings = DesktopSettingsStore(tempSettingsFile)
    }

    @After
    fun tearDown() {
        LikeState.clear()
        Files.deleteIfExists(tempSettingsFile)
    }

    @Test(timeout = 15_000L)
    fun `playQueue next previous and trackEnded auto-advance drive engine cleanly`(): Unit = runBlocking {
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })
        val resolvedUrls = mutableListOf<String>()
        val tracks = listOf(
            Song(videoId = "v1", title = "One", artist = "Artist A", thumbnailUrl = null),
            Song(videoId = "v2", title = "Two", artist = "Artist B", thumbnailUrl = null),
            Song(videoId = "v3", title = "Three", artist = "Artist C", thumbnailUrl = null),
        )
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            resolveStream = { song ->
                val url = "https://stream.example/${song.videoId}"
                resolvedUrls += url
                ResolvedStream(url = url, headers = mapOf("X-Track" to song.videoId))
            },
            autoLoadHome = false,
        )
        try {
            vm.playQueue(tracks, startIndex = 0)
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 1L }
            }
            assertEquals("v1", vm.currentSong.value?.videoId)
            assertEquals(0, vm.currentIndex.value)
            assertEquals(1, fakeSession.loadUrls.size)
            assertEquals("https://stream.example/v1", fakeSession.loadUrls.last())

            // Explicit next
            vm.next()
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 2L }
            }
            assertEquals("v2", vm.currentSong.value?.videoId)
            assertEquals(1, vm.currentIndex.value)
            assertEquals(2, fakeSession.loadUrls.size)

            // Explicit previous
            vm.previous()
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 3L }
            }
            assertEquals("v1", vm.currentSong.value?.videoId)
            assertEquals(0, vm.currentIndex.value)
            assertEquals(3, fakeSession.loadUrls.size)

            // Natural EOF auto-advances to v2
            fakeSession.emitEvent(MpvEvent.EndFile(reason = "eof"))
            withTimeout(5_000) {
                vm.currentSong.first { it?.videoId == "v2" }
                engine.armedTrackGeneration.first { it == 4L }
            }
            assertEquals(1, vm.currentIndex.value)
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `trackEnded respects RepeatModes ONE and ALL`(): Unit = runBlocking {
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })
        val tracks = listOf(
            Song(videoId = "v1", title = "One", artist = "Artist", thumbnailUrl = null),
            Song(videoId = "v2", title = "Two", artist = "Artist", thumbnailUrl = null),
        )
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            resolveStream = { song -> ResolvedStream("https://stream.example/${song.videoId}") },
            autoLoadHome = false,
        )
        try {
            settings.setRepeatMode(RepeatModes.ONE)
            vm.playQueue(tracks, startIndex = 0)
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 1L }
            }
            assertEquals(1, fakeSession.loadUrls.size)

            fakeSession.emitEvent(MpvEvent.EndFile(reason = "eof"))
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 2L }
            }
            assertEquals(2, fakeSession.loadUrls.size)
            assertEquals("v1", vm.currentSong.value?.videoId)

            settings.setRepeatMode(RepeatModes.ALL)
            vm.next()
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 3L }
            }
            assertEquals("v2", vm.currentSong.value?.videoId)
            assertEquals("https://stream.example/v2", fakeSession.loadUrls.last())
            // EOF at end of queue wraps back to v1 when RepeatModes.ALL is active
            fakeSession.emitEvent(MpvEvent.EndFile(reason = "eof"))
            withTimeout(5_000) {
                vm.currentSong.first { it?.videoId == "v1" }
                engine.armedTrackGeneration.first { it == 4L }
            }
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test
    fun `toggleLike updates local LikeState without requiring sign-in`() {
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val vm = DesktopViewModel(settings = settings, engine = engine, autoLoadHome = false)
        try {
            val song = Song(videoId = "local-like-1", title = "Track", artist = "Artist", thumbnailUrl = null)
            assertFalse(vm.isLiked(song.videoId))

            vm.toggleLike(song)
            assertTrue(vm.isLiked(song.videoId))
            assertEquals(LikeStatus.LIKE, LikeState.overrides.value[song.videoId])

            vm.toggleLike(song)
            assertFalse(vm.isLiked(song.videoId))
            assertEquals(LikeStatus.INDIFFERENT, LikeState.overrides.value[song.videoId])
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `debounced search suggestions filter change and submit update state cleanly`(): Unit = runBlocking {
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val hitSong = Song(videoId = "hit-1", title = "Around the World", artist = "Daft Punk", thumbnailUrl = null)
        val requestedFilters = mutableListOf<SearchFilter>()
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            fetchSuggestions = { q -> Result.success(listOf("$q punk", "$q discovery")) },
            fetchTypeahead = {
                Result.success(YtMusicRepository.SearchPage(listOf(SearchResult.Track(hitSong)), continuation = null))
            },
            fetchSearchPage = { q, filter ->
                requestedFilters += filter
                Result.success(
                    YtMusicRepository.SearchPage(
                        rows = listOf(SearchResult.Track(hitSong.copy(title = "$q (${filter.name})"))),
                        continuation = null,
                    ),
                )
            },
            searchDebounceMs = 15L,
            autoLoadHome = false,
        )
        try {
            vm.onQueryChange("daft")
            withTimeout(5_000) {
                vm.suggestions.first { it.size == 3 }
            }
            assertEquals(listOf("daft", "daft punk", "daft discovery"), vm.suggestions.value)
            assertEquals(1, vm.typeaheadResults.value.size)

            vm.submitSearch()
            withTimeout(5_000) {
                vm.searchResults.first { it is UiState.Success }
            }
            assertTrue(vm.suggestions.value.isEmpty())
            assertTrue(vm.typeaheadResults.value.isEmpty())
            val firstSuccess = (vm.searchResults.value as UiState.Success).data
            assertEquals("daft (ALL)", (firstSuccess.first() as SearchResult.Track).song.title)

            vm.onFilterChange(SearchFilter.SONGS)
            withTimeout(5_000) {
                vm.searchResults.first { state ->
                    state is UiState.Success &&
                        (state.data.firstOrNull() as? SearchResult.Track)?.song?.title == "daft (SONGS)"
                }
            }
            assertEquals(listOf(SearchFilter.ALL, SearchFilter.SONGS), requestedFilters)

            vm.onQueryChange("")
            assertNull(vm.searchResults.value)
            assertTrue(vm.suggestions.value.isEmpty())
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `missing mpv and stream resolution failures surface non-crashing error banners`(): Unit = runBlocking {
        val missingEngine = MpvAudioEngine(
            sessionFactory = { throw MissingMpvException(listOf("/usr/bin/mpv")) },
        )
        val vmMissing = DesktopViewModel(
            settings = settings,
            engine = missingEngine,
            resolveStream = { ResolvedStream("https://example.com/a.opus") },
            autoLoadHome = false,
        )
        try {
            vmMissing.playSong(Song(videoId = "v1", title = "A", artist = "B", thumbnailUrl = null))
            withTimeout(5_000) {
                vmMissing.mpvMissing.first { it }
            }
            assertFalse(vmMissing.errorBanner.value.isNullOrBlank())
        } finally {
            vmMissing.close()
            missingEngine.shutdown()
        }

        val okEngine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val vmStreamError = DesktopViewModel(
            settings = settings,
            engine = okEngine,
            resolveStream = { throw IllegalStateException("network offline") },
            autoLoadHome = false,
        )
        try {
            vmStreamError.playSong(Song(videoId = "v2", title = "C", artist = "D", thumbnailUrl = null))
            withTimeout(5_000) {
                vmStreamError.errorBanner.first { it != null }
            }
            assertTrue(vmStreamError.errorBanner.value!!.contains("network offline"))
            vmStreamError.dismissError()
            assertNull(vmStreamError.errorBanner.value)
        } finally {
            vmStreamError.close()
            okEngine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `home feed load and continuation paging populate homeState`(): Unit = runBlocking {
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val shelf1 = HomeShelf("Quick picks", listOf(ShelfItem("Song 1", "Artist 1", null, "v1", null)))
        val shelf2 = HomeShelf("Trending", listOf(ShelfItem("Song 2", "Artist 2", null, "v2", null)))
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            fetchHome = { Result.success(HomeFeed(listOf(shelf1), continuation = "cont-1")) },
            fetchMoreHome = { token ->
                assertEquals("cont-1", token)
                Result.success(HomeFeed(listOf(shelf2), continuation = null))
            },
            autoLoadHome = true,
        )
        try {
            withTimeout(5_000) {
                vm.homeState.first { it is UiState.Success }
            }
            assertEquals(1, (vm.homeState.value as UiState.Success).data.size)

            vm.loadMoreHome()
            withTimeout(5_000) {
                vm.homeState.first { it is UiState.Success && it.data.size == 2 }
            }
            assertEquals(listOf("Quick picks", "Trending"), (vm.homeState.value as UiState.Success).data.map { it.title })
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `loadExplore and refreshExplore backfill MoodGenre thumbnailUrl with bounded concurrency`(): Unit = runBlocking {
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val activeFetches = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)
        val initialSections = listOf(
            MoodGenreSection(
                title = "Moods",
                items = (1..6).map { idx ->
                    MoodGenre(
                        title = "Mood $idx",
                        browseId = "FEmood_$idx",
                        params = "p$idx",
                        thumbnailUrl = null,
                    )
                },
            ),
        )
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            fetchExplore = { Result.success(initialSections) },
            fetchMoodGenreArtwork = { browseId, _ ->
                val active = activeFetches.incrementAndGet()
                maxConcurrent.accumulateAndGet(active, ::maxOf)
                try {
                    delay(30)
                    Result.success("https://img.example/$browseId.jpg")
                } finally {
                    activeFetches.decrementAndGet()
                }
            },
            autoLoadHome = false,
        )
        try {
            vm.loadExplore()
            withTimeout(5_000) {
                vm.exploreState.first { state ->
                    state is UiState.Success && state.data.first().items.all { it.thumbnailUrl != null }
                }
            }
            val loadedItems = (vm.exploreState.value as UiState.Success).data.first().items
            assertEquals(
                (1..6).map { "https://img.example/FEmood_$it.jpg" },
                loadedItems.map { it.thumbnailUrl },
            )
            assertTrue("Concurrency $maxConcurrent should be <= 4", maxConcurrent.get() in 1..4)

            vm.refreshExplore()
            withTimeout(5_000) {
                vm.exploreState.first { state ->
                    state is UiState.Success && state.data.first().items.all { it.thumbnailUrl != null }
                }
            }
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `loading YTM LIKED_MUSIC seeds DesktopLikesStore for Sync Liked`(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("openchord-vm-likes-seed")
        val authStore = DesktopAuthStore(tempDir.resolve("auth.json")).apply {
            saveAndActivate(
                DesktopAccountSession(
                    accountId = "acc1",
                    name = "Listener",
                    email = "listener@example.com",
                    cookie = "SAPISID=abc",
                ),
            )
        }
        val likesStore = DesktopLikesStore(tempDir.resolve("likes.json"))
        val engine = MpvAudioEngine(sessionFactory = { FakeMpvIpcSession() })
        val likedFromRemote = listOf(
            Song(videoId = "ytm1", title = "Liked One", artist = "Artist 1", thumbnailUrl = "https://img/1.jpg"),
            Song(videoId = "ytm2", title = "Liked Two", artist = "Artist 2", thumbnailUrl = "https://img/2.jpg"),
        )
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            authStore = authStore,
            likesStore = likesStore,
            fetchLibrary = {
                Result.success(
                    LibraryPage(
                        likedSongs = likedFromRemote,
                        librarySongs = emptyList(),
                        shelves = emptyList(),
                    ),
                )
            },
            autoLoadHome = false,
        )
        try {
            vm.loadLibrary()
            withTimeout(5_000) {
                vm.likedSongs.first { it.size == 2 }
            }
            assertEquals(setOf("ytm1", "ytm2"), vm.likedSongs.value.map { it.videoId }.toSet())
            assertTrue(vm.isLiked("ytm1"))
            assertTrue(vm.isLiked("ytm2"))
            assertTrue(likesStore.pendingSync.value.isEmpty())
        } finally {
            vm.close()
            engine.shutdown()
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test(timeout = 15_000L)
    fun `video mode, audio-video toggle, audioEnergy pulse, and inline search state work`(): Unit = runBlocking {
        val fakeSession = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fakeSession })
        val audioSong = Song(videoId = "aud1", title = "Track", artist = "Artist", thumbnailUrl = null, isVideo = false)
        val videoSong = Song(videoId = "vid1", title = "Track (Video)", artist = "Artist", thumbnailUrl = null, isVideo = true)
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            resolveStream = { song -> ResolvedStream("https://stream.example/${song.videoId}") },
            fetchSearchPage = { q, _ ->
                Result.success(YtMusicRepository.SearchPage(rows = listOf(SearchResult.Track(audioSong)), continuation = null))
            },
            fetchSuggestions = { Result.success(emptyList()) },
            fetchTypeahead = { Result.success(YtMusicRepository.SearchPage(emptyList(), null)) },
            searchDebounceMs = 20L,
            resolveVideoVersion = { song -> if (song.videoId == "aud1") videoSong else null },
            resolveAudioVersion = { song -> if (song.videoId == "vid1") audioSong else song },
            autoLoadHome = false,
        )
        try {
            // Search bar helpers
            vm.updateSearchQuery("daft punk")
            assertEquals("daft punk", vm.searchQuery.value)
            vm.submitSearch()
            withTimeout(5_000) {
                vm.searchResults.first { it is UiState.Success }
            }
            vm.clearSearch()
            assertEquals("", vm.searchQuery.value)
            assertNull(vm.searchResults.value)

            // Video capability & toggle
            assertFalse(vm.canSwitchAudioVideo(Song(videoId = "file:///a.mp3", title = "Local", artist = "A", thumbnailUrl = null, localUri = "file:///a.mp3")))
            assertTrue(vm.canSwitchAudioVideo(audioSong))
            assertFalse(vm.videoModeEnabled.value)
            vm.toggleVideoMode()
            assertTrue(vm.videoModeEnabled.value)
            vm.toggleVideoMode()
            assertFalse(vm.videoModeEnabled.value)

            // Audio/video switch preserves position and updates queue
            vm.playSong(audioSong)
            withTimeout(5_000) {
                engine.armedTrackGeneration.first { it == 1L }
            }
            fakeSession.emitEvent(MpvEvent.PropertyChange(id = 2, name = "time-pos", data = JsonPrimitive(18.0)))
            fakeSession.emitEvent(MpvEvent.PropertyChange(id = 1, name = "pause", data = JsonPrimitive(false)))
            withTimeout(5_000) {
                vm.playbackState.first { it.positionMs == 18_000L }
                vm.audioEnergy.first { it > 0f }
            }

            vm.toggleAudioVideoVersion(audioSong)
            withTimeout(5_000) {
                vm.currentSong.first { it?.videoId == "vid1" }
                engine.armedTrackGeneration.first { it == 2L }
            }
            assertTrue(vm.videoModeEnabled.value)
            assertEquals("https://stream.example/vid1", fakeSession.loadUrls.last())
            val lastLoadOpts = fakeSession.lastLoadOptions
            assertEquals(18.0, lastLoadOpts?.get("start")?.jsonPrimitive?.double ?: 0.0, 0.1)

            // Pausing zeroes audioEnergy
            fakeSession.emitEvent(MpvEvent.PropertyChange(id = 1, name = "pause", data = JsonPrimitive(true)))
            withTimeout(5_000) {
                vm.audioEnergy.first { it == 0f }
            }
        } finally {
            vm.close()
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `local playlists merge into signed-out and signed-in Library and support open append rename remove delete`(): Unit =
        runBlocking {
            val fakeSession = FakeMpvIpcSession()
            val engine = MpvAudioEngine(sessionFactory = { fakeSession })
            val tempDir = Files.createTempDirectory("openchord-vm-local-pl-test")
            val authStore = DesktopAuthStore(tempDir.resolve("auth.json"))
            val localStore = DesktopLocalPlaylistStore(tempDir.resolve("local_playlists.json"))
            val track1 = Song(videoId = "s1", title = "Track One", artist = "Artist 1", thumbnailUrl = "https://img/1.jpg")
            val track2 = Song(videoId = "s2", title = "Track Two", artist = "Artist 2", thumbnailUrl = null)
            val track3 = Song(videoId = "s3", title = "Track Three", artist = "Artist 3", thumbnailUrl = null)

            val vm = DesktopViewModel(
                settings = settings,
                engine = engine,
                authStore = authStore,
                localPlaylistStore = localStore,
                fetchHome = { Result.success(HomeFeed(emptyList(), continuation = null)) },
                fetchLibrary = {
                    Result.success(
                        LibraryPage(
                            likedSongs = emptyList(),
                            librarySongs = emptyList(),
                            shelves = listOf(
                                HomeShelf(
                                    title = YtMusicRepository.PLAYLISTS_SHELF,
                                    items = listOf(
                                        ShelfItem("Remote PL", "3 songs", null, null, "VL_remote"),
                                    ),
                                ),
                            ),
                        ),
                    )
                },
                fetchLibraryPlaylists = {
                    Result.success(listOf(ShelfItem("Remote PL", "3 songs", null, null, "VL_remote")))
                },
                ensureSessionScope = {},
                fetchHomeRecents = { Result.success(null) },
                fetchHomeSupplement = { Result.success(emptyList()) },
                buildTopPicksFn = { _, _ -> emptyList() },
                autoLoadHome = false,
            )
            try {
                // Signed-out import saves locally and exposes Playlists shelf in Library
                val created = vm.createImportedPlaylist("My Local Mix", PlaylistPrivacy.PRIVATE, listOf(track1)).getOrThrow()
                assertTrue(created.isLocal)
                assertTrue(DesktopLocalPlaylist.isLocalBrowseId(created.playlistId))

                val signedOutState = vm.libraryState.value as UiState.Success
                val signedOutPlaylistsShelf = signedOutState.data.shelves.first { it.title == YtMusicRepository.PLAYLISTS_SHELF }
                assertEquals(listOf("My Local Mix"), signedOutPlaylistsShelf.items.map { it.title })

                // Append recovered track deduped
                val added = vm.appendSongsToImportedPlaylist(created.playlistId, listOf(track1, track2)).getOrThrow()
                assertEquals(1, added)
                assertEquals(2, localStore.getPlaylist(created.playlistId)!!.songs.size)

                // Open detail view, rename, remove track
                vm.openBrowse(browseId = created.playlistId, title = created.title)
                val opened = vm.detailStack.value.last()
                assertEquals(listOf("s1", "s2"), (opened.songs as UiState.Success).data.map { it.videoId })

                vm.renameLocalPlaylist(created.playlistId, "Renamed Local Mix")
                assertEquals("Renamed Local Mix", vm.detailStack.value.last().title)

                vm.removeSongFromLocalPlaylist(created.playlistId, track1)
                assertEquals(listOf("s2"), (vm.detailStack.value.last().songs as UiState.Success).data.map { it.videoId })

                // Sign in: local playlist merges into Playlists shelf ahead of remote playlists
                vm.completeSignIn("SID=abc; SAPISID=xyz")
                withTimeout(5_000) {
                    vm.libraryState.first { state ->
                        state is UiState.Success &&
                            state.data.shelves.any { shelf ->
                                shelf.title == YtMusicRepository.PLAYLISTS_SHELF &&
                                    shelf.items.any { it.browseId == "VL_remote" }
                            }
                    }
                }
                val mergedItems = (vm.libraryState.value as UiState.Success)
                    .data.shelves.first { it.title == YtMusicRepository.PLAYLISTS_SHELF }.items
                assertEquals(listOf("Renamed Local Mix", "Remote PL"), mergedItems.map { it.title })

                // Signed-in import with remote failure falls back to local store
                val fallbackVm = DesktopViewModel(
                    settings = settings,
                    engine = engine,
                    authStore = authStore,
                    localPlaylistStore = localStore,
                    createRemotePlaylist = { _, _, _ -> Result.failure(IllegalStateException("network down")) },
                    autoLoadHome = false,
                )
                try {
                    val fallbackCreated = fallbackVm.createImportedPlaylist("Fallback Mix", PlaylistPrivacy.PRIVATE, listOf(track3)).getOrThrow()
                    assertTrue(fallbackCreated.isLocal)
                    assertEquals(2, localStore.playlists.value.size)
                } finally {
                    fallbackVm.close()
                }

                // Delete local playlist pops detail page and updates Library
                vm.deleteLocalPlaylist(created.playlistId)
                assertTrue(vm.detailStack.value.none { it.browseId == created.playlistId })
                assertNull(localStore.getPlaylist(created.playlistId))
            } finally {
                vm.close()
                engine.shutdown()
                tempDir.toFile().deleteRecursively()
            }
        }

    private class FakeMpvIpcSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(
            replay = 0,
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        val loadUrls = CopyOnWriteArrayList<String>()

        @Volatile
        var lastLoadOptions: kotlinx.serialization.json.JsonObject? = null

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            val cmd = args.firstOrNull()?.jsonPrimitive?.content
            if (cmd == "loadfile" && args.size > 1) {
                loadUrls.add(args[1].jsonPrimitive.content)
                lastLoadOptions = args.lastOrNull() as? kotlinx.serialization.json.JsonObject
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
