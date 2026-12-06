// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.ui.graphics.ColorUtils
import kotlin.math.max
import kotlin.math.min
import kotlinx.serialization.Serializable

/**
 * Cross-platform preferences driving the Mochy-style Floating Lyrics pill overlay
 * on both Android (`SYSTEM_ALERT_WINDOW`) and Desktop (always-on-top transparent window).
 */
@Serializable
data class FloatingLyricsPreferences(
    val enabled: Boolean = false,
    val autoShowOnMinimize: Boolean = true,
    val locked: Boolean = false,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val opacity: Float = DEFAULT_OPACITY,
    val widthScale: Float = DEFAULT_WIDTH_SCALE,
    val cornerDp: Int = DEFAULT_CORNER_DP,
    val showThumbnail: Boolean = true,
    val showControls: Boolean = true,
) {
    /** Returns a copy with all numeric bounds clamped to valid ranges (handling non-finite floats safely). */
    fun clamped(): FloatingLyricsPreferences = copy(
        fontSizeSp = clampFontSizeSp(fontSizeSp),
        opacity = clampOpacity(opacity),
        widthScale = clampWidthScale(widthScale),
        cornerDp = clampCornerDp(cornerDp),
    )

    companion object {
        const val MIN_FONT_SIZE_SP = 11f
        const val MAX_FONT_SIZE_SP = 20f
        const val DEFAULT_FONT_SIZE_SP = 15f

        const val MIN_OPACITY = 0.45f
        const val MAX_OPACITY = 1f
        const val DEFAULT_OPACITY = 0.95f

        const val MIN_WIDTH_SCALE = 0.8f
        const val MAX_WIDTH_SCALE = 1.35f
        const val DEFAULT_WIDTH_SCALE = 1f

        const val MIN_CORNER_DP = 0
        const val MAX_CORNER_DP = 36
        const val DEFAULT_CORNER_DP = 18

        fun clampFontSizeSp(value: Float): Float =
            value.takeIf { it.isFinite() }?.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP) ?: DEFAULT_FONT_SIZE_SP

        fun clampOpacity(value: Float): Float =
            value.takeIf { it.isFinite() }?.coerceIn(MIN_OPACITY, MAX_OPACITY) ?: DEFAULT_OPACITY

        fun clampWidthScale(value: Float): Float =
            value.takeIf { it.isFinite() }?.coerceIn(MIN_WIDTH_SCALE, MAX_WIDTH_SCALE) ?: DEFAULT_WIDTH_SCALE

        fun clampCornerDp(value: Int): Int = value.coerceIn(MIN_CORNER_DP, MAX_CORNER_DP)
    }
}

/**
 * Pure-Kotlin visibility gate shared by Android's `FloatingLyricsOverlayController`
 * and Desktop's `FloatingLyricsWindow`.
 */
fun shouldShowFloatingLyrics(
    enabled: Boolean,
    autoShowOnMinimize: Boolean,
    isAppMinimizedOrBackgrounded: Boolean,
    hasSong: Boolean,
    dismissed: Boolean = false,
    canDrawOverlay: Boolean = true,
    screenOn: Boolean = true,
): Boolean =
    enabled &&
        hasSong &&
        !dismissed &&
        canDrawOverlay &&
        screenOn &&
        (!autoShowOnMinimize || isAppMinimizedOrBackgrounded)

/** Minimum silence/instrumental stretch before showing the 3-dot interlude indicator. */
internal const val FLOATING_INTERLUDE_GAP_MS = 4_000L
internal const val FLOATING_INTERLUDE_DOTS = 3
private const val FLOATING_OUTRO_HOLD_MS = 1_500L

@Immutable
data class FloatingLyricsDisplayState(
    val primaryText: String,
    val secondaryText: String?,
    val activeLine: LyricLine? = null,
    val revealedChars: Float = 0f,
    val lineProgress: Float = 0f,
    val dotsLit: Int = -1,
    val isInfoFallback: Boolean = false,
    val alignment: LyricAlignment = LyricAlignment.Start,
    val activeLineIndex: Int = -1,
)

/**
 * Resolves the active lyric line, word/sweep reveal, secondary reading/translation or upcoming
 * line, and interlude dots for the given [positionMs] and [offsetMs].
 */
fun resolveFloatingLyricsDisplay(
    lines: List<LyricLine>?,
    positionMs: Long,
    offsetMs: Int,
    songTitle: String,
    songArtist: String,
    secondaryLines: List<LyricLine>? = null,
): FloatingLyricsDisplayState {
    val safeTitle = songTitle.ifBlank { "OpenChord" }
    val safeArtist = songArtist.ifBlank { "" }
    val nonGapIndices = lines?.indices?.filter { lines[it].text.isNotBlank() }.orEmpty()
    val hasSyncedLines = lines != null && nonGapIndices.isNotEmpty() &&
        (nonGapIndices.any { lines[it].timeMs > 0L } || nonGapIndices.size == 1)

    if (!hasSyncedLines || lines == null) {
        return FloatingLyricsDisplayState(
            primaryText = safeTitle,
            secondaryText = safeArtist.takeIf { it.isNotBlank() },
            isInfoFallback = true,
        )
    }

    val pos = adjustedLyricsPosition(positionMs, offsetMs)
    val firstIdx = nonGapIndices.first()
    val firstLine = lines[firstIdx]

    // Intro interlude before the first sung line.
    if (pos < firstLine.timeMs) {
        if (firstLine.timeMs >= FLOATING_INTERLUDE_GAP_MS) {
            val span = firstLine.timeMs.coerceAtLeast(1L)
            val dots = ((pos * FLOATING_INTERLUDE_DOTS) / span).toInt() + 1
            return FloatingLyricsDisplayState(
                primaryText = "",
                secondaryText = firstLine.text,
                dotsLit = dots.coerceIn(1, FLOATING_INTERLUDE_DOTS),
                alignment = firstLine.alignment,
                activeLineIndex = -1,
            )
        }
        return FloatingLyricsDisplayState(
            primaryText = safeTitle,
            secondaryText = firstLine.text,
            isInfoFallback = true,
            activeLineIndex = -1,
        )
    }

    // Last non-gap line whose start timestamp has passed.
    var activePosInList = 0
    for (i in nonGapIndices.indices) {
        if (lines[nonGapIndices[i]].timeMs <= pos) {
            activePosInList = i
        } else {
            break
        }
    }
    val activeIdx = nonGapIndices[activePosInList]
    val activeLine = lines[activeIdx]
    val nextIdx = nonGapIndices.getOrNull(activePosInList + 1)
    val nextLine = nextIdx?.let { lines[it] }

    // Interlude dots between sung lines when the current line has a known end and a long gap follows.
    if (nextLine != null && activeLine.hasKnownEnd) {
        val gapStart = activeLine.endMs
        val gapSpan = nextLine.timeMs - gapStart
        if (gapSpan >= FLOATING_INTERLUDE_GAP_MS && pos > gapStart && pos < nextLine.timeMs) {
            val dots = (((pos - gapStart) * FLOATING_INTERLUDE_DOTS) / gapSpan.coerceAtLeast(1L)).toInt() + 1
            return FloatingLyricsDisplayState(
                primaryText = "",
                secondaryText = nextLine.text,
                dotsLit = dots.coerceIn(1, FLOATING_INTERLUDE_DOTS),
                alignment = nextLine.alignment,
                activeLineIndex = activeIdx,
            )
        }
    }

    // Outro hold after the last line finishes (when its end is known).
    if (nextLine == null && activeLine.hasKnownEnd && pos > activeLine.endMs + FLOATING_OUTRO_HOLD_MS) {
        return FloatingLyricsDisplayState(
            primaryText = safeTitle,
            secondaryText = safeArtist.takeIf { it.isNotBlank() },
            isInfoFallback = true,
            activeLineIndex = activeIdx,
        )
    }

    val revealed = activeLine.revealedChars(pos)
    val lineLen = activeLine.text.length
    val lineEnd = when {
        activeLine.hasKnownEnd -> activeLine.endMs
        nextLine != null -> nextLine.timeMs
        else -> activeLine.timeMs + 4_000L
    }
    val progress = when {
        lineLen <= 0 -> 0f
        activeLine.isWordSynced -> (revealed / lineLen.toFloat()).coerceIn(0f, 1f)
        else -> ((pos - activeLine.timeMs).toFloat() / (lineEnd - activeLine.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    }

    val companion = secondaryLines?.getOrNull(activeIdx)?.text?.takeIf { it.isNotBlank() && it != activeLine.text }
        ?: activeLine.background?.text?.takeIf { it.isNotBlank() }
        ?: nextLine?.text?.takeIf { it.isNotBlank() }

    return FloatingLyricsDisplayState(
        primaryText = activeLine.text,
        secondaryText = companion,
        activeLine = activeLine,
        revealedChars = revealed,
        lineProgress = progress,
        dotsLit = -1,
        isInfoFallback = false,
        alignment = activeLine.alignment,
        activeLineIndex = activeIdx,
    )
}

/**
 * Bubble fill + high-contrast ink derived from an optional album cover accent, matching
 * Mochy-Music's `PillColors.from(accent)` with a >= 4.5:1 WCAG contrast guarantee.
 */
@Immutable
data class FloatingPillColors(
    val bubble: Color,
    val ink: Color,
    val waiting: Color,
    val soft: Color,
) {
    companion object {
        private val DarkInk = Color(0xFF0D0D0E)
        private val LightInk = Color.White
        private const val MIN_CONTRAST = 4.5
        private const val WAITING_ALPHA = 0.44f
        private const val SOFT_ALPHA = 0.64f

        val Default = FloatingPillColors(
            bubble = Color(0xFFE8EEF1),
            ink = DarkInk,
            waiting = DarkInk.copy(alpha = WAITING_ALPHA),
            soft = DarkInk.copy(alpha = SOFT_ALPHA),
        )

        fun from(accent: Color?): FloatingPillColors {
            if (accent == null) return Default
            var r = (accent.red * 255f).toInt().coerceIn(0, 255)
            var g = (accent.green * 255f).toInt().coerceIn(0, 255)
            var b = (accent.blue * 255f).toInt().coerceIn(0, 255)
            var fillArgb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

            val darkContrast = contrastRatio(DarkInk.toArgb(), fillArgb)
            val lightContrast = contrastRatio(LightInk.toArgb(), fillArgb)
            val useDarkInk = darkContrast >= lightContrast
            val ink = if (useDarkInk) DarkInk else LightInk
            val inkArgb = ink.toArgb()
            val targetR = if (useDarkInk) 255 else 0
            val targetG = if (useDarkInk) 255 else 0
            val targetB = if (useDarkInk) 255 else 0

            var steps = 0
            while (contrastRatio(inkArgb, fillArgb) < MIN_CONTRAST && steps < 12) {
                r = (r + (targetR - r) * 0.1f).toInt().coerceIn(0, 255)
                g = (g + (targetG - g) * 0.1f).toInt().coerceIn(0, 255)
                b = (b + (targetB - b) * 0.1f).toInt().coerceIn(0, 255)
                fillArgb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                steps++
            }
            val bubble = Color(fillArgb)
            return FloatingPillColors(
                bubble = bubble,
                ink = ink,
                waiting = ink.copy(alpha = WAITING_ALPHA),
                soft = ink.copy(alpha = SOFT_ALPHA),
            )
        }

        internal fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
            val l1 = ColorUtils.calculateLuminance(fgArgb)
            val l2 = ColorUtils.calculateLuminance(bgArgb)
            return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
        }
    }
}
