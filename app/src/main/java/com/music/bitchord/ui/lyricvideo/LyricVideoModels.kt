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
    val songDurationMs: Long = 0L,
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

    /** End timestamp of the selected clip on the song's timeline (never stuck at 4s). */
    val clipEndMs: Long
        get() {
            val lastIdx = selectedIndices.filter { it in allLines.indices }.maxOrNull() ?: return 0L
            val last = allLines[lastIdx]
            val start = clipStartMs
            val estimatedLineMs = estimateLineDurationMs(last.text)
            val wordEnd = last.words.lastOrNull()?.endMs?.takeIf { it > last.timeMs }
            val sungEnd = last.sungUntilMs?.takeIf { it > last.timeMs }
            val nextStart = allLines.getOrNull(lastIdx + 1)?.timeMs?.takeIf { it > last.timeMs }
            val songCap = songDurationMs.takeIf { it > start + 1_500L }

            val rawEnd = when {
                wordEnd != null -> wordEnd
                sungEnd != null -> sungEnd
                nextStart != null -> nextStart
                else -> last.timeMs + estimatedLineMs
            }
            val capped = if (songCap != null) minOf(rawEnd, songCap) else rawEnd
            return maxOf(start + 1_500L, capped)
        }

    /** Total duration of the exported short clip, scaling dynamically with selected lyrics & song length. */
    val clipDurationMs: Long
        get() = (clipEndMs - clipStartMs).coerceAtLeast(1_500L)
}

/** Realistic duration heuristic for a single lyric line when timestamps are absent. */
internal fun estimateLineDurationMs(text: String): Long {
    val len = text.trim().length
    return (1_600L + len * 70L).coerceIn(2_400L, 6_500L)
}

/**
 * Normalizes raw [lines] for Lyric Video Studio:
 * - Drops blank lines.
 * - For unsynced lyrics (all lines share the same timestamp, e.g. `0L`), distributes proportional
 *   chronological timestamps across [songDurationMs] (or a natural per-line sum when unknown).
 * - For synced lyrics, preserves exact `timeMs` and word timings while populating missing
 *   `sungUntilMs` from the next strictly-later line (or an estimated duration for the final line).
 */
fun normalizeLyricLinesForVideo(
    lines: List<LyricLine>,
    songDurationMs: Long,
): List<LyricLine> {
    val cleaned = lines.filter { it.text.isNotBlank() }
    if (cleaned.isEmpty()) return emptyList()

    val isUnsynced = cleaned.size > 1 && cleaned.map { it.timeMs }.distinct().size <= 1
    if (isUnsynced) {
        val weights = cleaned.map { it.text.trim().length.coerceAtLeast(4).toLong() + 8L }
        val totalWeight = weights.sum().coerceAtLeast(1L)
        val totalMs = if (songDurationMs > cleaned.size * 1_500L) {
            // Trim brief intro/outro padding while keeping full proportional span.
            (songDurationMs * 0.90).toLong().coerceAtLeast(cleaned.size * 1_500L)
        } else {
            cleaned.sumOf { estimateLineDurationMs(it.text) }
        }
        val leadInMs = if (songDurationMs > totalMs) (songDurationMs - totalMs) / 3L else 0L
        var cursor = leadInMs
        return cleaned.mapIndexed { idx, line ->
            val span = if (idx == cleaned.lastIndex) {
                (leadInMs + totalMs - cursor).coerceAtLeast(1_500L)
            } else {
                ((totalMs * weights[idx]) / totalWeight).coerceAtLeast(1_500L)
            }
            val start = cursor
            cursor += span
            line.copy(timeMs = start, sungUntilMs = start + span)
        }
    }

    val sorted = cleaned.sortedBy { it.timeMs }
    return sorted.mapIndexed { idx, line ->
        val existingWordEnd = line.words.lastOrNull()?.endMs?.takeIf { it > line.timeMs }
        val existingSungEnd = line.sungUntilMs?.takeIf { it > line.timeMs }
        if (existingWordEnd != null || existingSungEnd != null) {
            line
        } else {
            val nextStart = sorted.getOrNull(idx + 1)?.timeMs?.takeIf { it > line.timeMs }
            val fallbackEnd = line.timeMs + estimateLineDurationMs(line.text)
            val chosenEnd = when {
                nextStart != null -> nextStart
                songDurationMs > line.timeMs -> minOf(fallbackEnd, songDurationMs)
                else -> fallbackEnd
            }
            line.copy(sungUntilMs = maxOf(line.timeMs + 1_200L, chosenEnd))
        }
    }
}

/** Formats milliseconds as `M:SS`. */
fun formatMmSs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}
