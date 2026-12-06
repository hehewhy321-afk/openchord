package com.music.bitchord.data.sources.module

import com.music.bitchord.data.Http
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.sources.readBounded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared cross-platform Spine JS module manager using [PlatformJsExecutor]
 * (QuickJS on Android, QuickJS JVM on Desktop).
 */
class SharedModuleManager {

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val loadedModules = ConcurrentHashMap<String, LoadedModule>()

    data class LoadedModule(
        val module: SpineModule,
        val jsCode: String,
        val baseUrl: String,
    )

    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun keyOf(vararg parts: String) = parts.joinToString("|") { "${it.length}:$it" }

    private val loads = SharedCalls<LoadedModule>(ttlMs = 0, scope = calls, log = ::logReuse)
    private val searches = SharedCalls<ModuleSearchResponse>(SEARCH_TTL_MS, calls, ::logReuse)
    private val streams = SharedCalls<ModuleStreamResponse>(STREAM_TTL_MS, calls, ::logReuse)

    private fun logReuse(line: String) = TrackLog.d(TAG, line)

    private class CachedIndex(val modules: List<SpineModule>, val fetchedAtMs: Long)

    private val indexCache = mutableMapOf<String, CachedIndex>()
    private val indexLock = Mutex()

    suspend fun fetchIndex(sourceUrl: String): Result<List<SpineModule>> =
        withContext(Dispatchers.IO) {
            indexLock.withLock {
                val cached = indexCache[sourceUrl]
                if (cached != null && System.currentTimeMillis() - cached.fetchedAtMs < INDEX_TTL_MS) {
                    return@withContext Result.success(cached.modules)
                }
                runCatching {
                    val request = Request.Builder().url(sourceUrl).build()
                    Http.transportClient.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw Exception("HTTP ${resp.code} from $sourceUrl")
                        }
                        val body = resp.body?.string() ?: throw Exception("Empty body from $sourceUrl")
                        ModuleIndex.parseModules(json, body)
                    }
                }.onSuccess {
                    indexCache[sourceUrl] = CachedIndex(it, System.currentTimeMillis())
                }
            }
        }

    suspend fun loadModule(
        module: SpineModule,
        resolveBaseUrl: suspend (String) -> String = { it },
    ): Result<LoadedModule> = loads.get(
        key = module.id,
        describe = { "loadModule(${module.id})" },
    ) {
        loadModuleNow(module, resolveBaseUrl)
    }

    private suspend fun loadModuleNow(
        module: SpineModule,
        resolveBaseUrl: suspend (String) -> String,
    ): Result<LoadedModule> = withContext(Dispatchers.IO) {
        val cached = loadedModules[module.id]
        if (cached != null) {
            if (PlatformJsExecutor.isLoaded(module.id)) {
                return@withContext Result.success(cached)
            }
            val revived = PlatformJsExecutor.loadModule(module.id, cached.jsCode, cached.baseUrl).map { cached }
            if (revived.isSuccess) return@withContext revived
            loadedModules.remove(module.id)
        }

        runCatching {
            val downloadUrl = if (module.download.startsWith("http")) {
                module.download
            } else {
                val base = resolveBaseUrl(module.download)
                "$base/${module.download}"
            }
            if (!ModuleSandboxPolicy.allowsModuleDownload(downloadUrl)) {
                throw Exception("Module ${module.id} must be served over HTTPS (or a local index)")
            }
            val request = Request.Builder().url(downloadUrl).build()
            val jsCode = Http.transportClient.newCall(request).execute().use { resp ->
                if (!ModuleSandboxPolicy.allowsModuleDownload(resp.request.url.toString())) {
                    throw Exception("Module ${module.id} redirected to an address that is not HTTPS")
                }
                if (!resp.isSuccessful) {
                    throw Exception("HTTP ${resp.code} downloading module ${module.id}")
                }
                val body = resp.body ?: throw Exception("Empty body for module ${module.id}")
                val bytes = body.byteStream().use { readBounded(it, ModuleSandboxPolicy.MAX_MODULE_BYTES) }
                bytes.toString(Charsets.UTF_8)
            }
            val baseUrl = downloadUrl.substringBeforeLast("/")
            PlatformJsExecutor.loadModule(module.id, jsCode, baseUrl).getOrThrow()
            LoadedModule(module = module, jsCode = jsCode, baseUrl = baseUrl).also {
                loadedModules[module.id] = it
            }
        }
    }

    suspend fun searchTracks(
        loaded: LoadedModule,
        query: String,
        limit: Int = 50,
        settings: Map<String, String> = emptyMap(),
    ): Result<ModuleSearchResponse> = searches.get(
        key = keyOf(loaded.module.id, query, limit.toString(), settingsContextArg(settings)),
        describe = { "searchTracks(${loaded.module.id}, \"$query\")" },
    ) {
        withContext(Dispatchers.IO) {
            val contextArg = settingsContextArg(settings)
            runCatching {
                val result = PlatformJsExecutor.callExport(
                    moduleId = loaded.module.id,
                    functionName = "searchTracks",
                    args = listOf(JsLiteral.encode(query), limit.toString(), contextArg),
                ).getOrThrow()
                json.decodeFromString<ModuleSearchResponse>(result)
            }.onCancellation()
        }
    }

    suspend fun getStreamUrl(
        loaded: LoadedModule,
        trackId: String,
        quality: String = "",
        settings: Map<String, String> = emptyMap(),
    ): Result<ModuleStreamResponse> = streams.get(
        key = keyOf(loaded.module.id, trackId, quality, settingsContextArg(settings)),
        describe = { "getStreamUrl(${loaded.module.id}, $trackId, $quality)" },
    ) {
        withContext(Dispatchers.IO) {
            val contextArg = settingsContextArg(settings)
            runCatching {
                val result = PlatformJsExecutor.callExport(
                    moduleId = loaded.module.id,
                    functionName = "getTrackStreamUrl",
                    args = listOf(JsLiteral.encode(trackId), JsLiteral.encode(quality), contextArg),
                ).getOrThrow()
                json.decodeFromString<ModuleStreamResponse>(result)
            }.onCancellation()
        }
    }

    private fun <T> Result<T>.onCancellation(): Result<T> = also {
        (exceptionOrNull() as? CancellationException)?.let { throw it }
    }

    fun unloadModule(moduleId: String) {
        loadedModules.remove(moduleId)
        PlatformJsExecutor.unload(moduleId)
    }

    fun unloadAll() {
        loadedModules.clear()
        loads.clear()
        searches.clear()
        streams.clear()
        PlatformJsExecutor.unloadAll()
    }

    private companion object {
        const val TAG = "OpenChordJs"
        const val INDEX_TTL_MS = 10 * 60 * 1000L
        const val SEARCH_TTL_MS = 10 * 60 * 1000L
        const val STREAM_TTL_MS = 5 * 60 * 1000L
    }
}
