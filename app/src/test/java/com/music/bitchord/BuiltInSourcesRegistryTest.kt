package com.music.bitchord

import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.permits
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.builtin.AppleMusicClient
import com.music.bitchord.data.sources.builtin.JioSaavnClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInSourcesRegistryTest {

    @Test
    fun `fresh install seeds Monochrome Apple Music JioSaavn and YouTube with expected defaults`() {
        val seeded = SourceRegistry.sourcesForInit(emptyList(), forceJioSaavnOff = true)
        val byKind = seeded.associateBy { it.kind }

        assertTrue(byKind.containsKey(SourceKind.MONOCHROME))
        assertTrue(byKind.containsKey(SourceKind.APPLE_MUSIC))
        assertTrue(byKind.containsKey(SourceKind.JIOSAAVN))
        assertTrue(byKind.containsKey(SourceKind.YOUTUBE))

        assertTrue(byKind.getValue(SourceKind.MONOCHROME).enabled)
        assertFalse(byKind.getValue(SourceKind.APPLE_MUSIC).enabled)
        assertFalse(byKind.getValue(SourceKind.JIOSAAVN).enabled)
        assertTrue(byKind.getValue(SourceKind.YOUTUBE).enabled)
    }

    @Test
    fun `quality ceiling permits Monochrome on Lossless only and Apple Music on Lossless and High`() {
        assertTrue(AudioQuality.LOSSLESS.permits(SourceKind.MONOCHROME))
        assertFalse(AudioQuality.HIGH.permits(SourceKind.MONOCHROME))
        assertFalse(AudioQuality.MEDIUM.permits(SourceKind.MONOCHROME))

        assertTrue(AudioQuality.LOSSLESS.permits(SourceKind.APPLE_MUSIC))
        assertTrue(AudioQuality.HIGH.permits(SourceKind.APPLE_MUSIC))
        assertFalse(AudioQuality.LOW.permits(SourceKind.APPLE_MUSIC))
    }

    @Test
    fun `unified priority reorder and module picks update registry state`() {
        val mono = SourceConfig(id = "m", kind = SourceKind.MONOCHROME, enabled = true)
        val apple = SourceConfig(id = "a", kind = SourceKind.APPLE_MUSIC, enabled = true)
        val jio = SourceConfig(id = "j", kind = SourceKind.JIOSAAVN, enabled = true)
        val yt = SourceConfig(id = "y", kind = SourceKind.YOUTUBE, enabled = true)

        SourceRegistry.configs.value = listOf(mono, apple, jio, yt)
        SourceRegistry.reorderAll(listOf("j", "m", "a", "y"))

        assertEquals(listOf("j", "m", "a", "y"), SourceRegistry.configs.value.map { it.id })
        assertEquals(listOf("j", "m", "a", "y"), SourceRegistry.active().map { it.configId })

        SourceRegistry.setPickedQuality("j", JioSaavnClient.OPTION_160)
        SourceRegistry.setPickedRegion("a", "gb")
        assertEquals(JioSaavnClient.OPTION_160, SourceRegistry.config("j")?.pickedQuality)
        assertEquals("gb", SourceRegistry.config("a")?.pickedRegion)

        val added = SourceRegistry.addCustomModule("Spine Demo", "https://mods.example.com/index.json")
        assertEquals(SourceKind.CUSTOM_MODULE, added.kind)
        // Duplicate URL returns existing entry instead of creating a second one
        assertEquals(added.id, SourceRegistry.addCustomModule("Spine Demo 2", "https://mods.example.com/index.json").id)
    }
}
