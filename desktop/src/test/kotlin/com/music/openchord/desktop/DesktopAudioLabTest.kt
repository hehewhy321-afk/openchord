package com.music.openchord.desktop

import com.music.bitchord.playback.audiolab.AudioLabState
import com.music.bitchord.playback.audiolab.BusFocus
import com.music.bitchord.playback.audiolab.EightDPresets
import com.music.bitchord.playback.audiolab.FilterType
import com.music.bitchord.playback.audiolab.LabEqPresets
import com.music.bitchord.playback.audiolab.LabEqSettings
import com.music.bitchord.playback.audiolab.LabPlaybackSettings
import com.music.bitchord.playback.audiolab.LoudnessSettings
import com.music.bitchord.playback.audiolab.MixBus
import com.music.bitchord.playback.audiolab.MixSlot
import com.music.bitchord.playback.audiolab.MixerBuiltIns
import com.music.bitchord.playback.audiolab.MixerState
import com.music.bitchord.playback.audiolab.ParametricEqBand
import com.music.bitchord.playback.audiolab.ReverbPresets
import com.music.bitchord.playback.audiolab.ReverbSettings
import com.music.bitchord.playback.audiolab.SpatialMode
import com.music.bitchord.playback.audiolab.SpatialSettings
import com.music.bitchord.playback.audiolab.StageSettings
import com.music.bitchord.playback.audiolab.VolumeCurveSettings
import com.music.openchord.desktop.audio.MpvAudioEngine
import com.music.openchord.desktop.audio.MpvAudioLabFilterGraph
import com.music.openchord.desktop.audio.MpvEvent
import com.music.openchord.desktop.audio.MpvIpcSession
import com.music.openchord.desktop.platform.DesktopSettingsStore
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopAudioLabTest {

    private lateinit var tempDir: Path

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("openchord-desktop-audiolab-test")
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun `MpvAudioLabFilterGraph returns empty af when idle and ordered lavfi stages when active`() {
        val idle = MpvAudioLabFilterGraph.build(AudioLabState())
        assertEquals("", idle.af)
        assertEquals(1.0, idle.speed, 1e-4)
        assertTrue(idle.audioPitchCorrection)
        assertEquals(1.0, idle.pitch, 1e-4)

        val activeState = AudioLabState(
            eq = LabEqSettings(
                enabled = true,
                nodes = listOf(
                    ParametricEqBand(frequency = 80.0, gain = 5.0, q = 0.71, filterType = FilterType.LSC),
                    ParametricEqBand(frequency = 1000.0, gain = -3.0, q = 1.41, filterType = FilterType.PK),
                    ParametricEqBand(frequency = 10_000.0, gain = 4.0, q = 0.71, filterType = FilterType.HSC),
                ),
                preamp = -2.0,
                autoPreamp = false,
            ),
            mixer = MixerState(
                enabled = true,
                buses = listOf(
                    MixBus(
                        id = 0,
                        name = "Main",
                        focus = BusFocus.All,
                        slots = listOf(MixSlot(1L, "stereo", listOf(1.3f, 0f))),
                    ),
                ),
            ),
            spatial = SpatialSettings(enabled = true, mode = SpatialMode.Crossfeed, cutoffHz = 700f, feedDb = 4.5f, amount = 1f),
            reverb = ReverbSettings(enabled = true).withPreset(ReverbPresets.All.first { it.id == "hall" }),
            eightD = EightDPresets.Balanced,
            loudness = LoudnessSettings(enabled = true, boostDb = 4f, compression = 0.4f),
            playback = LabPlaybackSettings(speed = 0.85f, preservePitch = false, pitchSemitones = 0f),
            volume = VolumeCurveSettings(enabled = true, exponent = 2.2f, limit = 0.8f),
        )

        val plan = MpvAudioLabFilterGraph.build(activeState)
        assertTrue(plan.af.startsWith("lavfi=["))
        assertTrue(plan.af.endsWith("]"))
        assertTrue(plan.af.contains("lowshelf=f=80.00"))
        assertTrue(plan.af.contains("equalizer=f=1000.00"))
        assertTrue(plan.af.contains("highshelf=f=10000.00"))
        assertTrue(plan.af.contains("volume=volume=-2.00dB"))
        assertTrue(plan.af.contains("crossfeed="))
        assertTrue(plan.af.contains("aecho="))
        assertTrue(plan.af.contains("apulsator="))
        assertTrue(plan.af.contains("acompressor="))
        assertTrue(plan.af.contains("alimiter="))

        // Verify canonical stage ordering in the filtergraph
        val eqIdx = plan.af.indexOf("equalizer=")
        val cfIdx = plan.af.indexOf("crossfeed=")
        val revIdx = plan.af.indexOf("aecho=")
        val eightDIdx = plan.af.indexOf("apulsator=")
        val loudIdx = plan.af.indexOf("acompressor=")
        assertTrue("Expected EQ -> Crossfeed -> Reverb -> 8D -> Loudness order", eqIdx < cfIdx && cfIdx < revIdx && revIdx < eightDIdx && eightDIdx < loudIdx)

        assertEquals(0.85, plan.speed, 1e-3)
        assertFalse(plan.audioPitchCorrection)
    }

    @Test
    fun `MpvAudioLabFilterGraph bypasses spatial crossfeed when 3D stage is active`() {
        val state = AudioLabState(
            stage = StageSettings(enabled = true),
            spatial = SpatialSettings(enabled = true, mode = SpatialMode.Crossfeed, mono = true),
        )
        val plan = MpvAudioLabFilterGraph.build(state)
        assertTrue(plan.af.contains("extrastereo="))
        assertTrue(plan.af.contains("pan=stereo|c0=0.5*c0+0.5*c1"))
        assertFalse("Crossfeed should be bypassed while 3D Stage is active", plan.af.contains("crossfeed="))
    }

    @Test(timeout = 10_000L)
    fun `MpvAudioEngine applyAudioLab dispatches af, pitch, speed, and nonlinear volume curve over IPC`(): Unit = runBlocking {
        val session = RecordingMpvSession()
        val engine = MpvAudioEngine(
            sessionFactory = { session },
            externalScope = this,
        )
        try {
            engine.loadTrack(generation = 1L, url = "https://example.com/track.m4a")
            engine.setVolume(0.5f)
            awaitCondition { session.commands.any { it.getOrNull(1) == "volume" } }
            session.commands.clear()

            val labState = AudioLabState(
                reverb = ReverbSettings(enabled = true).withPreset(ReverbPresets.All.first { it.id == "plate" }),
                playback = LabPlaybackSettings(speed = 1.25f, preservePitch = true, pitchSemitones = 2f),
                volume = VolumeCurveSettings(enabled = true, exponent = 2.0f, limit = 0.8f),
            )
            engine.applyAudioLab(labState)

            awaitCondition {
                session.commands.any { it.getOrNull(1) == "af" } &&
                    session.commands.any { it.getOrNull(1) == "audio-pitch-correction" } &&
                    session.commands.any { it.getOrNull(1) == "pitch" } &&
                    session.commands.any { it.getOrNull(1) == "speed" } &&
                    session.commands.any { it.getOrNull(1) == "volume" }
            }

            val afCmd = session.commands.last { it.getOrNull(1) == "af" }
            assertTrue(afCmd[2].contains("aecho="))
            val volCmd = session.commands.last { it.getOrNull(1) == "volume" }
            // logical volume 0.5 -> 0.8 * 0.5^2 * 100 = 20.0
            assertEquals(20.0, volCmd[2].toDouble(), 0.1)
            // Logical UI slider volume must stay 0.5f
            assertEquals(0.5f, engine.state.value.volume, 1e-4f)
        } finally {
            engine.shutdown()
        }
    }

    @Test
    fun `DesktopSettingsStore persists and reloads full AudioLabState`() {
        val file = tempDir.resolve("settings.json")
        val store1 = DesktopSettingsStore(file)
        val rockNodes = LabEqPresets.BuiltIn.first { it.id == "rock" }.nodes
        val saved = AudioLabState(
            eq = LabEqSettings(enabled = true, presetId = "rock", nodes = rockNodes, preamp = -2.5),
            eightD = EightDPresets.Extreme,
            volume = VolumeCurveSettings(enabled = true, exponent = 3.2f, limit = 0.75f),
            mixer = MixerState(
                enabled = true,
                buses = listOf(MixBus(0, "Main", slots = listOf(MixSlot(1L, "eq", MixerBuiltIns.find("eq")!!.defaults)))),
            ),
        )
        store1.setAudioLabState(saved)

        val store2 = DesktopSettingsStore(file)
        assertEquals(saved, store2.audioLabState.value)
    }

    @Test(timeout = 10_000L)
    fun `DesktopViewModel audioLabController updates settings store and dispatches mpv IPC`(): Unit = runBlocking {
        val store = DesktopSettingsStore(tempDir.resolve("vm-settings.json"))
        val session = RecordingMpvSession()
        val vmScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = MpvAudioEngine(sessionFactory = { session }, externalScope = vmScope)
        val vm = DesktopViewModel(
            settings = store,
            engine = engine,
            externalScope = vmScope,
            autoLoadHome = false,
            discordPresence = null,
        )
        try {
            engine.loadTrack(generation = 1L, url = "https://example.com/song.opus")
            awaitCondition { session.commands.isNotEmpty() }
            session.commands.clear()

            vm.audioLabController.updateEightD { EightDPresets.Chill }
            assertTrue(store.audioLabState.value.eightD.enabled)
            awaitCondition {
                session.commands.any { it.getOrNull(1) == "af" && it.getOrNull(2)?.contains("apulsator=") == true }
            }
        } finally {
            vm.close()
            vmScope.cancel()
        }
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) delay(15L)
        }
    }

    private class RecordingMpvSession : MpvIpcSession {
        private val _events = MutableSharedFlow<MpvEvent>(
            replay = 0,
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val events: SharedFlow<MpvEvent> = _events.asSharedFlow()
        val commands = CopyOnWriteArrayList<List<String>>()

        override suspend fun sendCommand(vararg args: JsonElement): JsonElement {
            commands.add(args.map { it.jsonPrimitive.content })
            return JsonNull
        }

        override suspend fun observeProperty(id: Int, name: String) = Unit

        override fun close() = Unit
    }
}
