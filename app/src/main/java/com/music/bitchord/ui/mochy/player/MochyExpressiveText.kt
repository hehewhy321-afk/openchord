// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import android.graphics.Shader
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.text.TextDirectionHeuristicsCompat
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.mochy.LivePosition
import com.music.bitchord.ui.mochy.MochyBlurCache
import com.music.bitchord.ui.mochy.MochyInterludeDots
import com.music.bitchord.ui.mochy.MochyLyricsAlignment
import com.music.bitchord.ui.mochy.mochyFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Bidi
import java.text.BreakIterator
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal fun posterType(size: TextUnit, weight: FontWeight = FontWeight.Bold, fontFamily: FontFamily = FontFamily.SansSerif) = TextStyle(
    fontFamily = fontFamily,
    fontSize = size,
    lineHeight = size * 0.96f,
    fontWeight = weight,
    letterSpacing = (-0.035).em,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    textMotion = TextMotion.Animated,
)

internal fun isRtlText(text: CharSequence): Boolean =
    TextDirectionHeuristicsCompat.FIRSTSTRONG_LTR.isRtl(text, 0, text.length)

internal fun wordScales(words: List<String>): FloatArray {
    val emphasised = words.withIndex()
        .filter { it.value.length >= 3 }
        .minByOrNull { it.value.length }?.index ?: -1
    return FloatArray(words.size) { i ->
        val length = words[i].length
        when {
            i == emphasised && words.size > 1 -> 1.55f
            length >= 11 -> 0.74f
            length >= 9 -> 0.86f
            else -> 1f
        }
    }
}

private data class TitleFitKey(
    val text: String,
    val baseSize: TextUnit,
    val maxWidth: Int,
    val maxHeight: Int,
    val density: Float,
    val fontScale: Float,
)

private val TitleFits = LruCache<TitleFitKey, TextUnit>(48)

private fun titleWordStyle(size: TextUnit, scale: Float, fontFamily: FontFamily) =
    posterType(size * scale, if (scale > 1f) FontWeight.Black else FontWeight.Bold, fontFamily)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExpressiveTitle(
    text: String,
    baseSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val words = remember(text) { text.split(' ').filter { it.isNotBlank() } }
    val scales = remember(words) { wordScales(words) }
    val rtl = remember(text) { isRtlText(text) }
    val density = LocalDensity.current
    val fontFamily = mochyFontFamily()
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val enter = remember(text) { Animatable(0f) }
    LaunchedEffect(text) {
        enter.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 220f))
    }
    BoxWithConstraints(modifier = modifier) {
        val maxWidth = constraints.maxWidth
        val maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val fitKey = TitleFitKey(text, baseSize, maxWidth, maxHeight, density.density, density.fontScale)
        val fitted = remember(fitKey) {
            TitleFits[fitKey] ?: fitTitle(measurer, words, scales, text.length, baseSize, maxWidth, maxHeight, density, fontFamily)
                .also { TitleFits.put(fitKey, it) }
        }
        val gap = (fitted.value * 0.24f).dp
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            FlowRow(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap * 0.15f),
            ) {
                words.forEachIndexed { index, word ->
                    Text(
                        text = word,
                        style = titleWordStyle(fitted, scales[index], fontFamily),
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer {
                            val delay = index * 0.09f
                            val p = ((enter.value - delay) / (1f - delay).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
                            translationY = (1f - p) * 30.dp.toPx()
                            alpha = p
                        },
                    )
                }
            }
        }
    }
}

private fun fitTitle(
    measurer: TextMeasurer,
    words: List<String>,
    scales: FloatArray,
    length: Int,
    baseSize: TextUnit,
    maxWidth: Int,
    maxHeight: Int,
    density: Density,
    fontFamily: FontFamily,
): TextUnit {
    var size = baseSize * sqrt((14f / length.coerceAtLeast(1)).coerceIn(0.52f, 1f))
    repeat(8) {
        if (titleFits(measurer, words, scales, size, maxWidth, maxHeight, density, fontFamily)) return size
        size *= 0.9f
    }
    return size
}

private fun titleFits(
    measurer: TextMeasurer,
    words: List<String>,
    scales: FloatArray,
    size: TextUnit,
    maxWidth: Int,
    maxHeight: Int,
    density: Density,
    fontFamily: FontFamily,
): Boolean {
    val spacing = with(density) { (size.value * 0.24f).dp.toPx() }
    var rowWidth = 0f
    var rowHeight = 0f
    var total = 0f
    words.forEachIndexed { i, word ->
        val layout = measurer.measure(word, titleWordStyle(size, scales[i], fontFamily), maxLines = 1, softWrap = false, constraints = Constraints())
        val w = layout.size.width.toFloat()
        if (w > maxWidth) return false
        if (rowWidth > 0f && rowWidth + spacing + w > maxWidth) {
            total += rowHeight
            rowWidth = 0f
            rowHeight = 0f
        }
        rowWidth += (if (rowWidth > 0f) spacing else 0f) + w
        rowHeight = max(rowHeight, layout.size.height.toFloat())
    }
    return total + rowHeight <= maxHeight
}

private class TimedWord(val text: String, val startMs: Long, val endMs: Long) {
    val sungLength: Float = text.sumOf { ch ->
        if (ch.code >= 0x3000) 2.2 else 1.0
    }.toFloat().coerceAtLeast(1f)
}

private fun timedWords(entry: LyricLine, nextStartMs: Long?): List<TimedWord> {
    val synced = entry.words.filter { it.text.isNotBlank() }
    if (synced.isNotEmpty()) {
        return synced.map { TimedWord(it.text.trim(), it.startMs, it.endMs.coerceAtLeast(it.startMs + 80L)) }
    }
    val words = entry.text.split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    val lineEnd = (entry.sungUntilMs ?: nextStartMs ?: (entry.timeMs + 4_000L)).coerceAtLeast(entry.timeMs + 600L)
    val singing = ((lineEnd - entry.timeMs) * 0.86f).coerceAtMost(words.size * 900f)
    val weights = words.map { it.length + 1.5f }
    val total = weights.sum()
    var cursor = entry.timeMs.toFloat()
    return words.mapIndexed { i, word ->
        val length = singing * weights[i] / total
        TimedWord(word, cursor.toLong(), (cursor + length).toLong()).also { cursor += length }
    }
}

private const val MinInterludeGapMs = 4_000L
private const val EnterLeadMs = 420L
private const val EnterMs = 560f
private const val EnterStaggerMs = 65f
private const val ExitMs = 460f
private const val ExitStaggerMs = 40f
private const val RiseShare = 0.55f
private const val RiseLeadChars = 0.8f
private const val RiseSpanChars = 3.2f
private const val GapExitDelayMs = 450L
private const val ActiveFadeMs = 450f
private const val GlowAlpha = 0.6f
private const val GlowSoftness = 0.13f
private const val GlowTrailChars = 2.5f
private const val GlowRest = 0.3f
private const val GlowRes = 0.5f
private const val GlowCutoff = 0.04f
private const val BlurShownPx = 0.5f

private enum class LineSide { LEFT, CENTER, RIGHT }

private fun sideOf(entry: LyricLine, duet: Boolean, rtl: Boolean): LineSide {
    val answering = duet && entry.alignment == LyricAlignment.End
    return if (answering != rtl) LineSide.RIGHT else LineSide.LEFT
}

private fun readsRightToLeft(lines: List<LyricLine>): Boolean =
    lines.count { isRtlText(it.text) } * 2 > lines.size

private class WordCell(
    val word: TimedWord,
    val letters: Array<TextLayoutResult>,
    val letterX: FloatArray,
    val width: Float,
    val height: Float,
    val baseline: Float,
    val rest: Float,
    val sizePx: Float,
    val row: Int,
    val charStart: Int,
    val bleed: Float,
    val rtl: Boolean,
) {
    val lift = FloatArray(letters.size)
    val zoom = FloatArray(letters.size)
    val glow = FloatArray(letters.size)
}

private enum class WordStage { Waiting, Live, Done }

private fun splitsIntoLetters(s: String): Boolean {
    for (ch in s) {
        if (ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\u08A0'..'\u08FF' ||
            ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
        ) return false
    }
    return !isRtlText(s)
}

private fun letterBounds(word: String, graphemes: BreakIterator): IntArray {
    if (word.isEmpty() || !splitsIntoLetters(word)) return intArrayOf(0, word.length)
    graphemes.setText(word)
    val bounds = ArrayList<Int>(word.length + 1)
    var at = graphemes.first()
    while (at != BreakIterator.DONE) {
        bounds += at
        at = graphemes.next()
    }
    return bounds.toIntArray()
}

private fun visualOrder(words: List<TimedWord>, rows: IntArray): IntArray {
    val order = IntArray(words.size) { it }
    val joined = words.joinToString(" ") { it.text }
    if (!Bidi.requiresBidi(joined.toCharArray(), 0, joined.length)) return order
    val bidi = Bidi(joined, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
    val levels = ByteArray(words.size)
    var offset = 0
    words.forEachIndexed { i, w ->
        levels[i] = bidi.getLevelAt(offset).toByte()
        offset += w.text.length + 1
    }
    val boxed = Array<Any>(words.size) { it }
    var start = 0
    while (start < words.size) {
        var end = start
        while (end < words.size && rows[end] == rows[start]) end++
        Bidi.reorderVisually(levels, start, boxed, start, end - start)
        start = end
    }
    return IntArray(words.size) { boxed[it] as Int }
}

private class LineCells(
    val words: List<WordCell>,
    val spacePx: Float,
    val maxWidth: Float,
    val side: LineSide,
    val visual: IntArray = IntArray(words.size) { it },
) {
    val chars = words.sumOf { it.letters.size }
    val x = FloatArray(words.size)
    val y = FloatArray(words.size)
    val scale = FloatArray(words.size)
    var totalHeight = 0f
        private set
    private var frameT = Long.MIN_VALUE

    private val liveFrom = LongArray(words.size)
    private val liveUntil = LongArray(words.size)

    init {
        var settled = Long.MIN_VALUE
        words.forEachIndexed { i, cell ->
            val w = cell.word
            settled = max(settled, max(w.startMs, w.endMs))
            liveFrom[i] = w.startMs
            liveUntil[i] = maxOf(settled, w.endMs + ActiveFadeMs.toLong(), w.startMs + growSpanOf(w).toLong()) + 1L
        }
    }

    fun stageAt(index: Int, t: Long): WordStage = when {
        t < liveFrom[index] -> WordStage.Waiting
        t >= liveUntil[index] -> WordStage.Done
        else -> WordStage.Live
    }

    fun drawTimeOf(index: Int, stage: WordStage, t: Long): Long = when (stage) {
        WordStage.Waiting -> liveFrom[index] - 1L
        WordStage.Done -> liveUntil[index]
        WordStage.Live -> t
    }

    fun frameAt(t: Long) {
        if (t == frameT) return
        frameT = t
        var i = 0
        var rowTop = 0f
        var bottom = 0f
        while (i < words.size) {
            val row = words[i].row
            var j = i
            var baseline = 0f
            var height = 0f
            var rowWidth = 0f
            while (j < words.size && words[j].row == row) {
                val w = words[j]
                val s = if (w.rest >= 1f) 1f else w.rest + (1f - w.rest) * grow(w.word, t)
                scale[j] = s
                baseline = max(baseline, w.baseline * s)
                height = max(height, w.height * s)
                rowWidth += w.width * s + (if (j > i) spacePx else 0f)
                j++
            }
            var cx = when (side) {
                LineSide.LEFT -> 0f
                LineSide.CENTER -> (maxWidth - rowWidth) / 2f
                LineSide.RIGHT -> maxWidth - rowWidth
            }
            for (p in i until j) {
                val k = visual[p]
                val w = words[k]
                x[k] = cx
                y[k] = rowTop + baseline - w.baseline * scale[k]
                cx += w.width * scale[k] + spacePx
            }
            bottom = rowTop + height
            rowTop += height * 0.98f
            i = j
        }
        totalHeight = bottom
    }

    fun headAt(t: Long): Float {
        for (w in words) {
            val n = w.letters.size
            if (t < w.word.startMs) return w.charStart.toFloat()
            if (t < w.word.endMs) {
                val span = (w.word.endMs - w.word.startMs).coerceAtLeast(1L)
                return w.charStart + n * ((t - w.word.startMs).toFloat() / span)
            }
        }
        return chars.toFloat()
    }
}

private fun grow(word: TimedWord, t: Long): Float = smootherstep((t - word.startMs) / growSpanOf(word))
private fun growSpanOf(word: TimedWord): Float = max(520f, (word.endMs - word.startMs) * 0.75f)

private fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun smootherstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

private fun easeOutCubic(x: Float): Float {
    val u = 1f - x.coerceIn(0f, 1f)
    return 1f - u * u * u
}

private fun measureLine(
    measurer: TextMeasurer,
    entry: LyricLine,
    nextStartMs: Long?,
    maxWidth: Float,
    maxHeight: Float,
    basePx: Float,
    density: Density,
    color: Color,
    side: LineSide,
    fontFamily: FontFamily,
): LineCells {
    val words = timedWords(entry, nextStartMs)
    if (words.isEmpty()) return LineCells(emptyList(), 0f, maxWidth, side)
    val lineHeightBudget = maxHeight * 0.94f
    val scales = wordScales(words.map { it.text })
    fun style(i: Int, base: Float) = posterType(with(density) { (base * scales[i]).toSp() }, FontWeight.Bold, fontFamily).copy(color = color)
    var base = basePx
    var attempt = 0
    while (true) {
        val wholes = words.mapIndexed { i, w ->
            measurer.measure(w.text, style(i, base), maxLines = 1, softWrap = false, constraints = Constraints())
        }
        val space = base * 0.26f
        val rows = IntArray(words.size)
        var x = 0f
        var row = 0
        var rowHeight = 0f
        var total = 0f
        var widest = 0f
        wholes.forEachIndexed { i, layout ->
            val ww = layout.size.width.toFloat()
            if (x > 0f && x + ww > maxWidth) {
                total += rowHeight * 0.98f
                rowHeight = 0f
                x = 0f
                row++
            }
            rows[i] = row
            x += ww + space
            rowHeight = max(rowHeight, layout.size.height.toFloat())
            widest = max(widest, ww)
        }
        total += rowHeight
        if ((widest <= maxWidth && total <= lineHeightBudget) || attempt >= 10) {
            var charStart = 0
            val graphemes = BreakIterator.getCharacterInstance()
            val cells = words.mapIndexed { i, w ->
                val whole = wholes[i]
                val st = style(i, base)
                val bounds = letterBounds(w.text, graphemes)
                val pieces = bounds.size - 1
                val letters = if (pieces == 1) arrayOf(whole) else Array(pieces) { k ->
                    measurer.measure(w.text.substring(bounds[k], bounds[k + 1]), st, maxLines = 1, softWrap = false, constraints = Constraints())
                }
                val letterX = if (pieces == 1) FloatArray(1) else FloatArray(pieces) { k ->
                    whole.getHorizontalPosition(bounds[k], usePrimaryDirection = true)
                }
                val sizePx = base * scales[i]
                WordCell(
                    word = w,
                    letters = letters,
                    letterX = letterX,
                    width = whole.size.width.toFloat(),
                    height = whole.size.height.toFloat(),
                    baseline = whole.firstBaseline,
                    rest = if (scales[i] > 1f) 1f / scales[i] else 1f,
                    sizePx = sizePx,
                    row = rows[i],
                    charStart = charStart,
                    bleed = sizePx * 0.45f + with(density) { 14.dp.toPx() },
                    rtl = pieces == 1 && isRtlText(w.text),
                ).also { charStart += pieces }
            }
            return LineCells(cells, space, maxWidth, side, visualOrder(words, rows))
        }
        base *= 0.88f
        attempt++
    }
}

private fun enterTimes(lines: List<LyricLine>): LongArray = LongArray(lines.size) { i ->
    val start = lines[i].timeMs
    if (i == 0) (if (start < MinInterludeGapMs) 0L else start - EnterLeadMs)
    else (start - EnterLeadMs).coerceAtLeast(lines[i - 1].timeMs)
}

private class Interlude(val startMs: Long, val endMs: Long, val afterIndex: Int, val side: LineSide)

private fun interludesOf(lines: List<LyricLine>, ends: LongArray, enterAts: LongArray, duet: Boolean, rtl: Boolean): List<Interlude> {
    if (lines.isEmpty()) return emptyList()
    val gaps = ArrayList<Interlude>()
    if (lines[0].timeMs >= MinInterludeGapMs) {
        gaps += Interlude(300L, enterAts[0], -1, sideOf(lines[0], duet, rtl))
    }
    for (i in 0 until lines.lastIndex) {
        val next = i + 1
        if (lines[next].timeMs - ends[i] >= MinInterludeGapMs) {
            val start = ends[i] + GapExitDelayMs + 250L
            if (enterAts[next] - start > 1_500L) gaps += Interlude(start, enterAts[next], i, sideOf(lines[next], duet, rtl))
        }
    }
    return gaps
}

private fun lastAtOrBefore(times: LongArray, t: Long): Int {
    var lo = 0
    var hi = times.lastIndex
    var found = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (times[mid] <= t) {
            found = mid
            lo = mid + 1
        } else hi = mid - 1
    }
    return found
}

private class LineCache {
    private val measured = HashMap<Int, LineCells>()
    private val landed = mutableIntStateOf(0)

    fun has(index: Int): Boolean = index in measured
    fun cellsFor(index: Int): LineCells? {
        landed.intValue
        return measured[index]
    }
    fun put(index: Int, cells: LineCells, shows: Boolean) {
        measured[index] = cells
        if (shows) landed.intValue++
    }
    fun keepOnly(indices: IntRange) {
        measured.keys.retainAll { it in indices }
    }
}

@Composable
internal fun ExpressiveLyrics(
    lines: List<LyricLine>,
    position: LivePosition,
    color: Color,
    baseSize: TextUnit,
    modifier: Modifier = Modifier,
    dimAlpha: Float = 0.32f,
) {
    val density = LocalDensity.current
    val fontFamily = mochyFontFamily()
    val fontFamilyResolver = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current
    val elementBlur by AppSettings.elementBlur.collectAsState()
    val duet = remember(lines) { lines.map { it.alignment }.distinct().size > 1 }
    val rtl = remember(lines) { readsRightToLeft(lines) }
    val enterAts = remember(lines) { enterTimes(lines) }
    val ends = remember(lines) {
        LongArray(lines.size) { i ->
            timedWords(lines[i], lines.getOrNull(i + 1)?.timeMs).lastOrNull()?.endMs ?: lines[i].timeMs
        }
    }
    val interludes = remember(lines, ends, enterAts, duet, rtl) { interludesOf(lines, ends, enterAts, duet, rtl) }
    val overlaps = remember(lines, ends, enterAts) {
        BooleanArray(lines.size) { i -> i < lines.lastIndex && ends[i] - 100L > enterAts[i + 1] }
    }
    val exitAts = remember(lines, ends, enterAts, interludes, overlaps) {
        Array(lines.size) { index ->
            val next = index + 1
            when {
                next !in lines.indices -> null
                interludes.any { it.afterIndex == index } -> (ends[index] + GapExitDelayMs).coerceAtMost(enterAts[next])
                overlaps[index] -> ends[index] + 150L
                else -> (ends[index] - 100L).coerceIn(enterAts[next], max(enterAts[next], lines[next].timeMs))
            }
        }
    }
    val shown by remember(lines, position) {
        derivedStateOf { lastAtOrBefore(enterAts, position.positionMs()) }
    }
    val first by remember(lines, position, exitAts) {
        derivedStateOf {
            val t = position.positionMs()
            val top = lastAtOrBefore(enterAts, t)
            var firstOn = top
            var j = top - 1
            while (j >= 0 && top - j <= 3) {
                val exit = exitAts[j] ?: break
                val gone = t >= exit + ExitMs + 12 * ExitStaggerMs + 120L
                if (!gone) firstOn = j else if (!overlaps[j]) break
                j--
            }
            firstOn
        }
    }
    val gap by remember(interludes, position) {
        derivedStateOf {
            val t = position.positionMs()
            interludes.firstOrNull { t >= it.startMs - 150L && t < it.endMs + 700L }
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else widthPx
        val basePx = with(density) { baseSize.toPx() }
        val stackGapPx = basePx * 0.28f
        val cache = remember(lines, widthPx, heightPx, basePx, color, fontFamily) { LineCache() }

        suspend fun measure(index: Int): LineCells = withContext(Dispatchers.Default) {
            val shared = overlaps[index] || (index > 0 && overlaps[index - 1])
            val budget = if (shared) (heightPx * 0.94f - stackGapPx) / 2f else heightPx * 0.94f
            measureLine(
                TextMeasurer(fontFamilyResolver, density, layoutDirection, 128),
                lines[index],
                lines.getOrNull(index + 1)?.timeMs,
                widthPx,
                budget,
                basePx,
                density,
                color,
                sideOf(lines[index], duet, rtl),
                fontFamily,
            )
        }

        LaunchedEffect(shown, cache) {
            withFrameMillis { }
            cache.keepOnly((first - 1)..(shown + 1))
            val next = shown + 1
            if (next in lines.indices && !cache.has(next)) {
                cache.put(next, measure(next), shows = false)
            }
        }

        gap?.let { interlude ->
            key(interlude.startMs) {
                InterludeRow(interlude, position, baseSize)
            }
        }

        if (shown in lines.indices) {
            val above = ArrayList<LineCells>()
            val aboveExits = ArrayList<Long>()
            for (index in first.coerceAtLeast(0)..shown) {
                key(index) {
                    if (!cache.has(index)) {
                        LaunchedEffect(index, cache) { cache.put(index, measure(index), shows = true) }
                    }
                    val cells = cache.cellsFor(index)
                    if (cells != null) {
                        val pushers = above.toList()
                        val pusherExits = aboveExits.toList()
                        LyricLineBlock(
                            cells = cells,
                            enterAt = enterAts[index],
                            exitAt = exitAts[index],
                            position = position,
                            color = color,
                            dimAlpha = dimAlpha,
                            elementBlur = elementBlur,
                            offsetY = { t ->
                                var y = 0f
                                for (k in pushers.indices) {
                                    val holder = pushers[k]
                                    holder.frameAt(t)
                                    val hold = 1f - smootherstep((t - pusherExits[k]) / ExitMs)
                                    y += (holder.totalHeight + stackGapPx) * hold
                                }
                                y
                            },
                        )
                        val exit = exitAts[index]
                        if (overlaps[index] && exit != null) {
                            above += cells
                            aboveExits += exit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InterludeRow(gap: Interlude, position: LivePosition, baseSize: TextUnit) {
    val visible by remember(gap, position) {
        derivedStateOf {
            val t = position.positionMs()
            t >= gap.startMs && t < gap.endMs
        }
    }
    val provider = remember(position) { { position.positionMs() } }
    val scale = (baseSize.value / 30f).coerceIn(1f, 1.8f)
    val origin = when (gap.side) {
        LineSide.LEFT -> 0f
        LineSide.CENTER -> 0.5f
        LineSide.RIGHT -> 1f
    }
    MochyInterludeDots(
        startMs = gap.startMs,
        endMs = gap.endMs,
        positionProvider = provider,
        visible = visible,
        alignment = when (gap.side) {
            LineSide.LEFT -> MochyLyricsAlignment.START
            LineSide.CENTER -> MochyLyricsAlignment.CENTER
            LineSide.RIGHT -> MochyLyricsAlignment.END
        },
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(origin, 0f)
        },
    )
}

@Composable
private fun LyricLineBlock(
    cells: LineCells,
    enterAt: Long,
    exitAt: Long?,
    position: LivePosition,
    color: Color,
    dimAlpha: Float,
    elementBlur: Boolean,
    offsetY: (Long) -> Float,
) {
    val density = LocalDensity.current
    val blurIn = with(density) { 10.dp.toPx() }
    val blurOut = with(density) { 12.dp.toPx() }
    val dim = color.copy(alpha = color.alpha * dimAlpha)
    val gpuGlow = Build.VERSION.SDK_INT >= 31

    fun enterOf(order: Int, t: Long) = easeOutCubic((t - enterAt - order * EnterStaggerMs) / EnterMs)
    fun exitOf(order: Int, t: Long) = if (exitAt == null) 0f else smoothstep((t - exitAt - order * ExitStaggerMs) / ExitMs)
    fun blurOf(order: Int, t: Long): Float =
        if (!gpuGlow || !elementBlur) 0f else (1f - enterOf(order, t)) * blurIn + exitOf(order, t) * blurOut

    fun GraphicsLayerScope.motion(order: Int, t: Long, liftPx: Float, x: Float, y: Float, bleed: Float, mayGlow: Boolean) {
        val e = enterOf(order, t)
        val out = exitOf(order, t)
        translationX = x - bleed
        translationY = y + offsetY(t) - bleed + (1f - e) * liftPx * 0.55f - out * out * liftPx * 0.9f
        alpha = (e * (1f - out)).coerceIn(0f, 1f)
        val zoom = (0.94f + 0.06f * e) * (1f + 0.08f * out)
        scaleX = zoom
        scaleY = zoom
        val pivotX = when (cells.side) {
            LineSide.LEFT -> 0f
            LineSide.CENTER -> cells.maxWidth / 2f
            LineSide.RIGHT -> cells.maxWidth
        }
        transformOrigin = TransformOrigin((pivotX - (x - bleed)) / size.width, (cells.totalHeight / 2f - (y - bleed)) / size.height)
        val blurred = blurOf(order, t) > BlurShownPx
        compositingStrategy = if (blurred || (!mayGlow && alpha > 0.95f)) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
    }

    cells.words.forEachIndexed { w, cell ->
        key(w) {
            val stage = remember(cells, w, position) { derivedStateOf { cells.stageAt(w, position.positionMs()) } }
            val blurring = remember(cells, w, position) { derivedStateOf { blurOf(w, position.positionMs()) > BlurShownPx } }
            val glowLayer = if (gpuGlow) rememberGraphicsLayer() else null
            val blurLayer = if (gpuGlow) rememberGraphicsLayer() else null
            Spacer(
                modifier = Modifier
                    .layout { measurable, _ ->
                        val p = measurable.measure(
                            Constraints.fixed(
                                (cell.width + cell.bleed * 2f).roundToInt().coerceAtLeast(1),
                                (cell.height + cell.bleed * 2f).roundToInt().coerceAtLeast(1),
                            ),
                        )
                        layout(0, 0) {
                            p.placeWithLayer(0, 0) {
                                val t = position.positionMs()
                                cells.frameAt(t)
                                motion(w, t, cell.sizePx, cells.x[w], cells.y[w], cell.bleed, mayGlow = stage.value == WordStage.Live)
                            }
                        }
                    }
                    .drawBehind {
                        val now = stage.value
                        val moving = blurring.value
                        val clock = if (now == WordStage.Live || moving) position.positionMs() else 0L
                        val t = cells.drawTimeOf(w, now, clock)
                        cells.frameAt(t)
                        if (moving && blurLayer != null) {
                            drawBlurred(blurLayer, blurOf(w, clock)) { drawWord(cell, cells.scale[w], cells.headAt(t), t, color, dim, glowLayer) }
                        } else {
                            drawWord(cell, cells.scale[w], cells.headAt(t), t, color, dim, glowLayer)
                        }
                    },
            )
        }
    }
}

private fun DrawScope.drawBlurred(layer: GraphicsLayer, radius: Float, content: DrawScope.() -> Unit) {
    val res = if (radius >= 12f) 0.5f else 1f
    layer.renderEffect = MochyBlurCache.get(radius * res, Shader.TileMode.DECAL)
    val box = IntSize((size.width * res).roundToInt().coerceAtLeast(1), (size.height * res).roundToInt().coerceAtLeast(1))
    layer.record(box) { scale(res, res, pivot = Offset.Zero) { content() } }
    scale(1f / res, 1f / res, pivot = Offset.Zero) { drawLayer(layer) }
}

private enum class LetterPass { Plain, Shadowed, Glow }

private fun DrawScope.drawWord(cell: WordCell, scale: Float, head: Float, t: Long, color: Color, dim: Color, glowLayer: GraphicsLayer?) {
    val word = cell.word
    val n = cell.letters.size
    if (n == 0) return
    val k = (head - cell.charStart).coerceIn(0f, n.toFloat())
    val through = k / n
    val wordRise = smootherstep(through / 0.85f)
    val soft = cell.width / n * 1.15f
    val frontAtHead = cell.width * through
    val front = frontAtHead + soft * through
    val litFrom = front - soft
    val span = (word.endMs - word.startMs).coerceAtLeast(1L).toFloat()
    val hold = smoothstep((span / word.sungLength - 140f) / 200f)
    val within = ((t - word.startMs) / span).coerceIn(0f, 1f)
    val swellEnvelope = hold * smootherstep(within / 0.2f) * smootherstep((1f - within) / 0.12f)
    val active = smootherstep(through / 0.15f) * (1f - smootherstep((t - word.endMs) / ActiveFadeMs))

    var glowing = false
    for (i in 0 until n) {
        val lx = cell.letterX[i]
        val lw = cell.letters[i].size.width.toFloat()
        val c = i.toFloat()
        val letterRise = if (k >= n) 1f else smootherstep((k - c + RiseLeadChars) / RiseSpanChars)
        val rise = wordRise + (letterRise - wordRise) * RiseShare
        val d = k - (c + 0.5f)
        val wave = smootherstep((d + 1.6f) / 1.6f) * (1f - smootherstep(d / 3.2f)) * active
        val swell = swellEnvelope * smootherstep((k - c + 0.35f) / 1.4f)
        cell.lift[i] = (rise * 0.07f + wave * 0.025f + swell * 0.02f) * cell.sizePx
        cell.zoom[i] = 1f + wave * 0.035f + swell * 0.07f
        val lit = ((front - (lx + lw / 2f)) / soft).coerceIn(0f, 1f)
        val since = k - (c + 0.5f)
        val trail = if (since <= 0f) 1f else 1f - smootherstep(since / GlowTrailChars)
        val glow = if (lx >= front) 0f else (active * lit * (GlowRest + (1f - GlowRest) * trail) + swell * 0.6f).coerceIn(0f, 1f)
        cell.glow[i] = if (glow > GlowCutoff) glow else 0f
        if (glow > GlowCutoff) glowing = true
    }
    if (glowing && glowLayer != null) {
        glowLayer.renderEffect = MochyBlurCache.get(cell.sizePx * GlowSoftness * GlowRes, Shader.TileMode.DECAL)
        val half = IntSize((size.width * GlowRes).roundToInt().coerceAtLeast(1), (size.height * GlowRes).roundToInt().coerceAtLeast(1))
        glowLayer.record(half) {
            scale(GlowRes, GlowRes, pivot = Offset.Zero) { drawLetters(cell, scale, litFrom, front, color, dim, LetterPass.Glow) }
        }
        scale(1f / GlowRes, 1f / GlowRes, pivot = Offset.Zero) { drawLayer(glowLayer) }
    }
    drawLetters(cell, scale, litFrom, front, color, dim, if (glowLayer == null) LetterPass.Shadowed else LetterPass.Plain)
}

private fun DrawScope.drawLetters(cell: WordCell, scale: Float, litFrom: Float, front: Float, color: Color, dim: Color, pass: LetterPass) {
    withTransform({
        translate(cell.bleed, cell.bleed)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        for (i in cell.letters.indices) {
            val glow = cell.glow[i]
            if (pass == LetterPass.Glow && glow == 0f) continue
            val layout = cell.letters[i]
            val lx = cell.letterX[i]
            val lw = layout.size.width.toFloat()
            val lh = layout.size.height.toFloat()
            val zoom = cell.zoom[i]
            val shadow = if (pass == LetterPass.Shadowed && glow > 0f) {
                Shadow(color.copy(alpha = GlowAlpha * glow), Offset.Zero, cell.sizePx * GlowSoftness)
            } else Shadow.None
            withTransform({
                translate(lx, -cell.lift[i])
                scale(zoom, zoom, pivot = Offset(lw / 2f, lh * 0.85f))
            }) {
                when {
                    lx + lw <= litFrom -> drawText(
                        layout,
                        color = if (pass == LetterPass.Glow) color.copy(alpha = GlowAlpha * glow) else color,
                        shadow = shadow,
                    )
                    lx >= front -> drawText(layout, color = dim, shadow = Shadow.None)
                    else -> {
                        val litX = if (cell.rtl) cell.width - litFrom - lx else litFrom - lx
                        val frontX = if (cell.rtl) cell.width - front - lx else front - lx
                        drawText(
                            layout,
                            brush = Brush.horizontalGradient(0f to color, 1f to dim, startX = litX, endX = frontX),
                            alpha = if (pass == LetterPass.Glow) GlowAlpha * glow else Float.NaN,
                            shadow = shadow,
                        )
                    }
                }
            }
        }
    }
}
