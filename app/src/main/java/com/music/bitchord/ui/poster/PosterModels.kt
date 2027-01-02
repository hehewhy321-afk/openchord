// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.poster

import com.music.bitchord.data.model.Song

/** Aspect ratio presets for Poster Studio export and live preview. */
enum class PosterRatio(val label: String, val widthPx: Int, val heightPx: Int) {
    SQUARE("1:1", 1080, 1080),
    PORTRAIT("4:5", 1080, 1350),
    STORY("9:16", 1080, 1920),
    WIDE("16:9", 1920, 1080),
    ;

    val aspect: Float get() = widthPx.toFloat() / heightPx.toFloat()
}

/** Visual card treatments for songs placed on the poster. */
enum class PosterCardStyle(val label: String) {
    FROSTED_GLASS("Frosted"),
    APPLE_MINIMAL("Minimal"),
    VINYL_SLEEVE("Vinyl"),
    POLAROID("Polaroid"),
    NEON_EDGE("Neon"),
    COMPACT_PILL("Pill"),
}

/** Backdrop treatments behind the floating song cards. */
enum class PosterBackdropStyle(val label: String) {
    ALBUM_MESH("Mesh"),
    ALBUM_BLUR("Blur"),
    CUSTOM_PHOTO("Photo"),
    DARK_GLASS("Dark"),
    PURE_OLED("OLED"),
    SUNSET_AURORA("Aurora"),
}

/** One-tap layout presets for 1–5 songs. */
enum class PosterArrangement(val label: String) {
    HERO("Hero"),
    FANNED_STACK("Fan"),
    DIAGONAL_CASCADE("Cascade"),
    COLLAGE_GRID("Grid"),
    FLOATING_DUO("Duo"),
}

/** Bottom dock tabs in Poster Studio. */
enum class PosterTab(val label: String) {
    BACKDROP("Backdrop"),
    CARDS("Cards"),
    STYLE("Style"),
    EFFECTS("Effects"),
    EXPORT("Export"),
}

/** Normalized per-card transform relative to canvas center. */
data class PosterCardTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
)

/** Full editable design state for Poster Studio. */
data class PosterDesign(
    val ratio: PosterRatio = PosterRatio.STORY,
    val cardStyle: PosterCardStyle = PosterCardStyle.FROSTED_GLASS,
    val backdropStyle: PosterBackdropStyle = PosterBackdropStyle.ALBUM_MESH,
    val arrangement: PosterArrangement = PosterArrangement.HERO,
    val cornerRadiusFraction: Float = 0.08f,
    val glassOpacity: Float = 0.24f,
    val backdropBlur: Float = 0.45f,
    val backdropDim: Float = 0.28f,
    val vignette: Float = 0.35f,
    val filmGrain: Float = 0.12f,
    val glowIntensity: Float = 0.40f,
    val showWatermark: Boolean = true,
    val showArtist: Boolean = true,
    val showSubtitle: Boolean = true,
    val headerText: String = "",
)

/** Computes balanced card transforms for [arrangement] and [count] songs (1..5). */
fun presetTransforms(
    arrangement: PosterArrangement,
    songs: List<Song>,
): Map<String, PosterCardTransform> {
    val count = songs.size.coerceAtMost(5)
    if (count == 0) return emptyMap()
    return buildMap {
        songs.take(count).forEachIndexed { index, song ->
            val t = when (arrangement) {
                PosterArrangement.HERO -> {
                    val spread = if (count == 1) 0f else (index - (count - 1) / 2f)
                    PosterCardTransform(
                        offsetX = spread * 0.14f,
                        offsetY = if (index == 0) -0.02f else 0.06f * index,
                        scale = if (index == 0) 1.0f else (0.86f - index * 0.05f).coerceAtLeast(0.65f),
                        rotationDeg = if (count == 1) 0f else spread * 6f,
                    )
                }
                PosterArrangement.FANNED_STACK -> {
                    val mid = (count - 1) / 2f
                    val delta = index - mid
                    PosterCardTransform(
                        offsetX = delta * 0.13f,
                        offsetY = kotlin.math.abs(delta) * 0.04f,
                        scale = (1.0f - kotlin.math.abs(delta) * 0.08f).coerceAtLeast(0.72f),
                        rotationDeg = delta * 9f,
                    )
                }
                PosterArrangement.DIAGONAL_CASCADE -> {
                    val mid = (count - 1) / 2f
                    val delta = index - mid
                    PosterCardTransform(
                        offsetX = delta * 0.12f,
                        offsetY = delta * 0.13f,
                        scale = 0.88f,
                        rotationDeg = -5f + index * 3f,
                    )
                }
                PosterArrangement.COLLAGE_GRID -> when (count) {
                    1 -> PosterCardTransform(0f, 0f, 1.0f, 0f)
                    2 -> PosterCardTransform(if (index == 0) -0.18f else 0.18f, if (index == 0) -0.08f else 0.08f, 0.78f, if (index == 0) -3f else 3f)
                    3 -> when (index) {
                        0 -> PosterCardTransform(0f, -0.17f, 0.78f, -2f)
                        1 -> PosterCardTransform(-0.20f, 0.14f, 0.70f, -4f)
                        else -> PosterCardTransform(0.20f, 0.14f, 0.70f, 4f)
                    }
                    else -> {
                        val col = if (index % 2 == 0) -0.20f else 0.20f
                        val row = if (index < 2) -0.15f else 0.15f
                        PosterCardTransform(col, row, 0.68f, if (index % 2 == 0) -2.5f else 2.5f)
                    }
                }
                PosterArrangement.FLOATING_DUO -> {
                    val top = index % 2 == 0
                    PosterCardTransform(
                        offsetX = if (top) -0.08f else 0.10f,
                        offsetY = (index - (count - 1) / 2f) * 0.16f,
                        scale = if (index == 0) 0.94f else 0.80f,
                        rotationDeg = if (top) -3f else 3.5f,
                    )
                }
            }
            put(song.videoId, t)
        }
    }
}
