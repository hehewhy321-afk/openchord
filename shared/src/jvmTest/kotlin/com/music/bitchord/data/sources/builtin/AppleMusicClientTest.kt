package com.music.bitchord.data.sources.builtin

import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AppleMusicClientTest {

    private fun fakeJwt(expEpochSec: Long): String {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"ES256"}""".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"exp":$expEpochSec}""".toByteArray())
        return "$header.$payload.sig"
    }

    @Test
    fun exposesQualityAndRegionChoicesAndAccountLifecycle() {
        val devToken = fakeJwt(4_000_000_000L)
        val mediaUserToken = "mut-1234567890-abcdef1234567890"
        val store = InMemoryModuleStore()
        val client = AppleMusicClient(storage = store, http = { req ->
            if (req.url.endsWith("/v1/me/storefront")) {
                assertEquals("Bearer $devToken", req.headers["Authorization"])
                assertEquals(mediaUserToken, req.headers["Media-User-Token"])
                ModuleHttpResponse(200, """{"data":[{"id":"us","attributes":{"name":"United States"}}]}""".toByteArray())
            } else {
                ModuleHttpResponse(404, ByteArray(0))
            }
        })

        assertEquals(2, client.choices.size)
        assertEquals(AppleMusicClient.CHOICE_QUALITY, client.choices[0].id)
        assertEquals(AppleMusicClient.CHOICE_REGION, client.choices[1].id)
        assertTrue(client.choices[1].options.size >= 17)

        assertIs<ModuleAccountState.SignedOut>(client.accountState())

        // Authorization alone isn't ready until Media-User-Token is also captured
        client.onSignInHeader("Authorization", "Bearer $devToken")
        assertTrue(client.onSignInHeader("Media-User-Token", mediaUserToken))

        val verified = client.verifyAccount()
        val signedIn = assertIs<ModuleAccountState.SignedIn>(verified)
        assertTrue(signedIn.label.contains("US") || signedIn.label.contains("United States"))
        assertEquals("us", client.storefront)

        client.signOut()
        assertIs<ModuleAccountState.SignedOut>(client.accountState())
    }

    @Test
    fun parsesCookiesAndPageProbeTokens() {
        val devToken = fakeJwt(4_000_000_000L)
        val client = AppleMusicClient(storage = InMemoryModuleStore(), http = { ModuleHttpResponse(404, ByteArray(0)) })

        client.onAppleCookies("foo=bar; media-user-token=mut_cookie_token_value_123456; baz=1")
        assertEquals("mut_cookie_token_value_123456", client.userToken)

        assertTrue(client.onApplePageProbe("""{"dev":"$devToken"}"""))
        assertEquals(devToken, client.developerTokenStored)
    }

    @Test
    fun rewritesLegacyHlsWithWidevinePssh() {
        val keyId = ByteArray(16) { (it + 1).toByte() }
        val keyUri = "data:text/plain;base64," + Base64.getEncoder().encodeToString(keyId)
        val rawMedia = """
            #EXTM3U
            #EXT-X-VERSION:4
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="$keyUri"
            #EXTINF:6.0,
            seg1.mp4
            #EXTINF:6.0,
            seg2.mp4
        """.trimIndent()

        val legacy = AppleHls.legacyKey(rawMedia)
        assertNotNull(legacy)
        assertContentEquals(keyId, legacy.second)

        val pssh = AppleHls.psshFor(keyId)
        assertContentEquals(keyId, AppleHls.keyIdOf(pssh))

        val rewritten = AppleHls.rewriteLegacy(rawMedia, "https://cdn.apple.test/hls/media.m3u8", legacy.first, pssh)
        assertTrue(rewritten.contains(AppleHls.WIDE_VINE_KEY_FORMAT))
        assertTrue(rewritten.contains("https://cdn.apple.test/hls/seg1.mp4"))
        assertEquals(2, AppleHls.segmentCount(rewritten))
    }

    @Test
    fun resolvesIsrcTrackToHlsStreamWithWidevineLicenseCallback() {
        val devToken = fakeJwt(4_000_000_000L)
        val keyId = ByteArray(16) { (it + 10).toByte() }
        val keyUri = "data:text/plain;base64," + Base64.getEncoder().encodeToString(keyId)
        val licenseBytes = byteArrayOf(1, 2, 3, 4)

        val masterPlaylist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=268000,AVERAGE-BANDWIDTH=256000,AUDIO="aac"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aac",NAME="Audio",URI="audio_256.m3u8"
        """.trimIndent()
        val mediaPlaylist = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="$keyUri"
            #EXTINF:6.0,
            chunk0.m4s
        """.trimIndent()

        val client = AppleMusicClient(storage = InMemoryModuleStore(), http = { req ->
            when {
                req.url.endsWith("/v1/me/storefront") ->
                    ModuleHttpResponse(200, """{"data":[{"id":"us","attributes":{"name":"United States"}}]}""".toByteArray())
                req.url.contains("filter[isrc]=USUG11904206") ->
                    ModuleHttpResponse(
                        200,
                        """
                        {
                          "data": [{
                            "id": "1488408568",
                            "attributes": {
                              "name": "Blinding Lights",
                              "artistName": "The Weeknd",
                              "albumName": "After Hours",
                              "durationInMillis": 200040,
                              "isrc": "USUG11904206"
                            }
                          }]
                        }
                        """.trimIndent().toByteArray(),
                    )
                req.url.contains("webPlayback") ->
                    ModuleHttpResponse(
                        200,
                        """
                        {
                          "songList": [{
                            "assets": [{
                              "flavor": "28:ctrp256",
                              "URL": "https://stream.apple.test/audio_256.m3u8"
                            }]
                          }]
                        }
                        """.trimIndent().toByteArray(),
                    )
                req.url == "https://stream.apple.test/audio_256.m3u8" ->
                    ModuleHttpResponse(200, mediaPlaylist.toByteArray())
                req.url.contains("acquireWebPlaybackLicense") ->
                    ModuleHttpResponse(
                        200,
                        """{"status":0,"license":"${Base64.getEncoder().encodeToString(licenseBytes)}"}""".toByteArray(),
                    )
                else -> ModuleHttpResponse(404, ByteArray(0))
            }
        })
        client.setManualTokens("mut-valid-token", devToken)

        val steps = mutableListOf<ModuleDiagnosticStep>()
        val result = client.resolve(
            track = BuiltInTrackQuery(
                title = "Blinding Lights",
                artists = listOf("The Weeknd"),
                durationMs = 200_040L,
                isrc = "USUG11904206",
            ),
            picks = mapOf(
                AppleMusicClient.CHOICE_QUALITY to AppleMusicClient.OPTION_AAC_256,
                AppleMusicClient.CHOICE_REGION to AppleMusicClient.REGION_AUTO,
            ),
            report = { steps += it },
        )

        val found = assertIs<BuiltInResolveResult.Found>(result)
        assertEquals(BuiltInStreamDelivery.HLS, found.stream.delivery)
        assertTrue(found.stream.url.startsWith("data:application/vnd.apple.mpegurl;base64,"))
        assertNotNull(found.stream.widevine)
        assertContentEquals(licenseBytes, found.stream.widevine.acquireLicense(byteArrayOf(9, 8, 7)))
        assertTrue(steps.any { it.name == "Account" && it.ok == true })
        assertTrue(steps.any { it.name == "Find the song" && it.ok == true })
        assertTrue(steps.any { it.name == "Stream" && it.ok == true })
    }
}
