package com.music.bitchord.data.sources.builtin

import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.SourceTrackKeys
import com.music.bitchord.data.sources.StreamFormat
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.data.sources.module.SharedModuleManager
import com.music.bitchord.data.sources.module.SpineModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

enum class SharedSourceKind(
    val defaultName: String,
    val defaultDescription: String,
    val version: String,
    val canServeLossless: Boolean,
    val builtIn: Boolean,
) {
    MONOCHROME(
        defaultName = "Monochrome",
        defaultDescription = "Lossless FLAC from tracks.monochrome.st and user-added servers, no account needed",
        version = "2.1",
        canServeLossless = true,
        builtIn = true,
    ),
    APPLE_MUSIC(
        defaultName = "Apple Music",
        defaultDescription = "Plays your Apple Music subscription in AAC 256 or HE-AAC 64",
        version = "1.0",
        canServeLossless = false,
        builtIn = true,
    ),
    JIOSAAVN(
        defaultName = "JioSaavn",
        defaultDescription = "AAC streams up to 320 kbps, no account needed. Strongest on Indian music",
        version = "1.0",
        canServeLossless = false,
        builtIn = true,
    ),
    JS_MODULE(
        defaultName = "JS Module",
        defaultDescription = "Sandboxed Spine JavaScript module index",
        version = "1.0",
        canServeLossless = true,
        builtIn = false,
    ),
    YOUTUBE(
        defaultName = "YouTube Music",
        defaultDescription = "Full catalog fallback in Opus/AAC",
        version = "1.0",
        canServeLossless = false,
        builtIn = true,
    ),
}

@Serializable
data class SharedSourceConfig(
    val id: String,
    val kind: SharedSourceKind,
    val name: String = kind.defaultName,
    val description: String = kind.defaultDescription,
    val version: String = kind.version,
    val enabled: Boolean = true,
    val baseUrl: String = "",
    val pickedQuality: String? = null,
    val pickedRegion: String? = null,
) {
    val isComplete: Boolean
        get() = kind != SharedSourceKind.JS_MODULE || baseUrl.isNotBlank()
}

data class SharedResolvedTrack(
    val sourceId: String,
    val sourceName: String,
    val stream: BuiltInStream,
)

/**
 * Cross-platform manager coordinating Monochrome, Apple Music, JioSaavn,
 * Spine JS modules (`SharedModuleManager`), priority ordering, and Health Check (`diagnose`).
 *
 * Used directly by Desktop (`desktop/`) and shared with Android (`app/`).
 */
class SharedSourceManager(
    monochromeStore: ModuleKeyValueStore = InMemoryModuleStore(),
    appleMusicStore: ModuleKeyValueStore = InMemoryModuleStore(),
    jioSaavnStore: ModuleKeyValueStore = InMemoryModuleStore(),
    http: ModuleHttpClient = KtorModuleHttpClient,
    private val onPersist: ((List<SharedSourceConfig>) -> Unit)? = null,
) {
    val monochrome = MonochromeClient(storage = monochromeStore, http = http)
    val appleMusic = AppleMusicClient(storage = appleMusicStore, http = http)
    val jioSaavn = JioSaavnClient(storage = jioSaavnStore, http = http)
    val jsModules = SharedModuleManager()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }
    private val configSerializer = ListSerializer(SharedSourceConfig.serializer())

    private val _configs = MutableStateFlow(defaultConfigs())
    val configs: StateFlow<List<SharedSourceConfig>> = _configs.asStateFlow()

    fun loadFromJson(raw: String?) {
        val decoded = raw?.takeIf { it.isNotBlank() }?.let { text ->
            runCatching { json.decodeFromString(configSerializer, text) }.getOrNull()
        }.orEmpty()
        val seeded = normalizeConfigs(decoded)
        _configs.value = seeded
    }

    fun exportToJson(): String = json.encodeToString(configSerializer, _configs.value)

    fun activeSourcesLine(): String {
        val activeNames = _configs.value
            .filter { it.enabled && it.isComplete && isAccountUsable(it) }
            .map { it.name }
        return if (activeNames.isEmpty()) "sources: youtube-only" else "sources: ${activeNames.joinToString(" -> ")}"
    }

    fun accountStateFor(config: SharedSourceConfig): ModuleAccountState = when (config.kind) {
        SharedSourceKind.MONOCHROME -> monochrome.accountState()
        SharedSourceKind.APPLE_MUSIC -> appleMusic.accountState()
        SharedSourceKind.JIOSAAVN -> jioSaavn.accountState()
        SharedSourceKind.JS_MODULE -> if (config.baseUrl.isNotBlank()) {
            ModuleAccountState.SignedIn(NO_ACCOUNT_LABEL)
        } else {
            ModuleAccountState.Expired("Module URL missing")
        }
        SharedSourceKind.YOUTUBE -> ModuleAccountState.SignedIn(NO_ACCOUNT_LABEL)
    }

    fun isAccountUsable(config: SharedSourceConfig): Boolean = when (config.kind) {
        SharedSourceKind.APPLE_MUSIC -> appleMusic.accountState() is ModuleAccountState.SignedIn
        SharedSourceKind.MONOCHROME -> monochrome.accountState() is ModuleAccountState.SignedIn
        SharedSourceKind.JIOSAAVN -> jioSaavn.accountState() is ModuleAccountState.SignedIn
        else -> true
    }

    fun choicesFor(config: SharedSourceConfig): List<ModuleChoiceSpec> = when (config.kind) {
        SharedSourceKind.APPLE_MUSIC -> appleMusic.choices
        SharedSourceKind.JIOSAAVN -> jioSaavn.choices
        else -> emptyList()
    }

    fun setEnabled(id: String, enabled: Boolean) {
        val target = _configs.value.firstOrNull { it.id == id } ?: return
        if (!enabled && target.kind == SharedSourceKind.YOUTUBE) return
        updateConfigs(_configs.value.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun setPick(id: String, choiceId: String, optionId: String) {
        updateConfigs(
            _configs.value.map { cfg ->
                if (cfg.id != id) cfg
                else when (choiceId) {
                    AppleMusicClient.CHOICE_QUALITY, JioSaavnClient.CHOICE_QUALITY -> cfg.copy(pickedQuality = optionId)
                    AppleMusicClient.CHOICE_REGION -> cfg.copy(pickedRegion = optionId)
                    else -> cfg
                }
            },
        )
    }

    fun addJsModule(name: String, indexUrl: String, description: String = ""): SharedSourceConfig {
        val trimmedUrl = indexUrl.trim()
        val existing = _configs.value.firstOrNull {
            it.kind == SharedSourceKind.JS_MODULE && it.baseUrl.equals(trimmedUrl, ignoreCase = true)
        }
        if (existing != null) return existing
        val created = SharedSourceConfig(
            id = "js-${UUID.randomUUID().toString().take(8)}",
            kind = SharedSourceKind.JS_MODULE,
            name = name.ifBlank { trimmedUrl.substringAfter("://").substringBefore('/') },
            description = description.ifBlank { "Spine JS module index ($trimmedUrl)" },
            version = "1.0",
            enabled = true,
            baseUrl = trimmedUrl,
        )
        val current = _configs.value
        val ytIndex = current.indexOfFirst { it.kind == SharedSourceKind.YOUTUBE }.let { if (it < 0) current.size else it }
        updateConfigs(current.take(ytIndex) + created + current.drop(ytIndex))
        return created
    }

    fun removeSource(id: String) {
        val target = _configs.value.firstOrNull { it.id == id } ?: return
        if (target.kind.builtIn) return
        updateConfigs(_configs.value.filterNot { it.id == id })
    }

    fun reorder(orderedIds: List<String>) {
        val current = _configs.value
        val byId = current.associateBy { it.id }
        val moved = orderedIds.mapNotNull(byId::get)
        val missed = current.filterNot { cfg -> moved.any { it.id == cfg.id } }
        val reordered = moved + missed
        if (reordered.map { it.id } != current.map { it.id }) {
            updateConfigs(reordered)
        }
    }

    fun moveBy(id: String, delta: Int) {
        val list = _configs.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return
        val item = list.removeAt(idx)
        list.add(target, item)
        updateConfigs(list)
    }

    fun picksFor(config: SharedSourceConfig): Map<String, String> = buildMap {
        config.pickedQuality?.let { put(AppleMusicClient.CHOICE_QUALITY, it) }
        config.pickedRegion?.let { put(AppleMusicClient.CHOICE_REGION, it) }
    }

    /**
     * Resolves a track across enabled sources in priority order ahead of YouTube.
     * Returns null when YouTube should handle the track (or nothing matched).
     */
    suspend fun resolveForPlayback(
        query: BuiltInTrackQuery,
        maxKbps: Int = Int.MAX_VALUE,
        allowDrmHls: Boolean = true,
        skipIds: Set<String> = emptySet(),
    ): SharedResolvedTrack? = withContext(Dispatchers.IO) {
        if (query.title.isBlank()) return@withContext null
        val ordered = _configs.value.filter { it.enabled && it.isComplete && it.id !in skipIds }
        for (cfg in ordered) {
            if (cfg.kind == SharedSourceKind.YOUTUBE) {
                return@withContext null
            }
            if (cfg.kind == SharedSourceKind.MONOCHROME && maxKbps < Int.MAX_VALUE) {
                // Capped streaming quality (Low / Medium / High) skips lossless FLAC to honor bandwidth limits.
                continue
            }
            if (cfg.kind == SharedSourceKind.APPLE_MUSIC && !allowDrmHls) {
                continue
            }
            val result = withTimeoutOrNull(MODULE_RESOLVE_TIMEOUT_MS) {
                resolveSingleSource(cfg, query, maxKbps) {}
            }
            if (result is BuiltInResolveResult.Found) {
                if (result.stream.widevine != null && !allowDrmHls) continue
                return@withContext SharedResolvedTrack(cfg.id, cfg.name, result.stream)
            }
        }
        null
    }

    /**
     * Interactive Health Check (`ModuleTest`) runner for any configured source.
     */
    suspend fun diagnose(
        id: String,
        query: BuiltInTrackQuery,
        onStep: (ModuleDiagnosticStep) -> Unit,
    ): BuiltInResolveResult = withContext(Dispatchers.IO) {
        val cfg = _configs.value.firstOrNull { it.id == id }
            ?: return@withContext BuiltInResolveResult.Unavailable("Module not found")
        resolveSingleSource(cfg, query, Int.MAX_VALUE, onStep)
    }

    private suspend fun resolveSingleSource(
        cfg: SharedSourceConfig,
        query: BuiltInTrackQuery,
        maxKbps: Int,
        report: (ModuleDiagnosticStep) -> Unit,
    ): BuiltInResolveResult = when (cfg.kind) {
        SharedSourceKind.MONOCHROME -> monochrome.resolve(query, report)
        SharedSourceKind.APPLE_MUSIC -> appleMusic.resolve(query, picksFor(cfg), report)
        SharedSourceKind.JIOSAAVN -> {
            val picks = buildMap {
                val chosen = cfg.pickedQuality ?: JioSaavnClient.OPTION_320
                val capped = when {
                    maxKbps <= 96 -> JioSaavnClient.OPTION_96
                    maxKbps <= 160 && chosen == JioSaavnClient.OPTION_320 -> JioSaavnClient.OPTION_160
                    else -> chosen
                }
                put(JioSaavnClient.CHOICE_QUALITY, capped)
            }
            jioSaavn.resolve(query, picks, report)
        }
        SharedSourceKind.JS_MODULE -> resolveJsModule(cfg, query, maxKbps, report)
        SharedSourceKind.YOUTUBE -> {
            report(ModuleDiagnosticStep("Catalog", true, "YouTube Music handles standard video IDs directly"))
            BuiltInResolveResult.NotFound("Fallback handled by StreamResolver")
        }
    }

    private suspend fun resolveJsModule(
        cfg: SharedSourceConfig,
        query: BuiltInTrackQuery,
        maxKbps: Int,
        report: (ModuleDiagnosticStep) -> Unit,
    ): BuiltInResolveResult {
        if (cfg.baseUrl.isBlank()) {
            report(ModuleDiagnosticStep("Index", false, "Module index URL is empty"))
            return BuiltInResolveResult.Unavailable("Module index URL is empty")
        }
        report(ModuleDiagnosticStep("Index", null, "Loading ${cfg.name} index…"))
        val modules = jsModules.fetchIndex(cfg.baseUrl).getOrElse { e ->
            val msg = e.message ?: "Failed to load index"
            report(ModuleDiagnosticStep("Index", false, msg))
            return BuiltInResolveResult.Unavailable(msg)
        }
        if (modules.isEmpty()) {
            report(ModuleDiagnosticStep("Index", false, "Index has no modules"))
            return BuiltInResolveResult.Unavailable("Index has no modules")
        }
        report(ModuleDiagnosticStep("Index", true, "${modules.size} module(s) ready"))

        val searchQuery = searchQueryString(query)
        val baseUrl = cfg.baseUrl.substringBeforeLast('/')
        val target = query.toMatcherTarget()
        val qualityTier = when {
            maxKbps == Int.MAX_VALUE -> "LOSSLESS"
            maxKbps <= 128 -> "LOW"
            else -> "HIGH"
        }
        val settings = mapOf(
            "quality" to qualityTier,
            "fallbackMode" to if (qualityTier == "LOSSLESS") "strict" else "flexible",
        )

        report(ModuleDiagnosticStep("Find the song", null, "Searching ${modules.size} JS module(s)…"))
        val candidates = mutableListOf<Triple<SpineModule, Song, BuiltInCatalogTrack>>()
        for (mod in modules) {
            val loaded = jsModules.loadModule(mod) { baseUrl }.getOrNull() ?: continue
            val resp = jsModules.searchTracks(loaded, searchQuery, 15, settings).getOrNull() ?: continue
            resp.tracks.forEach { t ->
                val catalog = BuiltInCatalogTrack(
                    id = t.id,
                    title = t.title,
                    artist = t.artist,
                    album = t.album.ifBlank { null },
                    durationMs = t.duration.takeIf { it > 0 }?.times(1000L),
                    artworkUrl = t.albumCover,
                )
                val song = catalog.toSong(
                    videoId = SourceTrackKeys.PREFIX + cfg.id + SourceTrackKeys.SEPARATOR + mod.id + "::" + t.id,
                    sourceQuality = t.audioQuality.ifBlank { t.format },
                )
                candidates += Triple(mod, song, catalog)
            }
        }
        val bestSong = TrackMatcher.ranked(candidates.map { it.second }, target).firstOrNull()
        val winner = bestSong?.let { song -> candidates.firstOrNull { it.second == song } }
        if (winner == null) {
            report(ModuleDiagnosticStep("Find the song", false, "No matching recording of \"${query.title}\""))
            return BuiltInResolveResult.NotFound("No match in ${cfg.name}")
        }
        report(ModuleDiagnosticStep("Find the song", true, "${winner.third.title} · ${winner.third.artist}"))

        report(ModuleDiagnosticStep("Stream", null, "Resolving stream via ${winner.first.name}…"))
        val loaded = jsModules.loadModule(winner.first) { baseUrl }.getOrElse {
            report(ModuleDiagnosticStep("Stream", false, it.message ?: "Load failed"))
            return BuiltInResolveResult.Unavailable(it.message ?: "Load failed")
        }
        val streamResp = jsModules.getStreamUrl(loaded, winner.third.id, qualityTier, settings).getOrElse {
            report(ModuleDiagnosticStep("Stream", false, it.message ?: "Stream error"))
            return BuiltInResolveResult.Unavailable(it.message ?: "Stream error")
        }
        val url = streamResp.streamUrl?.takeIf { it.isNotBlank() }
        if (url == null) {
            report(ModuleDiagnosticStep("Stream", false, "Empty stream URL"))
            return BuiltInResolveResult.NotFound("Empty stream URL")
        }
        val meta = streamResp.track
        val codec = meta?.mimeType?.substringAfterLast('/')?.substringBefore(';')?.lowercase(Locale.ROOT)
            ?: if (meta?.audioQuality?.contains("FLAC", ignoreCase = true) == true ||
                meta?.audioQuality?.contains("LOSSLESS", ignoreCase = true) == true
            ) "flac" else url.substringBefore('?').substringAfterLast('.').lowercase(Locale.ROOT).takeIf { it.length in 2..5 }
        val rateHz = meta?.sampleRate?.let { if (it < 1000) (it * 1000).toInt() else it.toInt() }
        val fmt = StreamFormat(
            codec = codec,
            kbps = meta?.bitrate,
            sampleRateHz = rateHz,
            bitDepth = meta?.bitDepth,
            kbpsInferred = meta?.bitrate == null,
        )
        report(ModuleDiagnosticStep("Stream", true, "${fmt.summary} · ${winner.first.name}"))
        TrackLog.d(TAG, "${cfg.name}/${winner.first.name}: ${query.title} -> ${fmt.summary}")
        return BuiltInResolveResult.Found(
            BuiltInStream(
                url = url,
                delivery = BuiltInStreamDelivery.PROGRESSIVE,
                format = fmt,
                sourceLabel = "${cfg.name} (${winner.first.name})",
                qualityLabel = fmt.summary,
                matched = winner.third,
            ),
        )
    }

    private fun updateConfigs(next: List<SharedSourceConfig>) {
        _configs.value = next
        onPersist?.invoke(next)
    }

    private fun normalizeConfigs(saved: List<SharedSourceConfig>): List<SharedSourceConfig> {
        val defaults = defaultConfigs()
        if (saved.isEmpty()) return defaults
        val byId = saved.associateBy { it.id }
        val knownBuiltIns = defaults.filter { it.id !in byId }
        val ytIdx = saved.indexOfFirst { it.kind == SharedSourceKind.YOUTUBE }.let { if (it < 0) saved.size else it }
        val merged = (saved.take(ytIdx) + knownBuiltIns.filter { it.kind != SharedSourceKind.YOUTUBE } +
            saved.drop(ytIdx) + knownBuiltIns.filter { it.kind == SharedSourceKind.YOUTUBE })
            .distinctBy { it.id }
        return merged.map { cfg ->
            if (cfg.kind == SharedSourceKind.YOUTUBE && !cfg.enabled) cfg.copy(enabled = true) else cfg
        }
    }

    companion object {
        private const val TAG = "OpenChordSources"
        private const val MODULE_RESOLVE_TIMEOUT_MS = 12_000L

        fun defaultConfigs(): List<SharedSourceConfig> = listOf(
            SharedSourceConfig(
                id = MonochromeClient.ID,
                kind = SharedSourceKind.MONOCHROME,
                enabled = true,
            ),
            SharedSourceConfig(
                id = AppleMusicClient.ID,
                kind = SharedSourceKind.APPLE_MUSIC,
                enabled = false,
                pickedQuality = AppleMusicClient.OPTION_AAC_256,
                pickedRegion = AppleMusicClient.REGION_AUTO,
            ),
            SharedSourceConfig(
                id = JioSaavnClient.ID,
                kind = SharedSourceKind.JIOSAAVN,
                enabled = false,
                pickedQuality = JioSaavnClient.OPTION_320,
            ),
            SharedSourceConfig(
                id = "youtube",
                kind = SharedSourceKind.YOUTUBE,
                enabled = true,
            ),
        )
    }
}
