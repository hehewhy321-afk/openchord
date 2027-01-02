package com.music.openchord.desktop

import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.data.model.UiState
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import com.music.openchord.desktop.platform.DesktopSettingsStore
import java.nio.file.Files
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAutoplayAndSyncTest {

    private class NoOpMpvSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(
            replay = 0,
            extraBufferCapacity = 16,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        override suspend fun sendCommand(vararg args: JsonElement): JsonElement = JsonNull
        override suspend fun observeProperty(id: Int, name: String) = Unit
        override fun close() = Unit
    }

    private fun testSong(id: String, title: String) = Song(
        videoId = id,
        title = title,
        artist = "Artist $id",
        thumbnailUrl = null,
        fromAutoplay = false,
    )

    @Test(timeout = 15_000L)
    fun `single song queues autoplay tracks and next advances into them`(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("oc-autoplay-test-")
        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        settings.setAutoplay(true)
        val engine = MpvAudioEngine(sessionFactory = { NoOpMpvSession() })
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            resolveStream = { ResolvedStream("https://example.com/${it.videoId}.mp3") },
            fetchRadio = { _, _ ->
                Result.success(
                    listOf(
                        testSong("bbbbbbbbbbb", "Next One"),
                        testSong("ccccccccccc", "Next Two"),
                    ),
                )
            },
            autoLoadHome = false,
            checkUpdatesOnStartup = false,
            enableConnectDiscovery = false,
            connectStoreFile = null,
            topPicksCacheFile = tempDir.resolve("top_picks.json"),
            discordPresence = null,
        )
        try {
            vm.playSong(testSong("aaaaaaaaaaa", "Seed Song"))
            withTimeout(5_000L) {
                vm.queue.first { it.size == 3 }
            }
            assertEquals(QueueTier.AUTOPLAY, vm.queue.value[1].queueTier)
            assertEquals("bbbbbbbbbbb", vm.queue.value[1].videoId)

            vm.next()
            assertEquals("bbbbbbbbbbb", vm.currentSong.value?.videoId)

            vm.toggleAutoplay()
            assertFalse(settings.autoplay.value)
            assertTrue(vm.queue.value.drop(vm.currentIndex.value + 1).none { it.queueTier == QueueTier.AUTOPLAY })
        } finally {
            vm.close()
            engine.shutdown()
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test(timeout = 15_000L)
    fun `loadHome merges home shelves with top picks and supplements`(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("oc-home-wide-test-")
        val settings = DesktopSettingsStore(tempDir.resolve("settings.json"))
        val engine = MpvAudioEngine(sessionFactory = { NoOpMpvSession() })
        val vm = DesktopViewModel(
            settings = settings,
            engine = engine,
            fetchHome = {
                Result.success(
                    HomeFeed(
                        shelves = listOf(
                            HomeShelf(
                                title = "Quick picks",
                                items = listOf(ShelfItem("Song 1", "Artist 1", null, videoId = "aaaaaaaaaaa", browseId = null)),
                            ),
                        ),
                        continuation = null,
                    ),
                )
            },
            fetchHomeSupplement = { browseId ->
                Result.success(
                    listOf(
                        HomeShelf(
                            title = "Supplement $browseId",
                            items = listOf(ShelfItem("Extra", "Artist", null, videoId = "ddddddddddd", browseId = null)),
                        ),
                    ),
                )
            },
            buildTopPicksFn = { _, _ ->
                listOf(
                    TopPick(
                        kind = TopPickKind.PERSONAL_STATION,
                        title = "Your Station",
                        subtitle = "Made for you",
                        images = emptyList(),
                    ),
                )
            },
            autoLoadHome = false,
            checkUpdatesOnStartup = false,
            enableConnectDiscovery = false,
            connectStoreFile = null,
            topPicksCacheFile = tempDir.resolve("top_picks.json"),
            discordPresence = null,
        )
        try {
            vm.loadHome()
            withTimeout(5_000L) {
                vm.homeState.first { state ->
                    state is UiState.Success &&
                        state.data.any { it.title == "Quick picks" } &&
                        state.data.any { it.title.startsWith("Supplement ") }
                }
            }
            withTimeout(5_000L) {
                vm.topPicks.first { !it.isNullOrEmpty() }
            }
            val homeSuccess = vm.homeState.value as? UiState.Success
            assertNotNull(homeSuccess)
            assertEquals(1, vm.topPicks.value?.size)
            assertEquals("Your Station", vm.topPicks.value?.first()?.title)
        } finally {
            vm.close()
            engine.shutdown()
            tempDir.toFile().deleteRecursively()
        }
    }
}
