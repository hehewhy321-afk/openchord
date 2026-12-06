package com.music.bitchord.data.sources.builtin

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JioSaavnClientTest {

    private fun encryptSaavnUrl(plain: String): String {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec("38346591".toByteArray(Charsets.UTF_8), "DES"))
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun decryptsDesEcbPkcs5UrlAndRejectsCorruptBase64() {
        val client = JioSaavnClient(storage = InMemoryModuleStore(), http = { ModuleHttpResponse(200, ByteArray(0)) })
        val expected = "https://aac.saavncdn.com/123/abc_96.mp4"
        val encrypted = encryptSaavnUrl(expected)

        assertEquals(expected, client.decryptMediaUrl(encrypted))
        assertNull(client.decryptMediaUrl("not-valid-base64!!!"))
    }

    @Test
    fun selectsQualityRespectingHas320AndUserPick() {
        val client = JioSaavnClient(storage = InMemoryModuleStore(), http = { ModuleHttpResponse(200, ByteArray(0)) })

        assertEquals(320, client.wantedKbps(JioSaavnClient.OPTION_320, has320 = true))
        assertEquals(160, client.wantedKbps(JioSaavnClient.OPTION_320, has320 = false))
        assertEquals(160, client.wantedKbps(JioSaavnClient.OPTION_160, has320 = true))
        assertEquals(96, client.wantedKbps(JioSaavnClient.OPTION_96, has320 = true))
        assertEquals(320, client.choices.first().options.size.let { if (it == 3) 320 else 0 })
    }

    @Test
    fun streamAtProbesRangeAndFallsBackWhenCdnReturns404() {
        val seenRanges = mutableListOf<String?>()
        val okClient = JioSaavnClient(storage = InMemoryModuleStore(), http = { req ->
            seenRanges += req.headers["Range"]
            ModuleHttpResponse(206, byteArrayOf(0, 1))
        })
        val promoted = okClient.streamAt("https://aac.saavncdn.com/123/track_96.mp4", 320)
        assertEquals("https://aac.saavncdn.com/123/track_320.mp4", promoted.url)
        assertEquals(320, promoted.kbps)
        assertEquals(listOf<String?>("bytes=0-1"), seenRanges)

        val missingClient = JioSaavnClient(storage = InMemoryModuleStore(), http = {
            ModuleHttpResponse(404, ByteArray(0))
        })
        val fallback = missingClient.streamAt("https://aac.saavncdn.com/123/track_96.mp4", 320)
        assertEquals("https://aac.saavncdn.com/123/track_96.mp4", fallback.url)
        assertEquals(96, fallback.kbps)
    }

    @Test
    fun unescapesHtmlEntities() {
        val client = JioSaavnClient(storage = InMemoryModuleStore(), http = { ModuleHttpResponse(200, ByteArray(0)) })
        assertEquals(
            """Rock & Roll "Live" '99""",
            client.unescape("Rock &amp; Roll &quot;Live&quot; &#039;99"),
        )
    }

    @Test
    fun resolvesTrackEndToEndAndReportsHealthSteps() {
        val encrypted = encryptSaavnUrl("https://aac.saavncdn.com/777/blinding_96.mp4")
        val searchJson = """
            {
              "results": [
                {
                  "id": "s1",
                  "title": "Blinding Lights",
                  "explicit_content": "1",
                  "image": "https://c.saavncdn.com/art_150x150.jpg",
                  "more_info": {
                    "duration": "200",
                    "album": "After Hours",
                    "320kbps": "true",
                    "encrypted_media_url": "$encrypted",
                    "artistMap": {
                      "primary_artists": [{"name": "The Weeknd"}]
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val client = JioSaavnClient(storage = InMemoryModuleStore(), http = { req ->
            when {
                req.url.contains("search.getResults") -> ModuleHttpResponse(200, searchJson.toByteArray())
                req.url.endsWith("_320.mp4") && req.headers["Range"] == "bytes=0-1" ->
                    ModuleHttpResponse(206, byteArrayOf(0x00, 0x00))
                else -> ModuleHttpResponse(404, ByteArray(0))
            }
        })

        val steps = mutableListOf<ModuleDiagnosticStep>()
        val result = client.resolve(
            track = BuiltInTrackQuery(
                title = "Blinding Lights",
                artists = listOf("The Weeknd"),
                durationMs = 200_000L,
            ),
            picks = mapOf(JioSaavnClient.CHOICE_QUALITY to JioSaavnClient.OPTION_320),
            report = { steps += it },
        )

        val found = assertIs<BuiltInResolveResult.Found>(result)
        assertEquals("https://aac.saavncdn.com/777/blinding_320.mp4", found.stream.url)
        assertEquals(320, found.stream.format.kbps)
        assertEquals("AAC 320", found.stream.qualityLabel)
        assertTrue(steps.any { it.name == "Find the song" && it.ok == true })
        assertTrue(steps.any { it.name == "Stream" && it.ok == true && it.detail.contains("320") })
    }
}
