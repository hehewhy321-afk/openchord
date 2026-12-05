package com.music.openchord.desktop.platform

import com.music.bitchord.data.Http
import com.music.openchord.desktop.DesktopAppInfo
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

data class DesktopUpdateInfo(
    val version: String,
    val releaseUrl: String,
    val assetName: String?,
    val assetUrl: String?,
    val assetSha256: String? = null,
    val assetSize: Long? = null,
    val notes: String? = null,
)

/**
 * Checks GitHub Releases for newer OpenChord Desktop builds and picks the best
 * OS-specific installer/package asset.
 */
object DesktopUpdater {

    const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/hehewhy321-afk/openchord/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }

    private data class ParsedVersion(
        val parts: List<Int>,
        val preReleaseParts: List<String>,
    ) {
        val isPreRelease: Boolean get() = preReleaseParts.isNotEmpty()
    }

    internal data class ReleaseAsset(
        val name: String,
        val url: String,
        val sha256: String?,
        val size: Long?,
    )

    /**
     * Compares semver-like dotted versions (`1.11.0 > 1.10.4 > 1.10.4-beta1`).
     */
    fun isNewer(latest: String, current: String): Boolean {
        val l = parseVersion(latest)
        val c = parseVersion(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        if (l.isPreRelease != c.isPreRelease) {
            return c.isPreRelease && !l.isPreRelease
        }
        if (!l.isPreRelease) return false
        return comparePreRelease(l.preReleaseParts, c.preReleaseParts) > 0
    }

    /**
     * Queries GitHub Releases (or [fetchReleaseJson] in tests) and returns update details
     * if a strictly newer release exists, or `null` when up to date or offline.
     */
    suspend fun checkLatest(
        currentVersion: String = DesktopAppInfo.versionName(),
        osName: String = System.getProperty("os.name").orEmpty(),
        client: OkHttpClient = Http.transportClient,
        fetchReleaseJson: (suspend () -> String?)? = null,
    ): DesktopUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val body = if (fetchReleaseJson != null) {
                fetchReleaseJson()
            } else {
                val request = Request.Builder()
                    .url(LATEST_RELEASE_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "OpenChord-Desktop/$currentVersion")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) null else response.body.string()
                }
            } ?: return@runCatching null

            val release = json.parseToJsonElement(body) as? JsonObject ?: return@runCatching null
            val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
            val releaseUrl = release["html_url"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
            val latestVersion = tag.trim().removePrefix("v").removePrefix("V")
            if (!isNewer(latestVersion, currentVersion)) return@runCatching null

            val notes = release["body"]?.jsonPrimitive?.contentOrNull
            val asset = selectDesktopAsset(release, osName)
            DesktopUpdateInfo(
                version = latestVersion,
                releaseUrl = releaseUrl,
                assetName = asset?.name,
                assetUrl = asset?.url,
                assetSha256 = asset?.sha256,
                assetSize = asset?.size,
                notes = notes,
            )
        }.getOrNull()
    }

    internal fun selectDesktopAsset(release: JsonObject, osName: String): ReleaseAsset? {
        val assets = release["assets"]?.jsonArray
            ?.mapNotNull { it as? JsonObject }
            ?.mapNotNull { obj ->
                val state = obj["state"]?.jsonPrimitive?.contentOrNull
                if (state != null && state != "uploaded") return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val url = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val digest = obj["digest"]?.jsonPrimitive?.contentOrNull
                    ?.removePrefix("sha256:")
                    ?.takeIf { it.length == 64 }
                val size = obj["size"]?.jsonPrimitive?.longOrNull
                ReleaseAsset(name = name, url = url, sha256 = digest, size = size)
            }
            .orEmpty()

        val preferredSuffixes = when {
            osName.contains("windows", ignoreCase = true) -> listOf(".exe", ".msi", ".zip")
            osName.contains("linux", ignoreCase = true) -> listOf(".appimage", ".deb", ".rpm", ".tar.gz")
            osName.contains("mac", ignoreCase = true) -> listOf(".dmg", ".pkg", ".zip")
            else -> listOf(".tar.gz", ".zip")
        }

        for (suffix in preferredSuffixes) {
            assets.firstOrNull { asset ->
                val lower = asset.name.lowercase(Locale.ROOT)
                lower.endsWith(suffix)
            }?.let { return it }
        }
        return null
    }

    private fun parseVersion(raw: String): ParsedVersion {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val dash = cleaned.indexOf('-')
        val numericPart = if (dash >= 0) cleaned.substring(0, dash) else cleaned
        val prePart = if (dash >= 0) cleaned.substring(dash + 1) else ""
        val numbers = numericPart.split('.').map { it.toIntOrNull() ?: 0 }
        val preParts = if (prePart.isBlank()) emptyList() else tokenizePreRelease(prePart)
        return ParsedVersion(parts = numbers, preReleaseParts = preParts)
    }

    private fun tokenizePreRelease(raw: String): List<String> =
        raw.split('.')
            .flatMap { segment ->
                Regex("""([A-Za-z]+|\d+)""")
                    .findAll(segment)
                    .map { it.value.lowercase(Locale.ROOT) }
                    .toList()
            }

    private fun comparePreRelease(a: List<String>, b: List<String>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrNull(i) ?: return -1
            val right = b.getOrNull(i) ?: return 1
            val leftNum = left.toIntOrNull()
            val rightNum = right.toIntOrNull()
            val cmp = when {
                leftNum != null && rightNum != null -> leftNum.compareTo(rightNum)
                leftNum != null -> -1
                rightNum != null -> 1
                else -> left.compareTo(right)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}
