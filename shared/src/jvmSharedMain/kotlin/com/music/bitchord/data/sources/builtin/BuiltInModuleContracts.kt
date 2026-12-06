package com.music.bitchord.data.sources.builtin

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.StreamFormat
import com.music.bitchord.data.sources.TrackMatcher
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.runBlocking
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

const val NO_ACCOUNT_LABEL = "No account needed"

sealed interface ModuleAccountState {
    data object SignedOut : ModuleAccountState
    data class SignedIn(val label: String) : ModuleAccountState
    data class Expired(val reason: String) : ModuleAccountState
}

data class ModuleDiagnosticStep(
    val name: String,
    val ok: Boolean?,
    val detail: String,
)

data class ModuleServerEntry(
    val url: String,
    val name: String,
    val builtIn: Boolean,
)

enum class ModuleServerProblem {
    NOT_A_LINK,
    UNREACHABLE,
    NOT_A_SERVER,
    ALREADY_ADDED,
}

data class ModuleOptionItem(
    val id: String,
    val label: String,
    val description: String,
)

data class ModuleChoiceSpec(
    val id: String,
    val label: String,
    val options: List<ModuleOptionItem>,
)

interface ModuleKeyValueStore {
    fun get(key: String): String?
    fun set(key: String, value: String?)
}

class InMemoryModuleStore : ModuleKeyValueStore {
    private val map = ConcurrentHashMap<String, String>()
    override fun get(key: String): String? = map[key]
    override fun set(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

class ModuleHttpRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val contentType: String? = null,
)

class ModuleHttpResponse(
    val code: Int,
    val body: ByteArray,
    val headers: Map<String, String> = emptyMap(),
) {
    val ok: Boolean get() = code in 200..299
    val text: String get() = body.decodeToString()
    fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]
}

fun interface ModuleHttpClient {
    fun execute(request: ModuleHttpRequest): ModuleHttpResponse
}

object KtorModuleHttpClient : ModuleHttpClient {
    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 8_000
                socketTimeoutMillis = 15_000
            }
            expectSuccess = false
        }
    }

    override fun execute(request: ModuleHttpRequest): ModuleHttpResponse = runBlocking {
        val response = client.request(request.url) {
            method = when (request.method.uppercase(Locale.ROOT)) {
                "POST" -> HttpMethod.Post
                "PUT" -> HttpMethod.Put
                "DELETE" -> HttpMethod.Delete
                "HEAD" -> HttpMethod.Head
                else -> HttpMethod.Get
            }
            headers {
                request.headers.forEach { (k, v) -> append(k, v) }
            }
            if (request.body != null) {
                request.contentType?.let { contentType(ContentType.parse(it)) }
                setBody(request.body)
            }
        }
        val responseHeaders = buildMap {
            response.headers.entries().forEach { (key, values) ->
                values.firstOrNull()?.let { put(key.lowercase(Locale.ROOT), it) }
            }
        }
        ModuleHttpResponse(
            code = response.status.value,
            body = response.readRawBytes(),
            headers = responseHeaders,
        )
    }
}

data class BuiltInTrackQuery(
    val title: String,
    val artists: List<String>,
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val videoId: String? = null,
) {
    fun toMatcherTarget(): TrackMatcher.Target = TrackMatcher.Target(
        title = title,
        artist = artists.joinToString(", "),
        durationSec = durationMs?.let { (it / 1000L).toInt() }?.takeIf { it > 0 },
        album = album,
    )

    companion object {
        fun fromTarget(target: TrackMatcher.Target, videoId: String? = null): BuiltInTrackQuery =
            BuiltInTrackQuery(
                title = target.title,
                artists = target.artist.split(',', '&').map { it.trim() }.filter { it.isNotEmpty() },
                album = target.album,
                durationMs = target.durationSec?.times(1000L),
                videoId = videoId,
            )

        fun fromSong(song: Song): BuiltInTrackQuery =
            fromTarget(TrackMatcher.targetOf(song), videoId = song.videoId)
    }
}

data class BuiltInCatalogTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val artworkUrl: String? = null,
    val isExplicit: Boolean? = null,
) {
    fun toSong(videoId: String, sourceQuality: String? = null, sourceHiRes: Boolean = false): Song =
        Song(
            videoId = videoId,
            title = title,
            artist = artist.ifBlank { "Unknown Artist" },
            albumName = album?.takeIf { it.isNotBlank() },
            thumbnailUrl = artworkUrl,
            durationText = durationMs?.takeIf { it > 0 }?.let { ms ->
                val totalSec = (ms / 1000L).toInt()
                "${totalSec / 60}:${"%02d".format(Locale.ROOT, totalSec % 60)}"
            },
            sourceQuality = sourceQuality,
            sourceHiRes = sourceHiRes,
            isExplicit = isExplicit,
        )
}

enum class BuiltInStreamDelivery {
    PROGRESSIVE,
    HLS,
    DASH,
}

class WidevineDrmSpec(
    val acquireLicense: (challenge: ByteArray) -> ByteArray,
    val initData: List<ByteArray>,
)

data class BuiltInStream(
    val url: String,
    val delivery: BuiltInStreamDelivery = BuiltInStreamDelivery.PROGRESSIVE,
    val headers: Map<String, String> = emptyMap(),
    val format: StreamFormat = StreamFormat(),
    val sourceLabel: String,
    val qualityLabel: String,
    val matched: BuiltInCatalogTrack,
    val widevine: WidevineDrmSpec? = null,
)

sealed interface BuiltInResolveResult {
    data class Found(val stream: BuiltInStream) : BuiltInResolveResult
    data class NotFound(val reason: String) : BuiltInResolveResult
    data class Unavailable(val reason: String) : BuiltInResolveResult
}

internal fun matchCatalogTracks(
    query: BuiltInTrackQuery,
    candidates: List<BuiltInCatalogTrack>,
): List<BuiltInCatalogTrack> {
    val isrc = query.isrc?.trim()?.takeIf { it.isNotEmpty() }
    if (isrc != null) {
        val exactIsrc = candidates.filter { it.isrc?.trim().equals(isrc, ignoreCase = true) }
        if (exactIsrc.isNotEmpty()) return exactIsrc
    }
    val target = query.toMatcherTarget()
    val songMap = LinkedHashMap<Song, BuiltInCatalogTrack>(candidates.size)
    val songs = candidates.map { candidate ->
        candidate.toSong(videoId = candidate.id).also { songMap[it] = candidate }
    }
    return TrackMatcher.ranked(songs, target).mapNotNull { songMap[it] }
}

internal fun searchQueryString(query: BuiltInTrackQuery): String {
    val cleanTitle = TrackMatcher.searchableTitle(query.title, query.artists.joinToString(", "))
        .ifBlank { query.title }
    val primaryArtist = query.artists.firstOrNull().orEmpty()
    return "$primaryArtist $cleanTitle".trim()
}
