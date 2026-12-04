package com.music.openchord.desktop.auth

import com.music.bitchord.data.innertube.potoken.PoTokenException
import com.music.bitchord.data.innertube.potoken.PoTokenGenerator
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.URI
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPoTokenUtilsTest {

    @Test
    fun `normalizeCookieHeader strips Cookie prefix, collapses newlines, and trims segments`() {
        assertEquals(
            "SID=abc; SAPISID=xyz; HSID=123",
            normalizeCookieHeader("Cookie:  SID=abc ;\r\n  SAPISID=xyz ; HSID=123  "),
        )
        assertEquals(
            "__Secure-3PAPISID=secret",
            normalizeCookieHeader("  cookie: __Secure-3PAPISID=secret\n"),
        )
        assertEquals("", normalizeCookieHeader("   \r\n  "))
    }

    @Test
    fun `request registry assigns unique keys per call even for identical identifiers`() {
        val registry = PoTokenRequestRegistry()
        val firstDeferred = CompletableDeferred<String>()
        val secondDeferred = CompletableDeferred<String>()

        val key1 = registry.register("dQw4w9WgXcQ", firstDeferred)
        val key2 = registry.register("dQw4w9WgXcQ", secondDeferred)

        assertNotEquals(key1, key2)
        assertTrue(key1.startsWith("dQw4w9WgXcQ#"))
        assertTrue(key2.startsWith("dQw4w9WgXcQ#"))

        // Resolving key2 must leave key1 intact.
        registry.complete(key2, "token-2")
        assertTrue(secondDeferred.isCompleted)
        assertEquals("token-2", runBlocking { secondDeferred.await() })
        assertEquals(false, firstDeferred.isCompleted)

        registry.complete(key1, "token-1")
        assertEquals("token-1", runBlocking { firstDeferred.await() })
    }

    @Test
    fun `request registry failAll fails every pending request on crash or close`() {
        val registry = PoTokenRequestRegistry()
        val d1 = CompletableDeferred<String>()
        val d2 = CompletableDeferred<String>()
        registry.register("id1", d1)
        registry.register("id2", d2)

        registry.failAll(PoTokenException("renderer died"))

        assertTrue(d1.isCompleted)
        assertTrue(d2.isCompleted)
        assertTrue(runCatching { runBlocking { d1.await() } }.exceptionOrNull() is PoTokenException)
        assertTrue(runCatching { runBlocking { d2.await() } }.exceptionOrNull() is PoTokenException)
    }

    @Test
    fun `JavaFxRuntime isSupported returns cleanly without throwing`() {
        val supported = JavaFxRuntime.isSupported()
        // Repeated calls are consistent and never throw in headless or desktop environments.
        assertEquals(supported, JavaFxRuntime.isSupported())
    }

    @Test
    fun `PoTokenGenerator with unavailable runtime returns null without calling createMinter`() = runBlocking {
        var createCalls = 0
        val generator = PoTokenGenerator(
            createMinter = {
                createCalls += 1
                error("should not be called when unavailable")
            },
            available = { false },
        )

        val result = generator.getWebClientPoToken(videoId = "abc123", sessionId = "visitor123")
        assertNull(result)
        assertEquals(0, createCalls)
    }

    @Test
    fun `extractCookiesForUrl reads YouTube Music cookies from CookieManager`() {
        val manager = CookieManager(null, CookiePolicy.ACCEPT_ALL)
        val ytUri = URI("https://music.youtube.com/")
        manager.cookieStore.add(
            ytUri,
            HttpCookie("SAPISID", "sapisid-val").apply {
                domain = ".youtube.com"
                path = "/"
            },
        )
        manager.cookieStore.add(
            ytUri,
            HttpCookie("SID", "sid-val").apply {
                domain = ".youtube.com"
                path = "/"
            },
        )
        manager.cookieStore.add(
            URI("https://example.com/"),
            HttpCookie("OTHER", "ignore").apply {
                domain = "example.com"
                path = "/"
            },
        )

        val header = extractCookiesForUrl(manager, ytUri)
        assertTrue(hasRequiredYoutubeAuthCookies(header))
        assertTrue(header.contains("SAPISID=sapisid-val"))
        assertTrue(header.contains("SID=sid-val"))
        assertFalse(header.contains("OTHER=ignore"))
    }
}
