// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.sources

import com.music.bitchord.data.sources.builtin.ModuleCatalogClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleCatalogWiolandTest {

    @Test
    fun builtInCatalogIncludesWiolandLosslessManifest() {
        val entry = ModuleCatalogClient.builtInCatalogSuggestions.firstOrNull {
            it.id == "art.wiochord.lossless"
        }
        assertNotNull("Wioland catalog entry should exist", entry)
        assertEquals(
            "https://raw.githubusercontent.com/Wiojelt/WioLand/main/bitchord/manifest.json",
            entry!!.url,
        )
        assertTrue(entry.adds.contains(ModuleCatalogClient.ModuleFeatureKind.AUDIO_SOURCE))
        assertTrue(entry.name.contains("Wiochord Lossless"))
    }
}
