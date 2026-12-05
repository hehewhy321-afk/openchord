package com.music.openchord.desktop.platform

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.player.AudioOutputKind
import com.music.bitchord.ui.player.LyricsRomanizationResult
import com.music.bitchord.ui.player.LyricsTranslationResult
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopHostsTest {

    @Test
    fun `AppUi install binds DesktopAppUiHost to DesktopSettingsStore and downloadedIds`() {
        val tempFile = Files.createTempFile("openchord-app-host", ".json")
        try {
            val settings = DesktopSettingsStore(tempFile)
            val downloadedIds = MutableStateFlow(setOf("vid-1", "vid-2"))
            val host = DesktopAppUiHost(settings = settings, downloadedIdsFlow = downloadedIds)

            AppUi.install(host)
            assertSame(host, AppUi.host)

            settings.setSwipeToPlayNext(true)
            settings.setPinnedPlaylists(listOf("VL_A", "VL_B"))
            settings.setLibrarySort(LibrarySort.TITLE_ASC)

            assertTrue(AppUi.host.swipeToPlayNext.value)
            assertEquals(listOf("VL_A", "VL_B"), AppUi.host.pinnedPlaylists.value)
            assertEquals(LibrarySort.TITLE_ASC, AppUi.host.librarySort.value)
            assertEquals(setOf("vid-1", "vid-2"), downloadedIds.value)
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }

    @Test(timeout = 10_000L)
    fun `PlayerPlatform install binds DesktopPlayerHost with volume devices outputFormat and disabled mobile features`(): Unit =
        runBlocking {
            val tempFile = Files.createTempFile("openchord-player-host", ".json")
            val fakeSession = FakeMpvIpcSession()
            val engine = MpvAudioEngine(sessionFactory = { fakeSession })
            val messages = mutableListOf<String>()
            try {
                val settings = DesktopSettingsStore(tempFile)
                settings.setAudioQualityWifi(AudioQuality.LOW)

                val videoModeEnabled = MutableStateFlow(false)
                val host = DesktopPlayerHost(
                    settings = settings,
                    engine = engine,
                    onBannerMessage = { messages += it },
                    videoModeEnabled = videoModeEnabled,
                )
                PlayerPlatform.install(host)

                assertSame(host, PlayerPlatform.host)
                assertSame(settings, PlayerPlatform.host.settings)
                assertEquals(AudioQuality.LOW, PlayerPlatform.host.settings.audioQualityWifi.value)
                assertTrue(PlayerPlatform.host.musicVideoSupported)
                assertFalse(PlayerPlatform.host.showsMusicVideoPicture("vid-1"))
                videoModeEnabled.value = true
                assertTrue(PlayerPlatform.host.showsMusicVideoPicture("vid-1"))
                assertFalse(PlayerPlatform.host.lyricsShareAvailable)

                // Volume wiring: updates engine and persists in DesktopSettingsStore
                PlayerPlatform.host.volume.set(0.35f)
                assertEquals(0.35f, PlayerPlatform.host.volume.level.value, 0.001f)
                assertEquals(0.35f, engine.state.value.volume, 0.001f)
                assertEquals(0.35f, settings.desktopVolume.value, 0.001f)

                // Banner message forwarding
                PlayerPlatform.host.showMessage("Queued next")
                assertEquals(listOf("Queued next"), messages)

                // Start session and simulate mpv sample rate & device list events
                engine.loadTrack(1L, "https://example.com/track.opus", emptyMap(), startPlaying = true)
                fakeSession.emitEvent(
                    MpvEvent.PropertyChange(
                        id = 8,
                        name = "audio-params/samplerate",
                        data = JsonPrimitive(48000),
                    ),
                )
                fakeSession.emitEvent(
                    MpvEvent.PropertyChange(
                        id = 7,
                        name = "audio-device-list",
                        data = JsonArray(
                            listOf(
                                JsonObject(
                                    mapOf(
                                        "name" to JsonPrimitive("auto"),
                                        "description" to JsonPrimitive("Autoselect device"),
                                    ),
                                ),
                                JsonObject(
                                    mapOf(
                                        "name" to JsonPrimitive("wasapi/usb-dac"),
                                        "description" to JsonPrimitive("USB DAC Output"),
                                    ),
                                ),
                            ),
                        ),
                    ),
                )

                val format = withTimeout(2_000) {
                    host.outputFormat.first { it.summary.contains("48") }
                }
                assertEquals("PCM · 48 kHz", format.summary)
                assertFalse(format.bitPerfect)
                assertFalse(format.dacLimited)

                withTimeout(2_000) {
                    engine.devices.first { it.size == 2 }
                }
                val mappedOutputs = host.currentAudioOutputs()
                assertEquals(2, mappedOutputs.size)
                assertTrue(mappedOutputs[0].isActive)
                assertEquals(AudioOutputKind.USB, mappedOutputs[1].kind)

                host.selectAudioOutput(mappedOutputs[1].id)
                withTimeout(2_000) {
                    while (
                        fakeSession.commands.none {
                            it[0].jsonPrimitive.content == "set_property" &&
                                it[1].jsonPrimitive.content == "audio-device"
                        }
                    ) {
                        kotlinx.coroutines.delay(10)
                    }
                }
                val updatedOutputs = host.currentAudioOutputs()
                assertFalse(updatedOutputs[0].isActive)
                assertTrue(updatedOutputs[1].isActive)

                // Lyrics translation/romanization delegation to :shared LyricsTranslation
                assertEquals(
                    LyricsTranslationResult.Unavailable,
                    host.translateLyrics("vid-1", emptyList(), "en"),
                )
                assertEquals(
                    LyricsRomanizationResult.AlreadyRomanized,
                    host.romanizeLyrics("vid-1", listOf(LyricLine(0L, "Hello world")), "en"),
                )
            } finally {
                engine.shutdown()
                Files.deleteIfExists(tempFile)
            }
        }

    private class FakeMpvIpcSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(
            replay = 0,
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        val commands = CopyOnWriteArrayList<List<JsonElement>>()

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            commands.add(args.toList())
            return JsonNull
        }

        override suspend fun observeProperty(id: Int, name: String) = Unit

        suspend fun emitEvent(event: MpvEvent) {
            withTimeout(2_000) {
                _events.subscriptionCount.first { it > 0 }
            }
            _events.emit(event)
        }

        override fun close() = Unit
    }
}
