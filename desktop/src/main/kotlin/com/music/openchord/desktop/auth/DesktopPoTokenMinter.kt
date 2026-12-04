package com.music.openchord.desktop.auth

import com.music.bitchord.data.Http
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.potoken.BadWebViewException
import com.music.bitchord.data.innertube.potoken.PO_TOKEN_HTML
import com.music.bitchord.data.innertube.potoken.PoTokenException
import com.music.bitchord.data.innertube.potoken.PoTokenMinter
import com.music.bitchord.data.innertube.potoken.buildExceptionForJsError
import com.music.bitchord.data.innertube.potoken.parseChallengeData
import com.music.bitchord.data.innertube.potoken.parseIntegrityTokenData
import com.music.bitchord.data.innertube.potoken.stringToU8
import com.music.bitchord.data.innertube.potoken.u8ToBase64
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javafx.concurrent.Worker
import javafx.scene.web.WebEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import netscape.javascript.JSObject
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Thread-safe correlation registry for concurrent `obtainPoToken` invocations.
 * Every call receives a unique `identifier#counter` key so parallel requests for the same
 * `videoId` never collide.
 */
class PoTokenRequestRegistry {
    private val counter = AtomicLong()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<String>>()

    fun register(identifier: String, deferred: CompletableDeferred<String>): String {
        val key = "$identifier#${counter.incrementAndGet()}"
        pending[key] = deferred
        return key
    }

    fun complete(requestKey: String, value: String): Boolean =
        pending.remove(requestKey)?.complete(value) == true

    fun fail(requestKey: String, error: Throwable): Boolean =
        pending.remove(requestKey)?.completeExceptionally(error) == true

    fun remove(requestKey: String) {
        pending.remove(requestKey)
    }

    fun failAll(error: Throwable) {
        val keys = pending.keys.toList()
        for (key in keys) {
            pending.remove(key)?.completeExceptionally(error)
        }
    }
}

/**
 * Desktop [PoTokenMinter] driving the shared [PO_TOKEN_HTML] BotGuard script inside a JavaFX
 * [WebEngine] using `netscape.javascript.JSObject` for Java-to-JS and JS-to-Java bridging.
 */
class DesktopPoTokenMinter private constructor(
    private val initDeferred: CompletableDeferred<DesktopPoTokenMinter>,
) : PoTokenMinter {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val initResumed = AtomicBoolean(false)
    private val requestRegistry = PoTokenRequestRegistry()
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        onInitializationErrorCloseAndCancel(throwable)
    }

    // Must be retained strongly: JavaFX JSObject holds a weak reference to bridge members.
    private val jsBridge = JsBridge(this)

    private lateinit var webEngine: WebEngine

    @Volatile
    private var expirationInstant: Instant? = null

    @Volatile
    private var closed = false

    @Volatile
    override var isDead: Boolean = false
        private set

    override val isExpired: Boolean
        get() = expirationInstant?.let { Instant.now().isAfter(it) } == true

    private fun startOnFxThread() {
        webEngine = WebEngine().apply {
            userAgent = USER_AGENT
            isJavaScriptEnabled = true
            setOnError { event ->
                val msg = event.message ?: "JavaFX WebEngine error"
                TrackLog.e(TAG, "WebEngine error: $msg")
                handleJsUncaught(msg)
            }
            loadWorker.stateProperty().addListener { _, _, newState ->
                when (newState) {
                    Worker.State.SUCCEEDED -> onPageLoaded()
                    Worker.State.FAILED -> {
                        val err = loadWorker.exception
                        onInitializationErrorCloseAndCancel(
                            BadWebViewException("WebEngine failed loading PO_TOKEN_HTML: ${err?.message ?: "unknown"}"),
                        )
                    }
                    Worker.State.CANCELLED -> {
                        onInitializationErrorCloseAndCancel(
                            PoTokenException("WebEngine load cancelled"),
                        )
                    }
                    else -> Unit
                }
            }
            loadContent(PO_TOKEN_HTML, "text/html")
        }
    }

    private fun onPageLoaded() {
        if (closed) return
        try {
            val window = webEngine.executeScript("window") as JSObject
            window.setMember(JS_INTERFACE, jsBridge)
            webEngine.executeScript(
                """window.onerror = function(msg, src, line) {
                    if (window.$JS_INTERFACE) {
                        window.$JS_INTERFACE.onJsUncaughtError(String(msg || ''), String(src || ''), Number(line || 0));
                    }
                };""",
            )
            downloadAndRunBotguard()
        } catch (t: Throwable) {
            onInitializationErrorCloseAndCancel(BadWebViewException("JavaFX JSObject bridge setup failed: ${t.message}"))
        }
    }

    internal fun downloadAndRunBotguard() {
        TrackLog.d(TAG, "downloadAndRunBotguard() called")
        makeBotguardServiceRequest(
            url = "https://www.youtube.com/api/jnn/v1/Create",
            data = "[ \"$REQUEST_KEY\" ]",
        ) { responseBody ->
            val parsedChallengeData = parseChallengeData(responseBody)
            runScriptOnFx(
                """try {
                    data = $parsedChallengeData;
                    runBotGuard(data).then(function (result) {
                        this.webPoSignalOutput = result.webPoSignalOutput;
                        $JS_INTERFACE.onRunBotguardResult(result.botguardResponse);
                    }, function (error) {
                        $JS_INTERFACE.onJsInitializationError(String(error) + "\n" + (error && error.stack ? error.stack : ""));
                    });
                } catch (error) {
                    $JS_INTERFACE.onJsInitializationError(String(error) + "\n" + (error && error.stack ? error.stack : ""));
                }""",
            )
        }
    }

    internal fun onRunBotguardResult(botguardResponse: String) {
        makeBotguardServiceRequest(
            url = "https://www.youtube.com/api/jnn/v1/GenerateIT",
            data = "[ \"$REQUEST_KEY\", \"$botguardResponse\" ]",
        ) { responseBody ->
            try {
                val (integrityToken, expirationSeconds) = parseIntegrityTokenData(responseBody)
                expirationInstant = Instant.now()
                    .plusSeconds(expirationSeconds)
                    .minus(10, ChronoUnit.MINUTES)

                runScriptOnFx(
                    """try {
                        this.integrityToken = $integrityToken;
                        createPoTokenMinter(webPoSignalOutput, integrityToken).then(function() {
                            $JS_INTERFACE.onMinterCreated();
                        }).catch(function(error) {
                            $JS_INTERFACE.onJsInitializationError(String(error) + "\n" + (error && error.stack ? error.stack : ""));
                        });
                    } catch (error) {
                        $JS_INTERFACE.onJsInitializationError(String(error) + "\n" + (error && error.stack ? error.stack : ""));
                    }""",
                )
            } catch (e: Exception) {
                onInitializationErrorCloseAndCancel(PoTokenException("parseIntegrityTokenData failed: ${e.message}"))
            }
        }
    }

    internal fun onMinterCreated() {
        TrackLog.d(TAG, "Desktop PoToken minter initialized")
        if (initResumed.compareAndSet(false, true)) {
            initDeferred.complete(this)
        }
    }

    internal fun onJsInitializationError(error: String) {
        TrackLog.e(TAG, "Desktop PO-token JS initialization failed: $error")
        onInitializationErrorCloseAndCancel(buildExceptionForJsError(error))
    }

    internal fun handleJsUncaught(details: String) {
        if (initResumed.get()) {
            TrackLog.e(TAG, "Uncaught JS error after initialization: $details")
            isDead = true
            val exception = PoTokenException(details)
            close()
            requestRegistry.failAll(exception)
        } else {
            val exception = BadWebViewException(details)
            onInitializationErrorCloseAndCancel(exception)
            requestRegistry.failAll(exception)
        }
    }

    override suspend fun generatePoToken(identifier: String): String {
        if (isDead || closed) {
            throw PoTokenException("PoToken WebEngine is dead/closed — instance must be recreated")
        }
        val deferred = CompletableDeferred<String>()
        val requestKey = requestRegistry.register(identifier, deferred)
        val quotedRequestKey = Json.encodeToString(String.serializer(), requestKey)

        return try {
            withTimeout(GENERATE_TIMEOUT_MS) {
                JavaFxRuntime.onFxThread {
                    if (isDead || closed) {
                        throw PoTokenException("PoToken WebEngine is dead/closed")
                    }
                    // Ensure bridge remains attached to window before executing.
                    (webEngine.executeScript("window") as? JSObject)?.setMember(JS_INTERFACE, jsBridge)
                    webEngine.executeScript(
                        """(function() {
                            var requestKey = $quotedRequestKey;
                            try {
                                var u8Identifier = ${stringToU8(identifier)};
                                obtainPoToken(u8Identifier).then(function(poTokenU8) {
                                    $JS_INTERFACE.onObtainPoTokenResult(requestKey, poTokenU8.join(","));
                                }).catch(function(error) {
                                    $JS_INTERFACE.onObtainPoTokenError(requestKey, String(error) + "\n" + (error && error.stack ? error.stack : ""));
                                });
                            } catch (error) {
                                $JS_INTERFACE.onObtainPoTokenError(requestKey, String(error) + "\n" + (error && error.stack ? error.stack : ""));
                            }
                        })()""",
                    )
                }
                deferred.await()
            }
        } catch (e: TimeoutCancellationException) {
            isDead = true
            requestRegistry.remove(requestKey)
            TrackLog.e(TAG, "PO-token generation timed out after ${GENERATE_TIMEOUT_MS}ms")
            throw PoTokenException("poToken generation timed out after ${GENERATE_TIMEOUT_MS}ms")
        } finally {
            requestRegistry.remove(requestKey)
        }
    }

    internal fun onObtainPoTokenResult(requestKey: String, poTokenU8: String) {
        val poToken = try {
            u8ToBase64(poTokenU8)
        } catch (t: Throwable) {
            requestRegistry.fail(requestKey, t)
            return
        }
        requestRegistry.complete(requestKey, poToken)
    }

    internal fun onObtainPoTokenError(requestKey: String, error: String) {
        requestRegistry.fail(requestKey, PoTokenException(error))
    }

    private fun makeBotguardServiceRequest(
        url: String,
        data: String,
        handleResponseBody: (String) -> Unit,
    ) {
        scope.launch(exceptionHandler) {
            val request = Request.Builder()
                .post(data.toRequestBody())
                .headers(
                    mapOf(
                        "User-Agent" to USER_AGENT,
                        "Accept" to "application/json",
                        "Content-Type" to "application/json+protobuf",
                        "x-goog-api-key" to GOOGLE_API_KEY,
                        "x-user-agent" to "grpc-web-javascript/0.1",
                    ).toHeaders(),
                )
                .url(url)
                .build()

            val (httpCode, body) = withContext(Dispatchers.IO) {
                Http.client.newCall(request).execute().use { response ->
                    response.code to if (response.code == 200) response.body?.string() else null
                }
            }

            if (body.isNullOrEmpty()) {
                onInitializationErrorCloseAndCancel(
                    PoTokenException("Invalid botguard response (code=$httpCode, empty body)"),
                )
            } else {
                JavaFxRuntime.onFxThread {
                    if (!closed) handleResponseBody(body)
                }
            }
        }
    }

    private fun runScriptOnFx(script: String) {
        if (closed) return
        webEngine.executeScript(script)
    }

    private fun onInitializationErrorCloseAndCancel(error: Throwable) {
        close()
        if (initResumed.compareAndSet(false, true)) {
            initDeferred.completeExceptionally(error)
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        requestRegistry.failAll(PoTokenException("PoToken minter closed"))

        if (::webEngine.isInitialized && JavaFxRuntime.isSupported()) {
            javafx.application.Platform.runLater {
                runCatching { webEngine.load(null) }
                    .onFailure { TrackLog.w(TAG, "WebEngine teardown failed: ${it.message}") }
            }
        }
    }

    /** Public JSObject bridge exposed to WebEngine `window.DesktopPoTokenBridge`. */
    class JsBridge(private val owner: DesktopPoTokenMinter) {
        fun downloadAndRunBotguard() = owner.downloadAndRunBotguard()
        fun onRunBotguardResult(botguardResponse: String) = owner.onRunBotguardResult(botguardResponse)
        fun onMinterCreated() = owner.onMinterCreated()
        fun onJsInitializationError(error: String) = owner.onJsInitializationError(error)
        fun onJsUncaughtError(message: String, source: String, line: Int) =
            owner.handleJsUncaught("\"$message\", source: $source ($line)")
        fun onObtainPoTokenResult(requestKey: String, poTokenU8: String) =
            owner.onObtainPoTokenResult(requestKey, poTokenU8)
        fun onObtainPoTokenError(requestKey: String, error: String) =
            owner.onObtainPoTokenError(requestKey, error)
    }

    companion object {
        private const val TAG = "DesktopPoTokenMinter"
        private const val GOOGLE_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
        private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"
        private const val JS_INTERFACE = "DesktopPoTokenBridge"
        private const val INIT_TIMEOUT_MS = 45_000L
        private const val GENERATE_TIMEOUT_MS = 15_000L

        /** Creates and initializes a ready [DesktopPoTokenMinter], or throws [BadWebViewException]/[PoTokenException]. */
        suspend fun create(): DesktopPoTokenMinter {
            if (!JavaFxRuntime.isSupported()) {
                throw BadWebViewException("JavaFX WebView runtime is unavailable on this system")
            }
            val initDeferred = CompletableDeferred<DesktopPoTokenMinter>()
            val minter = DesktopPoTokenMinter(initDeferred)
            return try {
                withTimeout(INIT_TIMEOUT_MS) {
                    JavaFxRuntime.onFxThread { minter.startOnFxThread() }
                    initDeferred.await()
                }
            } catch (e: TimeoutCancellationException) {
                TrackLog.e(TAG, "DesktopPoTokenMinter init timed out after ${INIT_TIMEOUT_MS}ms")
                withContext(NonCancellable) {
                    minter.initResumed.set(true)
                    minter.close()
                }
                throw PoTokenException("DesktopPoTokenMinter init timed out after ${INIT_TIMEOUT_MS}ms")
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    minter.initResumed.set(true)
                    minter.close()
                }
                throw e
            }
        }
    }
}
