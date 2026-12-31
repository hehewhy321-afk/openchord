// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.appearance

/**
 * High-level grouping for player visual appearances shown in Appearance / Customize UI.
 * Attribution: Modern player style concepts inspired by Mochy-Music (GPLv3).
 */
enum class PlayerStyleFamily(val label: String) {
    CLASSIC("Classic"),
    MODERN("Modern Players"),
    HARDWARE_DECK("Hardware Decks"),
}

/**
 * Home feed top-section presentation styles inspired by Mochy-Music.
 * [LISTEN_NOW] is OpenChord's default start layout.
 */
enum class HomeStyle(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
) {
    LISTEN_NOW(
        wireName = "listen_now",
        displayName = "Listen Now",
        subtitle = "OpenChord quick picks grid and personalized shelves",
    ),
    MOCHY_HERO(
        wireName = "mochy_hero",
        displayName = "Hero Showcase",
        subtitle = "Featured spotlight card with quick-play cover art",
    ),
    HOP_IN(
        wireName = "hop_in",
        displayName = "Hop In",
        subtitle = "Two-column quick-launch cards at the top of Home",
    ),
    SPEED_DIAL(
        wireName = "speed_dial",
        displayName = "Speed Dial",
        subtitle = "3-row horizontal cover grid at the top of Home",
    );

    companion object {
        fun fromWireName(raw: String?): HomeStyle =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: LISTEN_NOW
    }
}

/**
 * Album / playlist detail header layouts inspired by Mochy-Music.
 * [CLASSIC] keeps OpenChord's original square-sleeve or full-bleed detail header.
 */
enum class PlaylistStyle(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
) {
    CLASSIC(
        wireName = "classic",
        displayName = "Classic",
        subtitle = "Framed square sleeve or full-bleed banner (default)",
    ),
    FLOW(
        wireName = "flow",
        displayName = "Flow",
        subtitle = "Immersive dissolved artwork header fused into the palette",
    ),
    MINIMAL(
        wireName = "minimal",
        displayName = "Minimal",
        subtitle = "Compact round capsule header with crisp dark canvas",
    );

    companion object {
        fun fromWireName(raw: String?): PlaylistStyle =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: CLASSIC
    }
}

/**
 * Creative progress bar / seek scrubber styles across Now Playing and Desktop player bars.
 */
enum class PlayerSliderStyle(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
) {
    CLASSIC(
        wireName = "classic",
        displayName = "Classic",
        subtitle = "Crisp modern pill bar with subtle thumb",
    ),
    WAVY(
        wireName = "wavy",
        displayName = "Wavy",
        subtitle = "Animated sine-wave ribbon that flattens when paused",
    ),
    EQUALIZER_BARS(
        wireName = "equalizer_bars",
        displayName = "Equalizer",
        subtitle = "Rhythmic spectrum bar scrubber across the track",
    ),
    NEON_GLOW(
        wireName = "neon_glow",
        displayName = "Neon Glow",
        subtitle = "Luminous neon progress beam with glowing orb thumb",
    ),
    SEGMENTED_PILLS(
        wireName = "segmented_pills",
        displayName = "Segmented",
        subtitle = "Rounded pill-dash segments with active playhead pop",
    ),
    DOT_MATRIX(
        wireName = "dot_matrix",
        displayName = "Dot Matrix",
        subtitle = "Retro-modern LED dot matrix track with pulsing playhead",
    ),
    DUAL_RIBBON(
        wireName = "dual_ribbon",
        displayName = "Dual Ribbon",
        subtitle = "Dual-tone liquid gradient ribbon with vertical needle",
    ),
    STEPPED_VU(
        wireName = "stepped_vu",
        displayName = "Stepped VU",
        subtitle = "Tactile audio-deck VU meter blocks with diamond thumb",
    );

    companion object {
        fun fromWireName(raw: String?): PlayerSliderStyle =
            entries.firstOrNull {
                it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: CLASSIC
    }
}

/** Sampling quality for RenderEffect / Haze glass & backdrop blurs. */
enum class BlurQuality(
    val wireName: String,
    val displayName: String,
    val inputScale: Float,
) {
    HIGH(wireName = "high", displayName = "High", inputScale = 0.45f),
    LOW(wireName = "low", displayName = "Low (Fast)", inputScale = 0.22f);

    companion object {
        fun fromWireName(raw: String?): BlurQuality =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: HIGH
    }
}

/**
 * Active-line synced lyrics animation styles inspired by Mochy-Music.
 */
enum class LyricsMotionStyle(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
    val risesWords: Boolean,
    val usesGlow: Boolean,
) {
    MOTION(
        wireName = "motion",
        displayName = "Style 1 (Motion)",
        subtitle = "Words lift as they're sung with soft optical bloom",
        risesWords = true,
        usesGlow = true,
    ),
    LEGACY(
        wireName = "legacy",
        displayName = "Style 2 (Wave)",
        subtitle = "Classic smooth wave sweep & glow",
        risesWords = false,
        usesGlow = true,
    ),
    BORING(
        wireName = "boring",
        displayName = "Boring",
        subtitle = "Crisp word lift without optical glow",
        risesWords = true,
        usesGlow = false,
    ),
    PLAIN(
        wireName = "plain",
        displayName = "Plain",
        subtitle = "Clean karaoke highlight sweep without glow",
        risesWords = false,
        usesGlow = false,
    );

    companion object {
        fun fromWireName(raw: String?): LyricsMotionStyle =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: MOTION
    }
}

/**
 * Expressive word-level and line-level animation presets for synced lyrics.
 * Complements [LyricsMotionStyle] without altering its existing variants.
 */
enum class LyricsWordAnimation(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
) {
    DEFAULT(
        wireName = "default",
        displayName = "Default",
        subtitle = "Standard OpenChord word sweep and lift",
    ),
    SPRING_BUMP(
        wireName = "spring_bump",
        displayName = "Spring Bump",
        subtitle = "Bouncy spring pop scale on active word and line",
    ),
    KINETIC_WAVE(
        wireName = "kinetic_wave",
        displayName = "Kinetic Wave",
        subtitle = "Sinusoidal staggered word lift and scale ripple",
    ),
    KARAOKE_POP(
        wireName = "karaoke_pop",
        displayName = "Karaoke Pop",
        subtitle = "Punchy crisp sweep with snappy active word pop",
    ),
    GLASS_FLOAT(
        wireName = "glass_float",
        displayName = "Glass Float",
        subtitle = "Ethereal blur-to-crisp scale reveal",
    );

    companion object {
        fun fromWireName(raw: String?): LyricsWordAnimation =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: DEFAULT
    }
}

/**
 * Configurable swipe action on song rows.
 */
enum class SongSwipeAction(
    val wireName: String,
    val displayName: String,
) {
    QUEUE(wireName = "queue", displayName = "Add to queue"),
    PLAY_NEXT(wireName = "play_next", displayName = "Play next"),
    LIKE(wireName = "like", displayName = "Like / Save"),
    DOWNLOAD(wireName = "download", displayName = "Download"),
    OFF(wireName = "off", displayName = "Off");

    companion object {
        fun fromWireName(raw: String?, fallback: SongSwipeAction = QUEUE): SongSwipeAction =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: fallback
    }
}

/** Metallic/matte hardware finishes for the iPod Classic player style. */
enum class IpodTheme(
    val wireName: String,
    val displayName: String,
    val bodyColor: Long,
    val bezelColor: Long,
    val isDarkBody: Boolean,
) {
    SILVER("silver", "Silver", 0xFFD9DCE0, 0xFFE5E8EC, false),
    BLACK("black", "Space Black", 0xFF1F2024, 0xFF111214, true),
    U2("u2", "U2 Special", 0xFF18181A, 0xFF101012, true),
    TRUE_DARK("true_dark", "True OLED Dark", 0xFF0A0A0B, 0xFF050506, true);

    companion object {
        fun fromWireName(raw: String?): IpodTheme =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: SILVER
    }
}

/** Click wheel colorways for the iPod Classic player style. */
enum class IpodWheelColor(
    val wireName: String,
    val displayName: String,
) {
    THEME("theme", "Match Body"),
    WHITE("white", "Classic White"),
    BLACK("black", "Charcoal"),
    RED("red", "Crimson Red");

    companion object {
        fun fromWireName(raw: String?): IpodWheelColor =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: THEME
    }
}

/** Clock face styles for the Bedside nightstand player style. */
enum class BedsideClockFace(
    val wireName: String,
    val displayName: String,
) {
    BIG("big", "Big Digits"),
    STACKED("stacked", "Stacked"),
    ANALOG("analog", "Analog Dial"),
    COVER("cover", "Cover Backdrop");

    companion object {
        fun fromWireName(raw: String?): BedsideClockFace =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: BIG
    }
}

/** Night-vision tint modes for Bedside player styles. */
enum class BedsideNightTint(
    val wireName: String,
    val displayName: String,
) {
    OFF("off", "Crisp White"),
    ORANGE("orange", "Warm Amber"),
    COVER("cover", "Album Tint");

    companion object {
        fun fromWireName(raw: String?): BedsideNightTint =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: ORANGE
    }
}

/** Real-time FFT-driven audio visualizer styles for player, Lock Screen, and Desktop. */
enum class AudioVisualizerStyle(
    val wireName: String,
    val displayName: String,
    val subtitle: String,
) {
    OFF(
        wireName = "off",
        displayName = "Off",
        subtitle = "Disable live audio visualizer",
    ),
    SPECTRUM_BARS(
        wireName = "spectrum_bars",
        displayName = "Spectrum Bars",
        subtitle = "28-band live FFT bars with peak-hold caps",
    ),
    LIQUID_WAVEFORM(
        wireName = "liquid_waveform",
        displayName = "Liquid Waveform",
        subtitle = "Smooth FFT-reactive fluid Bezier wave",
    ),
    CIRCULAR_VINYL(
        wireName = "circular_vinyl",
        displayName = "Circular Vinyl Pulse",
        subtitle = "Radial frequency ring pulsing around album art",
    ),
    RETRO_LED_VU(
        wireName = "retro_led_vu",
        displayName = "Retro LED VU Meter",
        subtitle = "Classic Winamp & cassette green-amber-red LED meters",
    );

    companion object {
        fun fromWireName(raw: String?): AudioVisualizerStyle =
            entries.firstOrNull {
                it.wireName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: SPECTRUM_BARS
    }
}

object CustomizationDefaults {
    const val COVER_CORNER_RADIUS_DP = 12f
    const val MIN_COVER_CORNER_RADIUS_DP = 0f
    const val MAX_COVER_CORNER_RADIUS_DP = 32f

    const val BLUR_STRENGTH_DP = 25f
    const val MIN_BLUR_STRENGTH_DP = 8f
    const val MAX_BLUR_STRENGTH_DP = 50f

    const val ANIMATION_SPEED = 1.0f
    const val MIN_ANIMATION_SPEED = 0.4f
    const val MAX_ANIMATION_SPEED = 2.0f

    const val LYRICS_TEXT_SCALE = 1.0f
    const val MIN_LYRICS_TEXT_SCALE = 0.75f
    const val MAX_LYRICS_TEXT_SCALE = 1.45f

    const val LYRICS_LINE_SPACING_SCALE = 1.0f
    const val MIN_LYRICS_LINE_SPACING_SCALE = 0.75f
    const val MAX_LYRICS_LINE_SPACING_SCALE = 1.5f

    fun clampCoverCornerRadius(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(MIN_COVER_CORNER_RADIUS_DP, MAX_COVER_CORNER_RADIUS_DP)
            ?: COVER_CORNER_RADIUS_DP

    fun clampBlurStrength(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(MIN_BLUR_STRENGTH_DP, MAX_BLUR_STRENGTH_DP)
            ?: BLUR_STRENGTH_DP

    fun clampAnimationSpeed(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(MIN_ANIMATION_SPEED, MAX_ANIMATION_SPEED)
            ?: ANIMATION_SPEED

    fun clampLyricsTextScale(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(MIN_LYRICS_TEXT_SCALE, MAX_LYRICS_TEXT_SCALE)
            ?: LYRICS_TEXT_SCALE

    fun clampLyricsLineSpacingScale(value: Float): Float =
        value.takeIf { it.isFinite() }?.coerceIn(MIN_LYRICS_LINE_SPACING_SCALE, MAX_LYRICS_LINE_SPACING_SCALE)
            ?: LYRICS_LINE_SPACING_SCALE
}
