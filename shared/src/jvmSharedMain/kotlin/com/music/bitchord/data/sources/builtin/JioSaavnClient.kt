package com.music.bitchord.data.sources.builtin

import com.music.bitchord.data.sources.StreamFormat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM Ktor-backed JioSaavn client with DES/ECB/PKCS5Padding URL decryption,
 * quality selection (`320`, `160`, `96` kbps), and `Range: bytes=0-1` CDN probe,
 * ported from Mochy-Music's `JioSaavnModule`.
 */
class JioSaavnClient(
    private val storage: ModuleKeyValueStore = InMemoryModuleStore(),
    private val http: ModuleHttpClient = KtorModuleHttpClient,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    data class SaavnSong(
        val catalog: BuiltInCatalogTrack,
        val encryptedUrl: String,
        val has320: Boolean,
    )

    data class SaavnStreamResult(val url: String, val kbps: Int?)

    val choices: List<ModuleChoiceSpec> = listOf(
        ModuleChoiceSpec(
            id = CHOICE_QUALITY,
            label = "Stream",
            options = listOf(
                ModuleOptionItem(OPTION_320, "AAC 320", "JioSaavn's best, 160 for songs that don't have it"),
                ModuleOptionItem(OPTION_160, "AAC 160", "Half the data, still clear"),
                ModuleOptionItem(OPTION_96, "AAC 96", "For slow or metered networks"),
            ),
        ),
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val matches = ConcurrentHashMap<String, SaavnSong>()
    private val misses = ConcurrentHashMap<String, Long>()

    fun accountState(): ModuleAccountState {
        val reason = storage.get("unreachable") ?: return ModuleAccountState.SignedIn(NO_ACCOUNT_LABEL)
        val markedAt = storage.get("unreachable_at")?.toLongOrNull() ?: 0L
        return if (nowMs() - markedAt < UNREACHABLE_RETRY_MS) {
            ModuleAccountState.Expired(reason)
        } else {
            ModuleAccountState.SignedIn(NO_ACCOUNT_LABEL)
        }
    }

    fun verifyAccount(): ModuleAccountState {
        val response = runCatching {
            http.execute(ModuleHttpRequest(searchUrl("test", 1), headers = headers))
        }.getOrNull()
        return if (response?.ok == true) {
            storage.set("unreachable", null)
            ModuleAccountState.SignedIn("$NO_ACCOUNT_LABEL · server reachable")
        } else {
            val reason = "JioSaavn didn't answer (${response?.code ?: "offline"})"
            markUnreachable(reason)
            ModuleAccountState.Expired(reason)
        }
    }

    fun clearCaches() {
        matches.clear()
        misses.clear()
    }

    fun searchSongs(query: String, count: Int = 10): List<SaavnSong> {
        if (query.isBlank()) return emptyList()
        val response = runCatching {
            http.execute(ModuleHttpRequest(searchUrl(query, count), headers = headers))
        }.getOrNull() ?: return emptyList()
        if (!response.ok) return emptyList()
        storage.set("unreachable", null)
        return songsIn(response.text).sortedByDescending { it.catalog.isExplicit == true }
    }

    fun streamForTrackId(
        saavnSongId: String,
        qualityPick: String = OPTION_320,
    ): SaavnStreamResult? {
        val response = runCatching {
            http.execute(ModuleHttpRequest(detailsUrl(saavnSongId), headers = headers))
        }.getOrNull() ?: return null
        if (!response.ok) return null
        val song = songFromDetails(response.text) ?: return null
        val given = decryptMediaUrl(song.encryptedUrl) ?: return null
        val wanted = wantedKbps(qualityPick, song.has320)
        return streamAt(given, wanted)
    }

    fun resolve(
        track: BuiltInTrackQuery,
        picks: Map<String, String> = emptyMap(),
        report: (ModuleDiagnosticStep) -> Unit = {},
    ): BuiltInResolveResult {
        val key = "${track.title}|${track.artists.joinToString(",")}"
        val missedAt = misses[key]
        if (missedAt != null && nowMs() - missedAt < MISS_MEMORY_MS) {
            report(ModuleDiagnosticStep("Find the song", false, "Not on JioSaavn"))
            return BuiltInResolveResult.NotFound("Not on JioSaavn")
        }

        report(ModuleDiagnosticStep("Find the song", null, "Searching JioSaavn…"))
        val song = matches[key] ?: run {
            val query = searchQueryString(track)
            val response = runCatching {
                http.execute(ModuleHttpRequest(searchUrl(query, 10), headers = headers))
            }.getOrElse {
                report(ModuleDiagnosticStep("Find the song", false, "JioSaavn didn't answer"))
                markUnreachable("JioSaavn didn't answer")
                return BuiltInResolveResult.Unavailable("JioSaavn didn't answer")
            }
            if (!response.ok) {
                report(ModuleDiagnosticStep("Find the song", false, "JioSaavn answered ${response.code}"))
                return BuiltInResolveResult.Unavailable("JioSaavn answered ${response.code}")
            }
            storage.set("unreachable", null)
            val songs = songsIn(response.text).sortedByDescending { it.catalog.isExplicit == true }
            val matchedCatalog = matchCatalogTracks(track, songs.map { it.catalog }).firstOrNull()
            val best = matchedCatalog?.let { m -> songs.firstOrNull { it.catalog.id == m.id } }
            if (best == null) {
                misses[key] = nowMs()
                report(ModuleDiagnosticStep("Find the song", false, "No matching recording of \"${track.title}\""))
                return BuiltInResolveResult.NotFound("No matching recording on JioSaavn")
            }
            matches[key] = best
            best
        }
        report(ModuleDiagnosticStep("Find the song", true, "${song.catalog.title} · ${song.catalog.artist}"))

        report(ModuleDiagnosticStep("Stream", null, "Opening the stream…"))
        val given = decryptMediaUrl(song.encryptedUrl)
        if (given == null) {
            report(ModuleDiagnosticStep("Stream", false, "JioSaavn's link couldn't be read"))
            return BuiltInResolveResult.Unavailable("JioSaavn's link couldn't be read")
        }
        val wanted = wantedKbps(picks[CHOICE_QUALITY] ?: OPTION_320, song.has320)
        val stream = streamAt(given, wanted)
        report(ModuleDiagnosticStep("Stream", true, "AAC ${stream.kbps ?: "?"} kbps"))

        return BuiltInResolveResult.Found(
            BuiltInStream(
                url = stream.url,
                delivery = BuiltInStreamDelivery.PROGRESSIVE,
                headers = streamHeaders,
                format = StreamFormat(codec = "mp4", kbps = stream.kbps, sampleRateHz = 44_100),
                sourceLabel = "JioSaavn",
                qualityLabel = stream.kbps?.let { "AAC $it" } ?: "AAC",
                matched = song.catalog,
            ),
        )
    }

    internal fun wantedKbps(qualityPick: String, has320: Boolean): Int = when (qualityPick) {
        OPTION_96 -> 96
        OPTION_160 -> 160
        else -> if (has320) 320 else 160
    }

    internal fun songsIn(text: String): List<SaavnSong> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { parseSongObject(it as? JsonObject) }
    }

    internal fun songFromDetails(text: String): SaavnSong? {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        val songObj = (root["songs"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: root.values.firstOrNull { it is JsonObject } as? JsonObject
            ?: return null
        return parseSongObject(songObj)
    }

    private fun parseSongObject(song: JsonObject?): SaavnSong? {
        if (song == null) return null
        val more = song["more_info"] as? JsonObject ?: return null
        val encrypted = more.string("encrypted_media_url")?.takeIf { it.isNotBlank() } ?: return null
        val artists = ((more["artistMap"] as? JsonObject)?.get("primary_artists") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.string("name")?.let(::unescape) }
            .orEmpty()
        val image = song.string("image")
            ?.replace(Regex("150x150|50x50"), "500x500")
            ?.replace(Regex("^http://"), "https://")
        val explicitRaw = song.string("explicit_content").orEmpty()
        val explicit = explicitRaw == "1" || explicitRaw.equals("true", ignoreCase = true)
        return SaavnSong(
            catalog = BuiltInCatalogTrack(
                id = song.string("id") ?: return null,
                title = song.string("title")?.let(::unescape) ?: return null,
                artist = artists.joinToString(", "),
                album = more.string("album")?.let(::unescape),
                durationMs = more.string("duration")?.toLongOrNull()?.times(1000),
                artworkUrl = image,
                isExplicit = explicit,
            ),
            encryptedUrl = encrypted,
            has320 = more.string("320kbps").equals("true", ignoreCase = true),
        )
    }

    /** Decrypts JioSaavn's DES/ECB/PKCS5Padding media URL using the fixed key `"38346591"`. */
    fun decryptMediaUrl(encrypted: String): String? = runCatching {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(MEDIA_KEY.toByteArray(Charsets.UTF_8), "DES"))
        val decoded = Base64.getMimeDecoder().decode(encrypted.trim())
        cipher.doFinal(decoded).decodeToString().trim()
    }.getOrNull()?.takeIf { it.startsWith("http") }

    /**
     * Rewrites the rendition suffix to `_$kbps` and verifies with `Range: bytes=0-1`
     * before returning; falls back to [given] if the CDN returns non-2xx.
     */
    fun streamAt(given: String, kbps: Int): SaavnStreamResult {
        val rendition = RenditionPattern.find(given) ?: return SaavnStreamResult(given, null)
        val offered = rendition.groupValues[1].toInt()
        if (offered == kbps) return SaavnStreamResult(given, offered)
        val url = given.replaceRange(rendition.range, "_$kbps.${rendition.groupValues[2]}")
        val exists = runCatching {
            http.execute(ModuleHttpRequest(url, headers = streamHeaders + ("Range" to "bytes=0-1"))).ok
        }.getOrDefault(false)
        return if (exists) SaavnStreamResult(url, kbps) else SaavnStreamResult(given, offered)
    }

    private fun markUnreachable(reason: String) {
        storage.set("unreachable", reason)
        storage.set("unreachable_at", nowMs().toString())
    }

    private fun searchUrl(query: String, count: Int) =
        "$API?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=android&p=1&n=$count&q=${enc(query)}"

    private fun detailsUrl(songId: String) =
        "$API?__call=song.getDetails&_format=json&_marker=0&api_version=4&ctx=android&pids=${enc(songId)}"

    internal fun unescape(text: String): String = text
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
        .trim()

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    companion object {
        const val ID = "jiosaavn"
        const val CHOICE_QUALITY = "quality"
        const val OPTION_320 = "320"
        const val OPTION_160 = "160"
        const val OPTION_96 = "96"

        private const val API = "https://www.jiosaavn.com/api.php"
        private const val MEDIA_KEY = "38346591"
        private const val MISS_MEMORY_MS = 30L * 60 * 1000
        private const val UNREACHABLE_RETRY_MS = 10L * 60 * 1000
        private val RenditionPattern = Regex("_(12|48|96|160|320)\\.(mp4|m4a|aac|mp3)(?=[?#]|$)", RegexOption.IGNORE_CASE)
        private const val UserAgent =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        private val headers = mapOf(
            "Accept" to "application/json",
            "User-Agent" to UserAgent,
            "X-Forwarded-For" to "49.36.0.1",
            "X-Real-IP" to "49.36.0.1",
            "Accept-Language" to "en-IN,en;q=0.9",
            "Cookie" to "explicit_content=1",
        )
        private val streamHeaders = mapOf("User-Agent" to UserAgent)
    }
}
