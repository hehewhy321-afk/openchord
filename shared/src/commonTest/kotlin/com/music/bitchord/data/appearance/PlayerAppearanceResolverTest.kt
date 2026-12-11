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

    @Test
    fun modernPlayerStylesRoundTripAndClassifyCorrectly() {
        val modern = PlayerAppearanceLayout.modernEntries
        assertEquals(7, modern.size)
        for (style in modern) {
            assertNull(style.toDeckLayoutId())
            assertEquals(PlayerStyleFamily.MODERN, style.family)
            assertEquals(style, PlayerAppearanceLayout.fromWireName(style.wireName))
        }
        assertEquals(PlayerStyleFamily.CLASSIC, PlayerAppearanceLayout.CLASSIC.family)
        assertEquals(PlayerStyleFamily.HARDWARE_DECK, PlayerAppearanceLayout.CLASSIC_WALKMAN.family)
    }

    @Test
    fun customizationEnumsAndClampsFallbackSafely() {
        assertEquals(HomeStyle.LISTEN_NOW, HomeStyle.fromWireName("unknown"))
        assertEquals(PlaylistStyle.CLASSIC, PlaylistStyle.fromWireName("unknown"))
        assertEquals(BlurQuality.HIGH, BlurQuality.fromWireName("unknown"))
        assertEquals(LyricsMotionStyle.MOTION, LyricsMotionStyle.fromWireName("unknown"))
        assertEquals(SongSwipeAction.QUEUE, SongSwipeAction.fromWireName("unknown"))
        assertEquals(IpodTheme.SILVER, IpodTheme.fromWireName("unknown"))
        assertEquals(BedsideClockFace.BIG, BedsideClockFace.fromWireName("unknown"))
        assertEquals(BedsideNightTint.ORANGE, BedsideNightTint.fromWireName("unknown"))

        for (style in HomeStyle.entries) assertEquals(style, HomeStyle.fromWireName(style.wireName))
        for (style in PlaylistStyle.entries) assertEquals(style, PlaylistStyle.fromWireName(style.wireName))
        for (style in LyricsMotionStyle.entries) assertEquals(style, LyricsMotionStyle.fromWireName(style.wireName))

        assertEquals(0f, CustomizationDefaults.clampCoverCornerRadius(-10f))
        assertEquals(32f, CustomizationDefaults.clampCoverCornerRadius(99f))
        assertEquals(CustomizationDefaults.COVER_CORNER_RADIUS_DP, CustomizationDefaults.clampCoverCornerRadius(Float.NaN))
        assertEquals(8f, CustomizationDefaults.clampBlurStrength(1f))
        assertEquals(50f, CustomizationDefaults.clampBlurStrength(100f))
        assertEquals(0.4f, CustomizationDefaults.clampAnimationSpeed(0f))
        assertEquals(2.0f, CustomizationDefaults.clampAnimationSpeed(5f))
    }

    @Test
    fun playerSliderStyleRoundTripsAllEightEntriesAndFallsBackToClassic() {
        assertEquals(8, PlayerSliderStyle.entries.size)
        assertEquals(
            setOf(
                PlayerSliderStyle.CLASSIC,
                PlayerSliderStyle.WAVY,
                PlayerSliderStyle.EQUALIZER_BARS,
                PlayerSliderStyle.NEON_GLOW,
                PlayerSliderStyle.SEGMENTED_PILLS,
                PlayerSliderStyle.DOT_MATRIX,
                PlayerSliderStyle.DUAL_RIBBON,
                PlayerSliderStyle.STEPPED_VU,
            ),
            PlayerSliderStyle.entries.toSet(),
        )
        assertEquals(8, PlayerSliderStyle.entries.map { it.wireName }.toSet().size)
        assertEquals(PlayerSliderStyle.CLASSIC, PlayerSliderStyle.fromWireName(null))
        assertEquals(PlayerSliderStyle.CLASSIC, PlayerSliderStyle.fromWireName(""))
        assertEquals(PlayerSliderStyle.CLASSIC, PlayerSliderStyle.fromWireName("does_not_exist"))

        for (style in PlayerSliderStyle.entries) {
            kotlin.test.assertTrue(style.displayName.isNotBlank())
            kotlin.test.assertTrue(style.subtitle.isNotBlank())
            assertEquals(style, PlayerSliderStyle.fromWireName(style.wireName))
            assertEquals(style, PlayerSliderStyle.fromWireName(style.wireName.uppercase()))
            assertEquals(style, PlayerSliderStyle.fromWireName(style.name))
        }
    }
}
