package com.music.bitchord.data.sources.builtin

import com.music.bitchord.data.sources.module.JsLiteral
import com.music.bitchord.data.sources.module.ModuleSandboxPolicy
import com.music.bitchord.data.sources.module.PlatformJsExecutor
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlatformJsExecutorJvmTest {

    @AfterTest
    fun tearDown() {
        PlatformJsExecutor.unloadAll()
    }

    @Test
    fun sandboxPolicyBlocksLoopbackLanMetadataAndPlainHttp() {
        val remoteBase = "https://modules.example.com/index.json"
        assertFalse(ModuleSandboxPolicy.allowsDestination("http://example.com/track", remoteBase))
        assertFalse(ModuleSandboxPolicy.allowsDestination("https://127.0.0.1/secret", remoteBase))
        assertFalse(ModuleSandboxPolicy.allowsDestination("https://localhost/admin", remoteBase))
        assertFalse(ModuleSandboxPolicy.allowsDestination("https://10.0.0.1/internal", remoteBase))
        assertFalse(ModuleSandboxPolicy.allowsDestination("https://192.168.1.5/router", remoteBase))
        assertFalse(ModuleSandboxPolicy.allowsDestination("https://169.254.169.254/latest/meta-data", remoteBase))
        assertFalse(ModuleSandboxPolicy.allowsDestination("https://[::1]/loop", remoteBase))
        assertFalse(ModuleSandboxPolicy.allowsDestination("file:///etc/passwd", remoteBase))
        assertTrue(ModuleSandboxPolicy.allowsDestination("https://api.example.com/v1/tracks", remoteBase))
        // Self-hosted LAN module can reach its own LAN backend, never cloud metadata
        assertTrue(ModuleSandboxPolicy.allowsDestination("http://192.168.1.5:8080/api", "http://192.168.1.5:8080/index.json"))
        assertFalse(ModuleSandboxPolicy.allowsDestination("http://169.254.169.254/latest/meta-data", "http://192.168.1.5:8080/index.json"))
    }

    @Test
    fun executesAsyncExportedJsModuleFunctionsInQuickJsJvm() = runBlocking {
        val js = """
            export async function searchTracks(query, page) {
                const payload = await Promise.resolve({
                    tracks: [{ id: "trk-1", title: "Echo " + query, artist: "Tester", duration: 180 }],
                    page: Number(page)
                });
                return JSON.stringify(payload);
            }

            export async function getTrackStreamUrl(trackId, quality) {
                return JSON.stringify({
                    url: "https://cdn.example.com/" + trackId + "_" + quality + ".flac",
                    format: "flac"
                });
            }
        """.trimIndent()

        val loaded = PlatformJsExecutor.loadModule("test-mod", js, fetchBase = "https://api.example.com")
        assertTrue(loaded.isSuccess, "Expected QuickJS load success: ${loaded.exceptionOrNull()}")
        assertTrue(PlatformJsExecutor.isLoaded("test-mod"))

        val searchResult = PlatformJsExecutor.callExport("test-mod", "searchTracks", listOf(JsLiteral.encode("Lights"), "1"))
        assertTrue(searchResult.isSuccess, "Expected searchTracks success: ${searchResult.exceptionOrNull()}")
        assertTrue(searchResult.getOrThrow().contains("Echo Lights"))

        val streamResult = PlatformJsExecutor.callExport("test-mod", "getTrackStreamUrl", listOf(JsLiteral.encode("trk-1"), JsLiteral.encode("LOSSLESS")))
        assertTrue(streamResult.isSuccess, "Expected getTrackStreamUrl success: ${streamResult.exceptionOrNull()}")
        assertTrue(streamResult.getOrThrow().contains("https://cdn.example.com/trk-1_LOSSLESS.flac"))

        PlatformJsExecutor.unload("test-mod")
        assertFalse(PlatformJsExecutor.isLoaded("test-mod"))
    }

    @Test
    fun sandboxBlocksPrivateFetchFromInsideQuickJs() = runBlocking {
        val js = """
            export async function probe() {
                try {
                    await fetch("http://127.0.0.1:8080/secret");
                    return "LEAKED";
                } catch (e) {
                    return "BLOCKED:" + String(e.message || e);
                }
            }
        """.trimIndent()

        assertTrue(PlatformJsExecutor.loadModule("ssrf-mod", js).isSuccess)
        val res = PlatformJsExecutor.callExport("ssrf-mod", "probe", emptyList())
        assertTrue(res.isSuccess, "Expected JS catch block result: ${res.exceptionOrNull()}")
        val text = res.getOrThrow()
        assertTrue(text.startsWith("BLOCKED:"), "Expected fetch to be blocked, got: $text")
        assertEquals(false, text.contains("LEAKED"))
    }
}
