package com.music.bitchord.data.sources.builtin

import kotlinx.coroutines.runBlocking
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedSourceManagerTest {

    private fun encryptSaavn(plain: String): String {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec("38346591".toByteArray(), "DES"))
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray()))
    }

    private fun fakeFlac(): ByteArray {
        val b = ByteArray(42)
        b[0] = 'f'.code.toByte(); b[1] = 'L'.code.toByte(); b[2] = 'a'.code.toByte(); b[3] = 'C'.code.toByte()
        b[7] = 34
        val sr = 44_100; val bps = 16
        b[18] = ((sr ushr 12) and 0xFF).toByte()
        b[19] = ((sr ushr 4) and 0xFF).toByte()
        b[20] = (((sr and 0x0F) shl 4) or (1 shl 1) or (((bps - 1) ushr 4) and 0x01)).toByte()
        b[21] = (((bps - 1) and 0x0F) shl 4).toByte()
        return b
    }

    private fun makeTestHttp(): ModuleHttpClient {
        val saavnEnc = encryptSaavn("https://aac.saavncdn.com/1/lights_96.mp4")
        val monoManifest = Base64.getEncoder().encodeToString(
            """{"urls":["https://cdn.mono.test/lights.flac"]}""".toByteArray(),
        )
        return ModuleHttpClient { req ->
            when {
                req.url.contains("tracks.monochrome.st/search/tracks") -> ModuleHttpResponse(
                    200,
                    """{"tracks":[{"id":"10","title":"Blinding Lights","duration":200,"artist":"The Weeknd"}]}""".toByteArray(),
                )
                req.url.endsWith("tracks.monochrome.st/track/10") -> ModuleHttpResponse(206, fakeFlac())
                req.url.contains("jiosaavn.com") -> ModuleHttpResponse(
                    200,
                    """{"results":[{"id":"j1","title":"Blinding Lights","more_info":{"duration":"200","320kbps":"true","encrypted_media_url":"$saavnEnc","artistMap":{"primary_artists":[{"name":"The Weeknd"}]}}}]}""".toByteArray(),
                )
                req.url.endsWith("_320.mp4") -> ModuleHttpResponse(206, byteArrayOf(1, 2))
                else -> ModuleHttpResponse(404, ByteArray(0))
            }
        }
    }

    @Test
    fun resolvesInPriorityOrderAndRespectsReorderAndMaxKbps() = runBlocking {
        val manager = SharedSourceManager(http = makeTestHttp())
        manager.setEnabled(JioSaavnClient.ID, true)
        val defaultIds = manager.configs.value.map { it.id }
        assertEquals(
            listOf(
                MonochromeClient.ID,
                AppleMusicClient.ID,
                JioSaavnClient.ID,
                "youtube",
            ),
            defaultIds,
        )

        val query = BuiltInTrackQuery(title = "Blinding Lights", artists = listOf("The Weeknd"), durationMs = 200_000L)

        // Default order: Monochrome wins for lossless (maxKbps = Int.MAX_VALUE)
        val first = manager.resolveForPlayback(query, maxKbps = Int.MAX_VALUE, allowDrmHls = false)
        assertNotNull(first)
        assertEquals(MonochromeClient.ID, first.sourceId)

        // Bandwidth cap (320 kbps): skips lossless Monochrome, picks JioSaavn
        val capped = manager.resolveForPlayback(query, maxKbps = 320, allowDrmHls = false)
        assertNotNull(capped)
        assertEquals(JioSaavnClient.ID, capped.sourceId)

        // Reorder JioSaavn ahead of Monochrome: JioSaavn wins even at lossless ceiling
        manager.reorder(
            listOf(
                JioSaavnClient.ID,
                MonochromeClient.ID,
                AppleMusicClient.ID,
                "youtube",
            ),
        )
        val reordered = manager.resolveForPlayback(query, maxKbps = Int.MAX_VALUE, allowDrmHls = false)
        assertNotNull(reordered)
        assertEquals(JioSaavnClient.ID, reordered.sourceId)

        // Move YouTube to top -> returns null so caller falls back to YouTube directly
        manager.reorder(
            listOf(
                "youtube",
                JioSaavnClient.ID,
                MonochromeClient.ID,
                AppleMusicClient.ID,
            ),
        )
        assertNull(manager.resolveForPlayback(query, maxKbps = Int.MAX_VALUE, allowDrmHls = false))
    }

    @Test
    fun persistsJsonRoundTripAddsJsModuleAndRunsHealthCheck() = runBlocking {
        val manager = SharedSourceManager(http = makeTestHttp())
        val added = manager.addJsModule("Community FLAC", "https://mods.example.com/index.json", "Custom JS source")
        assertEquals(SharedSourceKind.JS_MODULE, added.kind)

        manager.setPick(JioSaavnClient.ID, JioSaavnClient.CHOICE_QUALITY, JioSaavnClient.OPTION_160)
        val json = manager.exportToJson()

        val restored = SharedSourceManager(http = makeTestHttp())
        restored.loadFromJson(json)
        assertTrue(restored.configs.value.any { it.id == added.id && it.baseUrl == "https://mods.example.com/index.json" })
        assertEquals(
            JioSaavnClient.OPTION_160,
            restored.configs.value.first { it.id == JioSaavnClient.ID }.pickedQuality,
        )

        val steps = mutableListOf<ModuleDiagnosticStep>()
        val diag = manager.diagnose(
            MonochromeClient.ID,
            BuiltInTrackQuery(title = "Blinding Lights", artists = listOf("The Weeknd"), durationMs = 200_000L),
        ) { steps += it }
        assertIs<BuiltInResolveResult.Found>(diag)
        assertTrue(steps.any { it.ok == true })
        assertTrue(manager.activeSourcesLine().contains("Monochrome"))
    }

    @Test
    fun parsesModuleCatalogJson() {
        val parsed = ModuleCatalogClient.parseCatalogJson(
            """
            {
              "modules": [
                {
                  "id": "example-spine",
                  "name": "Example Spine",
                  "url": "https://example.com/index.json",
                  "description": "Lossless catalog",
                  "adds": ["audio_source", "lyrics"]
                }
              ]
            }
            """.trimIndent(),
        )
        assertEquals(1, parsed.size)
        assertEquals("Example Spine", parsed.first().name)
        assertTrue(ModuleCatalogClient.ModuleFeatureKind.AUDIO_SOURCE in parsed.first().adds)
        assertTrue(ModuleCatalogClient.builtInCatalogSuggestions.isNotEmpty())
    }
}
