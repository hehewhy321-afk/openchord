// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.poster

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
import com.music.bitchord.data.model.Song
import kotlin.math.min
import kotlin.random.Random

/** Deterministic Canvas renderer used identically for live preview and PNG/MP4 export. */
object PosterRenderer {

    fun extractPaletteColors(bitmap: Bitmap?): Pair<Int, Int> {
        if (bitmap == null) return Color.rgb(42, 34, 68) to Color.rgb(18, 18, 26)
        val palette = runCatching { Palette.from(bitmap).maximumColorCount(8).generate() }.getOrNull()
        val primary = palette?.vibrantSwatch?.rgb
            ?: palette?.mutedSwatch?.rgb
            ?: palette?.dominantSwatch?.rgb
            ?: Color.rgb(54, 42, 92)
        val secondary = palette?.darkMutedSwatch?.rgb
            ?: palette?.darkVibrantSwatch?.rgb
            ?: darkenColor(primary, 0.35f)
        return primary to secondary
    }

    fun render(
        canvas: Canvas,
        width: Int,
        height: Int,
        design: PosterDesign,
        songs: List<Song>,
        covers: Map<String, Bitmap>,
        transforms: Map<String, PosterCardTransform>,
        backdropPhoto: Bitmap?,
        activeCardId: String? = null,
        animPhase: Float = 0f,
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val minDim = min(w, h)
        val primaryCover = songs.firstOrNull()?.let { covers[it.videoId] }
        val (accent, deep) = extractPaletteColors(primaryCover)

        // 1. Backdrop
        drawBackdrop(canvas, w, h, design, accent, deep, primaryCover, backdropPhoto, animPhase)

        // 2. Dim & vignette
        if (design.backdropDim > 0.01f) {
            val dimPaint = Paint().apply {
                color = Color.argb((design.backdropDim * 245f).toInt().coerceIn(0, 245), 0, 0, 0)
            }
            canvas.drawRect(0f, 0f, w, h, dimPaint)
        }
        if (design.vignette > 0.01f) {
            val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w / 2f, h / 2f, maxOf(w, h) * 0.68f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((design.vignette * 190f).toInt().coerceIn(0, 210), 0, 0, 0)),
                    floatArrayOf(0.42f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w, h, vig)
        }

        // 3. Optional header caption
        if (design.headerText.isNotBlank()) {
            val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 255, 255, 255)
                textSize = minDim * 0.052f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(minDim * 0.02f, 0f, minDim * 0.004f, Color.argb(120, 0, 0, 0))
            }
            canvas.drawText(design.headerText.take(40), w / 2f, h * 0.12f, headerPaint)
        }

        // 4. Floating song cards (back to front, active card on top if dragging)
        val ordered = songs.take(5).sortedBy { if (it.videoId == activeCardId) 1 else 0 }
        val defaults = presetTransforms(design.arrangement, songs.take(5))
        ordered.forEach { song ->
            val t = transforms[song.videoId] ?: defaults[song.videoId] ?: PosterCardTransform()
            val cover = covers[song.videoId]
            drawSongCard(
                canvas = canvas,
                canvasW = w,
                canvasH = h,
                minDim = minDim,
                song = song,
                cover = cover,
                transform = t,
                design = design,
                accent = accent,
                highlighted = song.videoId == activeCardId,
                animPhase = animPhase,
            )
        }

        // 5. Film grain overlay
        if (design.filmGrain > 0.02f) {
            val rng = Random(73)
            val grainPaint = Paint().apply {
                color = Color.argb((design.filmGrain * 46f).toInt().coerceIn(0, 60), 255, 255, 255)
                strokeWidth = (minDim * 0.0022f).coerceAtLeast(1f)
            }
            val dots = (design.filmGrain * 900).toInt().coerceIn(0, 1200)
            repeat(dots) {
                canvas.drawPoint(rng.nextFloat() * w, rng.nextFloat() * h, grainPaint)
            }
        }

        // 6. Subtle OpenChord watermark pill
        if (design.showWatermark) {
            drawWatermark(canvas, w, h, minDim)
        }
    }

    private fun drawBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        design: PosterDesign,
        accent: Int,
        deep: Int,
        cover: Bitmap?,
        backdropPhoto: Bitmap?,
        animPhase: Float,
    ) {
        when (design.backdropStyle) {
            PosterBackdropStyle.PURE_OLED -> {
                canvas.drawColor(Color.BLACK)
            }
            PosterBackdropStyle.DARK_GLASS -> {
                val p = Paint().apply {
                    shader = LinearGradient(0f, 0f, w, h, Color.rgb(18, 18, 24), Color.rgb(8, 8, 12), Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            PosterBackdropStyle.SUNSET_AURORA -> {
                val p = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(Color.rgb(255, 94, 98), Color.rgb(122, 40, 138), Color.rgb(24, 16, 48)),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            PosterBackdropStyle.ALBUM_BLUR -> {
                drawBackdropBitmapOrMesh(canvas, w, h, cover, accent, deep, design.backdropBlur, animPhase)
            }
            PosterBackdropStyle.CUSTOM_PHOTO -> {
                drawBackdropBitmapOrMesh(canvas, w, h, backdropPhoto ?: cover, accent, deep, design.backdropBlur * 0.5f, animPhase)
            }
            PosterBackdropStyle.ALBUM_MESH -> {
                val blurMix = design.backdropBlur.coerceIn(0f, 1f)
                val base = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w, h,
                        darkenColor(accent, 0.56f - blurMix * 0.14f),
                        darkenColor(deep, 0.30f - blurMix * 0.10f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, base)
                val drift = kotlin.math.sin(animPhase * Math.PI * 2.0).toFloat() * w * 0.08f
                val orbScale = 0.42f + blurMix * 0.38f
                val orbAlpha = (225f - blurMix * 60f).toInt().coerceIn(135, 235)
                val orb1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.24f + drift, h * 0.26f, maxOf(w, h) * orbScale,
                        intArrayOf(withAlpha(brightenColor(accent, 1.25f), orbAlpha), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                val orb2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.78f - drift, h * 0.74f, maxOf(w, h) * (orbScale + 0.05f),
                        intArrayOf(withAlpha(accent, (orbAlpha * 0.85f).toInt()), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, orb1)
                canvas.drawRect(0f, 0f, w, h, orb2)
            }
        }
    }

    private fun drawBackdropBitmapOrMesh(
        canvas: Canvas,
        w: Float,
        h: Float,
        bmp: Bitmap?,
        accent: Int,
        deep: Int,
        blurAmount: Float,
        animPhase: Float,
    ) {
        if (bmp == null) {
            val base = Paint().apply {
                shader = LinearGradient(0f, 0f, w, h, accent, deep, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, w, h, base)
            return
        }
        val scale = (maxOf(w / bmp.width, h / bmp.height) * (1f + 0.04f * kotlin.math.sin(animPhase * Math.PI * 2.0).toFloat())).coerceAtLeast(0.1f)
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val dst = RectF((w - drawW) / 2f, (h - drawH) / 2f, (w + drawW) / 2f, (h + drawH) / 2f)
        val sample = if (blurAmount > 0.05f) {
            val factor = (1f - blurAmount * 0.94f).coerceIn(0.03f, 1f)
            val sw = (bmp.width * factor).toInt().coerceIn(12, bmp.width)
            val sh = (bmp.height * factor).toInt().coerceIn(12, bmp.height)
            val pass1 = Bitmap.createScaledBitmap(bmp, sw, sh, true)
            if (blurAmount > 0.45f) {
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
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(sample, null, dst, paint)
        if (sample !== bmp) sample.recycle()
    }

    private fun drawSongCard(
        canvas: Canvas,
        canvasW: Float,
        canvasH: Float,
        minDim: Float,
        song: Song,
        cover: Bitmap?,
        transform: PosterCardTransform,
        design: PosterDesign,
        accent: Int,
        highlighted: Boolean,
        animPhase: Float,
    ) {
        val baseCardW = minDim * (if (design.cardStyle == PosterCardStyle.COMPACT_PILL) 0.72f else 0.58f) * transform.scale
        val cardW = baseCardW
        val cardH = when (design.cardStyle) {
            PosterCardStyle.COMPACT_PILL -> cardW * 0.30f
            PosterCardStyle.POLAROID -> cardW * 1.24f
            else -> cardW * 1.22f
        }
        val cx = canvasW / 2f + transform.offsetX * canvasW
        val cy = canvasH / 2f + transform.offsetY * canvasH + kotlin.math.sin(animPhase * Math.PI * 2.0).toFloat() * minDim * 0.006f
        val corner = cardW * design.cornerRadiusFraction.coerceIn(0.02f, 0.22f)

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(transform.rotationDeg)
        val rect = RectF(-cardW / 2f, -cardH / 2f, cardW / 2f, cardH / 2f)

        // Drop shadow / glow
        if (design.glowIntensity > 0.01f || design.cardStyle == PosterCardStyle.NEON_EDGE) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (design.cardStyle == PosterCardStyle.NEON_EDGE) {
                    withAlpha(brightenColor(accent, 1.35f), 190)
                } else {
                    Color.argb((design.glowIntensity * 140f).toInt().coerceIn(0, 170), 0, 0, 0)
                }
                maskFilter = BlurMaskFilter(cardW * 0.09f, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawRoundRect(rect, corner, corner, glowPaint)
        }

        // Card fill
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (design.cardStyle) {
                PosterCardStyle.POLAROID -> Color.rgb(248, 246, 241)
                PosterCardStyle.APPLE_MINIMAL -> Color.argb((design.glassOpacity * 165f + 50f).toInt().coerceIn(40, 235), 255, 255, 255)
                PosterCardStyle.VINYL_SLEEVE -> Color.rgb(22, 22, 28)
                PosterCardStyle.NEON_EDGE -> Color.argb(215, 12, 12, 18)
                PosterCardStyle.COMPACT_PILL -> Color.argb((design.glassOpacity * 220f + 40f).toInt().coerceIn(60, 235), 24, 24, 30)
                PosterCardStyle.FROSTED_GLASS -> Color.argb((design.glassOpacity * 255f).toInt().coerceIn(28, 200), 255, 255, 255)
            }
        }
        canvas.drawRoundRect(rect, corner, corner, bgPaint)

        // Border stroke
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (highlighted || design.cardStyle == PosterCardStyle.NEON_EDGE) minDim * 0.0055f else minDim * 0.0028f
            color = when {
                highlighted -> Color.WHITE
                design.cardStyle == PosterCardStyle.NEON_EDGE -> brightenColor(accent, 1.4f)
                design.cardStyle == PosterCardStyle.POLAROID -> Color.argb(45, 0, 0, 0)
                else -> Color.argb(95, 255, 255, 255)
            }
        }
        canvas.drawRoundRect(rect, corner, corner, borderPaint)

        val isDarkText = design.cardStyle == PosterCardStyle.POLAROID || design.cardStyle == PosterCardStyle.APPLE_MINIMAL
        val titleColor = if (isDarkText) Color.rgb(18, 18, 22) else Color.WHITE
        val artistColor = if (isDarkText) Color.rgb(88, 88, 96) else Color.argb(200, 255, 255, 255)

        if (design.cardStyle == PosterCardStyle.COMPACT_PILL) {
            val pad = cardH * 0.14f
            val artSize = cardH - pad * 2f
            val artRect = RectF(rect.left + pad, rect.top + pad, rect.left + pad + artSize, rect.bottom - pad)
            drawRoundedBitmap(canvas, cover, artRect, artSize * 0.22f, accent)

            val textLeft = artRect.right + pad * 1.1f
            val maxTextW = rect.right - pad - textLeft
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = titleColor
                textSize = cardH * 0.24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val title = TextUtils.ellipsize(song.title, titlePaint, maxTextW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(title, textLeft, rect.centerY() - cardH * 0.02f, titlePaint)
            if (design.showArtist) {
                val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = artistColor
                    textSize = cardH * 0.17f
                }
                val artist = TextUtils.ellipsize(song.artist, artistPaint, maxTextW, TextUtils.TruncateAt.END).toString()
                canvas.drawText(artist, textLeft, rect.centerY() + cardH * 0.20f, artistPaint)
            }
        } else {
            val pad = cardW * 0.065f
            val artSide = cardW - pad * 2f
            val artRect = RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.top + pad + artSide)
            if (design.cardStyle == PosterCardStyle.VINYL_SLEEVE) {
                val vinylR = artSide * 0.44f
                val vinylPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 12, 14) }
                canvas.drawCircle(artRect.right - vinylR * 0.15f, artRect.centerY(), vinylR, vinylPaint)
                val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = Color.argb(45, 255, 255, 255)
                }
                canvas.drawCircle(artRect.right - vinylR * 0.15f, artRect.centerY(), vinylR * 0.72f, groovePaint)
            }
            drawRoundedBitmap(canvas, cover, artRect, (corner * 0.78f).coerceAtLeast(10f), accent)

            val maxTextW = cardW - pad * 2f
            val titleY = artRect.bottom + (rect.bottom - artRect.bottom) * 0.46f
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = titleColor
                textSize = cardW * 0.080f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val title = TextUtils.ellipsize(song.title, titlePaint, maxTextW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(title, rect.left + pad, titleY, titlePaint)
            if (design.showArtist) {
                val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = artistColor
                    textSize = cardW * 0.056f
                }
                val artist = TextUtils.ellipsize(song.artist, artistPaint, maxTextW, TextUtils.TruncateAt.END).toString()
                canvas.drawText(artist, rect.left + pad, titleY + cardW * 0.072f, artistPaint)
            }
        }
        canvas.restore()
    }

    private fun drawRoundedBitmap(canvas: Canvas, bmp: Bitmap?, dst: RectF, radius: Float, fallbackColor: Int) {
        val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        if (bmp != null) {
            val scale = maxOf(dst.width() / bmp.width, dst.height() / bmp.height)
            val srcW = (dst.width() / scale).toInt()
            val srcH = (dst.height() / scale).toInt()
            val srcLeft = ((bmp.width - srcW) / 2).coerceAtLeast(0)
            val srcTop = ((bmp.height - srcH) / 2).coerceAtLeast(0)
            val src = Rect(srcLeft, srcTop, (srcLeft + srcW).coerceAtMost(bmp.width), (srcTop + srcH).coerceAtMost(bmp.height))
            canvas.drawBitmap(bmp, src, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRect(dst, Paint().apply { color = fallbackColor })
        }
        canvas.restore()
    }

    private fun drawWatermark(canvas: Canvas, w: Float, h: Float, minDim: Float) {
        val text = "OpenChord"
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 255, 255, 255)
            textSize = minDim * 0.032f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val tw = paint.measureText(text)
        val padH = minDim * 0.028f
        val padV = minDim * 0.014f
        val pill = RectF(
            w / 2f - tw / 2f - padH,
            h * 0.92f - paint.textSize - padV * 0.4f,
            w / 2f + tw / 2f + padH,
            h * 0.92f + padV,
        )
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 0, 0, 0) }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.argb(65, 255, 255, 255)
        }
        canvas.drawRoundRect(pill, pill.height() / 2f, pill.height() / 2f, bg)
        canvas.drawRoundRect(pill, pill.height() / 2f, pill.height() / 2f, stroke)
        canvas.drawText(text, w / 2f, h * 0.92f - padV * 0.1f, paint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun darkenColor(color: Int, factor: Float): Int =
        Color.rgb(
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255),
        )

    private fun brightenColor(color: Int, factor: Float): Int =
        Color.rgb(
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255),
        )
}
