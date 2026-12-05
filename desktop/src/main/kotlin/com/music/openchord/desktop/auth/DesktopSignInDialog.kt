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

private const val GOOGLE_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
private const val MUSIC_YOUTUBE_ORIGIN = "https://music.youtube.com"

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
) {
    val fxSupported = remember { JavaFxRuntime.isSupported() }
    var selectedTab by remember { mutableIntStateOf(if (fxSupported) 0 else 1) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.width(760.dp).height(640.dp),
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
                        text = { Text("Paste Cookie") },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedTab == 0 && fxSupported) {
                    BrowserSignInTab(
                        onCookieCaptured = onCookieCaptured,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    CookiePasteTab(
                        fxUnavailable = !fxSupported,
                        onCookieCaptured = onCookieCaptured,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserSignInTab(
    onCookieCaptured: (cookie: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cookieManager = remember {
        (CookieHandler.getDefault() as? CookieManager)
            ?: CookieManager(null, CookiePolicy.ACCEPT_ALL).also { CookieHandler.setDefault(it) }
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentLocation by remember { mutableStateOf(GOOGLE_LOGIN_URL) }
    var capturedCookie by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf("Sign in with your Google account, then confirm below.") }

    val refreshCookies = {
        val extracted = extractCookiesForUrl(cookieManager)
        if (hasRequiredYoutubeAuthCookies(extracted)) {
            capturedCookie = extracted
            statusText = "YouTube Music session ready. Click 'Complete Sign-In' to save."
        } else {
            capturedCookie = null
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            SwingPanel(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    val jfxPanel = JFXPanel()
                    Platform.runLater {
                        val webView = WebView()
                        webViewRef = webView
                        val engine = webView.engine
                        engine.isJavaScriptEnabled = true
                        engine.locationProperty().addListener { _, _, loc ->
                            SwingUtilities.invokeLater {
                                currentLocation = loc.orEmpty()
                                refreshCookies()
                            }
                        }
                        engine.loadWorker.stateProperty().addListener { _, _, state ->
                            if (state == Worker.State.SUCCEEDED) {
                                SwingUtilities.invokeLater {
                                    refreshCookies()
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
                        cookieManager.cookieStore.removeAll()
                        capturedCookie = null
                        Platform.runLater { webViewRef?.engine?.load(GOOGLE_LOGIN_URL) }
                    },
                ) {
                    Text("Reset Session")
                }
                OutlinedButton(onClick = refreshCookies) {
                    Text("Check Session")
                }
            }

            Button(
                enabled = capturedCookie != null && currentLocation.startsWith(MUSIC_YOUTUBE_ORIGIN),
                onClick = { capturedCookie?.let(onCookieCaptured) },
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
                text = "Embedded browser sign-in is unavailable in this environment. Paste a YouTube Music Cookie header instead.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "Open music.youtube.com in your browser, open DevTools -> Network -> select any request to music.youtube.com -> copy the Cookie request header.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = cookieInput,
            onValueChange = {
                cookieInput = it
                errorText = null
            },
            label = { Text("Cookie header") },
            placeholder = { Text("SID=...; HSID=...; SAPISID=...; ...") },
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
