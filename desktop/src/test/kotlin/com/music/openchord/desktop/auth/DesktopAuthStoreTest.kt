package com.music.openchord.desktop.auth

import com.music.bitchord.data.innertube.Innertube
import java.net.CookieHandler
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAuthStoreTest {

    @After
    fun resetInnertubeCookie() {
        Innertube.selectChannel(null, null, null)
        Innertube.cookie = null
    }

    @Test
    fun `hasRequiredYoutubeAuthCookies accepts SAPISID and secure variants only`() {
        assertTrue(hasRequiredYoutubeAuthCookies("SID=abc; SAPISID=secret; HSID=def"))
        assertTrue(hasRequiredYoutubeAuthCookies("SID=abc; __Secure-3PAPISID=secret"))
        assertTrue(hasRequiredYoutubeAuthCookies("SID=abc; __Secure-1PAPISID=secret"))
        assertTrue(hasRequiredYoutubeAuthCookies("SID=abc;SAPISID=secret;HSID=def"))
        assertTrue(hasRequiredYoutubeAuthCookies("  SAPISID = secret  "))
        assertTrue(hasRequiredYoutubeAuthCookies("Cookie: SID=abc; SAPISID=secret"))

        assertFalse(hasRequiredYoutubeAuthCookies(""))
        assertFalse(hasRequiredYoutubeAuthCookies("   "))
        assertFalse(hasRequiredYoutubeAuthCookies("SID=abc; HSID=def; SSID=ghi; APISID=jkl"))
        assertFalse(hasRequiredYoutubeAuthCookies("SID=abc; SAPISID=; HSID=def"))
        assertFalse(hasRequiredYoutubeAuthCookies("APISID=secret"))
        assertFalse(hasRequiredYoutubeAuthCookies("NOT-SAPISID=secret"))
        assertFalse(hasRequiredYoutubeAuthCookies("PREF=tz=SAPISID"))
    }

    @Test
    fun `saveAndActivate persists multi-account sessions across reloads`() {
        val tempDir = Files.createTempDirectory("openchord-auth-persist")
        val authFile = tempDir.resolve("nested/auth.json")
        try {
            val store = DesktopAuthStore(authFile)
            assertFalse(store.signedIn.value)
            assertNull(store.activeSession.value)
            assertTrue(store.sessions.value.isEmpty())

            val first = DesktopAccountSession(
                accountId = "acc-1",
                name = "Alice",
                email = "alice@example.com",
                handle = "@alice",
                cookie = "SID=s1; SAPISID=key1",
                pageId = null,
                dataSyncId = "ds-1",
                authUser = "0",
            )
            val second = DesktopAccountSession(
                accountId = "acc-2",
                name = "Brand Channel",
                cookie = "SID=s2; __Secure-3PAPISID=key2",
                pageId = "page-99",
                dataSyncId = "page-99",
                authUser = "1",
            )

            store.saveAndActivate(first)
            store.saveAndActivate(second)

            assertTrue(store.signedIn.value)
            assertEquals(2, store.sessions.value.size)
            assertEquals("acc-2", store.activeSession.value?.accountId)

            val reloaded = DesktopAuthStore(authFile)
            assertTrue(reloaded.signedIn.value)
            assertEquals(2, reloaded.sessions.value.size)
            assertEquals(second, reloaded.activeSession.value)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `saveAndActivate updates existing account in place without duplicating`() {
        val tempDir = Files.createTempDirectory("openchord-auth-upsert")
        val authFile = tempDir.resolve("auth.json")
        try {
            val store = DesktopAuthStore(authFile)
            val original = DesktopAccountSession(
                accountId = "acc-1",
                name = "Alice",
                cookie = "SAPISID=old",
            )
            val updated = original.copy(name = "Alice Updated", cookie = "SAPISID=new")

            store.saveAndActivate(original)
            store.saveAndActivate(updated)

            assertEquals(1, store.sessions.value.size)
            assertEquals("Alice Updated", store.activeSession.value?.name)
            assertEquals("SAPISID=new", store.activeSession.value?.cookie)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `switchAccount changes active session and returns false for unknown account`() {
        val tempDir = Files.createTempDirectory("openchord-auth-switch")
        val authFile = tempDir.resolve("auth.json")
        try {
            val store = DesktopAuthStore(authFile)
            val first = DesktopAccountSession(accountId = "acc-1", name = "One", cookie = "SAPISID=1")
            val second = DesktopAccountSession(accountId = "acc-2", name = "Two", cookie = "SAPISID=2")
            store.saveAndActivate(first)
            store.saveAndActivate(second)

            assertTrue(store.switchAccount("acc-1"))
            assertEquals("acc-1", store.activeSession.value?.accountId)
            assertFalse(store.switchAccount("does-not-exist"))
            assertEquals("acc-1", store.activeSession.value?.accountId)

            val reloaded = DesktopAuthStore(authFile)
            assertEquals("acc-1", reloaded.activeSession.value?.accountId)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `signOut clears active session and applyToInnertube clears Innertube cookie`() {
        val tempDir = Files.createTempDirectory("openchord-auth-signout")
        val authFile = tempDir.resolve("auth.json")
        try {
            val store = DesktopAuthStore(authFile)
            val session = DesktopAccountSession(
                accountId = "acc-1",
                name = "Alice",
                cookie = "SID=s1; SAPISID=secret1",
                pageId = "page-1",
                dataSyncId = "ds-1",
                authUser = "0",
            )
            store.saveAndActivate(session)
            store.applyToInnertube()
            assertEquals("SID=s1; SAPISID=secret1", Innertube.cookie)

            store.signOut()
            store.applyToInnertube()
            assertFalse(store.signedIn.value)
            assertNull(store.activeSession.value)
            assertTrue(store.sessions.value.isEmpty())
            assertNull(Innertube.cookie)

            val reloaded = DesktopAuthStore(authFile)
            assertFalse(reloaded.signedIn.value)
            assertNull(reloaded.activeSession.value)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `corrupt auth json fails safe without crashing`() {
        val tempDir = Files.createTempDirectory("openchord-auth-corrupt")
        val authFile = tempDir.resolve("auth.json")
        try {
            Files.writeString(authFile, "{not valid json")
            val store = DesktopAuthStore(authFile)
            assertFalse(store.signedIn.value)
            assertNull(store.activeSession.value)
            assertTrue(store.sessions.value.isEmpty())
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `auth file uses owner-only 0600 permissions on posix filesystems`() {
        val supportsPosix = FileSystems.getDefault().supportedFileAttributeViews().contains("posix")
        if (!supportsPosix) return

        val tempDir = Files.createTempDirectory("openchord-auth-posix")
        val authFile = tempDir.resolve("auth.json")
        try {
            val store = DesktopAuthStore(authFile)
            store.saveAndActivate(
                DesktopAccountSession(
                    accountId = "acc-1",
                    name = "Posix User",
                    cookie = "SAPISID=secret",
                ),
            )
            val perms = Files.getPosixFilePermissions(authFile)
            assertEquals(
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                perms,
            )
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `normalizeCookieHeader extracts cookie header from DevTools Copy as cURL commands`() {
        val curlWithHeader = """
            curl 'https://music.youtube.com/youtubei/v1/browse' \
              -H 'accept: */*' \
              -H 'cookie: SID=s123; SAPISID=sapi999; __Secure-3PAPISID=sec999' \
              -H 'user-agent: Mozilla/5.0'
        """.trimIndent()
        val parsed = normalizeCookieHeader(curlWithHeader)
        assertEquals("SID=s123; SAPISID=sapi999; __Secure-3PAPISID=sec999", parsed)
        assertTrue(hasRequiredYoutubeAuthCookies(parsed))

        val curlWithB = """curl "https://music.youtube.com" -b "HSID=h1; __Secure-1PAPISID=abc_1" """
        val parsedB = normalizeCookieHeader(curlWithB)
        assertEquals("HSID=h1; __Secure-1PAPISID=abc_1", parsedB)
        assertTrue(hasRequiredYoutubeAuthCookies(parsedB))
    }

    @Test
    fun `extractCookiesFromHandler reads cookies from non-CookieManager WebKit handlers`() {
        val webkitLikeHandler = object : CookieHandler() {
            override fun get(uri: URI, requestHeaders: MutableMap<String, MutableList<String>>): Map<String, List<String>> {
                return when (uri.host) {
                    "music.youtube.com" -> mapOf("Cookie" to listOf("SID=a1; SAPISID=sapi1"))
                    "accounts.google.com" -> mapOf("Cookie" to listOf("HSID=h1; __Secure-3PAPISID=sec3"))
                    else -> emptyMap()
                }
            }

            override fun put(uri: URI, responseHeaders: MutableMap<String, MutableList<String>>) = Unit
        }

        val combined = extractCookiesFromHandler(webkitLikeHandler)
        assertTrue(hasRequiredYoutubeAuthCookies(combined))
        assertTrue(combined.contains("SAPISID=sapi1"))
        assertTrue(combined.contains("__Secure-3PAPISID=sec3"))
    }
}
