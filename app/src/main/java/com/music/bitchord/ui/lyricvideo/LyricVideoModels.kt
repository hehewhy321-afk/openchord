// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.lyricvideo

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricMotionStyle
import com.music.bitchord.data.model.Song

/** Aspect ratios matching Image 5's `1:1 | 4:5 | 9:16 | 16:9` selector. */
enum class LyricVideoAspect(val label: String, val width720: Int, val height720: Int, val width1080: Int, val height1080: Int) {
    SQUARE("1:1", 720, 720, 1080, 1080),
    PORTRAIT("4:5", 720, 900, 1080, 1350),
    STORY("9:16", 720, 1280, 1080, 1920),
    LANDSCAPE("16:9", 1280, 720, 1920, 1080),
    ;

    val aspect: Float get() = width720.toFloat() / height720.toFloat()
}

/** Visual card layout inside the lyric video frame. */
enum class LyricVideoCardStyle(val label: String) {
    FROSTED_GLASS("Frosted"),
    MINIMAL_FLOATING("Minimal"),
    CLASSIC_SLEEVE("Sleeve"),
    FULL_BLEED("Full"),
    CODE_EDITOR("Code"),
    EDITORIAL("Editorial"),
}

/** Backdrop treatment behind the lyric video card. */
enum class LyricVideoBackdrop(val label: String) {
    ARTWORK_MESH("Mesh"),
    BLURRED_COVER("Blur"),
    DARK_GLASS("Dark"),
    PURE_OLED("OLED"),
    CUSTOM_PHOTO("Photo"),
}

/** The 5-tab floating bottom dock in Lyric Video Studio (matching Image 5). */
enum class LyricVideoTab(val label: String) {
    LYRICS("Lyrics"),
    CARDS("Cards"),
    BACKDROP("Backdrop"),
    EFFECTS("Effects"),
    EXPORT("Export"),
}

/** Complete editable state driving both live 60fps preview and MP4 export. */
data class LyricVideoState(
    val song: Song,
    val allLines: List<LyricLine>,
    val selectedIndices: Set<Int>,
    val aspect: LyricVideoAspect = LyricVideoAspect.STORY,
    val cardStyle: LyricVideoCardStyle = LyricVideoCardStyle.FROSTED_GLASS,
    val backdrop: LyricVideoBackdrop = LyricVideoBackdrop.ARTWORK_MESH,
    val motionStyle: LyricMotionStyle = LyricMotionStyle.KaraokeSweep,
    val lyricsOffsetMs: Int = 0,
    val motionStrength: Float = 1.0f,
    val textGlow: Float = 0.45f,
    val backdropBlur: Float = 0.50f,
    val backdropDim: Float = 0.30f,
    val vignette: Float = 0.32f,
    val filmGrain: Float = 0.08f,
    val showHeaderPill: Boolean = true,
    val showWatermark: Boolean = true,
    val centeredText: Boolean = true,
    val export1080p: Boolean = true,
    val export60fps: Boolean = false,
) {
    /** Selected lines in chronological order. */
    val pickedLines: List<LyricLine>
        get() = allLines.filterIndexed { index, _ -> index in selectedIndices }

    /** Start timestamp of the selected clip on the song's timeline. */
    val clipStartMs: Long
        get() = pickedLines.firstOrNull()?.timeMs ?: 0L

    /** End timestamp of the selected clip on the song's timeline. */
    val clipEndMs: Long
        get() {
            val last = pickedLines.lastOrNull() ?: return 0L
            val nextIdx = (selectedIndices.maxOrNull() ?: 0) + 1
            val naturalEnd = last.words.lastOrNull()?.endMs
                ?: last.sungUntilMs
                ?: allLines.getOrNull(nextIdx)?.timeMs
                ?: (last.timeMs + 4_000L)
            return maxOf(clipStartMs + 1_500L, naturalEnd)
        }

    /** Total duration of the exported short clip. */
    val clipDurationMs: Long
        get() = (clipEndMs - clipStartMs).coerceAtLeast(1_500L)
}

/** Formats milliseconds as `M:SS`. */
fun formatMmSs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}
