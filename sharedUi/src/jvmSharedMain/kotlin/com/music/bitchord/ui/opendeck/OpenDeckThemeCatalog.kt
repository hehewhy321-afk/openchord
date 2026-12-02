// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.appearance.DeckSkinManifest
import com.music.bitchord.data.appearance.DeckSkinParseResult
import com.music.bitchord.data.appearance.DeckSkinReader
import com.music.bitchord.sharedui.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Loads and caches OpenDeck's 42 exported `.deckskin.json` themes shipped in Compose resources.
 *
 * Never throws on missing or corrupt theme files; falls back to [DeckSkin.FallbackCream].
 */
object OpenDeckThemeCatalog {
    private const val THEMES_BASE_PATH = "files/opendeck/themes"

    private val loadMutex = Mutex()
    @Volatile
    private var cachedState: CatalogState? = null

    data class CatalogState(
        val themes: List<DeckSkin>,
        val manifest: DeckSkinManifest?,
    ) {
        private val byIdMap: Map<String, DeckSkin> = themes.associateBy { it.id }

        fun byId(id: String?): DeckSkin =
            if (id.isNullOrBlank()) DeckSkin.FallbackCream
            else byIdMap[id] ?: themes.firstOrNull() ?: DeckSkin.FallbackCream

        fun findById(id: String?): DeckSkin? =
            if (id.isNullOrBlank()) null else byIdMap[id]
    }

    /** Returns the cached catalog immediately if already loaded, or null before first load. */
    fun cachedOrNull(): CatalogState? = cachedState

    /** Loads all bundled themes once from Compose resources on an IO/Default dispatcher. */
    suspend fun load(): CatalogState {
        cachedState?.let { return it }
        return loadMutex.withLock {
            cachedState?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                loadFromReader { relativePath ->
                    Res.readBytes("$THEMES_BASE_PATH/$relativePath").decodeToString()
                }
            }
            cachedState = loaded
            loaded
        }
    }

    internal suspend fun loadFromReader(
        readText: suspend (relativePath: String) -> String?,
    ): CatalogState {
        val manifestText = runCatching { readText("manifest.json") }.getOrNull()
        val manifest = manifestText?.let { DeckSkinReader.parseManifest(it) }
        val themeIds = manifest?.themes.orEmpty()
        val parsed = ArrayList<DeckSkin>(themeIds.size.coerceAtLeast(1))
        for (id in themeIds) {
            val payload = runCatching { readText("$id.deckskin.json") }.getOrNull() ?: continue
            val result = DeckSkinReader.parse(payload, isCustom = false)
            if (result is DeckSkinParseResult.Success) {
                parsed.add(result.skin)
            }
        }
        val finalThemes = if (parsed.isEmpty()) listOf(DeckSkin.FallbackCream) else parsed
        return CatalogState(themes = finalThemes, manifest = manifest)
    }
}

@Composable
fun rememberOpenDeckThemeCatalog(): OpenDeckThemeCatalog.CatalogState {
    var state by remember {
        mutableStateOf(
            OpenDeckThemeCatalog.cachedOrNull()
                ?: OpenDeckThemeCatalog.CatalogState(
                    themes = listOf(DeckSkin.FallbackCream),
                    manifest = null,
                ),
        )
    }
    LaunchedEffect(Unit) {
        state = OpenDeckThemeCatalog.load()
    }
    return state
}

internal fun Int.toComposeColor(): Color = Color(this)
