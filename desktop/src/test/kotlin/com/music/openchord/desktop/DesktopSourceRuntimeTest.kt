package com.music.openchord.desktop

import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.builtin.AppleMusicClient
import com.music.bitchord.data.sources.builtin.BuiltInResolveResult
import com.music.bitchord.data.sources.builtin.BuiltInTrackQuery
import com.music.bitchord.data.sources.builtin.JioSaavnClient
import com.music.bitchord.data.sources.builtin.ModuleDiagnosticStep
import com.music.bitchord.data.sources.builtin.ModuleHttpClient
import com.music.bitchord.data.sources.builtin.ModuleHttpResponse
import com.music.bitchord.data.sources.builtin.MonochromeClient
import com.music.openchord.desktop.platform.DesktopPaths
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopSourceRuntime
import com.music.openchord.desktop.platform.DesktopStreamHooks
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSourceRuntimeTest {

    private fun encryptSaavn(plain: String): String {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec("38346591".toByteArray(), "DES"))
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray()))
    }

    private fun fakeFlac(): ByteArray {
        val b = ByteArray(42)
        b[0] = 'f'.code.toByte(); b[1] = 'L'.code.toByte(); b[2] = 'a'.code.toByte(); b[3] = 'C'.code.toByte()
        b[7] = 34
        val sr = 48_000; val bps = 24
        b[18] = ((sr ushr 12) and 0xFF).toByte()
        b[19] = ((sr ushr 4) and 0xFF).toByte()
        b[20] = (((sr and 0x0F) shl 4) or (1 shl 1) or (((bps - 1) ushr 4) and 0x01)).toByte()
        b[21] = (((bps - 1) and 0x0F) shl 4).toByte()
        return b
    }

    private fun fakeHttp(): ModuleHttpClient {
        val saavnEnc = encryptSaavn("https://aac.saavncdn.com/9/starboy_96.mp4")
        return ModuleHttpClient { req ->
            when {
                req.url.contains("tracks.monochrome.st/search/tracks") -> ModuleHttpResponse(
                    200,
                    """{"tracks":[{"id":"55","title":"Starboy","duration":230,"artistNames":["The Weeknd"]}]}""".toByteArray(),
                )
                req.url.endsWith("tracks.monochrome.st/track/55") -> ModuleHttpResponse(206, fakeFlac())
                req.url.contains("jiosaavn.com") -> ModuleHttpResponse(
                    200,
                    """{"results":[{"id":"js55","title":"Starboy","more_info":{"duration":"230","320kbps":"true","encrypted_media_url":"$saavnEnc","artistMap":{"primary_artists":[{"name":"The Weeknd"}]}}}]}""".toByteArray(),
                )
                req.url.endsWith("_320.mp4") -> ModuleHttpResponse(206, byteArrayOf(1, 2))
                else -> ModuleHttpResponse(404, ByteArray(0))
            }
        }
    }

    @Test
    fun persistsSourceOrderAndPicksAcrossSettingsReload() {
        val tmp = Files.createTempDirectory("openchord-src-settings")
        val settingsFile = tmp.resolve("settings.json")
        val store1 = DesktopSettingsStore(settingsFile)
        val mgr1 = DesktopSourceRuntime.createManager(store1, fakeHttp())

        mgr1.setEnabled(JioSaavnClient.ID, true)
        mgr1.setPick(JioSaavnClient.ID, JioSaavnClient.CHOICE_QUALITY, JioSaavnClient.OPTION_160)
        mgr1.setPick(AppleMusicClient.ID, AppleMusicClient.CHOICE_REGION, "jp")
        mgr1.moveBy(JioSaavnClient.ID, -2) // Move JioSaavn to #1
        mgr1.addJsModule("Custom Spine", "https://mods.example.com/index.json")

        val store2 = DesktopSettingsStore(settingsFile)
        val mgr2 = DesktopSourceRuntime.createManager(store2, fakeHttp())

        assertEquals(JioSaavnClient.ID, mgr2.configs.value.first().id)
        assertEquals(
            JioSaavnClient.OPTION_160,
            mgr2.configs.value.first { it.id == JioSaavnClient.ID }.pickedQuality,
        )
        assertEquals(
            "jp",
            mgr2.configs.value.first { it.id == AppleMusicClient.ID }.pickedRegion,
        )
        assertTrue(mgr2.configs.value.any { it.baseUrl == "https://mods.example.com/index.json" })
    }

    @Test
    fun resolvesHigherQualitySourcesAheadOfYouTubeAndRunsHealthCheck() = runBlocking {
        val tmp = Files.createTempDirectory("openchord-src-resolve")
        val store = DesktopSettingsStore(tmp.resolve("settings.json"))
        val mgr = DesktopSourceRuntime.createManager(store, fakeHttp())
        mgr.setEnabled(JioSaavnClient.ID, true)

        val song = Song(
            videoId = "yt123456789",
            title = "Starboy",
            artist = "The Weeknd",
            thumbnailUrl = "",
            durationText = "3:50",
            fromAutoplay = false,
        )

        // Default priority: Monochrome resolves lossless 24-bit/48kHz FLAC
        val lossless = DesktopSourceRuntime.resolveForSong(song, maxKbps = Int.MAX_VALUE, sourceManager = mgr)
        assertNotNull(lossless)
        assertEquals(MonochromeClient.ID, lossless.sourceId)
        assertEquals("flac", lossless.stream.format.codec)

        // Bandwidth cap (320 kbps): skips Monochrome FLAC -> JioSaavn 320 kbps
        val capped = DesktopSourceRuntime.resolveForSong(song, maxKbps = 320, sourceManager = mgr)
        assertNotNull(capped)
        assertEquals(JioSaavnClient.ID, capped.sourceId)
        assertEquals(320, capped.stream.format.kbps)

        // Move YouTube ahead of everything -> returns null to fall back to YouTube
        mgr.reorder(listOf("youtube", MonochromeClient.ID, JioSaavnClient.ID, AppleMusicClient.ID))
        assertNull(DesktopSourceRuntime.resolveForSong(song, maxKbps = Int.MAX_VALUE, sourceManager = mgr))

        // Health check emits passing steps
        val steps = mutableListOf<ModuleDiagnosticStep>()
        val diag = mgr.diagnose(
            MonochromeClient.ID,
            BuiltInTrackQuery(title = "Starboy", artists = listOf("The Weeknd"), durationMs = 230_000L),
        ) { steps += it }
        assertIs<BuiltInResolveResult.Found>(diag)
        assertTrue(steps.any { it.name == "Stream" && it.ok == true })
    }

    @Test
    fun streamHooksReportsConfiguredDesktopSourcesLine() {
        val tmp = Files.createTempDirectory("openchord-src-hooks")
        val dirs = DesktopPaths.Directories(
            configDir = tmp.resolve("config"),
            dataDir = tmp.resolve("data"),
            cacheDir = tmp.resolve("cache"),
        )
        val settings = DesktopSettingsStore(dirs.configDir.resolve("settings.json"))
        DesktopStreamHooks.install(dirs, settings)

        val line = TrackLog.sourcesLine().orEmpty()
        assertTrue(line.contains("Monochrome"), "Expected Monochrome in sourcesLine: $line")
        assertTrue(line.contains("YouTube"), "Expected YouTube in sourcesLine: $line")
        assertTrue(line.contains("(desktop)"), "Expected (desktop) suffix in sourcesLine: $line")
    }
}
