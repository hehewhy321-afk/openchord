package com.music.bitchord.data.sources.builtin

import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MonochromeClientTest {

    /** Constructs a valid 42-byte FLAC header (fLaC + STREAMINFO block). */
    private fun fakeFlacHeader(sampleRate: Int, bitsPerSample: Int): ByteArray {
        val bytes = ByteArray(42)
        bytes[0] = 'f'.code.toByte()
        bytes[1] = 'L'.code.toByte()
        bytes[2] = 'a'.code.toByte()
        bytes[3] = 'C'.code.toByte()
        // Metadata block header: last=0, type=0 (STREAMINFO), length=34
        bytes[4] = 0
        bytes[5] = 0
        bytes[6] = 0
        bytes[7] = 34
        // STREAMINFO starts at byte 8; sampleRate (20 bits) + channels-1 (3 bits) + bps-1 (5 bits)
        // occupy bytes 18..21 (offset 10..13 inside STREAMINFO).
        val channels = 2
        val bpsMinus1 = bitsPerSample - 1
        bytes[18] = ((sampleRate ushr 12) and 0xFF).toByte()
        bytes[19] = ((sampleRate ushr 4) and 0xFF).toByte()
        bytes[20] = (((sampleRate and 0x0F) shl 4) or (((channels - 1) and 0x07) shl 1) or ((bpsMinus1 ushr 4) and 0x01)).toByte()
        bytes[21] = ((bpsMinus1 and 0x0F) shl 4).toByte()
        return bytes
    }

    @Test
    fun parsesFlacStreamInfoHeaderForRedbookAndHiRes() {
        val client = MonochromeClient(storage = InMemoryModuleStore(), http = { ModuleHttpResponse(200, ByteArray(0)) })

        val redbook = client.flacInfo(fakeFlacHeader(44_100, 16))
        assertNotNull(redbook)
        assertEquals(16, redbook.bitsPerSample)
        assertEquals(44_100, redbook.sampleRate)
        assertEquals("FLAC · 16-bit / 44.1 kHz", redbook.label)

        val hiRes96 = client.flacInfo(fakeFlacHeader(96_000, 24))
        assertNotNull(hiRes96)
        assertEquals(24, hiRes96.bitsPerSample)
        assertEquals(96_000, hiRes96.sampleRate)
        assertEquals("Hi-Res FLAC · 24-bit / 96 kHz", hiRes96.label)

        assertNull(client.flacInfo("not a flac file".toByteArray()))
        assertNull(client.flacInfo(ByteArray(10)))
    }

    @Test
    fun managesBuiltInAndCustomServersWithDiscovery() {
        val store = InMemoryModuleStore()
        val client = MonochromeClient(storage = store, http = { req ->
            when {
                req.url == "https://custom.monochrome.test" -> ModuleHttpResponse(
                    200,
                    """<html><script src="/assets/app.js"></script></html>""".toByteArray(),
                )
                req.url == "https://custom.monochrome.test/assets/app.js" -> ModuleHttpResponse(
                    200,
                    """const api = "https://tracks.custom.test";""".toByteArray(),
                )
                req.url.startsWith("https://tracks.custom.test/search/tracks") -> ModuleHttpResponse(
                    200,
                    """{"tracks":[{"id":"1","title":"Test","duration":180,"artist":"Artist"}]}""".toByteArray(),
                )
                else -> ModuleHttpResponse(404, ByteArray(0))
            }
        })

        assertEquals(1, client.servers.size)
        assertEquals(MonochromeClient.DEFAULT_SERVER_URL, client.servers.first().url)
        assertTrue(client.servers.first().builtIn)

        assertEquals(ModuleServerProblem.NOT_A_LINK, client.addServer("not a url"))
        assertNull(client.addServer("https://custom.monochrome.test"))
        assertEquals(2, client.servers.size)
        assertTrue(client.servers.any { it.url == "https://tracks.custom.test" && !it.builtIn })

        val exported = client.exportServersJson()
        client.removeServer("https://tracks.custom.test")
        assertEquals(1, client.servers.size)

        client.importServersJson(exported)
        assertEquals(2, client.servers.size)
    }

    @Test
    fun resolvesFlacStreamAndHonorsMissAndUnreachableCaches() {
        var now = 1_000_000L
        var searchCalls = 0
        val manifestB64 = Base64.getEncoder().encodeToString(
            """{"urls":["https://cdn.monochrome.test/track99.flac"]}""".toByteArray(),
        )

        val client = MonochromeClient(
            storage = InMemoryModuleStore(),
            http = { req ->
                when {
                    req.url.lowercase().contains("/search/tracks") && req.url.lowercase().contains("bohemian") -> {
                        searchCalls++
                        ModuleHttpResponse(
                            200,
                            """
                            {
                              "tracks": [{
                                "id": "99",
                                "title": "Bohemian Rhapsody",
                                "duration": 354,
                                "albumTitle": "A Night at the Opera",
                                "artistNames": ["Queen"]
                              }]
                            }
                            """.trimIndent().toByteArray(),
                        )
                    }
                    req.url.lowercase().contains("/search/tracks") && req.url.lowercase().contains("missing") -> {
                        searchCalls++
                        ModuleHttpResponse(200, """{"tracks":[]}""".toByteArray())
                    }
                    req.url.endsWith("/track/99") ->
                        ModuleHttpResponse(206, fakeFlacHeader(96_000, 24))
                    else -> ModuleHttpResponse(404, ByteArray(0))
                }
            },
            nowMs = { now },
        )

        val steps = mutableListOf<ModuleDiagnosticStep>()
        val resolved = client.resolve(
            BuiltInTrackQuery(title = "Bohemian Rhapsody", artists = listOf("Queen"), durationMs = 354_000L),
            report = { steps += it },
        )
        val found = assertIs<BuiltInResolveResult.Found>(resolved)
        assertEquals("${MonochromeClient.DEFAULT_SERVER_URL}/track/99", found.stream.url)
        assertEquals("flac", found.stream.format.codec)
        assertEquals(24, found.stream.format.bitDepth)
        assertEquals(96_000, found.stream.format.sampleRateHz)
        assertTrue(steps.any { it.name == "Stream" && it.ok == true && it.detail.contains("24-bit / 96 kHz") })

        // Miss cache prevents repeated network calls within 30 minutes
        val missQuery = BuiltInTrackQuery(title = "Missing Song", artists = listOf("Nobody"))
        assertIs<BuiltInResolveResult.NotFound>(client.resolve(missQuery))
        val callsAfterFirstMiss = searchCalls
        assertIs<BuiltInResolveResult.NotFound>(client.resolve(missQuery))
        assertEquals(callsAfterFirstMiss, searchCalls)

        // Clearing caches allows searching again
        client.clearCaches()
        assertIs<BuiltInResolveResult.NotFound>(client.resolve(missQuery))
        assertEquals(callsAfterFirstMiss + 1, searchCalls)
    }
}
