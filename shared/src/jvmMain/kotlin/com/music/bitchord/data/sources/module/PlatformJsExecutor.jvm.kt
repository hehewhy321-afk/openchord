package com.music.bitchord.data.sources.module

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.AsyncFunctionBinding
import com.dokar.quickjs.binding.FunctionBinding
import com.dokar.quickjs.binding.define
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.sources.readBounded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Desktop JVM sandboxed QuickJS engine pool executing Spine JS modules
 * under [ModuleSandboxPolicy].
 */
actual object PlatformJsExecutor {

    private const val TAG = "OpenChordJs"
    private const val MAX_MODULES = 12
    private const val ENGINES_PER_MODULE = 3

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private class Pool(val jsCode: String, val fetchBase: String) {
        val free = Channel<QuickJs>(Channel.UNLIMITED)
        val lock = Mutex()
        var started = 0
        val made = mutableListOf<QuickJs>()
        val inUse = AtomicInteger()
    }

    private val syncHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val remoteModuleClient by lazy {
        syncHttpClient.newBuilder().dns(SandboxDns(allowPrivate = false)).build()
    }

    private val localModuleClient by lazy {
        syncHttpClient.newBuilder().dns(SandboxDns(allowPrivate = true)).build()
    }

    private fun clientFor(fetchBase: String): OkHttpClient =
        if (ModuleSandboxPolicy.baseAllowsPrivate(fetchBase)) localModuleClient else remoteModuleClient

    private val engineLock = Any()
    private val pools = LinkedHashMap<String, Pool>(16, 0.75f, true)

    internal fun evictionVictims(
        lruOrder: List<String>,
        inUse: (String) -> Int,
        excess: Int,
    ): List<String> {
        if (excess <= 0) return emptyList()
        return lruOrder.filter { inUse(it) == 0 }.take(excess)
    }

    actual fun isLoaded(moduleId: String): Boolean =
        synchronized(engineLock) { pools.containsKey(moduleId) }

    actual suspend fun loadModule(moduleId: String, jsCode: String, fetchBase: String): Result<Unit> {
        val evicted = synchronized(engineLock) {
            if (pools.containsKey(moduleId)) {
                return Result.success(Unit)
            }
            buildList {
                if (pools.size >= MAX_MODULES) {
                    val victims = evictionVictims(
                        lruOrder = pools.keys.toList(),
                        inUse = { id -> pools[id]?.inUse?.get() ?: 0 },
                        excess = pools.size - MAX_MODULES + 1,
                    )
                    victims.forEach { id ->
                        pools.remove(id)?.let { addAll(it.made) }
                    }
                }
            }
        }
        evicted.forEach { runCatching { it.close() } }

        return withContext(Dispatchers.Default) {
            runCatching { newEngine(jsCode, fetchBase) }
                .onSuccess { qjs ->
                    val pool = Pool(jsCode, fetchBase)
                    pool.started = 1
                    pool.made += qjs
                    pool.free.trySend(qjs)
                    synchronized(engineLock) { pools[moduleId] = pool }
                }
                .onFailure { TrackLog.e(TAG, "loadModule FAILED for $moduleId: ${it.message}", it) }
                .map { }
        }
    }

    private suspend fun newEngine(jsCode: String, fetchBase: String): QuickJs {
        val qjs = QuickJs.create(Dispatchers.Default)
        qjs.maxStackSize = 512 * 1024L
        qjs.memoryLimit = ModuleSandboxPolicy.MEMORY_LIMIT_BYTES
        qjs.evaluationTimeoutMillis = ModuleSandboxPolicy.EVALUATION_TIMEOUT_MS
        try {
            bindConsole(qjs)
            bindAsyncFetch(qjs, fetchBase)
            qjs.evaluate<String>(POLYFILLS)
            val cleanCode = preprocessModuleCode(jsCode)
            val exportedNames = extractExportedNames(jsCode)
            val exportAttach = exportedNames.joinToString("\n") { name ->
                "if (typeof $name !== 'undefined' && typeof module.exports['$name'] === 'undefined') { module.exports['$name'] = $name; }"
            }
            qjs.evaluate<String>(
                """
                var __spine_iife_error = null;
                var __spine_mod = (function() {
                    try {
                        var module = { exports: {} };
                        var exports = module.exports;
                        var self = {};
                        $cleanCode
                        $exportAttach
                        if (module.exports && Object.keys(module.exports).length > 0) {
                            return module.exports;
                        }
                        var fallback = {};
                        var names = ['searchTracks','getTrackStreamUrl','getTrackMetadata','getAlbumTracks','getArtistTopTracks','searchAlbums','searchArtists'];
                        for (var i = 0; i < names.length; i++) {
                            try {
                                var v = eval(names[i]);
                                if (typeof v === 'function') fallback[names[i]] = v;
                            } catch(_) {}
                        }
                        return fallback;
                    } catch(e) {
                        __spine_iife_error = e && e.message ? e.message : String(e);
                        return {};
                    }
                })();
                'ok'
                """.trimIndent(),
            )
            val iifeError = qjs.evaluate<String>("__spine_iife_error || 'none'")
            if (iifeError != "none") throw IllegalStateException("Module init error: $iifeError")
            return qjs
        } catch (e: Throwable) {
            qjs.close()
            throw e
        }
    }

    private suspend fun acquire(pool: Pool): QuickJs {
        pool.free.tryReceive().getOrNull()?.let { return it }
        val mine = pool.lock.withLock {
            if (pool.started >= ENGINES_PER_MODULE) return@withLock false
            pool.started++
            true
        }
        if (!mine) return pool.free.receive()
        return try {
            newEngine(pool.jsCode, pool.fetchBase).also { fresh ->
                pool.lock.withLock { pool.made += fresh }
            }
        } catch (e: Throwable) {
            pool.lock.withLock { pool.started-- }
            throw e
        }
    }

    actual suspend fun callExport(moduleId: String, functionName: String, args: List<String>): Result<String> {
        val pool = synchronized(engineLock) { pools[moduleId] }
            ?: return Result.failure(IllegalStateException("Module $moduleId is not loaded"))

        return withContext(Dispatchers.Default) {
            val qjs = try {
                acquire(pool)
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                return@withContext Result.failure(e)
            }
            pool.inUse.incrementAndGet()
            val cancellation = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause is CancellationException) {
                    runCatching { qjs.interruptEvaluation() }
                }
            }
            try {
                runCatching {
                    val hasFn = qjs.evaluate<String>("typeof __spine_mod['$functionName']")
                    if (hasFn != "function") {
                        throw IllegalStateException("$functionName is not a function on module $moduleId")
                    }
                    val argsStr = args.joinToString(",")
                    qjs.evaluate<String>(
                        """
                        var __spine_resolved_json = undefined;
                        (async function() {
                            var __fn = __spine_mod['$functionName'];
                            if (!__fn) {
                                __spine_resolved_json = JSON.stringify({ error: '$functionName not found' });
                                return;
                            }
                            try {
                                var r = await __fn($argsStr);
                                __spine_resolved_json = typeof r === 'string' ? r : JSON.stringify(r);
                            } catch(e) {
                                __spine_resolved_json = JSON.stringify({ error: e && e.message ? e.message : String(e) });
                            }
                        })();
                        """.trimIndent(),
                    )
                    qjs.evaluate<String>("__spine_resolved_json")
                }.onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    TrackLog.e(TAG, "callExport FAILED for $moduleId.$functionName: ${failure.message}", failure)
                }
            } finally {
                cancellation?.dispose()
                pool.inUse.decrementAndGet()
                pool.free.trySend(qjs)
            }
        }
    }

    actual fun unload(moduleId: String) {
        val closing = synchronized(engineLock) { pools.remove(moduleId) }?.made.orEmpty()
        closing.forEach { runCatching { it.close() } }
    }

    actual fun unloadAll() {
        val all = synchronized(engineLock) {
            val values = pools.values.flatMap { it.made }
            pools.clear()
            values
        }
        all.forEach { runCatching { it.close() } }
    }

    internal fun preprocessModuleCode(jsCode: String): String {
        val code = jsCode.trim()
        val exportPattern = Regex("""^export\s+const\s+\w+\s*=\s*`""")
        val exportMatch = exportPattern.find(code)
        if (exportMatch != null) {
            val contentStart = exportMatch.range.last + 1
            var i = contentStart
            while (i < code.length) {
                if (code[i] == '\\' && i + 1 < code.length) { i += 2; continue }
                if (code[i] == '`') return code.substring(contentStart, i).trim()
                i++
            }
        }
        var result = code
        result = result.replace(Regex("""\bexport\s+default\s+(?=function|class|const|let|var|async)"""), "")
        result = result.replace(Regex("""\bexport\s+(const|let|var|function|class|async)\b"""), "$1")
        result = result.replace(Regex("""\bexport\s*\{[^}]*\}\s*;?"""), "")
        return result
    }

    private fun extractExportedNames(code: String): Set<String> {
        val names = linkedSetOf<String>()
        Regex("""\bexport\s+(?:default\s+)?(?:async\s+)?function\s+([A-Za-z_${'$'}][\w${'$'}]*)""")
            .findAll(code).forEach { names += it.groupValues[1] }
        Regex("""\bexport\s+(?:const|let|var|class)\s+([A-Za-z_${'$'}][\w${'$'}]*)""")
            .findAll(code).forEach { names += it.groupValues[1] }
        Regex("""\bexport\s*\{([^}]*)\}""").findAll(code).forEach { match ->
            match.groupValues[1].split(',').forEach { entry ->
                val clean = entry.trim().substringBefore(" as ").trim()
                if (clean.matches(Regex("""[A-Za-z_${'$'}][\w${'$'}]*"""))) names += clean
            }
        }
        return names
    }

    private fun bindConsole(qjs: QuickJs) {
        qjs.define("console") {
            function("log", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.d(TAG, "[JS] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
            function("error", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.e(TAG, "[JS-ERR] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
            function("warn", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.w(TAG, "[JS-WARN] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
            function("info", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.i(TAG, "[JS-INFO] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
        }
    }

    private suspend fun bindAsyncFetch(qjs: QuickJs, fetchBase: String) {
        qjs.define("__spine") {
            asyncFunction("fetch", object : AsyncFunctionBinding<String> {
                override suspend fun invoke(args: Array<Any?>): String {
                    val rawUrl = args[0]?.toString() ?: throw IllegalArgumentException("fetch requires a URL")
                    val method = args[1]?.toString() ?: "GET"
                    val headersJson = args[2]?.toString() ?: "{}"
                    val body = args[3]?.toString()
                    val url = resolveUrl(rawUrl, fetchBase)

                    val (statusCode, responseBody) = withContext(Dispatchers.IO) {
                        fetchUrlSync(url, method, headersJson, body, fetchBase)
                    }
                    return buildJsonObject {
                        put("status", statusCode)
                        put("ok", statusCode in 200..299)
                        put("body", responseBody)
                    }.toString()
                }
            })
            asyncFunction("setTimeout", object : AsyncFunctionBinding<String> {
                override suspend fun invoke(args: Array<Any?>): String {
                    val ms = args.getOrNull(1)?.toString()?.toLongOrNull() ?: 0L
                    delay(ms)
                    return "0"
                }
            })
            asyncFunction("clearTimeout", object : AsyncFunctionBinding<String> {
                override suspend fun invoke(args: Array<Any?>): String = "ok"
            })
        }

        qjs.evaluate<Unit>(
            """
            var fetch = async function(url, options) {
                var method = 'GET';
                var headers = '{}';
                var body = null;
                if (options) {
                    method = options.method || 'GET';
                    if (options.headers) {
                        if (typeof options.headers === 'string') {
                            headers = options.headers;
                        } else {
                            try { headers = JSON.stringify(options.headers); } catch(e) { headers = '{}'; }
                        }
                    }
                    if (options.body !== undefined && options.body !== null) {
                        body = typeof options.body === 'string' ? options.body : JSON.stringify(options.body);
                    }
                    if (options.signal && options.signal.aborted) {
                        throw new Error('Aborted');
                    }
                }
                var raw = JSON.parse(await __spine.fetch(url, method, headers, body));
                var respBody = raw.body;
                return {
                    ok: raw.ok,
                    status: raw.status,
                    statusText: raw.ok ? 'OK' : 'Error',
                    json: function() { try { return JSON.parse(respBody); } catch(e) { throw new Error('Invalid JSON: ' + respBody.substring(0, 200)); } },
                    text: function() { return respBody; },
                    arrayBuffer: function() { throw new Error('Not implemented'); },
                    clone: function() { return this; },
                    headers: { get: function(k) { return null; } }
                };
            };
            var setTimeout = async function(fn, ms) {
                await __spine.setTimeout(null, ms || 0);
                if (typeof fn === 'function') fn();
                return 0;
            };
            var clearTimeout = function(id) {};
            """.trimIndent(),
        )
    }

    private fun resolveUrl(url: String, base: String): String {
        if (url.startsWith("http://") || url.startsWith("https://")) return url
        if (base.isEmpty()) return url
        return if (url.startsWith("/")) {
            val scheme = base.substringBefore("://")
            val host = base.substringAfter("://").substringBefore("/")
            "$scheme://$host$url"
        } else {
            "$base/$url"
        }
    }

    private fun fetchUrlSync(
        url: String,
        method: String,
        headersJson: String,
        body: String?,
        fetchBase: String,
    ): Pair<Int, String> {
        var currentUrl = url
        var currentHeaders = parseHeaders(headersJson)
        repeat(ModuleSandboxPolicy.MAX_REDIRECTS + 1) {
            if (!ModuleSandboxPolicy.allowsDestination(currentUrl, fetchBase)) {
                throw IllegalStateException("Module network destination is not permitted")
            }
            val builder = Request.Builder().url(currentUrl)
            var hasUserAgent = false
            for ((key, value) in currentHeaders) {
                builder.header(key, value)
                if (key.equals("user-agent", ignoreCase = true)) hasUserAgent = true
            }
            if (!hasUserAgent) builder.header("User-Agent", MODULE_USER_AGENT)

            when (method.uppercase(Locale.ROOT)) {
                "POST" -> builder.post((body ?: "").toRequestBody(JSON_MEDIA))
                "PUT" -> builder.put((body ?: "").toRequestBody(JSON_MEDIA))
                "DELETE" -> builder.delete()
                "HEAD" -> builder.head()
                else -> builder.get()
            }

            clientFor(fetchBase).newCall(builder.build()).execute().use { response ->
                if (response.code in 300..399) {
                    val next = response.header("Location")
                        ?.let { response.request.url.resolve(it)?.toString() }
                        ?: throw IllegalStateException("Module redirect without a usable Location")
                    currentHeaders = ModuleSandboxPolicy.headersForRedirect(currentUrl, next, currentHeaders)
                    currentUrl = next
                    return@repeat
                }
                val respBody = response.body ?: return response.code to ""
                if (respBody.contentLength() > ModuleSandboxPolicy.MAX_RESPONSE_BYTES) {
                    throw IllegalStateException("Module response exceeded the size limit")
                }
                val bytes = respBody.byteStream().use { readBounded(it, ModuleSandboxPolicy.MAX_RESPONSE_BYTES) }
                return response.code to bytes.toString(Charsets.UTF_8)
            }
        }
        throw IllegalStateException("Module request followed too many redirects")
    }

    private fun parseHeaders(headersJson: String): Map<String, String> = runCatching {
        val obj = json.parseToJsonElement(headersJson) as? JsonObject ?: return emptyMap()
        buildMap {
            for ((k, v) in obj) {
                val str = (v as? JsonPrimitive)?.contentOrNull ?: v.toString()
                put(k, str)
            }
        }
    }.getOrDefault(emptyMap())

    private const val MODULE_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private const val POLYFILLS = """
        if (typeof AbortController === 'undefined') {
            var AbortController = function() { this.signal = { aborted: false }; };
            AbortController.prototype.abort = function() { this.signal.aborted = true; };
        }
        if (typeof Object.assign !== 'function') {
            Object.assign = function(target) {
                if (target == null) throw new TypeError('Cannot convert undefined or null to object');
                var to = Object(target);
                for (var i = 1; i < arguments.length; i++) {
                    var source = arguments[i];
                    if (source != null) {
                        for (var key in source) {
                            if (Object.prototype.hasOwnProperty.call(source, key)) to[key] = source[key];
                        }
                    }
                }
                return to;
            };
        }
        if (typeof Promise.any !== 'function') {
            Promise.any = function(promises) {
                return new Promise(function(resolve, reject) {
                    var errors = [];
                    var remaining = promises.length;
                    if (remaining === 0) { reject(new AggregateError([], 'All promises were rejected')); return; }
                    promises.forEach(function(p, i) {
                        Promise.resolve(p).then(resolve, function(e) {
                            errors[i] = e;
                            remaining--;
                            if (remaining === 0) reject(new AggregateError(errors, 'All promises were rejected'));
                        });
                    });
                });
            };
        }
        if (typeof Promise.allSettled !== 'function') {
            Promise.allSettled = function(promises) {
                return Promise.all(promises.map(function(p) {
                    return Promise.resolve(p).then(
                        function(value) { return { status: 'fulfilled', value: value }; },
                        function(reason) { return { status: 'rejected', reason: reason }; }
                    );
                }));
            };
        }
        if (typeof AggregateError === 'undefined') {
            var AggregateError = function(errors, message) {
                this.errors = errors;
                this.message = message || '';
                this.name = 'AggregateError';
            };
            AggregateError.prototype = Object.create(Error.prototype);
        }
        if (typeof atob === 'undefined') {
            var atob = function(input) {
                var chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=';
                var str = String(input).replace(/=+${'$'}/, '');
                var output = '';
                for (var bc = 0, bs, buffer, idx = 0; buffer = str.charAt(idx++); ~buffer && (bs = bc % 4 ? bs * 64 + buffer : buffer, bc++ % 4) ? output += String.fromCharCode(255 & bs >> (-2 * bc & 6)) : 0) {
                    buffer = chars.indexOf(buffer);
                }
                return output;
            };
        }
        if (typeof setTimeout === 'undefined') {
            var __spine_timers = {};
            var __spine_timer_id = 0;
            var setTimeout = function(fn, ms) {
                var id = ++__spine_timer_id;
                __spine_timers[id] = { fn: fn, ms: ms || 0 };
                return id;
            };
            var clearTimeout = function(id) {
                if (__spine_timers[id]) delete __spine_timers[id];
            };
        }
        if (typeof clearTimeout === 'undefined') {
            var clearTimeout = function(id) {
                if (typeof __spine_timers !== 'undefined' && __spine_timers[id]) delete __spine_timers[id];
            };
        }
        if (typeof URL === 'undefined') {
            var URL = function(url, base) {
                this.href = url;
                try {
                    var a = url.replace(/^[^:]+:/, 'http:');
                    var match = a.match(/^\/\/([^/]+)(\/.*)?$/);
                    if (match) {
                        this.hostname = match[1];
                        this.pathname = match[2] || '/';
                    } else {
                        var m2 = a.match(/^https?:\/\/([^/]+)(\/.*)?$/);
                        if (m2) { this.hostname = m2[1]; this.pathname = m2[2] || '/'; }
                    }
                } catch(e) {}
            };
        }
    """
}
