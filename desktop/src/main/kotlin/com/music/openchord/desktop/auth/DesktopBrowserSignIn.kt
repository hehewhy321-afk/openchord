package com.music.openchord.desktop.auth

import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** A real Chromium-based browser installed on the user's machine. */
data class DetectedBrowser(
    val name: String,
    val executable: Path,
)

/** Credentials and channel context captured from a signed-in YouTube Music browser session. */
data class CapturedBrowserSession(
    val cookie: String,
    val pageId: String? = null,
    val dataSyncId: String? = null,
    val authUser: String? = null,
)

/** Live state updates emitted by [BrowserSignInSession.awaitSession]. */
sealed interface BrowserSignInEvent {
    data class Waiting(val browserName: String) : BrowserSignInEvent
    data class AuthDetected(val message: String) : BrowserSignInEvent
    data class Completed(val session: CapturedBrowserSession) : BrowserSignInEvent
    data class Failed(val message: String) : BrowserSignInEvent
}

internal const val GOOGLE_YTM_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&prompt=select_account&continue=https%3A%2F%2Fmusic.youtube.com%2F"
internal const val MUSIC_YTM_ORIGIN = "https://music.youtube.com"

private val cdpJson = Json { ignoreUnknownKeys = true }

private val YT_CFG_EXPRESSION = """
    (function(){
      try {
        var cfg = window.ytcfg;
        if (!cfg || typeof cfg.get !== 'function') return '';
        return [
          cfg.get('DELEGATED_SESSION_ID') || '',
          cfg.get('DATASYNC_ID') || '',
          cfg.get('SESSION_INDEX') !== undefined ? String(cfg.get('SESSION_INDEX')) : ''
        ].join('\n');
      } catch (e) { return ''; }
    })()
""".trimIndent()

/**
 * Detects an installed Chromium-based browser (Edge, Chrome, Brave, Chromium) so
 * Google Sign-In runs inside a genuine, up-to-date browser with full Passkey and 2FA
 * support instead of an outdated embedded WebView.
 */
fun detectChromiumBrowser(
    osName: String = System.getProperty("os.name").orEmpty(),
    env: Map<String, String> = System.getenv(),
): DetectedBrowser? {
    val os = osName.lowercase()
    val candidates = if (os.contains("win")) {
        val localAppData = env["LOCALAPPDATA"].orEmpty()
        val programFiles = env["ProgramFiles"].orEmpty().ifBlank { """C:\Program Files""" }
        val programFilesX86 = env["ProgramFiles(x86)"].orEmpty().ifBlank { """C:\Program Files (x86)""" }
        buildList {
            add("Google Chrome" to Path.of(programFiles, "Google", "Chrome", "Application", "chrome.exe"))
            add("Google Chrome" to Path.of(programFilesX86, "Google", "Chrome", "Application", "chrome.exe"))
            if (localAppData.isNotBlank()) {
                add("Google Chrome" to Path.of(localAppData, "Google", "Chrome", "Application", "chrome.exe"))
            }
            add("Microsoft Edge" to Path.of(programFilesX86, "Microsoft", "Edge", "Application", "msedge.exe"))
            add("Microsoft Edge" to Path.of(programFiles, "Microsoft", "Edge", "Application", "msedge.exe"))
            add("Brave" to Path.of(programFiles, "BraveSoftware", "Brave-Browser", "Application", "brave.exe"))
            add("Brave" to Path.of(programFilesX86, "BraveSoftware", "Brave-Browser", "Application", "brave.exe"))
            if (localAppData.isNotBlank()) {
                add("Brave" to Path.of(localAppData, "BraveSoftware", "Brave-Browser", "Application", "brave.exe"))
                add("Chromium" to Path.of(localAppData, "Chromium", "Application", "chrome.exe"))
            }
        }
    } else if (os.contains("mac")) {
        listOf(
            "Google Chrome" to Path.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"),
            "Microsoft Edge" to Path.of("/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge"),
            "Brave" to Path.of("/Applications/Brave Browser.app/Contents/MacOS/Brave Browser"),
            "Chromium" to Path.of("/Applications/Chromium.app/Contents/MacOS/Chromium"),
        )
    } else {
        val pathDirs = env["PATH"].orEmpty()
            .split(':')
            .filter { it.isNotBlank() }
            .map { Path.of(it) }
        val binaries = listOf(
            "Google Chrome" to "google-chrome",
            "Google Chrome" to "google-chrome-stable",
            "Microsoft Edge" to "microsoft-edge",
            "Brave" to "brave-browser",
            "Chromium" to "chromium",
            "Chromium" to "chromium-browser",
        )
        binaries.flatMap { (name, bin) ->
            pathDirs.map { dir -> name to dir.resolve(bin) }
        }
    }

    return candidates.firstOrNull { (_, path) ->
        runCatching { Files.isRegularFile(path) && (os.contains("win") || Files.isExecutable(path)) }
            .getOrDefault(false)
    }?.let { (name, path) -> DetectedBrowser(name = name, executable = path) }
}

/** Parses CDP `Network.getAllCookies` JSON payload into a deduplicated YouTube/Google Cookie header. */
internal fun parseCdpCookiesHeader(responseJson: String): String {
    val root = runCatching { cdpJson.parseToJsonElement(responseJson).jsonObject }.getOrNull() ?: return ""
    val cookies = root["result"]?.jsonObject?.get("cookies")?.jsonArray ?: return ""
    return formatCdpCookies(cookies)
}

internal fun formatCdpCookies(cookies: JsonArray): String {
    val pairs = LinkedHashMap<String, String>()
    for (element in cookies) {
        val obj = element as? JsonObject ?: continue
        val domain = obj["domain"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
        val isGoogleOrYt = domain == "youtube.com" || domain.endsWith(".youtube.com") ||
            domain == "google.com" || domain.endsWith(".google.com")
        if (!isGoogleOrYt) continue
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val value = obj["value"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (name.isEmpty()) continue
        // Prefer music.youtube.com / .youtube.com over generic google.com if duplicates exist.
        if (name !in pairs || domain.endsWith("youtube.com")) {
            pairs[name] = value
        }
    }
    if (pairs.isEmpty()) return ""
    return normalizeCookieHeader(pairs.entries.joinToString("; ") { "${it.key}=${it.value}" })
}

/** Parses the three-line `window.ytcfg` result returned by CDP `Runtime.evaluate`. */
internal fun parseYtCfgResult(rawValue: String): Triple<String?, String?, String?> {
    if (rawValue.isBlank()) return Triple(null, null, null)
    val parts = rawValue.split('\n')
    val pageId = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }
    val dataSyncId = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        ?.substringBefore("||")?.trim()?.takeIf { it.isNotEmpty() }
    val authUser = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
    return Triple(pageId, dataSyncId ?: pageId, authUser)
}

/** Parses CDP `/json/list` to pick the active page target (`webSocketDebuggerUrl` to `url`). */
internal fun findCdpPageTarget(targetsJson: String): Pair<String, String>? {
    val array = runCatching { cdpJson.parseToJsonElement(targetsJson).jsonArray }.getOrNull() ?: return null
    val pages = array.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val type = obj["type"]?.jsonPrimitive?.contentOrNull
        if (type != "page") return@mapNotNull null
        val ws = obj["webSocketDebuggerUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        ws to url
    }
    return pages.firstOrNull { (_, url) -> url.startsWith(MUSIC_YTM_ORIGIN, ignoreCase = true) }
        ?: pages.firstOrNull { (_, url) -> url.contains("google.com", ignoreCase = true) || url.contains("youtube.com", ignoreCase = true) }
        ?: pages.firstOrNull()
}

internal fun deleteDirectoryRecursively(dir: Path) {
    if (!Files.exists(dir)) return
    runCatching {
        Files.walk(dir).use { stream ->
            stream.sorted(Comparator.reverseOrder()).forEach { path ->
                runCatching { Files.deleteIfExists(path) }
            }
        }
    }
}

private fun pickEphemeralLocalPort(): Int = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { it.localPort }

/**
 * Manages a real system Chromium app-mode window communicating over localhost CDP
 * (without `--enable-automation`, so Google sees a standard modern browser with Passkeys/2FA).
 * Always cleans up both the browser process and temporary user-data-dir when finished or cancelled.
 */
class BrowserSignInSession(
    private val browser: DetectedBrowser,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Closeable {
    private val closed = AtomicBoolean(false)
    @Volatile
    private var process: Process? = null
    @Volatile
    private var tempProfileDir: Path? = null
    @Volatile
    private var latestPartialSession: CapturedBrowserSession? = null

    /** Returns the most recently detected valid cookie session, if Google login already completed. */
    fun currentValidSession(): CapturedBrowserSession? = latestPartialSession

    suspend fun run(onEvent: (BrowserSignInEvent) -> Unit): CapturedBrowserSession? = withContext(ioDispatcher) {
        val port = runCatching { pickEphemeralLocalPort() }.getOrElse {
            onEvent(BrowserSignInEvent.Failed("Unable to reserve a local sign-in port: ${it.message}"))
            return@withContext null
        }
        val profileDir = runCatching { Files.createTempDirectory("openchord-signin-") }.getOrElse {
            onEvent(BrowserSignInEvent.Failed("Unable to create a temporary browser profile: ${it.message}"))
            return@withContext null
        }
        tempProfileDir = profileDir

        val args = listOf(
            browser.executable.toString(),
            "--app=$GOOGLE_YTM_LOGIN_URL",
            "--user-data-dir=$profileDir",
            "--remote-debugging-port=$port",
            "--remote-allow-origins=*",
            "--no-first-run",
            "--no-default-browser-check",
            "--disable-background-networking",
            "--disable-sync",
            "--window-size=540,740",
        )
        val launched = runCatching {
            ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
        }.getOrElse { err ->
            cleanup()
            onEvent(BrowserSignInEvent.Failed("Failed to launch ${browser.name}: ${err.message}"))
            return@withContext null
        }
        process = launched
        onEvent(BrowserSignInEvent.Waiting(browser.name))

        var startupDeadline = System.currentTimeMillis() + 25_000L
        var sawCdpOnce = false
        var announcedAuth = false

        try {
            while (!closed.get()) {
                if (!launched.isAlive) {
                    val partial = latestPartialSession
                    if (partial != null) {
                        onEvent(BrowserSignInEvent.Completed(partial))
                        return@withContext partial
                    }
                    onEvent(BrowserSignInEvent.Failed("${browser.name} was closed before sign-in finished."))
                    return@withContext null
                }

                val target = fetchCdpTarget(port)
                if (target == null) {
                    if (!sawCdpOnce && System.currentTimeMillis() > startupDeadline) {
                        onEvent(
                            BrowserSignInEvent.Failed(
                                "Couldn't connect to ${browser.name}'s sign-in window. Try again or use Paste Cookie / cURL.",
                            ),
                        )
                        return@withContext null
                    }
                    delay(450L)
                    continue
                }
                sawCdpOnce = true
                startupDeadline = Long.MAX_VALUE

                val (wsUrl, pageUrl) = target
                val onMusicHome = pageUrl.startsWith(MUSIC_YTM_ORIGIN, ignoreCase = true)
                val pollResult = queryCookiesAndCfg(wsUrl = wsUrl, evaluateCfg = onMusicHome)
                if (pollResult != null && hasRequiredYoutubeAuthCookies(pollResult.cookie)) {
                    latestPartialSession = pollResult
                    if (onMusicHome) {
                        onEvent(BrowserSignInEvent.Completed(pollResult))
                        return@withContext pollResult
                    } else if (!announcedAuth) {
                        announcedAuth = true
                        onEvent(
                            BrowserSignInEvent.AuthDetected(
                                "Google sign-in detected! Finishing redirect to YouTube Music, or click 'Finish Sign-In' below.",
                            ),
                        )
                    }
                }

                delay(750L)
            }
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            onEvent(BrowserSignInEvent.Failed(t.message ?: "Sign-in interrupted"))
            null
        } finally {
            cleanup()
        }
    }

    private fun fetchCdpTarget(port: Int): Pair<String, String>? {
        val request = Request.Builder().url("http://127.0.0.1:$port/json/list").get().build()
        return runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body.string()
                findCdpPageTarget(body)
            }
        }.getOrNull()
    }

    private suspend fun queryCookiesAndCfg(wsUrl: String, evaluateCfg: Boolean): CapturedBrowserSession? {
        val cookiesDeferred = CompletableDeferred<String?>()
        val cfgDeferred = CompletableDeferred<String?>()
        if (!evaluateCfg) cfgDeferred.complete("")

        val req = Request.Builder().url(wsUrl).build()
        val socket = runCatching {
            httpClient.newWebSocket(
                req,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send("""{"id":1,"method":"Network.getAllCookies"}""")
                        if (evaluateCfg) {
                            val escaped = cdpJson.encodeToString(
                                kotlinx.serialization.serializer<String>(),
                                YT_CFG_EXPRESSION,
                            )
                            webSocket.send(
                                """{"id":2,"method":"Runtime.evaluate","params":{"expression":$escaped,"returnByValue":true}}""",
                            )
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val root = runCatching { cdpJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                        when (root["id"]?.jsonPrimitive?.intOrNull) {
                            1 -> cookiesDeferred.complete(parseCdpCookiesHeader(text))
                            2 -> {
                                val value = root["result"]?.jsonObject
                                    ?.get("result")?.jsonObject
                                    ?.get("value")?.jsonPrimitive?.contentOrNull.orEmpty()
                                val wasException = root["result"]?.jsonObject?.get("exceptionDetails") != null
                                cfgDeferred.complete(if (wasException) "" else value)
                            }
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        cookiesDeferred.complete(null)
                        cfgDeferred.complete("")
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        cookiesDeferred.complete(null)
                        cfgDeferred.complete("")
                    }
                },
            )
        }.getOrNull() ?: return null

        return try {
            val cookie = withTimeoutOrNull(3_000L) { cookiesDeferred.await() }.orEmpty()
            if (cookie.isBlank()) return null
            val cfgRaw = withTimeoutOrNull(2_000L) { cfgDeferred.await() }.orEmpty()
            val (pageId, dataSyncId, authUser) = parseYtCfgResult(cfgRaw)
            CapturedBrowserSession(
                cookie = cookie,
                pageId = pageId,
                dataSyncId = dataSyncId,
                authUser = authUser,
            )
        } finally {
            runCatching { socket.close(1000, "done") }
        }
    }

    fun cancel() {
        cleanup()
    }

    override fun close() {
        cleanup()
    }

    private fun cleanup() {
        if (!closed.compareAndSet(false, true)) return
        val proc = process
        process = null
        if (proc != null) {
            runCatching {
                proc.descendants().forEach { child -> runCatching { child.destroy() } }
                proc.destroy()
                if (!proc.waitFor(2, TimeUnit.SECONDS)) {
                    proc.descendants().forEach { child -> runCatching { child.destroyForcibly() } }
                    proc.destroyForcibly()
                    proc.waitFor(2, TimeUnit.SECONDS)
                }
            }
        }
        val dir = tempProfileDir
        tempProfileDir = null
        if (dir != null) {
            deleteDirectoryRecursively(dir)
        }
    }
}
