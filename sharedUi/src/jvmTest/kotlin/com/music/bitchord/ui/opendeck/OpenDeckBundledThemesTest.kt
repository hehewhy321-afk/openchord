// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import com.music.bitchord.data.appearance.DeckColorContrast
import com.music.bitchord.data.appearance.DeckLayoutId
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.appearance.DeckSkinParseResult
import com.music.bitchord.data.appearance.DeckSkinReader
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OpenDeckBundledThemesTest {

    private fun themesDir(): File {
        val candidates = listOf(
            File("src/commonMain/composeResources/files/opendeck/themes"),
            File("sharedUi/src/commonMain/composeResources/files/opendeck/themes"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate bundled themes directory from ${File(".").absolutePath}")
    }

    @Test
    fun all42ExportedThemesParseCleanlyAndMatchManifest() {
        val dir = themesDir()
        val manifestFile = File(dir, "manifest.json")
        assertTrue(manifestFile.isFile, "manifest.json missing")

        val manifest = DeckSkinReader.parseManifest(manifestFile.readText())
        assertNotNull(manifest)
        assertEquals(42, manifest.themes.size)
        assertEquals(42, manifest.themes.toSet().size)

        val parsedSkins = manifest.themes.map { id ->
            val file = File(dir, "$id.deckskin.json")
            assertTrue(file.isFile, "Missing theme file for $id")
            val result = DeckSkinReader.parse(file.readText(), isCustom = false)
            val skin = assertIs<DeckSkinParseResult.Success>(result, "Failed parsing $id").skin
            assertEquals(id, skin.id)
            assertTrue(DeckColorContrast.contrastRatio(skin.statusPrimaryInk, skin.colors.pageBg) >= 4.5)
            assertTrue(DeckColorContrast.contrastRatio(skin.statusMutedInk, skin.colors.pageBg) >= 4.5)
            skin
        }

        val byId = parsedSkins.associateBy { it.id }
        assertEquals(DeckSkin.FallbackCream.copy(isCustom = false), byId["walkman_cream"])

        // Every one of the 9 hardware deck layouts must have a valid signature theme in the catalog
        for (layout in DeckLayoutId.entries) {
            assertTrue(
                byId.containsKey(layout.defaultSignatureThemeId),
                "Missing signature theme ${layout.defaultSignatureThemeId} for ${layout.wireName}",
            )
        }
    }

    @Test
    fun catalogLoaderRecoversGracefullyFromCorruptFiles() = runBlocking {
        val state = OpenDeckThemeCatalog.loadFromReader { path ->
            when (path) {
                "manifest.json" -> """{"version":1,"themes":["good","bad","missing"]}"""
                "good.deckskin.json" -> DeckSkinReader.toJson(DeckSkin.FallbackCream)
                "bad.deckskin.json" -> "{corrupt json"
                else -> null
            }
        }
        assertEquals(1, state.themes.size)
        assertEquals("walkman_cream", state.themes.first().id)

        val allBroken = OpenDeckThemeCatalog.loadFromReader { null }
        assertEquals(1, allBroken.themes.size)
        assertEquals(DeckSkin.FallbackCream, allBroken.themes.first())
    }
}
