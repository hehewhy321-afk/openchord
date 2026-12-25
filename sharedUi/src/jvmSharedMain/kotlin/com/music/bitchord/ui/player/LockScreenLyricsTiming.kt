package com.music.bitchord.ui.player

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord

private val WORD_TOKEN_REGEX = Regex("""\S+""")
private const val FALLBACK_LINE_SPAN_MS = 4_000L
private const val MIN_LINE_SPAN_MS = 500L
private const val MAX_LINE_SPAN_MS = 6_500L
private const val MIN_WORD_SPAN_MS = 40L
private const val NEXT_LINE_FILL_RATIO = 0.90

/**
 * Ensures synced lyrics shown on the Lock Screen always support word-by-word
 * progressive highlight sweeps.
 *
 * Lines that already carry true syllable/word timings from providers (Apple
 * TTML, BetterLyrics, LyricsPlus, KuGou, etc.) are preserved untouched. Lines
 * from line-synced sources (e.g. LRCLIB) receive smooth proportional word
 * timestamps spanning each line's vocal window so every word lights up as the
 * singer progresses through the line.
 */
fun List<LyricLine>.withWordTimingsForLockScreen(durationMs: Long = 0L): List<LyricLine> {
    if (isEmpty() || all { it.timeMs <= 0L }) return this
    return mapIndexed { index, line ->
        if (line.isGap || line.words.isNotEmpty() || line.timeMs < 0L) {
            return@mapIndexed line
        }
        val tokens = WORD_TOKEN_REGEX.findAll(line.text).map { it.value }.toList()
        if (tokens.isEmpty()) return@mapIndexed line

        val nextStart = asSequence()
            .drop(index + 1)
            .firstOrNull { it.timeMs > line.timeMs }
            ?.timeMs
        val rawEnd = line.sungUntilMs?.takeIf { it > line.timeMs }
            ?: nextStart?.let { line.timeMs + ((it - line.timeMs) * NEXT_LINE_FILL_RATIO).toLong() }
            ?: durationMs.takeIf { it > line.timeMs }
            ?: (line.timeMs + FALLBACK_LINE_SPAN_MS)
        val spanMs = (rawEnd - line.timeMs).coerceIn(MIN_LINE_SPAN_MS, MAX_LINE_SPAN_MS)

        val weights = tokens.map { (it.length + 1).toLong() }
        val totalWeight = weights.sum().coerceAtLeast(1L)
        var cursor = line.timeMs
        var accumulatedWeight = 0L
        val targetEnd = line.timeMs + spanMs
        val syntheticWords = tokens.mapIndexed { tokenIndex, token ->
            accumulatedWeight += weights[tokenIndex]
            val proportionalEnd = if (tokenIndex == tokens.lastIndex) {
                targetEnd
            } else {
                line.timeMs + (spanMs * accumulatedWeight) / totalWeight
            }
            val start = cursor
            val end = maxOf(
                minOf(start + MIN_WORD_SPAN_MS, targetEnd),
                minOf(proportionalEnd, targetEnd),
            )
            cursor = end
            LyricWord(
                startMs = start,
                endMs = maxOf(start + 1L, end),
                text = token,
            )
        }
        line.copy(
            words = syntheticWords,
            sungUntilMs = line.sungUntilMs ?: targetEnd,
        )
    }
}
