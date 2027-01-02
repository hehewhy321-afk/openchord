package com.music.bitchord.data.sources.builtin

import com.music.bitchord.data.sources.module.ModuleIndex
import com.music.bitchord.data.sources.module.ModuleSandboxPolicy
import com.music.bitchord.data.sources.module.SpineModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Shared module catalog & URL inspection client for `FindModulesSheet` (Android)
 * and Desktop Sources import.
 */
object ModuleCatalogClient {

    enum class ModuleFeatureKind {
        AUDIO_SOURCE,
        LYRICS,
        LOOK,
        METADATA,
        AUDIO_PROCESSOR,
    }

    data class CatalogEntry(
        val id: String,
        val name: String,
        val description: String,
        val url: String,
        val adds: Set<ModuleFeatureKind>,
        val author: String? = null,
        val iconUrl: String? = null,
    )

    sealed interface InspectedLink {
        data class SpineIndex(
            val indexUrl: String,
            val modules: List<SpineModule>,
            val label: String,
        ) : InspectedLink

        data class WebManifest(
            val baseUrl: String,
            val id: String,
            val name: String,
            val description: String,
            val version: String,
        ) : InspectedLink

        data class Invalid(val reason: String) : InspectedLink
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    const val MOCHY_CATALOG_URL =
        "https://raw.githubusercontent.com/realidkroo/Mochy-Music/main/modules/catalog.json"

    /**
     * Built-in catalog entries displayed alongside any live entries fetched from [catalogUrl].
     */
    val builtInCatalogSuggestions: List<CatalogEntry> = listOf(
        CatalogEntry(
            id = MonochromeClient.ID,
            name = "Monochrome",
            description = "Lossless FLAC streaming from tracks.monochrome.st and community relays",
            url = MonochromeClient.DEFAULT_SERVER_URL,
            adds = setOf(ModuleFeatureKind.AUDIO_SOURCE),
            author = "Monochrome",
        ),
        CatalogEntry(
            id = AppleMusicClient.ID,
            name = "Apple Music",
            description = "AAC 256 / HE-AAC 64 from your Apple Music subscription",
            url = "https://music.apple.com",
            adds = setOf(ModuleFeatureKind.AUDIO_SOURCE),
            author = "Built-in",
        ),
        CatalogEntry(
            id = JioSaavnClient.ID,
            name = "JioSaavn",
            description = "AAC up to 320 kbps catalog with no account required",
            url = "https://www.jiosaavn.com",
            adds = setOf(ModuleFeatureKind.AUDIO_SOURCE),
            author = "Built-in",
        ),
        CatalogEntry(
            id = "art.wiochord.lossless",
            name = "Wioland & ⚡ Wiochord Lossless ⚡",
            description = "Lossless and Hi-Res music sources sorted fastest-to-slowest with automatic cascading failover",
            url = "https://raw.githubusercontent.com/Wiojelt/WioLand/main/bitchord/manifest.json",
            adds = setOf(ModuleFeatureKind.AUDIO_SOURCE),
            author = "WioJelt",
        ),
    )

    suspend fun fetchCatalog(
        catalogUrl: String = MOCHY_CATALOG_URL,
        http: ModuleHttpClient = KtorModuleHttpClient,
    ): Result<List<CatalogEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val response = http.execute(ModuleHttpRequest(catalogUrl))
            if (!response.ok) error("Catalog answered HTTP ${response.code}")
            parseCatalogJson(response.text)
        }
    }

    fun parseCatalogJson(text: String): List<CatalogEntry> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val modules = root["modules"] as? JsonArray ?: return emptyList()
        return modules.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.ifBlank { url } ?: url
            val desc = (obj["description"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val author = (obj["author"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val icon = (obj["icon"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("https://") }
            val adds = (obj["adds"] as? JsonArray)?.mapNotNull { f ->
                featureOf((f as? JsonPrimitive)?.contentOrNull.orEmpty())
            }?.toSet().orEmpty()
            CatalogEntry(
                id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: name.lowercase().replace(" ", "-"),
                name = name,
                description = desc,
                url = url,
                adds = adds,
                author = author,
                iconUrl = icon,
            )
        }
    }

    suspend fun inspectUrl(
        rawUrl: String,
        http: ModuleHttpClient = KtorModuleHttpClient,
    ): InspectedLink = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext InspectedLink.Invalid("Enter a valid http(s) URL")
        }
        if (!ModuleSandboxPolicy.allowsModuleDownload(trimmed)) {
            return@withContext InspectedLink.Invalid("Remote module links must use HTTPS")
        }
        val response = runCatching { http.execute(ModuleHttpRequest(trimmed)) }.getOrElse {
            return@withContext InspectedLink.Invalid(it.message ?: "Unreachable")
        }
        if (!response.ok) {
            return@withContext InspectedLink.Invalid("Server answered HTTP ${response.code}")
        }
        val text = response.text.trim()
        if (text.startsWith("<!DOCTYPE", ignoreCase = true) || text.startsWith("<html", ignoreCase = true)) {
            return@withContext InspectedLink.Invalid("That link is a webpage, not a module index or manifest")
        }
        val spineModules = runCatching { ModuleIndex.parseModules(json, text) }.getOrDefault(emptyList())
        if (spineModules.isNotEmpty()) {
            val label = spineModules.firstOrNull()?.name
                ?.let { first -> if (spineModules.size == 1) first else "$first +${spineModules.size - 1}" }
                ?: "JS Modules"
            return@withContext InspectedLink.SpineIndex(trimmed, spineModules, label)
        }
        val manifest = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        if (manifest != null && (manifest["name"] != null || manifest["id"] != null)) {
            val id = (manifest["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val name = (manifest["name"] as? JsonPrimitive)?.contentOrNull?.ifBlank { id } ?: id
            val desc = (manifest["description"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val version = (manifest["version"] as? JsonPrimitive)?.contentOrNull ?: "1.0"
            if (name.isNotBlank()) {
                return@withContext InspectedLink.WebManifest(trimmed, id.ifBlank { name.lowercase() }, name, desc, version)
            }
        }
        InspectedLink.Invalid("No Spine JS module index or manifest found at that URL")
    }

    private fun featureOf(name: String): ModuleFeatureKind? = when (name.lowercase()) {
        "audio", "source", "songs", "audio_source" -> ModuleFeatureKind.AUDIO_SOURCE
        "lyrics" -> ModuleFeatureKind.LYRICS
        "look", "theme" -> ModuleFeatureKind.LOOK
        "metadata", "info" -> ModuleFeatureKind.METADATA
        "effects", "fx", "dsp", "mixer", "audio_processor" -> ModuleFeatureKind.AUDIO_PROCESSOR
        else -> null
    }
}
