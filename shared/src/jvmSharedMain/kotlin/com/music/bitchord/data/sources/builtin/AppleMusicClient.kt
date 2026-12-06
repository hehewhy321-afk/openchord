package com.music.bitchord.data.sources.builtin

import com.music.bitchord.data.sources.StreamFormat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Apple Music storefront & WebPlayback client, ported from Mochy-Music's `AppleMusicModule`.
 */
class AppleMusicClient(
    private val storage: ModuleKeyValueStore = InMemoryModuleStore(),
    private val http: ModuleHttpClient = KtorModuleHttpClient,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    data class SignInSpec(
        val startUrl: String = "https://music.apple.com/us/library/playlists",
        val origins: List<String> = listOf(
            "https://music.apple.com",
            "https://idmsa.apple.com",
            "https://authorize.music.apple.com",
            "https://www.apple.com",
        ),
        val sessionOrigins: Set<String> = setOf("https://music.apple.com"),
        val desktopSite: Boolean = false,
        val title: String = "Sign in to Apple Music",
        val subtitle: String = "Your Apple Music subscription",
    )

    val signInSpec = SignInSpec()

    val choices: List<ModuleChoiceSpec> = listOf(
        ModuleChoiceSpec(
            id = CHOICE_QUALITY,
            label = "Stream",
            options = listOf(
                ModuleOptionItem(OPTION_AAC_256, "AAC 256", "Apple Music's standard stereo stream"),
                ModuleOptionItem(OPTION_HE_64, "HE-AAC 64", "A quarter of the data, for slow or metered networks"),
            ),
        ),
        ModuleChoiceSpec(
            id = CHOICE_REGION,
            label = "Region",
            options = listOf(
                ModuleOptionItem(REGION_AUTO, "Your account's", "Searches the catalog of your Apple account's country"),
            ) + Regions.map { (code, name) ->
                ModuleOptionItem(
                    code,
                    name,
                    "Searches the $name catalog. Songs your account's country doesn't license may still be refused",
                )
            },
        ),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val matches = ConcurrentHashMap<String, BuiltInCatalogTrack>()
    private val misses = ConcurrentHashMap<String, Long>()

    var userToken: String?
        get() = storage.get(KEY_USER_TOKEN)
        set(value) = storage.set(KEY_USER_TOKEN, value)

    var developerTokenStored: String?
        get() = storage.get(KEY_DEVELOPER_TOKEN)
        set(value) = storage.set(KEY_DEVELOPER_TOKEN, value)

    var storefront: String?
        get() = storage.get(KEY_STOREFRONT)
        set(value) = storage.set(KEY_STOREFRONT, value)

    var accountLabel: String?
        get() = storage.get(KEY_ACCOUNT_LABEL)
        set(value) = storage.set(KEY_ACCOUNT_LABEL, value)

    fun accountState(): ModuleAccountState = when {
        userToken.isNullOrBlank() -> ModuleAccountState.SignedOut
        storage.get(KEY_EXPIRED) != null -> ModuleAccountState.Expired(storage.get(KEY_EXPIRED)!!)
        else -> ModuleAccountState.SignedIn(accountLabel ?: "Signed in")
    }

    fun onSignInHeader(name: String, value: String, url: String = ""): Boolean {
        val trimmed = value.trim()
        when (name.trim().lowercase()) {
            "authorization" -> {
                val token = trimmed.removePrefix("Bearer ").removePrefix("bearer ").trim()
                if (token.startsWith("eyJ") && jwtExpiryMs(token) > nowMs()) {
                    developerTokenStored = token
                }
            }
            "media-user-token" -> if (trimmed.length >= 20) {
                userToken = trimmed
                storage.set(KEY_EXPIRED, null)
            }
        }
        return !userToken.isNullOrBlank() && !developerTokenStored.isNullOrBlank()
    }

    fun onApplePageProbe(rawJson: String?): Boolean {
        if (rawJson.isNullOrBlank() || rawJson == "null") return false
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return false
        var ready = false
        root.string("dev")?.takeIf { it.length > 20 && it != "null" }?.let {
            if (onSignInHeader("authorization", "Bearer $it", "https://amp-api.music.apple.com/")) ready = true
        }
        root.string("user")?.takeIf { it.length > 20 && it != "null" }?.let {
            if (onSignInHeader("media-user-token", it, "https://amp-api.music.apple.com/")) ready = true
        }
        return ready
    }

    fun onAppleCookies(cookies: String?): Boolean {
        if (cookies.isNullOrBlank()) return false
        var ready = false
        cookies.split(';').forEach { pair ->
            if (pair.substringBefore('=').trim().equals("media-user-token", ignoreCase = true)) {
                val value = pair.substringAfter('=').trim()
                if (onSignInHeader("media-user-token", value, "https://music.apple.com/")) {
                    ready = true
                }
            }
        }
        return ready
    }

    fun setManualTokens(mediaUserToken: String, devToken: String? = null) {
        val cleanUser = mediaUserToken.trim()
        if (cleanUser.isNotEmpty()) {
            userToken = cleanUser
            storage.set(KEY_EXPIRED, null)
        }
        devToken?.trim()?.takeIf { it.isNotEmpty() }?.let {
            developerTokenStored = it
        }
    }

    fun verifyAccount(): ModuleAccountState = verifyAccount(retried = false)

    private fun verifyAccount(retried: Boolean): ModuleAccountState {
        if (userToken.isNullOrBlank()) return ModuleAccountState.SignedOut
        val response = runCatching { api("/v1/me/storefront") }.getOrElse {
            return ModuleAccountState.Expired("Apple Music didn't answer (${it.message ?: "offline"})")
        }
        if (response.code == 401 || response.code == 403) {
            if (!retried && refreshDeveloperToken()) return verifyAccount(retried = true)
            storage.set(KEY_EXPIRED, "Apple signed this session out")
            return ModuleAccountState.Expired("Apple signed this session out")
        }
        if (!response.ok) return ModuleAccountState.Expired("Apple Music answered ${response.code}")
        val front = parse(response).array("data")?.firstOrNull()?.jsonObj
        val id = front?.string("id")
        val country = front?.get("attributes")?.jsonObj?.string("name")
        if (id != null) storefront = id
        val label = "Signed in${country?.let { " · $it" }.orEmpty()}"
        accountLabel = label
        storage.set(KEY_EXPIRED, null)
        return ModuleAccountState.SignedIn(label)
    }

    fun signOut() {
        listOf(KEY_USER_TOKEN, KEY_DEVELOPER_TOKEN, KEY_STOREFRONT, KEY_ACCOUNT_LABEL, KEY_EXPIRED)
            .forEach { storage.set(it, null) }
        matches.clear()
        misses.clear()
    }

    fun searchTracks(
        query: String,
        regionPick: String = REGION_AUTO,
        limit: Int = 15,
    ): List<BuiltInCatalogTrack> {
        if (query.isBlank() || userToken.isNullOrBlank()) return emptyList()
        val region = regionPick.takeIf { it != REGION_AUTO && it.isNotBlank() } ?: storefront ?: "us"
        val response = runCatching {
            api("/v1/catalog/$region/search?term=${enc(query)}&types=songs&limit=$limit")
        }.getOrNull() ?: return emptyList()
        if (!response.ok) return emptyList()
        return songsIn(parse(response)["results"]?.jsonObj?.get("songs")?.jsonObj?.get("data") as? JsonArray)
    }

    fun streamForTrackId(
        trackId: String,
        qualityPick: String = OPTION_AAC_256,
    ): BuiltInStream? {
        val token = userToken ?: return null
        val dummy = BuiltInCatalogTrack(id = trackId, title = "", artist = "")
        val query = BuiltInTrackQuery(title = "", artists = emptyList())
        return when (val attempt = webPlaybackStream(dummy, qualityPick, token, query)) {
            is StreamAttempt.Ok -> attempt.stream
            is StreamAttempt.Problem -> null
        }
    }

    fun resolve(
        track: BuiltInTrackQuery,
        picks: Map<String, String> = emptyMap(),
        report: (ModuleDiagnosticStep) -> Unit = {},
    ): BuiltInResolveResult {
        val token = userToken ?: return BuiltInResolveResult.Unavailable("Sign in to Apple Music first").also {
            report(ModuleDiagnosticStep("Account", false, "Not signed in"))
        }
        if (storefront == null) {
            report(ModuleDiagnosticStep("Account", null, "Checking your account…"))
            val state = verifyAccount()
            if (state !is ModuleAccountState.SignedIn) {
                report(ModuleDiagnosticStep("Account", false, (state as? ModuleAccountState.Expired)?.reason ?: "Signed out"))
                return BuiltInResolveResult.Unavailable("Apple Music account isn't signed in")
            }
        }
        report(ModuleDiagnosticStep("Account", true, accountLabel ?: "Signed in"))

        val region = picks[CHOICE_REGION]?.takeIf { it != REGION_AUTO && it.isNotBlank() } ?: storefront ?: "us"
        val quality = picks[CHOICE_QUALITY] ?: OPTION_AAC_256
        val key = "$region|${track.title}|${track.artists.joinToString(",")}"
        val missedAt = misses[key]
        if (missedAt != null && nowMs() - missedAt < MISS_MEMORY_MS) {
            report(ModuleDiagnosticStep("Find the song", false, "Not on Apple Music"))
            return BuiltInResolveResult.NotFound("Not on Apple Music")
        }
        report(ModuleDiagnosticStep("Find the song", null, "Searching Apple Music ($region)…"))
        val ranked = matches[key]?.let { listOf(it) } ?: runCatching { match(track, region) }.getOrElse {
            report(ModuleDiagnosticStep("Find the song", false, it.message ?: "Apple Music search failed"))
            return BuiltInResolveResult.Unavailable(it.message ?: "Apple Music search failed")
        }
        if (ranked.isEmpty()) {
            misses[key] = nowMs()
            report(ModuleDiagnosticStep("Find the song", false, "No matching recording of \"${track.title}\" in $region"))
            return BuiltInResolveResult.NotFound("No matching recording on Apple Music")
        }
        val best = ranked.first()
        report(
            ModuleDiagnosticStep(
                "Find the song",
                true,
                "${best.title} · ${best.artist}" + if (ranked.size > 1) " (${ranked.size} copies)" else "",
            ),
        )

        report(ModuleDiagnosticStep("Stream", null, "Opening the stream…"))
        var lastProblem = "No stream for this song in $region"
        for (candidate in ranked.take(4)) {
            when (val result = webPlaybackStream(candidate, quality, token, track)) {
                is StreamAttempt.Ok -> {
                    matches[key] = candidate
                    report(ModuleDiagnosticStep("Stream", true, result.detail))
                    return BuiltInResolveResult.Found(result.stream)
                }
                is StreamAttempt.Problem -> lastProblem = result.reason
            }
        }
        report(ModuleDiagnosticStep("Stream", false, lastProblem))
        return BuiltInResolveResult.Unavailable(lastProblem)
    }

    private sealed interface StreamAttempt {
        class Ok(val stream: BuiltInStream, val detail: String) : StreamAttempt
        class Problem(val reason: String) : StreamAttempt
    }

    private fun webPlaybackStream(
        song: BuiltInCatalogTrack,
        quality: String,
        token: String,
        track: BuiltInTrackQuery,
    ): StreamAttempt {
        val body = buildJsonObject {
            put("salableAdamId", song.id)
            put("language", "en-US")
        }.toString().toByteArray()
        val response = runCatching {
            http.execute(
                ModuleHttpRequest(
                    WEB_PLAYBACK_URL,
                    method = "POST",
                    headers = webHeaders + mapOf(
                        "Authorization" to "Bearer ${developerToken()}",
                        "Media-User-Token" to token,
                    ),
                    body = body,
                    contentType = "application/json",
                ),
            )
        }.getOrElse { return StreamAttempt.Problem("Web playback unreachable") }

        if (!response.ok) return StreamAttempt.Problem("Web playback answered ${response.code}")
        val answer = parse(response)
        val entry = answer.array("songList")?.firstOrNull()?.jsonObj
            ?: return StreamAttempt.Problem(answer.string("customerMessage") ?: "Web playback has no stream for this song")
        val assets = entry.array("assets").orEmpty().map { it.jsonObj }
        val wantedFlavor = if (quality == OPTION_HE_64) "ctrp64" else "ctrp256"
        val asset = assets.firstOrNull { it.string("flavor")?.endsWith(wantedFlavor) == true }
            ?: assets.firstOrNull { it.string("flavor")?.contains("ctrp") == true }
            ?: return StreamAttempt.Problem("Web playback offers only ${assets.mapNotNull { it.string("flavor") }.joinToString()}")
        val url = asset.string("URL") ?: return StreamAttempt.Problem("Web playback stream has no address")
        val media = runCatching { http.execute(ModuleHttpRequest(url, headers = webHeaders)) }
            .getOrElse { return StreamAttempt.Problem("Web playback playlist unreachable") }
        if (!media.ok) return StreamAttempt.Problem("Web playback playlist answered ${media.code}")
        val (keyUri, keyId) = AppleHls.legacyKey(media.text)
            ?: return StreamAttempt.Problem("Web playback stream has no Widevine key")
        val pssh = AppleHls.psshFor(keyId)
        val playlist = AppleHls.rewriteLegacy(media.text, url, keyUri, pssh)
        val key = AppleHls.WidevineKey(keyUri, pssh, keyId)
        val songId = song.id
        val flavor = asset.string("flavor").orEmpty()
        val label = when {
            flavor.endsWith("ctrp256") -> "AAC 256"
            flavor.endsWith("ctrp64") -> "HE-AAC 64"
            else -> "AAC"
        }
        val codec = if (flavor.endsWith("ctrp64")) "he-aac" else "aac"
        val kbps = if (flavor.endsWith("ctrp64")) 64 else 256
        return StreamAttempt.Ok(
            stream = BuiltInStream(
                url = "data:application/vnd.apple.mpegurl;base64," + Base64.getEncoder().encodeToString(playlist.toByteArray()),
                delivery = BuiltInStreamDelivery.HLS,
                format = StreamFormat(codec = codec, kbps = kbps, sampleRateHz = 44_100),
                sourceLabel = "Apple Music",
                qualityLabel = label,
                matched = if (song.title.isBlank() && track.title.isNotBlank()) {
                    song.copy(title = track.title, artist = track.artists.joinToString(", "))
                } else {
                    song
                },
                widevine = WidevineDrmSpec(
                    acquireLicense = { challenge -> acquireLicense(challenge, listOf(key), songId, token) },
                    initData = listOf(pssh),
                ),
            ),
            detail = "$label · ${AppleHls.segmentCount(playlist)} segments",
        )
    }

    private fun match(track: BuiltInTrackQuery, region: String): List<BuiltInCatalogTrack> {
        val isrc = track.isrc?.trim()?.takeIf { it.isNotEmpty() }
        if (isrc != null) {
            val byIsrc = api("/v1/catalog/$region/songs?filter[isrc]=${enc(isrc)}")
            if (byIsrc.ok) {
                val songs = songsIn(parse(byIsrc).array("data"))
                if (songs.isNotEmpty()) return songs
            }
        }
        val term = searchQueryString(track)
        val search = api("/v1/catalog/$region/search?term=${enc(term)}&types=songs&limit=15")
        if (!search.ok) throw IOException("Apple Music search answered ${search.code}")
        val songs = songsIn(parse(search)["results"]?.jsonObj?.get("songs")?.jsonObj?.get("data") as? JsonArray)
        return matchCatalogTracks(track, songs)
    }

    internal fun songsIn(data: JsonArray?): List<BuiltInCatalogTrack> = data.orEmpty().mapNotNull { element ->
        val obj = element.jsonObj
        val a = obj["attributes"]?.jsonObj ?: return@mapNotNull null
        val artwork = a["artwork"]?.jsonObj?.string("url")
            ?.replace("{w}", "500")
            ?.replace("{h}", "500")
        BuiltInCatalogTrack(
            id = obj.string("id") ?: return@mapNotNull null,
            title = a.string("name") ?: return@mapNotNull null,
            artist = a.string("artistName").orEmpty(),
            album = a.string("albumName"),
            durationMs = (a["durationInMillis"] as? JsonPrimitive)?.longOrNull,
            isrc = a.string("isrc"),
            artworkUrl = artwork,
        )
    }

    private fun acquireLicense(
        challenge: ByteArray,
        keys: List<AppleHls.WidevineKey>,
        songId: String,
        token: String,
    ): ByteArray {
        val key = keys.firstOrNull { challenge.indexOfBytes(it.keyId) >= 0 } ?: keys.last()
        val body = buildJsonObject {
            put("challenge", Base64.getEncoder().encodeToString(challenge))
            put("key-system", "com.widevine.alpha")
            put("uri", key.uri)
            put("adamId", songId)
            put("isLibrary", false)
            put("user-initiated", true)
        }.toString().toByteArray()
        val response = http.execute(
            ModuleHttpRequest(
                LICENSE_URL,
                method = "POST",
                headers = webHeaders + mapOf(
                    "Authorization" to "Bearer ${developerToken()}",
                    "Media-User-Token" to token,
                ),
                body = body,
                contentType = "application/json",
            ),
        )
        if (!response.ok) throw IOException("Apple's license server answered ${response.code}")
        val answer = parse(response)
        val status = (answer["status"] as? JsonPrimitive)?.intOrNull
        val license = answer.string("license")
        if (status != 0 || license == null) {
            val message = answer.string("customerMessage") ?: "status $status"
            if (status == -1002) storage.set(KEY_EXPIRED, message)
            throw IOException("Apple refused the license: $message")
        }
        return Base64.getDecoder().decode(license)
    }

    private fun api(path: String): ModuleHttpResponse = http.execute(
        ModuleHttpRequest(
            "https://amp-api.music.apple.com$path",
            headers = webHeaders + buildMap {
                put("Authorization", "Bearer ${developerToken()}")
                userToken?.let { put("Media-User-Token", it) }
            },
        ),
    )

    private fun developerToken(): String {
        developerTokenStored?.takeIf { jwtExpiryMs(it) > nowMs() + 60_000 }?.let { return it }
        refreshDeveloperToken()
        return developerTokenStored ?: ""
    }

    internal fun refreshDeveloperToken(): Boolean {
        val page = runCatching {
            http.execute(ModuleHttpRequest("https://music.apple.com/us/browse", headers = webHeaders))
        }.getOrNull()?.takeIf { it.ok } ?: return false
        val scripts = Regex("""/assets/index(?:-legacy)?[~-][a-zA-Z0-9_-]+\.js""")
            .findAll(page.text).map { it.value }.distinct()
        for (path in scripts) {
            val script = runCatching {
                http.execute(ModuleHttpRequest("https://music.apple.com$path", headers = webHeaders))
            }.getOrNull()?.takeIf { it.ok } ?: continue
            val token = Regex("""eyJ[a-zA-Z0-9_-]+\.eyJ[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+""")
                .findAll(script.text)
                .map { it.value }
                .filter { jwtExpiryMs(it) > nowMs() }
                .sortedByDescending { jwtPayload(it)?.contains("AMPWebPlay") == true }
                .firstOrNull()
            if (token != null) {
                developerTokenStored = token
                return true
            }
        }
        return false
    }

    private fun parse(response: ModuleHttpResponse): JsonObject =
        runCatching { json.parseToJsonElement(response.text).jsonObj }.getOrElse { JsonObject(emptyMap()) }

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray
    private val JsonElement.jsonObj: JsonObject get() = this as? JsonObject ?: JsonObject(emptyMap())

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    companion object {
        const val ID = "applemusic"
        const val CHOICE_QUALITY = "quality"
        const val CHOICE_REGION = "region"
        const val REGION_AUTO = "auto"
        const val OPTION_AAC_256 = "aac256"
        const val OPTION_HE_64 = "he64"

        private const val KEY_USER_TOKEN = "user_token"
        private const val KEY_DEVELOPER_TOKEN = "developer_token"
        private const val KEY_STOREFRONT = "storefront"
        private const val KEY_ACCOUNT_LABEL = "account_label"
        private const val KEY_EXPIRED = "expired"

        private const val LICENSE_URL = "https://play.itunes.apple.com/WebObjects/MZPlay.woa/wa/acquireWebPlaybackLicense"
        private const val WEB_PLAYBACK_URL = "https://play.itunes.apple.com/WebObjects/MZPlay.woa/wa/webPlayback"
        private const val MISS_MEMORY_MS = 30L * 60 * 1000

        /** JS probe evaluated inside WebView to harvest MusicKit developer & user tokens. */
        const val APPLE_PAGE_PROBE_JS = """
            (function(){
              try {
                var mk = window.MusicKit && window.MusicKit.getInstance && window.MusicKit.getInstance();
                var dev = (mk && (mk.developerToken || (mk.configuration && mk.configuration.developerToken))) || null;
                var user = (mk && mk.musicUserToken) || null;
                if (!user && window.localStorage) {
                  for (var i = 0; i < localStorage.length; i++) {
                    var k = localStorage.key(i);
                    if (k && k.indexOf('music-user-token') !== -1) { user = localStorage.getItem(k); break; }
                  }
                }
                return JSON.stringify({ dev: dev, user: user });
              } catch(e) { return null; }
            })()
        """

        val Regions: List<Pair<String, String>> = listOf(
            "us" to "United States",
            "gb" to "United Kingdom",
            "jp" to "Japan",
            "kr" to "South Korea",
            "id" to "Indonesia",
            "sg" to "Singapore",
            "my" to "Malaysia",
            "ph" to "Philippines",
            "th" to "Thailand",
            "in" to "India",
            "au" to "Australia",
            "ca" to "Canada",
            "de" to "Germany",
            "fr" to "France",
            "br" to "Brazil",
            "mx" to "Mexico",
        )

        private val webHeaders = mapOf(
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
        )

        fun jwtPayload(token: String): String? = runCatching {
            val parts = token.split(".")
            if (parts.size < 2) return@runCatching null
            String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
        }.getOrNull()

        fun jwtExpiryMs(token: String): Long =
            jwtPayload(token)?.let { Regex(""""exp"\s*:\s*(\d+)""").find(it)?.groupValues?.get(1)?.toLongOrNull() }?.times(1000) ?: 0L
    }
}
