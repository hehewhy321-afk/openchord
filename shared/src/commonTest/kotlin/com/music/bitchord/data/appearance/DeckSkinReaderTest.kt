// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.appearance

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeckSkinReaderTest {

    private val validMinimalJson = """
        {
          "version": 1,
          "id": "custom_ocean",
          "name": "Ocean Walkman",
          "family": "walkman",
          "colors": {
            "pageBg": "#112233",
            "panelBg": "#FF223344",
            "bayBg": "#334455",
            "speakerBg": "#445566",
            "speakerDots": "#0A0B0C",
            "accent": "#FF5500",
            "accentDeep": "#CC4400",
            "keyTop": "#555555",
            "keyBottom": "#333333",
            "keyEdge": "#111111",
            "keyLit": "#00AAFF",
            "keyLitEdge": "#006699",
            "shellBg": "#222222",
            "labelBg": "#F5F0E0",
            "labelStrip": "#00AAFF",
            "labelStripe": "#FFAA00",
            "caseSpine": "#FF5500"
          }
        }
    """.trimIndent()

    @Test
    fun parsesValidMinimalSkinAndAppliesDefaults() {
        val result = DeckSkinReader.parse(validMinimalJson)
        val success = assertIs<DeckSkinParseResult.Success>(result)
        val skin = success.skin

        assertEquals("custom_ocean", skin.id)
        assertEquals("Ocean Walkman", skin.name)
        assertEquals(DeckFamilyId.WALKMAN, skin.family)
        assertEquals(DeckLabelStyle.STRIPED_CLASSIC, skin.labelStyle)
        assertEquals(DeckKeyStyle.BEVELED_WALKMAN, skin.keyStyle)
        assertEquals(15.0f, skin.cornerRadius)
        assertNull(skin.preferredLayout)
        assertEquals(DeckLayoutId.CLASSIC, skin.defaultLayout)
        assertTrue(skin.isCustom)

        // Both #RRGGBB and #AARRGGBB parse accurately
        assertEquals(0xFF112233.toInt(), skin.colors.pageBg)
        assertEquals(0xFF223344.toInt(), skin.colors.panelBg)
        // Optional colors default to OpenDeck spec values
        assertEquals(DeckSkinColors.DEFAULT_METER_FACE_TOP, skin.colors.meterFaceTop)
        assertEquals(DeckSkinColors.DEFAULT_SEG_ACTIVE, skin.colors.segActive)
        assertEquals(DeckSkinColors.DEFAULT_INK_PRIMARY, skin.colors.inkPrimary)
    }

    @Test
    fun roundTripsThroughJson() {
        val exported = DeckSkinReader.toJson(DeckSkin.FallbackCream)
        val parsed = assertIs<DeckSkinParseResult.Success>(
            DeckSkinReader.parse(exported, isCustom = false),
        ).skin

        assertFalse(parsed.isCustom)
        assertEquals(DeckSkin.FallbackCream, parsed)
    }

    @Test
    fun clampsCornerRadiusAndFallsBackForUnknownEnums() {
        val json = """
            {
              "version": 1,
              "id": "clamped_skin",
              "name": "Clamped",
              "family": "floppy",
              "preferredLayout": "unknownLayout",
              "labelStyle": "unknownLabel",
              "keyStyle": "unknownKey",
              "cornerRadius": 999.0,
              "colors": {
                "pageBg": "#112233", "panelBg": "#223344", "bayBg": "#334455",
                "speakerBg": "#445566", "speakerDots": "#0A0B0C",
                "accent": "#FF5500", "accentDeep": "#CC4400",
                "keyTop": "#555555", "keyBottom": "#333333", "keyEdge": "#111111",
                "keyLit": "#00AAFF", "keyLitEdge": "#006699", "shellBg": "#222222",
                "labelBg": "#F5F0E0", "labelStrip": "#00AAFF", "labelStripe": "#FFAA00",
                "caseSpine": "#FF5500"
              }
            }
        """.trimIndent()
        val skin = assertIs<DeckSkinParseResult.Success>(DeckSkinReader.parse(json)).skin
        assertEquals(DeckSkin.MAX_CORNER_RADIUS, skin.cornerRadius)
        assertEquals(DeckLabelStyle.STRIPED_CLASSIC, skin.labelStyle)
        assertEquals(DeckKeyStyle.BEVELED_WALKMAN, skin.keyStyle)
        assertNull(skin.preferredLayout)
        assertEquals(DeckLayoutId.FLOPPY_DECK, skin.defaultLayout)
    }

    @Test
    fun rejectsBadInputsGracefully() {
        val badInputs = listOf(
            "",
            "   ",
            "{not json",
            "[]",
            "\"just a string\"",
            "{}",
            // Wrong / non-int versions
            validMinimalJson.replace("\"version\": 1", "\"version\": 2"),
            validMinimalJson.replace("\"version\": 1", "\"version\": 0"),
            validMinimalJson.replace("\"version\": 1", "\"version\": \"1\""),
            validMinimalJson.replace("\"version\": 1", "\"version\": 1.5"),
            // Bad IDs
            validMinimalJson.replace("\"custom_ocean\"", "\"\""),
            validMinimalJson.replace("\"custom_ocean\"", "\"../evil\""),
            validMinimalJson.replace("\"custom_ocean\"", "\"a/b\""),
            validMinimalJson.replace("\"custom_ocean\"", "\"${"x".repeat(65)}\""),
            // Bad Names
            validMinimalJson.replace("\"Ocean Walkman\"", "\"   \""),
            validMinimalJson.replace("\"Ocean Walkman\"", "\"${"n".repeat(41)}\""),
            // Unknown family
            validMinimalJson.replace("\"walkman\"", "\"boombox_invalid\""),
            // Missing required color
            validMinimalJson.replace("\"pageBg\": \"#112233\",", ""),
            // Bad hex color formats
            validMinimalJson.replace("\"#112233\"", "\"#123\""),
            validMinimalJson.replace("\"#112233\"", "\"#GGGGGG\""),
            validMinimalJson.replace("\"#112233\"", "\"blue\""),
            validMinimalJson.replace("\"#112233\"", "123456"),
        )

        for (bad in badInputs) {
            val result = DeckSkinReader.parse(bad)
            assertIs<DeckSkinParseResult.Error>(result, "Expected error for input: ${bad.take(80)}")
            assertNull(DeckSkinReader.parseOrNull(bad))
            assertEquals(DeckSkin.FallbackCream, DeckSkinReader.parseOrFallback(bad))
        }
    }

    @Test
    fun contrastHelpersProduceAccessibleInks() {
        val cream = DeckSkin.FallbackCream
        assertTrue(DeckColorContrast.contrastRatio(cream.statusPrimaryInk, cream.colors.pageBg) >= 4.5)
        assertTrue(DeckColorContrast.contrastRatio(cream.statusMutedInk, cream.colors.pageBg) >= 4.5)
        assertTrue(DeckColorContrast.contrastRatio(cream.wordmarkInk, cream.colors.pageBg) >= 3.0)
        assertTrue(DeckColorContrast.contrastRatio(cream.keyInk, cream.colors.keyTop) >= 4.5)
        assertTrue(DeckColorContrast.contrastRatio(cream.panelLabelInk, cream.colors.panelBg) >= 4.5)
    }

    @Test
    fun parsesManifestAndRejectsInvalidManifest() {
        val valid = """
            {
              "version": 1,
              "themes": ["walkman_cream", "soundman_iii"],
              "sections": {
                "primaryGrid": ["walkman_cream"],
                "diskCdVinyl": [],
                "specialCassette": ["soundman_iii"]
              }
            }
        """.trimIndent()
        val parsed = DeckSkinReader.parseManifest(valid)
        assertNotNull(parsed)
        assertEquals(listOf("walkman_cream", "soundman_iii"), parsed.themes)
        assertNull(DeckSkinReader.parseManifest("{\"version\": 2, \"themes\": []}"))
        assertNull(DeckSkinReader.parseManifest("not json"))
    }
}
