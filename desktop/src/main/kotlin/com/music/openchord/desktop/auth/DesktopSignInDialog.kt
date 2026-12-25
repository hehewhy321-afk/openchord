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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.net.CookieHandler
import java.net.CookieManager
import java.net.URI
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MUSIC_YOUTUBE_ORIGIN = "https://music.youtube.com"
private val YOUTUBE_COOKIE_URIS = listOf(
    URI("https://music.youtube.com/"),
    URI("https://www.youtube.com/"),
    URI("https://accounts.google.com/"),
)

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
 * Desktop Google / YouTube Music sign-in dialog using a genuine system Chromium browser
 * (Chrome, Edge, Brave, or Chromium) over localhost CDP with full Passkey and 2FA support,
 * plus a Cookie-Paste / cURL fallback tab.
 */
@Composable
fun DesktopSignInDialog(
    onCookieCaptured: (cookie: String) -> Unit,
    onDismiss: () -> Unit,
    onSessionCaptured: ((cookie: String, pageId: String?, dataSyncId: String?, authUser: String?) -> Unit)? = null,
) {
    val detectedBrowser = remember { detectChromiumBrowser() }
    var selectedTab by remember { mutableIntStateOf(if (detectedBrowser != null) 0 else 1) }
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
            modifier = Modifier.width(640.dp).height(480.dp),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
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
                        enabled = detectedBrowser != null,
                        onClick = { if (detectedBrowser != null) selectedTab = 0 },
                        text = {
                            Text(
                                if (detectedBrowser != null) "Browser Sign-In"
                                else "Browser (Unavailable)",
                            )
                        },
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Paste Cookie / cURL") },
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (selectedTab == 0 && detectedBrowser != null) {
                    BrowserSignInTab(
                        browser = detectedBrowser,
                        onSessionCaptured = handleCaptured,
                        onSwitchToPasteTab = { selectedTab = 1 },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    CookiePasteTab(
                        browserUnavailable = detectedBrowser == null,
                        onCookieCaptured = { cookie -> handleCaptured(cookie, null, null, null) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserSignInTab(
    browser: DetectedBrowser,
    onSessionCaptured: (cookie: String, pageId: String?, dataSyncId: String?, authUser: String?) -> Unit,
    onSwitchToPasteTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var activeSession by remember { mutableStateOf<BrowserSignInSession?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var isWaiting by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var statusText by remember {
        mutableStateOf("Opens a private, temporary ${browser.name} window for secure Google sign-in with Passkeys & 2FA.")
    }
    var readySession by remember { mutableStateOf<CapturedBrowserSession?>(null) }

    val startBrowserSignIn: () -> Unit = {
        activeJob?.cancel()
        activeSession?.cancel()
        readySession = null
        errorText = null
        isWaiting = true
        statusText = "Launching ${browser.name}…"
        val session = BrowserSignInSession(browser = browser)
        activeSession = session
        activeJob = scope.launch {
            session.run { event ->
                when (event) {
                    is BrowserSignInEvent.Waiting -> {
                        isWaiting = true
                        errorText = null
                        statusText = "Waiting for sign-in in ${event.browserName}… It will close automatically once YouTube Music loads."
                    }
                    is BrowserSignInEvent.AuthDetected -> {
                        readySession = session.currentValidSession()
                        statusText = event.message
                    }
                    is BrowserSignInEvent.Completed -> {
                        isWaiting = false
                        errorText = null
                        statusText = "Session captured! Signing in…"
                        onSessionCaptured(
                            event.session.cookie,
                            event.session.pageId,
                            event.session.dataSyncId,
                            event.session.authUser,
                        )
                    }
                    is BrowserSignInEvent.Failed -> {
                        isWaiting = false
                        errorText = event.message
                        statusText = "Sign-in did not complete."
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        startBrowserSignIn()
    }

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
            activeSession?.cancel()
            activeSession = null
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(horizontal = 24.dp),
            ) {
                if (isWaiting) {
                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                }
                Text(
                    text = "Sign in with ${browser.name}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = errorText ?: statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorText != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Uses your real, up-to-date browser in an isolated profile that is deleted immediately after sign-in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = startBrowserSignIn) {
                    Text(if (isWaiting) "Open Browser Again" else "Launch ${browser.name}")
                }
                OutlinedButton(onClick = onSwitchToPasteTab) {
                    Text("Use Cookie / cURL")
                }
            }

            if (readySession != null) {
                Button(
                    onClick = {
                        val s = readySession ?: return@Button
                        activeJob?.cancel()
                        activeSession?.cancel()
                        onSessionCaptured(s.cookie, s.pageId, s.dataSyncId, s.authUser)
                    },
                ) {
                    Text("Finish Sign-In")
                }
            }
        }
    }
}

@Composable
private fun CookiePasteTab(
    browserUnavailable: Boolean,
    onCookieCaptured: (cookie: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var cookieInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (browserUnavailable) {
            Text(
                text = "No supported Chromium browser (Chrome, Edge, Brave, or Chromium) was detected. Paste a YouTube Music Cookie header or DevTools cURL command instead.",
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
