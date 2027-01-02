// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.lyricvideo

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.palette.graphics.Palette
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricMotionStyle
import com.music.bitchord.data.lyrics.lyricMotionParticles
import com.music.bitchord.data.lyrics.rustTokenColor
import com.music.bitchord.data.lyrics.rustTokens
import com.music.bitchord.data.lyrics.sampleLyricMotion
import com.music.bitchord.data.lyrics.syntheticLyricLineEndMs
import com.music.bitchord.data.lyrics.syntheticLyricWords
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic frame renderer shared identically by Lyric Video Studio's live preview
 * and the hardware H.264 MP4 encoder.
 */
object LyricVideoRenderer {

    fun extractColors(cover: Bitmap?): Pair<Int, Int> {
        if (cover == null) return Color.rgb(68, 44, 118) to Color.rgb(18, 16, 28)
        val palette = runCatching { Palette.from(cover).maximumColorCount(8).generate() }.getOrNull()
        val accent = palette?.vibrantSwatch?.rgb
            ?: palette?.mutedSwatch?.rgb
            ?: palette?.dominantSwatch?.rgb
            ?: Color.rgb(78, 56, 128)
        val deep = palette?.darkMutedSwatch?.rgb
            ?: palette?.darkVibrantSwatch?.rgb
            ?: Color.rgb(
                (Color.red(accent) * 0.32f).toInt(),
                (Color.green(accent) * 0.32f).toInt(),
                (Color.blue(accent) * 0.32f).toInt(),
            )
        return accent to deep
    }

    fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        clipTimeMs: Long,
        state: LyricVideoState,
        coverBitmap: Bitmap?,
        backdropBitmap: Bitmap?,
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val minDim = min(w, h)
        val (accent, deep) = extractColors(coverBitmap)
        val songTimeMs = state.clipStartMs + clipTimeMs + state.lyricsOffsetMs

        // 1. Backdrop
        drawBackdrop(canvas, w, h, state, accent, deep, coverBitmap, backdropBitmap, clipTimeMs)

        // 2. Dim & vignette
        if (state.backdropDim > 0.01f) {
            canvas.drawRect(0f, 0f, w, h, Paint().apply {
                color = Color.argb((state.backdropDim * 245f).toInt().coerceIn(0, 245), 0, 0, 0)
            })
        }
        if (state.vignette > 0.01f) {
            canvas.drawRect(0f, 0f, w, h, Paint().apply {
                shader = RadialGradient(
                    w / 2f, h / 2f, maxOf(w, h) * 0.72f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((state.vignette * 190f).toInt().coerceIn(0, 210), 0, 0, 0)),
                    floatArrayOf(0.4f, 1f),
                    Shader.TileMode.CLAMP,
                )
            })
        }

        // 3. Top OpenChord song header pill (matching Image 5)
        if (state.showHeaderPill) {
            drawHeaderPill(canvas, w, h, minDim, state, coverBitmap, accent)
        }

        // 4. Card container + animated lyrics
        val cardMarginX = w * 0.08f
        val cardTop = h * (if (state.showHeaderPill) 0.16f else 0.10f)
        val cardBottom = h * 0.88f
        val cardRect = RectF(cardMarginX, cardTop, w - cardMarginX, cardBottom)
        drawCardContainer(canvas, cardRect, minDim, state, accent)

        // 5. Find active line within picked lines
        val picked = state.pickedLines
        if (picked.isNotEmpty()) {
            val activeIdx = picked.indexOfLast { songTimeMs >= it.timeMs }.coerceAtLeast(0)
            val activeLine = picked[activeIdx]
            val nextLine = picked.getOrNull(activeIdx + 1)
            val prevLine = picked.getOrNull(activeIdx - 1)
            drawLyricsStage(
                canvas = canvas,
                cardRect = cardRect,
                minDim = minDim,
                activeLine = activeLine,
                prevLine = prevLine,
                nextLine = nextLine,
                songTimeMs = songTimeMs,
                state = state,
                accent = accent,
            )
        } else {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(180, 255, 255, 255)
                textSize = minDim * 0.055f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(state.song.title, cardRect.centerX(), cardRect.centerY(), paint)
        }

        // 6. Film grain
        if (state.filmGrain > 0.02f) {
            val rng = Random((clipTimeMs / 66L).toInt())
            val gPaint = Paint().apply {
                color = Color.argb((state.filmGrain * 44f).toInt().coerceIn(0, 56), 255, 255, 255)
                strokeWidth = (minDim * 0.002f).coerceAtLeast(1f)
            }
            repeat((state.filmGrain * 650).toInt().coerceIn(0, 900)) {
                canvas.drawPoint(rng.nextFloat() * w, rng.nextFloat() * h, gPaint)
            }
        }
    }

    private fun drawBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        state: LyricVideoState,
        accent: Int,
        deep: Int,
        cover: Bitmap?,
        backdropPhoto: Bitmap?,
        clipTimeMs: Long,
    ) {
        when (state.backdrop) {
            LyricVideoBackdrop.PURE_OLED -> canvas.drawColor(Color.BLACK)
            LyricVideoBackdrop.DARK_GLASS -> {
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    shader = LinearGradient(0f, 0f, w, h, Color.rgb(22, 20, 30), Color.rgb(8, 8, 12), Shader.TileMode.CLAMP)
                })
            }
            LyricVideoBackdrop.BLURRED_COVER -> drawBlurredBitmap(canvas, w, h, cover, accent, deep, state.backdropBlur)
            LyricVideoBackdrop.CUSTOM_PHOTO -> drawBlurredBitmap(canvas, w, h, backdropPhoto ?: cover, accent, deep, state.backdropBlur * 0.45f)
            LyricVideoBackdrop.ARTWORK_MESH -> {
                val blurMix = state.backdropBlur.coerceIn(0f, 1f)
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    shader = LinearGradient(0f, 0f, w, h, darken(accent, 0.54f - blurMix * 0.14f), deep, Shader.TileMode.CLAMP)
                })
                val phase = clipTimeMs / 4_000f
                val dx = sin(phase.toDouble()).toFloat() * w * 0.10f
                val orbScale = 0.44f + blurMix * 0.36f
                val orbAlpha = (225f - blurMix * 55f).toInt().coerceIn(135, 235)
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    shader = RadialGradient(
                        w * 0.25f + dx, h * 0.24f, maxOf(w, h) * orbScale,
                        intArrayOf(withAlpha(brighten(accent, 1.25f), orbAlpha), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                })
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    shader = RadialGradient(
                        w * 0.78f - dx, h * 0.76f, maxOf(w, h) * (orbScale + 0.04f),
                        intArrayOf(withAlpha(accent, (orbAlpha * 0.80f).toInt()), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                })
            }
        }
    }

    private fun drawBlurredBitmap(
        canvas: Canvas,
        w: Float,
        h: Float,
        bmp: Bitmap?,
        accent: Int,
        deep: Int,
        blur: Float,
    ) {
        if (bmp == null) {
            canvas.drawRect(0f, 0f, w, h, Paint().apply {
                shader = LinearGradient(0f, 0f, w, h, accent, deep, Shader.TileMode.CLAMP)
            })
            return
        }
        val scale = maxOf(w / bmp.width, h / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val dst = RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f)
        val sample = if (blur > 0.05f) {
            val f = (1f - blur * 0.94f).coerceIn(0.03f, 1f)
            val sw = (bmp.width * f).toInt().coerceIn(12, bmp.width)
            val sh = (bmp.height * f).toInt().coerceIn(12, bmp.height)
            val pass1 = Bitmap.createScaledBitmap(bmp, sw, sh, true)
            if (blur > 0.45f) {
                val mw = (sw * 1.6f).toInt().coerceIn(sw, bmp.width)
                val mh = (sh * 1.6f).toInt().coerceIn(sh, bmp.height)
                val pass2 = Bitmap.createScaledBitmap(pass1, mw, mh, true)
                if (pass1 !== bmp && pass1 !== pass2) pass1.recycle()
                pass2
            } else {
                pass1
            }
        } else {
            bmp
        }
        canvas.drawBitmap(sample, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (sample !== bmp) sample.recycle()
    }

    private fun drawHeaderPill(
        canvas: Canvas,
        w: Float,
        h: Float,
        minDim: Float,
        state: LyricVideoState,
        cover: Bitmap?,
        accent: Int,
    ) {
        val marginX = w * 0.08f
        val top = h * 0.045f
        val artSide = minDim * 0.095f
        val artRect = RectF(marginX, top, marginX + artSide, top + artSide)

        drawRoundedBitmap(canvas, cover, artRect, artSide * 0.20f, accent)

        val textLeft = artRect.right + minDim * 0.025f
        val maxW = w - marginX - textLeft

        if (state.showWatermark) {
            val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 255, 255)
                textSize = minDim * 0.032f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("OpenChord", textLeft, top + artSide * 0.30f, brandPaint)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minDim * 0.038f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val title = TextUtils.ellipsize(state.song.title, titlePaint, maxW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(title, textLeft, top + artSide * 0.65f, titlePaint)

        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textSize = minDim * 0.027f
        }
        val artist = TextUtils.ellipsize(state.song.artist, artistPaint, maxW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(artist, textLeft, top + artSide * 0.94f, artistPaint)
    }

    private fun drawCardContainer(
        canvas: Canvas,
        rect: RectF,
        minDim: Float,
        state: LyricVideoState,
        accent: Int,
    ) {
        if (state.cardStyle == LyricVideoCardStyle.FULL_BLEED || state.cardStyle == LyricVideoCardStyle.MINIMAL_FLOATING) return
        val corner = minDim * 0.055f
        val fill = when (state.cardStyle) {
            LyricVideoCardStyle.CODE_EDITOR -> Color.argb(225, 13, 17, 23)
            LyricVideoCardStyle.EDITORIAL -> Color.argb(185, 18, 16, 22)
            LyricVideoCardStyle.CLASSIC_SLEEVE -> Color.argb(135, 24, 24, 32)
            else -> Color.argb(54, 255, 255, 255)
        }
        canvas.drawRoundRect(rect, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
        canvas.drawRoundRect(
            rect,
            corner,
            corner,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = minDim * 0.0028f
                color = if (state.cardStyle == LyricVideoCardStyle.CODE_EDITOR) Color.argb(95, 110, 231, 183) else Color.argb(80, 255, 255, 255)
            },
        )
        if (state.cardStyle == LyricVideoCardStyle.CODE_EDITOR) {
            val dotY = rect.top + minDim * 0.048f
            val dotR = minDim * 0.011f
            listOf(Color.rgb(255, 95, 87), Color.rgb(254, 188, 46), Color.rgb(40, 200, 64)).forEachIndexed { idx, col ->
                canvas.drawCircle(rect.left + minDim * 0.055f + idx * dotR * 3.1f, dotY, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
            }
        }
    }

    private fun drawLyricsStage(
        canvas: Canvas,
        cardRect: RectF,
        minDim: Float,
        activeLine: LyricLine,
        prevLine: LyricLine?,
        nextLine: LyricLine?,
        songTimeMs: Long,
        state: LyricVideoState,
        accent: Int,
    ) {
        val style = state.motionStyle
        val isCode = style == LyricMotionStyle.CodeEditor || state.cardStyle == LyricVideoCardStyle.CODE_EDITOR
        val baseSize = minDim * (if (isCode) 0.056f else 0.072f)
        val typeface = if (isCode) Typeface.MONOSPACE else Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = baseSize
            this.typeface = typeface
        }

        val words = if (activeLine.words.isNotEmpty()) {
            activeLine.words
        } else {
            val end = syntheticLyricLineEndMs(
                activeLine.text,
                activeLine.timeMs,
                activeLine.sungUntilMs ?: nextLine?.timeMs,
            )
            syntheticLyricWords(activeLine.text, activeLine.timeMs, end)
        }
        val lineStart = words.firstOrNull()?.startMs ?: activeLine.timeMs
        val lineEnd = words.lastOrNull()?.endMs ?: (activeLine.timeMs + 3_000L)

        // Wrap words manually into lines inside cardRect
        val maxLineW = cardRect.width() * 0.84f
        val spaceW = paint.measureText(" ")
        data class LayoutWord(val index: Int, val text: String, val startMs: Long, val endMs: Long, val width: Float)
        val rows = mutableListOf<MutableList<LayoutWord>>()
        var curRow = mutableListOf<LayoutWord>()
        var curW = 0f
        words.forEachIndexed { idx, w ->
            val ww = paint.measureText(w.text)
            if (curRow.isNotEmpty() && curW + spaceW + ww > maxLineW) {
                rows += curRow
                curRow = mutableListOf()
                curW = 0f
            }
            curRow += LayoutWord(idx, w.text, w.startMs, w.endMs, ww)
            curW += (if (curRow.size > 1) spaceW else 0f) + ww
        }
        if (curRow.isNotEmpty()) rows += curRow

        val lineH = baseSize * 1.32f
        val blockH = rows.size * lineH
        val startY = cardRect.centerY() - blockH / 2f + baseSize * 0.85f

        // Subtle previous / next context lines
        val ctxPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseSize * 0.52f
            color = Color.argb(95, 255, 255, 255)
            textAlign = if (state.centeredText) Paint.Align.CENTER else Paint.Align.LEFT
            this.typeface = typeface
        }
        if (prevLine != null && prevLine.text.isNotBlank()) {
            val txt = TextUtils.ellipsize(prevLine.text, ctxPaint, maxLineW, TextUtils.TruncateAt.END).toString()
            val x = if (state.centeredText) cardRect.centerX() else cardRect.left + cardRect.width() * 0.08f
            canvas.drawText(txt, x, startY - lineH * 1.1f, ctxPaint)
        }
        if (nextLine != null && nextLine.text.isNotBlank()) {
            val txt = TextUtils.ellipsize(nextLine.text, ctxPaint, maxLineW, TextUtils.TruncateAt.END).toString()
            val x = if (state.centeredText) cardRect.centerX() else cardRect.left + cardRect.width() * 0.08f
            canvas.drawText(txt, x, startY + blockH + lineH * 0.45f, ctxPaint)
        }

        val codeColorMap = if (isCode) {
            rustTokens(activeLine.text).associate { it.start to rustTokenColor(it.kind) }
        } else {
            emptyMap()
        }

        rows.forEachIndexed { rowIdx, row ->
            val rowW = row.sumOf { it.width.toDouble() }.toFloat() + spaceW * (row.size - 1).coerceAtLeast(0)
            var cursorX = if (state.centeredText) cardRect.centerX() - rowW / 2f else cardRect.left + cardRect.width() * 0.08f
            val baseY = startY + rowIdx * lineH

            row.forEach { lw ->
                val sample = sampleLyricMotion(
                    style = style,
                    wordIndex = lw.index,
                    wordStartMs = lw.startMs,
                    wordEndMs = lw.endMs,
                    lineStartMs = lineStart,
                    lineEndMs = lineEnd,
                    positionMs = songTimeMs.toFloat(),
                    strength = state.motionStrength,
                    wordCharCount = lw.text.length,
                )
                val sungOrActive = songTimeMs >= lw.startMs
                val wordColor = when {
                    sample.colorArgb != null -> sample.colorArgb!!
                    isCode -> codeColorMap.entries.firstOrNull { lw.text.isNotEmpty() }?.value ?: Color.rgb(214, 222, 235)
                    else -> Color.WHITE
                }
                val alpha = ((if (sungOrActive) 1f else 0.36f) * sample.alpha * 255f).toInt().coerceIn(0, 255)
                if (alpha > 2) {
                    val drawText = if (style.isReveal) {
                        val chars = (lw.text.length * sample.reveal).toInt().coerceIn(0, lw.text.length)
                        lw.text.take(chars)
                    } else {
                        lw.text
                    }
                    if (drawText.isNotEmpty()) {
                        canvas.save()
                        val pivotX = cursorX + lw.width / 2f
                        val pivotY = baseY - baseSize * 0.32f
                        canvas.translate(sample.dxEm * baseSize, sample.dyEm * baseSize)
                        canvas.rotate(sample.rotationDeg, pivotX, pivotY)
                        canvas.scale(sample.scaleX, sample.scaleY, pivotX, pivotY)

                        if (state.textGlow > 0.05f && sungOrActive) {
                            paint.color = withAlpha(if (sample.colorArgb != null) wordColor else accent, (state.textGlow * 145f).toInt())
                            paint.maskFilter = BlurMaskFilter(baseSize * 0.24f, BlurMaskFilter.Blur.NORMAL)
                            canvas.drawText(drawText, cursorX, baseY, paint)
                            paint.maskFilter = null
                        }
                        paint.color = withAlpha(wordColor, alpha)
                        canvas.drawText(drawText, cursorX, baseY, paint)

                        if (sample.underline > 0.01f) {
                            canvas.drawRect(
                                cursorX,
                                baseY + baseSize * 0.14f,
                                cursorX + lw.width * sample.underline,
                                baseY + baseSize * 0.22f,
                                Paint().apply { color = withAlpha(wordColor, 235) },
                            )
                        }
                        if (style == LyricMotionStyle.Particles && songTimeMs in lw.startMs..lw.endMs) {
                            for (p in lyricMotionParticles(lw.index * 97 + rowIdx, (songTimeMs - lw.startMs).toFloat())) {
                                canvas.drawCircle(
                                    pivotX + p.dxEm * baseSize,
                                    pivotY + p.dyEm * baseSize,
                                    (p.radiusEm * baseSize).coerceAtLeast(1.5f),
                                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        color = withAlpha(p.colorArgb, (p.alpha * 255f).toInt())
                                    },
                                )
                            }
                        }
                        canvas.restore()
                    }
                }
                cursorX += lw.width + spaceW
            }
        }
    }

    private fun drawRoundedBitmap(canvas: Canvas, bmp: Bitmap?, dst: RectF, radius: Float, fallback: Int) {
        val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        if (bmp != null) {
            val scale = maxOf(dst.width() / bmp.width, dst.height() / bmp.height)
            val sw = (dst.width() / scale).toInt()
            val sh = (dst.height() / scale).toInt()
            val sl = ((bmp.width - sw) / 2).coerceAtLeast(0)
            val st = ((bmp.height - sh) / 2).coerceAtLeast(0)
            canvas.drawBitmap(bmp, Rect(sl, st, (sl + sw).coerceAtMost(bmp.width), (st + sh).coerceAtMost(bmp.height)), dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRect(dst, Paint().apply { color = fallback })
        }
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun darken(color: Int, factor: Float): Int =
        Color.rgb(
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255),
        )

    private fun brighten(color: Int, factor: Float): Int =
        Color.rgb(
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255),
        )
}
