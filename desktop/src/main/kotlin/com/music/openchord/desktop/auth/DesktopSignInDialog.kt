package com.music.openchord.desktop.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.WebView
import javax.swing.SwingUtilities
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val GOOGLE_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&prompt=select_account&continue=https%3A%2F%2Fmusic.youtube.com%2F"
private const val MUSIC_YOUTUBE_ORIGIN = "https://music.youtube.com"
private val YOUTUBE_COOKIE_URIS = listOf(
    URI("https://music.youtube.com/"),
    URI("https://www.youtube.com/"),
    URI("https://accounts.google.com/"),
)

private fun desktopSignInUserAgent(): String {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return if (os.contains("linux")) {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    } else {
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

private fun openSignInExternalBrowser(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    }
}

/**
 * Extracts a merged, deduplicated `Cookie` header from any JVM [CookieHandler] (including
 * JavaFX WebKit's `com.sun.webkit.network.CookieManager`, which does not extend [CookieManager]).
 */
internal fun extractCookiesFromHandler(
    handler: CookieHandler?,
    uris: List<URI> = YOUTUBE_COOKIE_URIS,
    supplementalDocumentCookie: String = "",
): String {
    if (handler == null && supplementalDocumentCookie.isBlank()) return ""
    val pairs = LinkedHashMap<String, String>()

    fun absorbHeader(rawHeader: String?) {
        val normalized = normalizeCookieHeader(rawHeader.orEmpty())
        if (normalized.isEmpty()) return
        for (entry in normalized.split(';')) {
            val name = entry.substringBefore('=').trim()
            val value = entry.substringAfter('=', "").trim()
            if (name.isNotEmpty()) {
                pairs[name] = value
            }
        }
    }

    if (handler != null) {
        for (uri in uris) {
            val map = runCatching { handler.get(uri, emptyMap()) }.getOrNull().orEmpty()
            for ((headerName, values) in map) {
                if (headerName.equals("Cookie", ignoreCase = true) || headerName.equals("Cookie2", ignoreCase = true)) {
                    values.forEach(::absorbHeader)
                }
            }
        }
        if (handler is CookieManager) {
            for (uri in uris) {
                absorbHeader(extractCookiesForUrl(handler, uri))
            }
        }
    }

    absorbHeader(supplementalDocumentCookie)
    if (pairs.isEmpty()) return ""
    return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/**
 * Extracts a `Cookie` header string for [uri] from [cookieManager], falling back to matching
 * entries in `cookieStore` if `get()` returns empty.
 */
internal fun extractCookiesForUrl(
    cookieManager: CookieManager,
    uri: URI = URI("$MUSIC_YOUTUBE_ORIGIN/"),
): String {
    val host = uri.host.orEmpty().lowercase()
    val path = uri.path?.takeIf { it.isNotEmpty() } ?: "/"
    val matchedFromStore = runCatching { cookieManager.cookieStore.get(uri) }.getOrNull().orEmpty()
    val fallbackMatched = cookieManager.cookieStore.cookies.filter { cookie ->
        val domain = cookie.domain?.trimStart('.')?.lowercase().orEmpty()
        val domainMatch = domain.isEmpty() || host == domain || host.endsWith(".$domain")
        val cookiePath = cookie.path?.takeIf { it.isNotEmpty() } ?: "/"
        domainMatch && path.startsWith(cookiePath)
    }
    val combined = (matchedFromStore + fallbackMatched)
        .filter { !it.hasExpired() && it.name.isNotBlank() && it.value != null }
        .distinctBy { it.name }
        .joinToString("; ") { "${it.name}=${it.value}" }
    return normalizeCookieHeader(combined)
}

/**
 * Desktop Google / YouTube Music sign-in dialog combining an embedded JavaFX WebView
 * (`SwingPanel` + `JFXPanel`) with a Cookie-Paste fallback tab.
 */
@Composable
fun DesktopSignInDialog(
    onCookieCaptured: (cookie: String) -> Unit,
    onDismiss: () -> Unit,
    onSessionCaptured: ((cookie: String, pageId: String?, dataSyncId: String?, authUser: String?) -> Unit)? = null,
) {
    val fxSupported = remember { JavaFxRuntime.isSupported() }
    var selectedTab by remember { mutableIntStateOf(if (fxSupported) 0 else 1) }
    val handleCaptured: (String, String?, String?, String?) -> Unit = { cookie, pageId, dataSyncId, authUser ->
        if (onSessionCaptured != null) {
            onSessionCaptured(cookie, pageId, dataSyncId, authUser)
        } else {
            onCookieCaptured(cookie)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.width(780.dp).height(660.dp),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Sign in to YouTube Music",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                }

                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        enabled = fxSupported,
                        onClick = { if (fxSupported) selectedTab = 0 },
                        text = { Text(if (fxSupported) "Browser Sign-In" else "Browser (Unavailable)") },
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Paste Cookie / cURL") },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedTab == 0 && fxSupported) {
                    BrowserSignInTab(
                        onSessionCaptured = handleCaptured,
                        onSwitchToPasteTab = { selectedTab = 1 },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    CookiePasteTab(
                        fxUnavailable = !fxSupported,
                        onCookieCaptured = { cookie -> handleCaptured(cookie, null, null, null) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private data class CapturedYtCfg(
    val pageId: String? = null,
    val dataSyncId: String? = null,
    val authUser: String? = null,
)

@Composable
private fun BrowserSignInTab(
    onSessionCaptured: (cookie: String, pageId: String?, dataSyncId: String?, authUser: String?) -> Unit,
    onSwitchToPasteTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentLocation by remember { mutableStateOf(GOOGLE_LOGIN_URL) }
    var capturedCookie by remember { mutableStateOf<String?>(null) }
    var capturedCfg by remember { mutableStateOf(CapturedYtCfg()) }
    var statusText by remember {
        mutableStateOf("Sign in with Google below. If Google blocks the embedded view, use 'Paste Cookie / cURL'.")
    }

    val refreshFromView: (supplementalDocCookie: String, cfg: CapturedYtCfg?) -> Unit = { docCookie, cfg ->
        val extracted = extractCookiesFromHandler(
            handler = CookieHandler.getDefault(),
            supplementalDocumentCookie = docCookie,
        )
        if (cfg != null) {
            capturedCfg = cfg
        }
        if (hasRequiredYoutubeAuthCookies(extracted)) {
            capturedCookie = extracted
            statusText = if (currentLocation.startsWith(MUSIC_YOUTUBE_ORIGIN)) {
                "YouTube Music session ready. Click 'Complete Sign-In' to save."
            } else {
                "Google auth cookies detected — finish choosing a channel if asked, or click 'Complete Sign-In'."
            }
        } else {
            capturedCookie = null
        }
    }

    val probeWebViewSession = {
        val view = webViewRef
        if (view != null) {
            Platform.runLater {
                val loc = runCatching { view.engine.location.orEmpty() }.getOrDefault("")
                val docCookie = if (loc.contains("youtube.com", ignoreCase = true)) {
                    runCatching { view.engine.executeScript("document.cookie")?.toString().orEmpty() }.getOrDefault("")
                } else {
                    ""
                }
                val cfgRaw = if (loc.startsWith(MUSIC_YOUTUBE_ORIGIN)) {
                    runCatching {
                        view.engine.executeScript(
                            """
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
                            """.trimIndent(),
                        )?.toString().orEmpty()
                    }.getOrDefault("")
                } else {
                    ""
                }
                val cfgParts = cfgRaw.split('\n')
                val cfg = if (cfgRaw.isNotBlank()) {
                    CapturedYtCfg(
                        pageId = cfgParts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() },
                        dataSyncId = cfgParts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
                            ?.substringBefore("||")?.trim()?.takeIf { it.isNotEmpty() },
                        authUser = cfgParts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() },
                    )
                } else {
                    null
                }
                SwingUtilities.invokeLater {
                    if (loc.isNotBlank()) currentLocation = loc
                    refreshFromView(docCookie, cfg)
                }
            }
        } else {
            refreshFromView("", null)
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1_000L)
            probeWebViewSession()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val view = webViewRef
            webViewRef = null
            if (view != null) {
                Platform.runLater { runCatching { view.engine.load(null) } }
            }
        }
    }

    Column(modifier = modifier) {
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = if (capturedCookie != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(modifier = Modifier.height(8.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            SwingPanel(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    if (CookieHandler.getDefault() == null) {
                        CookieHandler.setDefault(CookieManager(null, CookiePolicy.ACCEPT_ALL))
                    }
                    val jfxPanel = JFXPanel()
                    Platform.runLater {
                        val webView = WebView()
                        webViewRef = webView
                        val engine = webView.engine
                        engine.isJavaScriptEnabled = true
                        engine.userAgent = desktopSignInUserAgent()
                        engine.locationProperty().addListener { _, _, loc ->
                            SwingUtilities.invokeLater {
                                currentLocation = loc.orEmpty()
                                probeWebViewSession()
                            }
                        }
                        engine.loadWorker.stateProperty().addListener { _, _, state ->
                            if (state == Worker.State.SUCCEEDED) {
                                SwingUtilities.invokeLater {
                                    probeWebViewSession()
                                }
                            }
                        }
                        jfxPanel.scene = Scene(webView)
                        engine.load(GOOGLE_LOGIN_URL)
                    }
                    jfxPanel
                },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        (CookieHandler.getDefault() as? CookieManager)?.cookieStore?.removeAll()
                        capturedCookie = null
                        capturedCfg = CapturedYtCfg()
                        Platform.runLater { webViewRef?.engine?.load(GOOGLE_LOGIN_URL) }
                    },
                ) {
                    Text("Reset Session")
                }
                OutlinedButton(onClick = probeWebViewSession) {
                    Text("Check Session")
                }
                OutlinedButton(onClick = onSwitchToPasteTab) {
                    Text("Use Browser Cookie")
                }
            }

            Button(
                enabled = capturedCookie != null,
                onClick = {
                    val cookie = capturedCookie ?: return@Button
                    onSessionCaptured(
                        cookie,
                        capturedCfg.pageId,
                        capturedCfg.dataSyncId ?: capturedCfg.pageId,
                        capturedCfg.authUser,
                    )
                },
            ) {
                Text("Complete Sign-In")
            }
        }
    }
}

@Composable
private fun CookiePasteTab(
    fxUnavailable: Boolean,
    onCookieCaptured: (cookie: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var cookieInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (fxUnavailable) {
            Text(
                text = "Embedded browser sign-in is unavailable in this environment. Paste a YouTube Music Cookie header or DevTools cURL command instead.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "1. Click 'Open YouTube Music' and sign in with your normal browser (Chrome, Edge, Firefox).\n2. Open DevTools (F12) -> Network -> right-click any request to music.youtube.com -> Copy as cURL (or copy the Cookie request header) and paste below.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { openSignInExternalBrowser(MUSIC_YOUTUBE_ORIGIN) }) {
                Text("Open YouTube Music")
            }
            OutlinedButton(
                onClick = {
                    val pasted = runCatching {
                        val cb = Toolkit.getDefaultToolkit().systemClipboard
                        if (cb.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                            cb.getData(DataFlavor.stringFlavor) as? String
                        } else {
                            null
                        }
                    }.getOrNull().orEmpty()
                    if (pasted.isNotBlank()) {
                        cookieInput = pasted
                        errorText = null
                    }
                },
            ) {
                Text("Paste from Clipboard")
            }
        }
        OutlinedTextField(
            value = cookieInput,
            onValueChange = {
                cookieInput = it
                errorText = null
            },
            label = { Text("Cookie header or Copy as cURL") },
            placeholder = { Text("SID=...; HSID=...; SAPISID=...; (or full curl 'https://music.youtube.com/...')") },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            isError = errorText != null,
        )
        errorText?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(
                onClick = {
                    val normalized = normalizeCookieHeader(cookieInput)
                    if (hasRequiredYoutubeAuthCookies(normalized)) {
                        onCookieCaptured(normalized)
                    } else {
                        errorText = "Cookie must include a non-empty SAPISID, __Secure-3PAPISID, or __Secure-1PAPISID value."
                    }
                },
            ) {
                Text("Sign In with Cookie")
            }
        }
    }
}
