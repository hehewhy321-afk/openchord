// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.appearance

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerAppearanceResolverTest {

    @Test
    fun layoutWireNamesRoundTripAndFallbackToClassic() {
        assertEquals(PlayerAppearanceLayout.CLASSIC, PlayerAppearanceLayout.fromWireName(null))
        assertEquals(PlayerAppearanceLayout.CLASSIC, PlayerAppearanceLayout.fromWireName(""))
        assertEquals(PlayerAppearanceLayout.CLASSIC, PlayerAppearanceLayout.fromWireName("nonexistent"))
        assertNull(PlayerAppearanceLayout.CLASSIC.toDeckLayoutId())

        for (layout in DeckLayoutId.entries) {
            val appearanceLayout = PlayerAppearanceLayout.fromDeckLayoutId(layout)
            assertEquals(layout, appearanceLayout.toDeckLayoutId())
            assertEquals(appearanceLayout, PlayerAppearanceLayout.fromWireName(appearanceLayout.wireName))
        }
    }

    @Test
    fun colorModeWireNamesRoundTripAndFallbackToAlbumArt() {
        assertEquals(DeckColorMode.ALBUM_ART, DeckColorMode.fromWireName(null))
        assertEquals(DeckColorMode.ALBUM_ART, DeckColorMode.fromWireName("bogus"))
        for (mode in DeckColorMode.entries) {
            assertEquals(mode, DeckColorMode.fromWireName(mode.wireName))
        }
    }

    @Test
    fun resolvesThemeAndFallsBackSafelyWhenMissing() {
        val custom = DeckSkin.FallbackCream.copy(id = "my_custom", name = "My Custom", isCustom = true)
        val resolvedMissing = resolveActiveDeckSkin(
            appearance = PlayerAppearanceState(
                layout = PlayerAppearanceLayout.CLASSIC_WALKMAN,
                themeId = "does_not_exist",
                colorMode = DeckColorMode.THEME,
            ),
            catalogThemes = emptyList(),
            customSkins = emptyList(),
        )
        assertEquals(DeckSkin.FallbackCream, resolvedMissing)

        val resolvedCustom = resolveActiveDeckSkin(
            appearance = PlayerAppearanceState(
                layout = PlayerAppearanceLayout.CLASSIC_WALKMAN,
                themeId = "my_custom",
                colorMode = DeckColorMode.THEME,
            ),
            catalogThemes = listOf(DeckSkin.FallbackCream),
            customSkins = listOf(custom),
        )
        assertEquals("my_custom", resolvedCustom.id)
    }

    @Test
    fun appliesAccentForAlbumArtAndCustomModesOnly() {
        val accentBlue = 0xFF1E88E5.toInt()
        val albumArtResolved = resolveActiveDeckSkin(
            appearance = PlayerAppearanceState(
                layout = PlayerAppearanceLayout.CLASSIC_WALKMAN,
                themeId = "walkman_cream",
                colorMode = DeckColorMode.ALBUM_ART,
                customAccentArgb = 0xFFFF00FF.toInt(),
            ),
            catalogThemes = listOf(DeckSkin.FallbackCream),
            albumArtAccentArgb = accentBlue,
        )
        assertEquals(accentBlue, albumArtResolved.colors.accent)
        assertEquals(accentBlue, albumArtResolved.colors.keyLit)

        val customResolved = resolveActiveDeckSkin(
            appearance = PlayerAppearanceState(
                layout = PlayerAppearanceLayout.CLASSIC_WALKMAN,
                themeId = "walkman_cream",
                colorMode = DeckColorMode.CUSTOM,
                customAccentArgb = 0xFF00AA55.toInt(),
            ),
            catalogThemes = listOf(DeckSkin.FallbackCream),
            albumArtAccentArgb = accentBlue,
        )
        assertEquals(0xFF00AA55.toInt(), customResolved.colors.accent)

        val themeModeResolved = resolveActiveDeckSkin(
            appearance = PlayerAppearanceState(
                layout = PlayerAppearanceLayout.CLASSIC_WALKMAN,
                themeId = "walkman_cream",
                colorMode = DeckColorMode.THEME,
                customAccentArgb = 0xFF00AA55.toInt(),
            ),
            catalogThemes = listOf(DeckSkin.FallbackCream),
            albumArtAccentArgb = accentBlue,
        )
        assertEquals(DeckSkin.FallbackCream.colors.accent, themeModeResolved.colors.accent)
    }
}
