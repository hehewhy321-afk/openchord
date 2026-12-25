package com.music.openchord.desktop.auth

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopBrowserSignInTest {

    @Test
    fun `parseCdpCookiesHeader filters google and youtube cookies and prefers youtube values`() {
        val json = """
            {
              "id": 1,
              "result": {
                "cookies": [
                  {"name": "SID", "value": "google-sid", "domain": ".google.com"},
                  {"name": "SID", "value": "yt-sid", "domain": ".youtube.com"},
                  {"name": "SAPISID", "value": "abc123/xyz", "domain": ".youtube.com"},
                  {"name": "__Secure-3PAPISID", "value": "sec3p", "domain": "music.youtube.com"},
                  {"name": "unrelated", "value": "ignore", "domain": ".example.com"}
                ]
              }
            }
        """.trimIndent()

        val header = parseCdpCookiesHeader(json)
        assertTrue(header.contains("SID=yt-sid"))
        assertTrue(header.contains("SAPISID=abc123/xyz"))
        assertTrue(header.contains("__Secure-3PAPISID=sec3p"))
        assertFalse(header.contains("unrelated"))
        assertTrue(hasRequiredYoutubeAuthCookies(header))
    }

    @Test
    fun `parseYtCfgResult splits delegated session id datasync id and session index`() {
        val (pageId, dataSyncId, authUser) = parseYtCfgResult("123456789\n987654321||111\n1")
        assertEquals("123456789", pageId)
        assertEquals("987654321", dataSyncId)
        assertEquals("1", authUser)

        val (emptyPage, emptySync, emptyAuth) = parseYtCfgResult("")
        assertNull(emptyPage)
        assertNull(emptySync)
        assertNull(emptyAuth)
    }

    @Test
    fun `findCdpPageTarget prefers music youtube page target`() {
        val targets = """
            [
              {"type": "background_page", "url": "chrome-extension://abc", "webSocketDebuggerUrl": "ws://127.0.0.1:9/ext"},
              {"type": "page", "url": "https://accounts.google.com/ServiceLogin", "webSocketDebuggerUrl": "ws://127.0.0.1:9/login"},
              {"type": "page", "url": "https://music.youtube.com/", "webSocketDebuggerUrl": "ws://127.0.0.1:9/music"}
            ]
        """.trimIndent()

        val picked = findCdpPageTarget(targets)
        assertNotNull(picked)
        assertEquals("ws://127.0.0.1:9/music", picked!!.first)
        assertEquals("https://music.youtube.com/", picked.second)
    }

    @Test
    fun `deleteDirectoryRecursively removes temp profile directory tree`() {
        val root = Files.createTempDirectory("openchord-signin-test-")
        val nested = root.resolve("Default/Network")
        Files.createDirectories(nested)
        Files.writeString(nested.resolve("Cookies"), "test")
        assertTrue(Files.exists(root))

        deleteDirectoryRecursively(root)
        assertFalse(Files.exists(root))
    }
}
