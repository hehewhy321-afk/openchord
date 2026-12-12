package com.music.openchord.desktop.audio

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MpvAudioEngineTest {

    @Test(timeout = 15_000L)
    fun `missing mpv binary sets mpvMissing and error cleanly without crashing`(): Unit = runBlocking {
        val engine = MpvAudioEngine(
            sessionFactory = {
                throw MissingMpvException(listOf("/usr/bin/mpv", "C:\\app\\bin\\mpv.exe"))
            },
        )
        try {
            engine.loadTrack(
                generation = 1L,
                url = "https://example.com/audio.webm",
                headers = emptyMap(),
                startPlaying = true,
            )

            val snap = engine.state.value
            assertTrue(snap.mpvMissing)
            assertFalse(snap.isPlaying)
            assertFalse(snap.isLoading)
            assertTrue(!snap.error.isNullOrBlank())
        } finally {
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `loadTrack applies per-track HTTP headers and clears them on next track`(): Unit = runBlocking {
        val fake = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fake })
        try {
            engine.loadTrack(
                generation = 1L,
                url = "https://example.com/track-a.opus",
                headers = mapOf(
                    "User-Agent" to "OpenChord/1.0, Desktop",
                    "Cookie" to "SID=abc; HSID=xyz",
                ),
                startPlaying = true,
            )

            val setHeadersA = fake.commands.last {
                it[0].jsonPrimitive.content == "set_property" &&
                    it[1].jsonPrimitive.content == "http-header-fields"
            }
            val headersArrayA = setHeadersA[2].jsonArray.map { it.jsonPrimitive.content }
            assertEquals(
                listOf("User-Agent: OpenChord/1.0, Desktop", "Cookie: SID=abc; HSID=xyz"),
                headersArrayA,
            )

            val loadA = fake.commands.last { it[0].jsonPrimitive.content == "loadfile" }
            assertEquals("https://example.com/track-a.opus", loadA[1].jsonPrimitive.content)
            assertEquals("replace", loadA[2].jsonPrimitive.content)

            // Now load Track B with empty headers and startPlaying = false
            engine.loadTrack(
                generation = 2L,
                url = "https://example.com/track-b.m4a",
                headers = emptyMap(),
                startPlaying = false,
            )

            val setHeadersB = fake.commands.last {
                it[0].jsonPrimitive.content == "set_property" &&
                    it[1].jsonPrimitive.content == "http-header-fields"
            }
            assertTrue(setHeadersB[2].jsonArray.isEmpty())

            val pauseB = fake.commands.last {
                it[0].jsonPrimitive.content == "set_property" &&
                    it[1].jsonPrimitive.content == "pause"
            }
            assertTrue(pauseB[2].jsonPrimitive.boolean)
            assertFalse(engine.state.value.isPlaying)
        } finally {
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `ignores stale end-file events during rapid track switches and emits active generation on eof`(): Unit = runBlocking {
        val fake = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fake })
        try {
            val endedGenerations = CopyOnWriteArrayList<Long>()
            val collectorJob = launch(start = CoroutineStart.UNDISPATCHED) {
                engine.trackEnded.collect { endedGenerations.add(it) }
            }

            // Load Track 1 cleanly
            engine.loadTrack(1L, "https://example.com/1.opus", emptyMap(), startPlaying = true)

            // Gate Track 2's loadfile so we can simulate a stale Track 1 EOF arriving mid-switch
            val gateLoad2 = CompletableDeferred<Unit>()
            val load2Entered = CompletableDeferred<Unit>()
            fake.nextLoadGateReached = load2Entered
            fake.nextLoadGate = gateLoad2
            val load2Job = launch {
                engine.loadTrack(2L, "https://example.com/2.opus", emptyMap(), startPlaying = true)
            }
            withTimeout(5_000) { load2Entered.await() }

            // Stale EOF and stop events while Track 2 is replacing Track 1 must be ignored
            fake.emitEvent(MpvEvent.EndFile(reason = "eof"))
            fake.emitEvent(MpvEvent.EndFile(reason = "stop"))
            delay(30)
            assertTrue(endedGenerations.isEmpty())

            // Complete Track 2 load
            gateLoad2.complete(Unit)
            load2Job.join()

            // Stop / redirect reasons never trigger trackEnded
            fake.emitEvent(MpvEvent.EndFile(reason = "redirect"))
            delay(20)
            assertTrue(endedGenerations.isEmpty())

            // Natural EOF while Track 2 is armed emits generation 2 once
            fake.emitEvent(MpvEvent.EndFile(reason = "eof"))
            withTimeout(5_000) {
                while (endedGenerations.isEmpty()) delay(10)
            }
            assertEquals(listOf(2L), endedGenerations.toList())

            // Duplicate EOF without a new load does not re-emit
            fake.emitEvent(MpvEvent.EndFile(reason = "eof"))
            delay(30)
            assertEquals(listOf(2L), endedGenerations.toList())

            collectorJob.cancel()
        } finally {
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `queueNext appends gapless track or clears playlist when url is null`(): Unit = runBlocking {
        val fake = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fake })
        try {
            engine.loadTrack(1L, "https://example.com/1.opus", emptyMap(), startPlaying = true)
            engine.queueNext(
                url = "https://example.com/2.opus",
                headers = mapOf("Authorization" to "Basic abc123"),
            )

            val appendCmd = fake.commands.last { it[0].jsonPrimitive.content == "loadfile" }
            assertEquals("https://example.com/2.opus", appendCmd[1].jsonPrimitive.content)
            assertEquals("append", appendCmd[2].jsonPrimitive.content)
            val opts = appendCmd.last().jsonObject
            assertEquals("Authorization: Basic abc123", opts["http-header-fields"]!!.jsonPrimitive.content)

            engine.queueNext(url = null, headers = emptyMap())
            assertTrue(fake.commands.any { it[0].jsonPrimitive.content == "playlist-clear" })
        } finally {
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `seek clamping volume scaling play-pause device selection and property updates work`(): Unit = runBlocking {
        val fake = FakeMpvIpcSession()
        val engine = MpvAudioEngine(sessionFactory = { fake })
        try {
            // Setting volume before initial load persists and applies on connect
            engine.setVolume(0.42f)
            assertEquals(0.42f, engine.state.value.volume, 0.001f)

            engine.loadTrack(1L, "https://example.com/1.opus", emptyMap(), startPlaying = true)

            val initialVolCmd = fake.commands.first {
                it[0].jsonPrimitive.content == "set_property" &&
                    it[1].jsonPrimitive.content == "volume"
            }
            assertEquals(42.0, initialVolCmd[2].jsonPrimitive.double, 0.1)

            // Emit duration = 120s and time-pos = 15.5s and device list and sample rate
            fake.emitEvent(
                MpvEvent.PropertyChange(
                    id = 3,
                    name = "duration",
                    data = JsonPrimitive(120.0),
                ),
            )
            fake.emitEvent(
                MpvEvent.PropertyChange(
                    id = 2,
                    name = "time-pos",
                    data = JsonPrimitive(15.5),
                ),
            )
            fake.emitEvent(
                MpvEvent.PropertyChange(
                    id = 8,
                    name = "audio-params/samplerate",
                    data = JsonPrimitive(48000),
                ),
            )
            fake.emitEvent(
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
                                    "name" to JsonPrimitive("wasapi/dac"),
                                    "description" to JsonPrimitive("USB DAC"),
                                ),
                            ),
                        ),
                    ),
                ),
            )

            withTimeout(5_000) {
                engine.activeSampleRateHz.first { it == 48000 }
                engine.devices.first { it.size == 2 }
                engine.state.first { it.durationMs == 120_000L && it.positionMs == 15_500L }
            }

            // Seek clamping: negative -> 0, above duration -> durationMs
            engine.seekMs(-5_000L)
            engine.seekMs(200_000L)
            withTimeout(5_000) {
                while (fake.commands.count { it[0].jsonPrimitive.content == "seek" } < 2) {
                    delay(10)
                }
            }
            val seeks = fake.commands.filter { it[0].jsonPrimitive.content == "seek" }
            assertEquals(0.0, seeks[0][1].jsonPrimitive.double, 0.001)
            assertEquals("absolute", seeks[0][2].jsonPrimitive.content)
            assertEquals(120.0, seeks[1][1].jsonPrimitive.double, 0.001)

            // Toggle play/pause and select audio device
            engine.togglePlayPause()
            engine.selectAudioDevice("wasapi/dac")
            withTimeout(5_000) {
                while (
                    fake.commands.none {
                        it[0].jsonPrimitive.content == "set_property" &&
                            it[1].jsonPrimitive.content == "audio-device"
                    }
                ) {
                    delay(10)
                }
            }
            assertFalse(engine.state.value.isPlaying)
            val devCmd = fake.commands.last {
                it[0].jsonPrimitive.content == "set_property" &&
                    it[1].jsonPrimitive.content == "audio-device"
            }
            assertEquals("wasapi/dac", devCmd[2].jsonPrimitive.content)
            assertEquals("USB DAC", engine.devices.value[1].description)
        } finally {
            engine.shutdown()
        }
    }

    @Test(timeout = 15_000L)
    fun `attachVideoSurface and detachVideoSurface restart session and resume position without firing trackEnded`(): Unit = runBlocking {
        val sessions = CopyOnWriteArrayList<FakeMpvIpcSession>()
        val preparedWids = CopyOnWriteArrayList<Long?>()
        val engine = MpvAudioEngine(
            sessionFactory = {
                FakeMpvIpcSession().also { sessions.add(it) }
            },
            onPrepareVideoWid = { wid, _ ->
                preparedWids.add(wid)
                true
            },
        )
        try {
            val endedGenerations = CopyOnWriteArrayList<Long>()
            val collector = launch(start = CoroutineStart.UNDISPATCHED) { engine.trackEnded.collect { endedGenerations.add(it) } }

            engine.loadTrack(
                generation = 7L,
                url = "https://example.com/song.webm",
                headers = mapOf("X-Test" to "1"),
                startPlaying = true,
            )
            engine.queueNext("https://example.com/next.webm", emptyMap())
            val firstSession = sessions[0]
            firstSession.emitEvent(
                MpvEvent.PropertyChange(id = 2, name = "time-pos", data = JsonPrimitive(42.5)),
            )
            withTimeout(5_000) {
                engine.state.first { it.positionMs == 42_500L }
            }

            engine.attachVideoSurface(555123L)
            withTimeout(5_000) {
                while (sessions.size < 2) delay(10)
                while (sessions[1].commands.count { it[0].jsonPrimitive.content == "loadfile" } < 2) delay(10)
            }
            assertTrue(engine.videoAttached.value)
            assertEquals(listOf(555123L), preparedWids.toList())
            val reloadedLoad = sessions[1].commands.first { it[0].jsonPrimitive.content == "loadfile" }
            assertEquals("https://example.com/song.webm", reloadedLoad[1].jsonPrimitive.content)
            val reloadedOpts = reloadedLoad.last().jsonObject
            assertEquals(42.5, reloadedOpts["start"]!!.jsonPrimitive.double, 0.1)
            val reappendedLoad = sessions[1].commands.last { it[0].jsonPrimitive.content == "loadfile" }
            assertEquals("https://example.com/next.webm", reappendedLoad[1].jsonPrimitive.content)
            assertEquals("append", reappendedLoad[2].jsonPrimitive.content)
            assertTrue(endedGenerations.isEmpty())

            engine.detachVideoSurface()
            withTimeout(5_000) {
                while (sessions.size < 3) delay(10)
            }
            assertFalse(engine.videoAttached.value)
            assertEquals(listOf(555123L, null), preparedWids.toList())
            assertTrue(endedGenerations.isEmpty())

            collector.cancel()
        } finally {
            engine.shutdown()
        }
    }

    private class FakeMpvIpcSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(
            replay = 0,
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()

        val commands = CopyOnWriteArrayList<List<JsonElement>>()
        val observedProperties = CopyOnWriteArrayList<Pair<Int, String>>()

        @Volatile
        var nextLoadGate: CompletableDeferred<Unit>? = null

        @Volatile
        var nextLoadGateReached: CompletableDeferred<Unit>? = null

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            val list = args.toList()
            if (list.firstOrNull()?.jsonPrimitive?.content == "loadfile") {
                val gate = nextLoadGate
                if (gate != null) {
                    nextLoadGate = null
                    nextLoadGateReached?.complete(Unit)
                    nextLoadGateReached = null
                    gate.await()
                }
            }
            commands.add(list)
            return JsonNull
        }

        override suspend fun observeProperty(id: Int, name: String) {
            observedProperties.add(id to name)
        }

        suspend fun emitEvent(event: MpvEvent) {
            withTimeout(5_000) {
                _events.subscriptionCount.first { it > 0 }
            }
            _events.emit(event)
        }

        override fun close() = Unit
    }
}
