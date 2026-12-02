// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.appearance

import kotlin.math.pow

/**
 * Hardware deck layouts ported from OpenDeck.
 *
 * Wire [wireName] matches OpenDeck's `DeckLayoutId.name` in `.deckskin.json` v1.
 */
enum class DeckLayoutId(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
    val defaultSignatureThemeId: String,
) {
    CLASSIC(
        wireName = "classic",
        displayName = "Classic Walkman",
        subtitle = "Speaker, cassette bay, vertical keys & VU",
        defaultSignatureThemeId = "walkman_cream",
    ),
    DECK_SHELL(
        wireName = "deckShell",
        displayName = "DeckShell",
        subtitle = "Minimal monospace terminal deck",
        defaultSignatureThemeId = "deckshell_bw",
    ),
    SOUND_MAN_III(
        wireName = "soundManIII",
        displayName = "SoundMan III",
        subtitle = "Sporty pocket cassette with dual meters",
        defaultSignatureThemeId = "soundman_iii",
    ),
    FLOPPY_DECK(
        wireName = "floppyDeck",
        displayName = "FloppyDeck",
        subtitle = "3.5\" diskette drive with CRT display",
        defaultSignatureThemeId = "floppy_deck",
    ),
    COMPACT_DECK(
        wireName = "compactDeck",
        displayName = "CompactDeck",
        subtitle = "Top-loading CD player & LED trackbar",
        defaultSignatureThemeId = "compact_deck",
    ),
    VINYL_DECK(
        wireName = "vinylDeck",
        displayName = "VinylDeck",
        subtitle = "Direct-drive turntable & tonearm",
        defaultSignatureThemeId = "vinyl_deck",
    ),
    REEL_DECK(
        wireName = "reelDeck",
        displayName = "ReelDeck",
        subtitle = "Open-reel 1/4\" studio tape machine",
        defaultSignatureThemeId = "reeldeck_studio",
    ),
    BOOM_BOX(
        wireName = "boomBox",
        displayName = "BoomBox",
        subtitle = "Twin-speaker portable ghettoblaster",
        defaultSignatureThemeId = "boombox_classic",
    ),
    HIFI_RACK(
        wireName = "hiFiRack",
        displayName = "HiFi Rack",
        subtitle = "Component stereo receiver & VFD",
        defaultSignatureThemeId = "hifirack_titanium",
    ),
    ;

    companion object {
        fun fromWireName(name: String?): DeckLayoutId? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.wireName == name }
        }
    }
}

/** Seven hardware families supported by OpenDeck `.deckskin.json` v1. */
enum class DeckFamilyId(val wireName: String) {
    WALKMAN("walkman"),
    MIXTAPE("mixtape"),
    FLOPPY("floppy"),
    COMPACT("compact"),
    DISCGO("discgo"),
    VINYL("vinyl"),
    SOUNDMAN("soundman"),
    ;

    companion object {
        fun fromWireName(name: String?): DeckFamilyId? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.wireName == name }
        }
    }
}

/** Label ornament style shown in the cassette/media window. */
enum class DeckLabelStyle(val wireName: String) {
    STRIPED_CLASSIC("stripedClassic"),
    CLEAN_STUDIO("cleanStudio"),
    HALFTONE_COVER("halftoneCover"),
    ;

    companion object {
        fun fromWireName(name: String?): DeckLabelStyle? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.wireName == name }
        }
    }
}

/** Key cap shaping across families. */
enum class DeckKeyStyle(val wireName: String) {
    BEVELED_WALKMAN("beveledWalkman"),
    FLAT_RECORDER("flatRecorder"),
    RETRO_STRIPE("retroStripe"),
    PILL_TRANSPORT("pillTransport"),
    ;

    companion object {
        fun fromWireName(name: String?): DeckKeyStyle? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.wireName == name }
        }
    }
}

/** Complete ARGB palette for a hardware deck skin (colors stored as 32-bit ARGB ints). */
data class DeckSkinColors(
    val pageBg: Int,
    val panelBg: Int,
    val bayBg: Int,
    val speakerBg: Int,
    val speakerDots: Int,
    val accent: Int,
    val accentDeep: Int,
    val keyTop: Int,
    val keyBottom: Int,
    val keyEdge: Int,
    val keyLit: Int,
    val keyLitEdge: Int,
    val shellBg: Int,
    val labelBg: Int,
    val labelStrip: Int,
    val labelStripe: Int,
    val caseSpine: Int,
    val paperBg: Int = DEFAULT_PAPER_BG,
    val paperRule: Int = DEFAULT_PAPER_RULE,
    val paperMargin: Int = DEFAULT_PAPER_MARGIN,
    val meterFaceTop: Int = DEFAULT_METER_FACE_TOP,
    val meterFaceBottom: Int = DEFAULT_METER_FACE_BOTTOM,
    val meterCasing: Int = DEFAULT_METER_CASING,
    val vuRed: Int = DEFAULT_VU_RED,
    val segActive: Int = DEFAULT_SEG_ACTIVE,
    val segBg: Int = DEFAULT_SEG_BG,
    val rulerBg: Int = DEFAULT_RULER_BG,
    val markerColor: Int = DEFAULT_MARKER_COLOR,
    val inkPrimary: Int = DEFAULT_INK_PRIMARY,
    val inkMuted: Int = DEFAULT_INK_MUTED,
) {
    companion object {
        const val DEFAULT_PAPER_BG: Int = 0xFFEFE6D2.toInt()
        const val DEFAULT_PAPER_RULE: Int = 0xFFC9D2D8.toInt()
        const val DEFAULT_PAPER_MARGIN: Int = 0xFFE3A69A.toInt()
        const val DEFAULT_METER_FACE_TOP: Int = 0xFFF3EAD3.toInt()
        const val DEFAULT_METER_FACE_BOTTOM: Int = 0xFFE7DEC4.toInt()
        const val DEFAULT_METER_CASING: Int = 0xFF1A1816.toInt()
        const val DEFAULT_VU_RED: Int = 0xFFB3261E.toInt()
        const val DEFAULT_SEG_ACTIVE: Int = 0xFF38F0D0.toInt()
        const val DEFAULT_SEG_BG: Int = 0xFF0D1514.toInt()
        const val DEFAULT_RULER_BG: Int = 0xFF1C1917.toInt()
        const val DEFAULT_MARKER_COLOR: Int = 0xFFE8532B.toInt()
        const val DEFAULT_INK_PRIMARY: Int = 0xFF1E1B18.toInt()
        const val DEFAULT_INK_MUTED: Int = 0xFF5A5248.toInt()
    }
}

/**
 * Immutable hardware theme & skin definition matching OpenDeck `.deckskin.json` v1.
 */
data class DeckSkin(
    val id: String,
    val name: String,
    val family: DeckFamilyId,
    val colors: DeckSkinColors,
    val cornerRadius: Float = DEFAULT_CORNER_RADIUS,
    val labelStyle: DeckLabelStyle = DeckLabelStyle.STRIPED_CLASSIC,
    val keyStyle: DeckKeyStyle = DeckKeyStyle.BEVELED_WALKMAN,
    val isCustom: Boolean = false,
    val preferredLayout: DeckLayoutId? = null,
) {
    val defaultLayout: DeckLayoutId
        get() = preferredLayout ?: when (family) {
            DeckFamilyId.WALKMAN, DeckFamilyId.MIXTAPE -> DeckLayoutId.CLASSIC
            DeckFamilyId.FLOPPY -> DeckLayoutId.FLOPPY_DECK
            DeckFamilyId.COMPACT, DeckFamilyId.DISCGO -> DeckLayoutId.COMPACT_DECK
            DeckFamilyId.VINYL -> DeckLayoutId.VINYL_DECK
            DeckFamilyId.SOUNDMAN -> DeckLayoutId.SOUND_MAN_III
        }

    val wordmarkInk: Int
        get() = DeckColorContrast.nudgeForContrast(colors.accent, colors.pageBg, 3.0)

    val accentIconInk: Int
        get() {
            val mid = DeckColorContrast.lerpArgb(colors.accent, colors.accentDeep, 0.5f)
            return if (DeckColorContrast.contrastRatio(LIGHT_INK, mid) >= 3.0) LIGHT_INK else DARK_INK
        }

    val accentPillInk: Int
        get() = if (DeckColorContrast.contrastRatio(LIGHT_INK, colors.accent) >= 3.0) LIGHT_INK else DARK_INK

    val accentPillTop: Int
        get() = DeckColorContrast.nudgeForContrast(colors.accent, accentPillInk, 4.5)

    val accentPillBottom: Int
        get() = DeckColorContrast.nudgeForContrast(colors.accentDeep, accentPillInk, 4.5)

    val keyInk: Int
        get() = DeckColorContrast.contrastInkFor(colors.keyTop)

    val keyLitInk: Int
        get() = if (DeckColorContrast.contrastRatio(LIGHT_INK, colors.keyLit) >= 3.0) LIGHT_INK else DARK_INK

    val keyLitSurface: Int
        get() = DeckColorContrast.nudgeForContrast(colors.keyLit, keyLitInk, 4.5)

    val statusPrimaryInk: Int
        get() = DeckColorContrast.nudgeForContrast(colors.inkPrimary, colors.pageBg, 4.5)

    val statusMutedInk: Int
        get() = DeckColorContrast.nudgeForContrast(colors.inkMuted, colors.pageBg, 4.5)

    val panelLabelInk: Int
        get() = DeckColorContrast.nudgeForContrast(colors.inkPrimary, colors.panelBg, 4.5)

    companion object {
        const val SCHEMA_VERSION: Int = 1
        const val DEFAULT_CORNER_RADIUS: Float = 15.0f
        const val MIN_CORNER_RADIUS: Float = 4.0f
        const val MAX_CORNER_RADIUS: Float = 28.0f
        const val MAX_ID_LENGTH: Int = 64
        const val MAX_NAME_LENGTH: Int = 40

        private const val DARK_INK: Int = 0xFF1A1715.toInt()
        private const val LIGHT_INK: Int = 0xFFFFFFFF.toInt()

        /** Hardcoded Classic Cream fallback used if asset loading fails or saved skin is missing. */
        val FallbackCream: DeckSkin = DeckSkin(
            id = "walkman_cream",
            name = "Cream",
            family = DeckFamilyId.WALKMAN,
            colors = DeckSkinColors(
                pageBg = 0xFFEDE3C9.toInt(),
                panelBg = 0xFFD9CFB2.toInt(),
                bayBg = 0xFFA89F89.toInt(),
                speakerBg = 0xFFDAD0B6.toInt(),
                speakerDots = 0xFF3B3631.toInt(),
                accent = 0xFFED5A23.toInt(),
                accentDeep = 0xFFCD5834.toInt(),
                keyTop = 0xFF45403B.toInt(),
                keyBottom = 0xFF2A2622.toInt(),
                keyEdge = 0xFF14110F.toInt(),
                keyLit = 0xFF2F9AA0.toInt(),
                keyLitEdge = 0xFF144E52.toInt(),
                shellBg = 0xFF201E1C.toInt(),
                labelBg = 0xFFF1E7D0.toInt(),
                labelStrip = 0xFF2F9AA0.toInt(),
                labelStripe = 0xFFF4B50D.toInt(),
                caseSpine = 0xFFE4603A.toInt(),
                paperBg = 0xFFEFE6D2.toInt(),
                paperRule = 0xFFC9D2D8.toInt(),
                paperMargin = 0xFFE3A69A.toInt(),
            ),
        )
    }
}

/**
 * User-selectable Now Playing layout: either [CLASSIC] (today's BitChord screen)
 * or one of OpenDeck's 9 hardware deck layouts.
 */
enum class PlayerAppearanceLayout(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
) {
    CLASSIC(
        wireName = "bitchord_classic",
        displayName = "OpenChord Classic",
        subtitle = "Dynamic album-art player (default)",
    ),
    CLASSIC_WALKMAN(
        wireName = DeckLayoutId.CLASSIC.wireName,
        displayName = DeckLayoutId.CLASSIC.displayName,
        subtitle = DeckLayoutId.CLASSIC.subtitle,
    ),
    DECK_SHELL(
        wireName = DeckLayoutId.DECK_SHELL.wireName,
        displayName = DeckLayoutId.DECK_SHELL.displayName,
        subtitle = DeckLayoutId.DECK_SHELL.subtitle,
    ),
    SOUND_MAN_III(
        wireName = DeckLayoutId.SOUND_MAN_III.wireName,
        displayName = DeckLayoutId.SOUND_MAN_III.displayName,
        subtitle = DeckLayoutId.SOUND_MAN_III.subtitle,
    ),
    FLOPPY_DECK(
        wireName = DeckLayoutId.FLOPPY_DECK.wireName,
        displayName = DeckLayoutId.FLOPPY_DECK.displayName,
        subtitle = DeckLayoutId.FLOPPY_DECK.subtitle,
    ),
    COMPACT_DECK(
        wireName = DeckLayoutId.COMPACT_DECK.wireName,
        displayName = DeckLayoutId.COMPACT_DECK.displayName,
        subtitle = DeckLayoutId.COMPACT_DECK.subtitle,
    ),
    VINYL_DECK(
        wireName = DeckLayoutId.VINYL_DECK.wireName,
        displayName = DeckLayoutId.VINYL_DECK.displayName,
        subtitle = DeckLayoutId.VINYL_DECK.subtitle,
    ),
    REEL_DECK(
        wireName = DeckLayoutId.REEL_DECK.wireName,
        displayName = DeckLayoutId.REEL_DECK.displayName,
        subtitle = DeckLayoutId.REEL_DECK.subtitle,
    ),
    BOOM_BOX(
        wireName = DeckLayoutId.BOOM_BOX.wireName,
        displayName = DeckLayoutId.BOOM_BOX.displayName,
        subtitle = DeckLayoutId.BOOM_BOX.subtitle,
    ),
    HIFI_RACK(
        wireName = DeckLayoutId.HIFI_RACK.wireName,
        displayName = DeckLayoutId.HIFI_RACK.displayName,
        subtitle = DeckLayoutId.HIFI_RACK.subtitle,
    ),
    TURNTABLE(
        wireName = "mochy_turntable",
        displayName = "Turntable",
        subtitle = "Spinning vinyl platter & interactive tonearm",
    ),
    POSTER(
        wireName = "mochy_poster",
        displayName = "Poster",
        subtitle = "Editorial type, circular art & radial visualizer",
    ),
    TIMELINE(
        wireName = "mochy_timeline",
        displayName = "Timeline",
        subtitle = "Oversized elapsed split timeline & lyrics strip",
    ),
    LYRICS_STAGE(
        wireName = "mochy_lyrics",
        displayName = "Lyrics Stage",
        subtitle = "Full-stage expressive word-by-word lyrics",
    ),
    BEDSIDE_CLOCK(
        wireName = "mochy_bedside_clock",
        displayName = "Bedside Clock",
        subtitle = "OLED nightstand clock & dimmable controls",
    ),
    BEDSIDE_TILES(
        wireName = "mochy_bedside_tiles",
        displayName = "Bedside Tiles",
        subtitle = "Two-pane nightstand tiles for art, lyrics & clock",
    ),
    IPOD_CLASSIC(
        wireName = "mochy_ipod",
        displayName = "iPod Classic",
        subtitle = "Interactive Click Wheel & classic LCD screen",
    ),
    ;

    val family: PlayerStyleFamily
        get() = when {
            this == CLASSIC -> PlayerStyleFamily.CLASSIC
            toDeckLayoutId() != null -> PlayerStyleFamily.HARDWARE_DECK
            else -> PlayerStyleFamily.MODERN
        }

    val isModernStyle: Boolean
        get() = family == PlayerStyleFamily.MODERN

    val isDeckLayout: Boolean
        get() = family == PlayerStyleFamily.HARDWARE_DECK

    fun toDeckLayoutId(): DeckLayoutId? = when (this) {
        CLASSIC -> null
        CLASSIC_WALKMAN -> DeckLayoutId.CLASSIC
        DECK_SHELL -> DeckLayoutId.DECK_SHELL
        SOUND_MAN_III -> DeckLayoutId.SOUND_MAN_III
        FLOPPY_DECK -> DeckLayoutId.FLOPPY_DECK
        COMPACT_DECK -> DeckLayoutId.COMPACT_DECK
        VINYL_DECK -> DeckLayoutId.VINYL_DECK
        REEL_DECK -> DeckLayoutId.REEL_DECK
        BOOM_BOX -> DeckLayoutId.BOOM_BOX
        HIFI_RACK -> DeckLayoutId.HIFI_RACK
        TURNTABLE, POSTER, TIMELINE, LYRICS_STAGE, BEDSIDE_CLOCK, BEDSIDE_TILES, IPOD_CLASSIC -> null
    }

    companion object {
        val modernEntries: List<PlayerAppearanceLayout>
            get() = entries.filter { it.isModernStyle }

        val deckEntries: List<PlayerAppearanceLayout>
            get() = entries.filter { it.isDeckLayout }

        fun fromWireName(raw: String?): PlayerAppearanceLayout {
            if (raw.isNullOrBlank()) return CLASSIC
            if (raw == "openchord_classic") return CLASSIC
            return entries.firstOrNull { it.wireName == raw }
                ?: entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: CLASSIC
        }

        fun fromDeckLayoutId(layoutId: DeckLayoutId?): PlayerAppearanceLayout = when (layoutId) {
            null -> CLASSIC
            DeckLayoutId.CLASSIC -> CLASSIC_WALKMAN
            DeckLayoutId.DECK_SHELL -> DECK_SHELL
            DeckLayoutId.SOUND_MAN_III -> SOUND_MAN_III
            DeckLayoutId.FLOPPY_DECK -> FLOPPY_DECK
            DeckLayoutId.COMPACT_DECK -> COMPACT_DECK
            DeckLayoutId.VINYL_DECK -> VINYL_DECK
            DeckLayoutId.REEL_DECK -> REEL_DECK
            DeckLayoutId.BOOM_BOX -> BOOM_BOX
            DeckLayoutId.HIFI_RACK -> HIFI_RACK
        }
    }
}

/** Accent color mode for the Now Playing appearance. */
enum class DeckColorMode(val wireName: String) {
    /** Keeps BitChord's dynamic album-art palette colors. */
    ALBUM_ART("album_art"),

    /** Uses the selected OpenDeck theme's own built-in accent colors. */
    THEME("theme"),

    /** Applies a user-picked accent color over the selected deck theme. */
    CUSTOM("custom"),
    ;

    companion object {
        fun fromWireName(raw: String?): DeckColorMode {
            if (raw.isNullOrBlank()) return ALBUM_ART
            return entries.firstOrNull { it.wireName == raw } ?: ALBUM_ART
        }
    }
}

/** Combined persisted appearance selection for the Now Playing screen. */
data class PlayerAppearanceState(
    val layout: PlayerAppearanceLayout = PlayerAppearanceLayout.CLASSIC,
    val themeId: String = DeckSkin.FallbackCream.id,
    val colorMode: DeckColorMode = DeckColorMode.ALBUM_ART,
    val customAccentArgb: Int? = null,
)

/**
 * Returns a copy of this [DeckSkin] tinted with [accentArgb] across hardware accents
 * (accent, lit key, cassette spine, and marker) while deriving deep shadow shades.
 */
fun DeckSkin.withAccentOverride(accentArgb: Int): DeckSkin {
    val opaqueAccent = accentArgb or (0xFF shl 24)
    val deep = DeckColorContrast.lerpArgb(opaqueAccent, 0xFF000000.toInt(), 0.24f)
    val litEdge = DeckColorContrast.lerpArgb(opaqueAccent, 0xFF000000.toInt(), 0.42f)
    return copy(
        colors = colors.copy(
            accent = opaqueAccent,
            accentDeep = deep,
            keyLit = opaqueAccent,
            keyLitEdge = litEdge,
            caseSpine = opaqueAccent,
            markerColor = opaqueAccent,
            labelStrip = opaqueAccent,
        ),
    )
}

/**
 * Resolves the effective [DeckSkin] from saved [appearance], loaded [catalogThemes],
 * user-imported [customSkins], and optional [albumArtAccentArgb], always falling back safely.
 */
fun resolveActiveDeckSkin(
    appearance: PlayerAppearanceState,
    catalogThemes: List<DeckSkin>,
    customSkins: List<DeckSkin> = emptyList(),
    albumArtAccentArgb: Int? = null,
): DeckSkin {
    val base = customSkins.firstOrNull { it.id == appearance.themeId }
        ?: catalogThemes.firstOrNull { it.id == appearance.themeId }
        ?: catalogThemes.firstOrNull()
        ?: DeckSkin.FallbackCream

    return when (appearance.colorMode) {
        DeckColorMode.THEME -> base
        DeckColorMode.ALBUM_ART -> albumArtAccentArgb?.let { base.withAccentOverride(it) } ?: base
        DeckColorMode.CUSTOM -> appearance.customAccentArgb?.let { base.withAccentOverride(it) } ?: base
    }
}

/** Manifest describing the bundled OpenDeck themes and section order. */
data class DeckSkinManifest(
    val version: Int,
    val themes: List<String>,
    val primaryGrid: List<String>,
    val diskCdVinyl: List<String>,
    val specialCassette: List<String>,
)

/** WCAG 2.1 luminance & contrast helpers matching OpenDeck's `DeckTheme`. */
object DeckColorContrast {
    private const val DARK_INK: Int = 0xFF1A1715.toInt()
    private const val LIGHT_INK: Int = 0xFFFFFFFF.toInt()

    fun relativeLuminance(argb: Int): Double {
        fun linear(channel: Int): Double {
            val srgb = (channel and 0xFF) / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(argb ushr 16) +
            0.7152 * linear(argb ushr 8) +
            0.0722 * linear(argb)
    }

    fun contrastRatio(foreground: Int, background: Int): Double {
        val bg = background or (0xFF shl 24)
        val alpha = (foreground ushr 24) and 0xFF
        val fg = if (alpha < 255) alphaBlend(foreground, bg) else foreground
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    fun contrastInkFor(
        background: Int,
        dark: Int = DARK_INK,
        light: Int = LIGHT_INK,
    ): Int = if (contrastRatio(dark, background) >= contrastRatio(light, background)) dark else light

    fun nudgeForContrast(
        foreground: Int,
        background: Int,
        minRatio: Double,
    ): Int {
        if (contrastRatio(foreground, background) >= minRatio) return foreground
        val target = contrastInkFor(background)
        var lo = 0f
        var hi = 1f
        repeat(12) {
            val mid = (lo + hi) * 0.5f
            val candidate = lerpArgb(foreground, target, mid)
            if (contrastRatio(candidate, background) >= minRatio) {
                hi = mid
            } else {
                lo = mid
            }
        }
        return lerpArgb(foreground, target, hi)
    }

    fun lerpArgb(a: Int, b: Int, t: Float): Int {
        val clamped = t.coerceIn(0f, 1f)
        val aA = (a ushr 24) and 0xFF
        val aR = (a ushr 16) and 0xFF
        val aG = (a ushr 8) and 0xFF
        val aB = a and 0xFF

        val bA = (b ushr 24) and 0xFF
        val bR = (b ushr 16) and 0xFF
        val bG = (b ushr 8) and 0xFF
        val bB = b and 0xFF

        val outA = (aA + (bA - aA) * clamped).toInt().coerceIn(0, 255)
        val outR = (aR + (bR - aR) * clamped).toInt().coerceIn(0, 255)
        val outG = (aG + (bG - aG) * clamped).toInt().coerceIn(0, 255)
        val outB = (aB + (bB - aB) * clamped).toInt().coerceIn(0, 255)
        return (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    private fun alphaBlend(fg: Int, bg: Int): Int {
        val fgA = ((fg ushr 24) and 0xFF) / 255.0
        val invA = 1.0 - fgA
        val r = (((fg ushr 16) and 0xFF) * fgA + ((bg ushr 16) and 0xFF) * invA).toInt().coerceIn(0, 255)
        val g = (((fg ushr 8) and 0xFF) * fgA + ((bg ushr 8) and 0xFF) * invA).toInt().coerceIn(0, 255)
        val b = ((fg and 0xFF) * fgA + (bg and 0xFF) * invA).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
