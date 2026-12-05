package com.music.openchord.desktop.os

import com.music.openchord.desktop.platform.writeTextAtomically
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.messages.ExportedObject
import org.freedesktop.dbus.types.Variant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopOsIntegrationTest {

    private fun recordingCallbacks(events: MutableList<String>) = MediaTransportCallbacks(
        onPlay = { events += "play" },
        onPause = { events += "pause" },
        onPlayPause = { events += "play_pause" },
        onNext = { events += "next" },
        onPrevious = { events += "previous" },
        onStop = { events += "stop" },
        onSeekOffsetUs = { offset -> events += "seek:$offset" },
    )

    @Test
    fun `PlatformMediaKeysBridge selects bridge type by OS name`() {
        assertTrue(PlatformMediaKeysBridge.create("Linux") is MprisService)
        assertTrue(PlatformMediaKeysBridge.create("Windows 11") is SmtcBridge)
        assertTrue(PlatformMediaKeysBridge.create("Mac OS X") === NoOpMediaKeysBridge)
    }

    @Test
    fun `MprisService start update and close are safe when headless or non-Linux`() {
        val events = mutableListOf<String>()
        val service = MprisService(osName = "Windows 11", isHeadless = { true })

        service.start(recordingCallbacks(events))
        service.updateNowPlaying(
            title = "Track One",
            artist = "Artist One",
            album = "Album One",
            artUrl = "https://example.com/art.jpg",
            trackId = "vid-123",
            durationUs = 180_000_000L,
            isPlaying = true,
        )
        service.updatePosition(45_000_000L)
        service.close()
        service.close()

        assertTrue(events.isEmpty())
    }

    @Test
    fun `SmtcBridge start update and close are safe when headless or non-Windows`() {
        val events = mutableListOf<String>()
        val nonWindowsBridge = SmtcBridge(osName = "Linux", isHeadless = { false })
        nonWindowsBridge.start(recordingCallbacks(events))
        nonWindowsBridge.updateNowPlaying("T", "A", null, null, "1", 1000L, true)
        nonWindowsBridge.updatePosition(500L)
        nonWindowsBridge.close()

        val headlessWindowsBridge = SmtcBridge(osName = "Windows 11", isHeadless = { true })
        headlessWindowsBridge.start(recordingCallbacks(events))
        headlessWindowsBridge.updateNowPlaying("T", "A", null, null, "1", 1000L, false)
        headlessWindowsBridge.updatePosition(0L)
        headlessWindowsBridge.close()
        headlessWindowsBridge.close()

        assertTrue(events.isEmpty())
    }

    @Test
    fun `current OS bridge lifecycle is headless safe`() {
        val bridge = PlatformMediaKeysBridge.create()
        val events = mutableListOf<String>()
        bridge.start(recordingCallbacks(events))
        bridge.updateNowPlaying("Song", "Artist", "Album", null, "track-1", 120_000_000L, false)
        bridge.updatePosition(10_000_000L)
        bridge.close()
    }

    @Test
    fun `MPRIS metadata and property builders format spec-compliant values`() {
        val service = MprisService(osName = "Linux", isHeadless = { true })
        service.updateNowPlaying(
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            artUrl = "https://example.com/cover.png",
            trackId = "track-42!",
            durationUs = 243_000_000L,
            isPlaying = true,
        )
        service.updatePosition(12_345_000L)

        val playerProps = service.exportedObject.GetAll(MprisService.PLAYER_INTERFACE)
        assertEquals("Playing", playerProps["PlaybackStatus"]?.value)
        assertEquals(12_345_000L, playerProps["Position"]?.value)
        assertEquals(true, playerProps["CanControl"]?.value)
        assertEquals(true, playerProps["CanPlay"]?.value)
        assertEquals(true, playerProps["CanPause"]?.value)
        assertEquals(true, playerProps["CanGoNext"]?.value)
        assertEquals(true, playerProps["CanGoPrevious"]?.value)
        assertEquals(true, playerProps["CanSeek"]?.value)

        @Suppress("UNCHECKED_CAST")
        val metadata = playerProps["Metadata"]?.value as Map<String, Variant<*>>
        val trackPath = metadata["mpris:trackid"]?.value as DBusPath
        assertTrue(trackPath.path.startsWith("/org/mpris/MediaPlayer2/Track/"))
        assertEquals(243_000_000L, metadata["mpris:length"]?.value)
        assertEquals("Midnight City", metadata["xesam:title"]?.value)
        assertEquals(listOf("M83"), metadata["xesam:artist"]?.value)
        assertEquals("Hurry Up, We're Dreaming", metadata["xesam:album"]?.value)
        assertEquals("https://example.com/cover.png", metadata["mpris:artUrl"]?.value)

        val rootProps = service.exportedObject.GetAll(MprisService.ROOT_INTERFACE)
        assertEquals("OpenChord", rootProps["Identity"]?.value)
        assertEquals("openchord", rootProps["DesktopEntry"]?.value)
    }

    @Test
    fun `MPRIS exported D-Bus object dispatches transport methods and passes ExportedObject introspection`() {
        val events = mutableListOf<String>()
        val service = MprisService(osName = "Linux", isHeadless = { true })
        service.start(recordingCallbacks(events))

        val exported = ExportedObject(service.exportedObject, false)
        assertTrue(exported.methods.isNotEmpty())
        assertTrue(exported.introspectiondata.contains(MprisService.ROOT_INTERFACE))
        assertTrue(exported.introspectiondata.contains(MprisService.PLAYER_INTERFACE))

        service.exportedObject.Play()
        service.exportedObject.Pause()
        service.exportedObject.PlayPause()
        service.exportedObject.Next()
        service.exportedObject.Previous()
        service.exportedObject.Stop()
        service.exportedObject.Seek(5_000_000L)
        service.exportedObject.Seek(-2_500_000L)

        assertEquals(
            listOf(
                "play",
                "pause",
                "play_pause",
                "next",
                "previous",
                "stop",
                "seek:5000000",
                "seek:-2500000",
            ),
            events,
        )
    }

    @Test
    fun `Windows hotkey ID dispatch maps all media keys and ignores unknown IDs`() {
        val events = mutableListOf<String>()
        val callbacks = recordingCallbacks(events)

        assertTrue(SmtcBridge.dispatchHotkey(SmtcBridge.HOTKEY_PLAY_PAUSE, callbacks))
        assertTrue(SmtcBridge.dispatchHotkey(SmtcBridge.HOTKEY_NEXT, callbacks))
        assertTrue(SmtcBridge.dispatchHotkey(SmtcBridge.HOTKEY_PREV, callbacks))
        assertTrue(SmtcBridge.dispatchHotkey(SmtcBridge.HOTKEY_STOP, callbacks))
        assertFalse(SmtcBridge.dispatchHotkey(999, callbacks))

        assertEquals(listOf("play_pause", "next", "previous", "stop"), events)
    }

    @Test
    fun `TrayController isSupported guards headless and unsupported system tray`() {
        assertFalse(TrayController.isSupported(headless = true, systemTraySupported = { true }))
        assertFalse(TrayController.isSupported(headless = false, systemTraySupported = { false }))
        assertFalse(
            TrayController.isSupported(
                headless = false,
                systemTraySupported = { throw UnsupportedOperationException("no tray") },
            ),
        )
        assertTrue(TrayController.isSupported(headless = false, systemTraySupported = { true }))

        assertEquals("OpenChord", TrayController.buildTooltip(null))
        assertEquals("OpenChord — Track", TrayController.buildTooltip("Track"))
        assertEquals("Pause", TrayController.playPauseLabel(isPlaying = true))
        assertEquals("Play", TrayController.playPauseLabel(isPlaying = false))
        assertEquals(32f, TrayController.createTrayIconPainter().intrinsicSize.width)
        assertEquals(32f, TrayController.createTrayIconPainter().intrinsicSize.height)
    }

    @Test
    fun `DesktopFilePicker returns null cleanly when headless`() {
        assertNull(DesktopFilePicker.pickDirectory(title = "Folder", isHeadless = { true }))
        assertNull(DesktopFilePicker.pickOpenFile(title = "Open", isHeadless = { true }))
        assertNull(
            DesktopFilePicker.pickSaveFile(
                title = "Save",
                defaultName = "openchord-backup.json",
                initialDir = Path.of("."),
                isHeadless = { true },
            ),
        )
    }

    @Test
    fun `DesktopInstanceLock enforces single primary instance, signals SHOW, and cleanly releases on close`() {
        val dir = Files.createTempDirectory("openchord-lock-test")
        try {
            val wakeLatch = CountDownLatch(1)
            val primary = DesktopInstanceLock.tryAcquire(dir) { wakeLatch.countDown() }
            assertNotNull(primary)

            val secondary = DesktopInstanceLock.tryAcquire(dir)
            assertNull(secondary)
            assertTrue("Expected secondary launch to wake primary instance", wakeLatch.await(2, TimeUnit.SECONDS))

            primary!!.close()
            val restarted = DesktopInstanceLock.tryAcquire(dir)
            assertNotNull("Expected new instance after clean close to re-acquire lock", restarted)
            restarted!!.close()
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `writeTextAtomically handles repeated rapid overwrites cleanly without leaving tmp files`() {
        val dir = Files.createTempDirectory("openchord-atomic-test")
        val target = dir.resolve("state.json")
        try {
            repeat(25) { i ->
                writeTextAtomically(target, """{"iteration":$i}""")
            }
            assertEquals("""{"iteration":24}""", Files.readString(target))
            val leftovers = Files.list(dir).use { s -> s.filter { it.fileName.toString().endsWith(".tmp") }.count() }
            assertEquals(0L, leftovers)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }
}
