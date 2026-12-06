package com.music.bitchord.data.sources.builtin

import com.music.bitchord.data.sources.StreamFormat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lossless FLAC client for Monochrome servers (`https://tracks.monochrome.st` default
 * plus user-added Streamer or Relay servers), ported from Mochy-Music's `MonochromeModule`.
 */
class MonochromeClient(
    private val storage: ModuleKeyValueStore = InMemoryModuleStore(),
    private val http: ModuleHttpClient = KtorModuleHttpClient,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    enum class ServerKind { Streamer, Relay }

    data class Server(val url: String, val kind: ServerKind, val name: String)

    private class Opened(val url: String, val head: ByteArray)

    data class FlacInfo(val bitsPerSample: Int, val sampleRate: Int) {
        val hiRes: Boolean get() = bitsPerSample > 16 || sampleRate > 48_000
        private val rate: String
            get() = if (sampleRate % 1000 == 0) {
                "${sampleRate / 1000}"
            } else {
                String.format(Locale.ROOT, "%.1f", sampleRate / 1000.0)
            }
        val shortLabel: String get() = if (hiRes) "Hi-Res FLAC" else "FLAC"
        val label: String get() = "$shortLabel · $bitsPerSample-bit / $rate kHz"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val matches = ConcurrentHashMap<String, BuiltInCatalogTrack>()
    private val misses = ConcurrentHashMap<String, Long>()

    @Volatile
    private var added: List<Server> = readServers()

    private val allServers: List<Server> get() = added + DefaultServer

    fun reloadServers() {
        added = readServers()
    }

    val servers: List<ModuleServerEntry>
        get() = allServers.map { ModuleServerEntry(it.url, it.name, builtIn = it == DefaultServer) }

    fun accountState(): ModuleAccountState {
        val reasons = allServers.map { downReason(it) }
        val down = reasons.filterNotNull()
        return if (down.size == reasons.size) {
            ModuleAccountState.Expired(down.first())
        } else {
            ModuleAccountState.SignedIn(NO_ACCOUNT_LABEL)
        }
    }

    fun verifyAccount(): ModuleAccountState {
        val reachable = allServers.count { isServerReachable(it) }
        return when {
            reachable == 0 -> accountState()
            allServers.size == 1 -> ModuleAccountState.SignedIn("$NO_ACCOUNT_LABEL · server reachable")
            else -> ModuleAccountState.SignedIn("$NO_ACCOUNT_LABEL · $reachable of ${allServers.size} servers reachable")
        }
    }

    fun clearCaches() {
        matches.clear()
        misses.clear()
    }

    fun searchTracks(query: String, limit: Int = SearchLimit): List<BuiltInCatalogTrack> {
        if (query.isBlank()) return emptyList()
        val usable = allServers.filter { downReason(it) == null }.ifEmpty { allServers }
        for (server in usable) {
            val response = httpOrNull(searchRequest(server, query, limit)) ?: continue
            if (!response.ok) continue
            clearDown(server.url)
            val tracks = tracksIn(server.kind, response.text)
            if (tracks.isNotEmpty()) return tracks
        }
        return emptyList()
    }

    fun streamForTrackId(trackId: String): BuiltInStream? {
        val usable = allServers.filter { downReason(it) == null }.ifEmpty { allServers }
        for (server in usable) {
            val opened = open(server, trackId) ?: continue
            val info = flacInfo(opened.head) ?: continue
            return BuiltInStream(
                url = opened.url,
                delivery = BuiltInStreamDelivery.PROGRESSIVE,
                headers = streamHeaders,
                format = StreamFormat(
                    codec = "flac",
                    sampleRateHz = info.sampleRate,
                    bitDepth = info.bitsPerSample,
                ),
                sourceLabel = "Monochrome",
                qualityLabel = info.shortLabel,
                matched = BuiltInCatalogTrack(id = trackId, title = "", artist = ""),
            )
        }
        return null
    }

    fun resolve(
        track: BuiltInTrackQuery,
        report: (ModuleDiagnosticStep) -> Unit = {},
    ): BuiltInResolveResult {
        val usable = allServers.filter { downReason(it) == null }.ifEmpty { allServers }
        var result: BuiltInResolveResult = BuiltInResolveResult.NotFound("Not on Monochrome")
        for (server in usable) {
            result = resolveOn(server, track, report)
            if (result is BuiltInResolveResult.Found) return result
        }
        return result
    }

    private fun resolveOn(
        server: Server,
        track: BuiltInTrackQuery,
        report: (ModuleDiagnosticStep) -> Unit,
    ): BuiltInResolveResult {
        val key = "${server.url}|${track.title}|${track.artists.joinToString(",")}"
        val missedAt = misses[key]
        if (missedAt != null && nowMs() - missedAt < MissMemoryMs) {
            report(ModuleDiagnosticStep("Find the song", false, "Not on ${server.name}"))
            return BuiltInResolveResult.NotFound("Not on Monochrome")
        }

        report(ModuleDiagnosticStep("Find the song", null, "Searching ${server.name}…"))
        val found = matches[key] ?: run {
            val query = searchQueryString(track)
            val response = runCatching { http.execute(searchRequest(server, query, SearchLimit)) }.getOrElse {
                val reason = "${server.name} didn't answer"
                report(ModuleDiagnosticStep("Find the song", false, reason))
                markDown(server.url, reason)
                return BuiltInResolveResult.Unavailable(reason)
            }
            if (!response.ok) {
                report(ModuleDiagnosticStep("Find the song", false, "${server.name} answered ${response.code}"))
                return BuiltInResolveResult.Unavailable("${server.name} answered ${response.code}")
            }
            clearDown(server.url)
            val best = matchCatalogTracks(track, tracksIn(server.kind, response.text)).firstOrNull()
            if (best == null) {
                misses[key] = nowMs()
                report(ModuleDiagnosticStep("Find the song", false, "No matching recording of \"${track.title}\""))
                return BuiltInResolveResult.NotFound("No matching recording on Monochrome")
            }
            matches[key] = best
            best
        }
        report(ModuleDiagnosticStep("Find the song", true, "${found.title} · ${found.artist}"))

        report(ModuleDiagnosticStep("Stream", null, "Opening the stream…"))
        val opened = open(server, found.id)
        if (opened == null) {
            report(ModuleDiagnosticStep("Stream", false, "${server.name} gave no stream"))
            return BuiltInResolveResult.Unavailable("${server.name} gave no stream")
        }
        val info = flacInfo(opened.head)
        if (info == null) {
            report(ModuleDiagnosticStep("Stream", false, "Not a FLAC file"))
            return BuiltInResolveResult.Unavailable("Monochrome's stream isn't FLAC")
        }
        report(ModuleDiagnosticStep("Stream", true, info.label))

        return BuiltInResolveResult.Found(
            BuiltInStream(
                url = opened.url,
                delivery = BuiltInStreamDelivery.PROGRESSIVE,
                headers = streamHeaders,
                format = StreamFormat(
                    codec = "flac",
                    sampleRateHz = info.sampleRate,
                    bitDepth = info.bitsPerSample,
                ),
                sourceLabel = "Monochrome",
                qualityLabel = info.shortLabel,
                matched = found,
            ),
        )
    }

    private fun open(server: Server, id: String): Opened? = when (server.kind) {
        ServerKind.Streamer -> {
            val url = "${server.url}/track/$id"
            httpOrNull(ModuleHttpRequest(url, headers = streamHeaders + HeadRange))
                ?.takeIf { it.ok }
                ?.let { Opened(url, it.body) }
        }
        ServerKind.Relay -> {
            val response = httpOrNull(
                ModuleHttpRequest("${server.url}/s/${enc(id)}?q=flac", headers = relayHeaders + HeadRange),
            )?.takeIf { it.ok }
            val link = response?.header("X-Relay-Stream")?.takeIf { it.startsWith("${originOf(server.url)}/") }
            if (response != null && link != null) Opened(link, response.body) else null
        }
    }

    private fun searchRequest(server: Server, query: String, limit: Int): ModuleHttpRequest = when (server.kind) {
        ServerKind.Streamer -> ModuleHttpRequest("${server.url}/search/tracks?q=${enc(query)}&limit=$limit", headers = headers)
        ServerKind.Relay -> ModuleHttpRequest("${server.url}/search?q=${enc(query)}&n=$limit", headers = relayHeaders)
    }

    internal fun tracksIn(kind: ServerKind, text: String): List<BuiltInCatalogTrack> = when (kind) {
        ServerKind.Streamer -> tracksIn(text)
        ServerKind.Relay -> relayTracksIn(text)
    }

    internal fun tracksIn(text: String): List<BuiltInCatalogTrack> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val tracks = root["tracks"] as? JsonArray ?: return emptyList()
        return tracks.mapNotNull { element ->
            val t = element as? JsonObject ?: return@mapNotNull null
            if ((t["playable"] as? JsonPrimitive)?.booleanOrNull == false) return@mapNotNull null
            val id = t.string("trackId") ?: t.string("id") ?: return@mapNotNull null
            val artists = (t["artistNames"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                ?.takeIf { it.isNotEmpty() }
                ?: listOfNotNull(t.string("artist"))
            val duration = (t["duration"] as? JsonPrimitive)?.longOrNull?.let { if (it > 10_000) it else it * 1000 }
            BuiltInCatalogTrack(
                id = id,
                title = t.string("title") ?: return@mapNotNull null,
                artist = artists.joinToString(", "),
                album = t.string("albumTitle") ?: t.string("releaseTitle") ?: t.string("album"),
                durationMs = duration,
                isrc = t.string("isrc"),
                artworkUrl = t.string("coverUrl") ?: t.string("artworkUrl") ?: t.string("albumCover"),
            )
        }
    }

    internal fun relayTracksIn(text: String): List<BuiltInCatalogTrack> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val rows = root["data"] as? JsonArray ?: return emptyList()
        return rows.mapNotNull { element ->
            val t = element as? JsonObject ?: return@mapNotNull null
            BuiltInCatalogTrack(
                id = t.string("id") ?: return@mapNotNull null,
                title = t.string("title") ?: return@mapNotNull null,
                artist = t.string("artist").orEmpty().split(RelayArtistJoin).joinToString(", ") { it.trim() },
                album = t.string("album")?.takeIf { it.isNotBlank() },
                durationMs = (t["duration"] as? JsonPrimitive)?.longOrNull?.let { if (it > 10_000) it else it * 1000 },
                isrc = t.string("isrc"),
                artworkUrl = t.string("cover") ?: t.string("artworkUrl"),
            )
        }
    }

    fun addServer(link: String): ModuleServerProblem? {
        val (base, origin) = linkParts(link) ?: return ModuleServerProblem.NOT_A_LINK
        val direct = listOf(base, origin).distinct().firstNotNullOfOrNull { identify(it) }
        val found = direct ?: run {
            val page = httpOrNull(ModuleHttpRequest(origin, headers = pageHeaders))
                ?: return ModuleServerProblem.UNREACHABLE
            if (!page.ok) return ModuleServerProblem.NOT_A_SERVER
            serverInSite(origin, page.text)?.copy(name = hostOf(origin))
        } ?: return ModuleServerProblem.NOT_A_SERVER
        if (allServers.any { it.url == found.url }) return ModuleServerProblem.ALREADY_ADDED
        added = added + found
        saveServers()
        clearDown(found.url)
        return null
    }

    fun removeServer(url: String) {
        added = added.filterNot { it.url == url }
        saveServers()
        clearDown(url)
        matches.keys.removeIf { it.startsWith("$url|") }
        misses.keys.removeIf { it.startsWith("$url|") }
    }

    private fun identify(base: String): Server? = ServerKind.entries.firstNotNullOfOrNull { kind ->
        val server = Server(base, kind, hostOf(base))
        httpOrNull(searchRequest(server, "test", 1))
            ?.takeIf { it.ok && answersSearch(kind, it.text) }
            ?.let { server }
    }

    private fun answersSearch(kind: ServerKind, text: String): Boolean {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return false
        return root[if (kind == ServerKind.Streamer) "tracks" else "data"] is JsonArray
    }

    private fun serverInSite(origin: String, html: String): Server? = ScriptSrc.findAll(html)
        .mapNotNull { runCatching { URI("$origin/").resolve(it.groupValues[1]).toString() }.getOrNull() }
        .filter { it.startsWith("$origin/") }
        .take(MaxScripts)
        .mapNotNull { script -> httpOrNull(ModuleHttpRequest(script, headers = pageHeaders))?.takeIf { it.ok }?.text }
        .flatMap { script -> ServerLink.findAll(script).map { it.value } }
        .filter { link -> hostOf(link).let { it.startsWith("tracks.") || "relay" in it } }
        .distinct()
        .take(MaxCandidates)
        .firstNotNullOfOrNull { identify(it) }

    private fun linkParts(link: String): Pair<String, String>? {
        val text = link.trim().replace(" ", "%20").let { if ("://" in it) it else "https://$it" }
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (uri.scheme !in setOf("https", "http") || uri.host.isNullOrBlank()) return null
        val origin = "${uri.scheme}://${uri.rawAuthority}"
        return (origin + uri.rawPath.orEmpty()).trimEnd('/') to origin
    }

    private fun readServers(): List<Server> = runCatching {
        val saved = json.parseToJsonElement(storage.get(ServersKey) ?: return emptyList()) as JsonArray
        saved.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val kind = ServerKind.entries.firstOrNull { it.name == o.string("kind") } ?: return@mapNotNull null
            Server(o.string("url") ?: return@mapNotNull null, kind, o.string("name").orEmpty())
        }
    }.getOrDefault(emptyList())

    private fun saveServers() {
        val list = buildJsonArray {
            added.forEach { server ->
                addJsonObject {
                    put("url", server.url)
                    put("kind", server.kind.name)
                    put("name", server.name)
                }
            }
        }
        storage.set(ServersKey, list.toString())
    }

    fun exportServersJson(): String = storage.get(ServersKey) ?: "[]"

    fun importServersJson(raw: String) {
        storage.set(ServersKey, raw)
        reloadServers()
    }

    private fun isServerReachable(server: Server): Boolean {
        val response = httpOrNull(searchRequest(server, "test", 1))
        if (response?.ok == true) {
            clearDown(server.url)
            return true
        }
        markDown(server.url, "${server.name} didn't answer (${response?.code ?: "offline"})")
        return false
    }

    private fun markDown(url: String, reason: String) {
        storage.set("$DownKey$url", reason)
        storage.set("$DownAtKey$url", nowMs().toString())
    }

    private fun clearDown(url: String) {
        storage.set("$DownKey$url", null)
    }

    private fun downReason(server: Server): String? {
        val reason = storage.get("$DownKey${server.url}") ?: return null
        val markedAt = storage.get("$DownAtKey${server.url}")?.toLongOrNull() ?: 0L
        return reason.takeIf { nowMs() - markedAt < UnreachableRetryMs }
    }

    /** Parses a FLAC header (`fLaC` + STREAMINFO) for bit depth and sample rate. */
    fun flacInfo(bytes: ByteArray): FlacInfo? {
        if (bytes.size < 4 || bytes.copyOfRange(0, 4).decodeToString() != "fLaC") return null
        if (bytes.size < 4 + 4 + 18) return FlacInfo(16, 44_100)
        val b = bytes.copyOfRange(8, 26).map { it.toInt() and 0xff }
        val sampleRate = (b[10] shl 12) or (b[11] shl 4) or (b[12] shr 4)
        val bits = (((b[12] and 0x01) shl 4) or (b[13] shr 4)) + 1
        return if (sampleRate in 8_000..768_000 && bits in 8..32) FlacInfo(bits, sampleRate) else FlacInfo(16, 44_100)
    }

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

    private fun httpOrNull(request: ModuleHttpRequest): ModuleHttpResponse? = runCatching { http.execute(request) }.getOrNull()

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull().orEmpty()

    private fun originOf(url: String): String = URI(url).let { "${it.scheme}://${it.rawAuthority}" }

    companion object {
        const val ID = "monochrome"
        const val DEFAULT_SERVER_URL = "https://tracks.monochrome.st"
        val DefaultServer = Server(DEFAULT_SERVER_URL, ServerKind.Streamer, "tracks.monochrome.st")
        const val MISS_MEMORY_MS = 30L * 60 * 1000
        const val UNREACHABLE_RETRY_MS = 10L * 60 * 1000
        private const val ServersKey = "servers"
        private const val DownKey = "unreachable@"
        private const val DownAtKey = "unreachable_at@"
        private const val SearchLimit = 8
        private const val MissMemoryMs = MISS_MEMORY_MS
        private const val UnreachableRetryMs = UNREACHABLE_RETRY_MS
        private const val MaxScripts = 4
        private const val MaxCandidates = 8
        private const val UserAgent =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        private val headers = mapOf("Accept" to "application/json", "User-Agent" to UserAgent)
        private val streamHeaders = mapOf("User-Agent" to UserAgent)
        private val pageHeaders = mapOf("User-Agent" to UserAgent)
        private val relayHeaders = headers + ("X-Relay-Client" to "relay/2")
        private val HeadRange = "Range" to "bytes=0-41"
        private val RelayArtistJoin = Regex("""(?<! )&(?! )""")
        private val ScriptSrc = Regex("""<script[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val ServerLink = Regex("""https://[a-z0-9-]+(?:\.[a-z0-9-]+)+""")
    }
}
