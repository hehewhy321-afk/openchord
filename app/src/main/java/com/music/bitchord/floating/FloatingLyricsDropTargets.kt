// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.floating

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.music.bitchord.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** Drop pills shown at the bottom of the screen while dragging the floating pill (unlocked). */
internal enum class PillDrop { CLOSE, NEVER }

private const val REST_FILL = 0xF0242528.toInt()
private const val CLOSE_FILL = 0xFFFFFFFF.toInt()
private const val CLOSE_INK = 0xFF1C1C1E.toInt()
private const val NEVER_FILL = 0xFFE5484D.toInt()
private const val SCRIM_DARK = 0x8C000000.toInt()

private const val SCRIM_HEIGHT_DP = 220f
private const val FROM_BOTTOM_DP = 28f
private const val PILL_GAP_DP = 12f
private const val REACH_DP = 28f
private const val LEAVE_DP = 18f
private const val REST_ABOVE_DP = 10f

internal class FloatingLyricsDropTargets(private val context: Context, private val coverPx: Int) {
    private val density = context.resources.displayMetrics.density
    private val targets = listOf(
        Target(PillDrop.CLOSE, R.string.floating_lyrics_close, CLOSE_FILL, CLOSE_INK),
        Target(PillDrop.NEVER, R.string.floating_lyrics_never, NEVER_FILL, Color.WHITE),
    )

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        clipChildren = false
        clipToPadding = false
        targets.forEachIndexed { i, target ->
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (i > 0) lp.marginStart = px(PILL_GAP_DP)
            addView(target.view, lp)
        }
    }

    val view = FrameLayout(context).apply {
        background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(SCRIM_DARK, Color.TRANSPARENT))
        alpha = 0f
        visibility = View.GONE
        clipChildren = false
        clipToPadding = false
        addView(
            row,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ),
        )
    }

    private val bounds = RectF()
    var hovered: PillDrop? = null
        private set

    fun layoutParams(bottomInset: Int): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(SCRIM_HEIGHT_DP) + bottomInset, Gravity.BOTTOM)

    fun show(bottomInset: Int) {
        view.animate().cancel()
        view.layoutParams = layoutParams(bottomInset)
        (row.layoutParams as FrameLayout.LayoutParams).bottomMargin = px(FROM_BOTTOM_DP) + bottomInset
        hovered = null
        targets.forEach { it.reset() }
        view.visibility = View.VISIBLE
        view.animate().alpha(1f).setDuration(180L).start()
        targets.forEachIndexed { i, target ->
            target.view.translationY = px(72f).toFloat()
            target.view.alpha = 0f
            target.view.animate()
                .translationY(0f)
                .alpha(1f)
                .setStartDelay(i * 45L)
                .setDuration(360L)
                .setInterpolator(OvershootInterpolator(1.4f))
                .start()
        }
    }

    fun hide(then: (() -> Unit)? = null) {
        if (view.visibility != View.VISIBLE) {
            then?.invoke()
            return
        }
        targets.forEach { target ->
            target.stop()
            target.view.animate()
                .translationY(px(56f).toFloat())
                .alpha(0f)
                .setStartDelay(0L)
                .setDuration(170L)
                .setInterpolator(AccelerateInterpolator())
                .start()
        }
        view.animate().alpha(0f).setDuration(200L).withEndAction {
            view.visibility = View.GONE
            then?.invoke()
        }.start()
    }

    fun hideNow() {
        targets.forEach { it.stop() }
        view.animate().cancel()
        view.alpha = 0f
        view.visibility = View.GONE
        hovered = null
    }

    fun hover(centerX: Float, centerY: Float): PillDrop? {
        var best: PillDrop? = null
        var bestDistance = Float.MAX_VALUE
        for (target in targets) {
            if (!boundsOf(target)) continue
            val reach = px(REACH_DP) + if (target.drop == hovered) px(LEAVE_DP) else 0
            val inside = centerX >= bounds.left - reach && centerX <= bounds.right + reach &&
                centerY >= bounds.top - coverPx - reach && centerY <= bounds.bottom + reach
            val distance = abs(centerX - bounds.centerX())
            if (inside && distance < bestDistance) {
                best = target.drop
                bestDistance = distance
            }
        }
        if (best != hovered) {
            hovered = best
            targets.forEach { it.light(it.drop == best) }
            if (best != null) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        return best
    }

    fun restSpot(drop: PillDrop): PointF? {
        if (!boundsOf(targets.first { it.drop == drop })) return null
        return PointF(bounds.centerX() - coverPx / 2f, bounds.top - px(REST_ABOVE_DP) - coverPx)
    }

    fun centerOf(drop: PillDrop): PointF? {
        if (!boundsOf(targets.first { it.drop == drop })) return null
        return PointF(bounds.centerX(), bounds.centerY())
    }

    fun swallow(drop: PillDrop) {
        val pill = targets.first { it.drop == drop }.view
        pill.animate().scaleX(0.92f).scaleY(0.92f).setDuration(110L).setInterpolator(DecelerateInterpolator())
            .withEndAction {
                pill.animate().scaleX(1f).scaleY(1f).setDuration(220L).setInterpolator(OvershootInterpolator(2f)).start()
            }
            .start()
    }

    private fun boundsOf(target: Target): Boolean {
        val pill = target.view
        if (view.visibility != View.VISIBLE || !view.isLaidOut || !pill.isLaidOut) return false
        val left = view.left + row.left + pill.left.toFloat()
        val top = view.top + row.top + pill.top.toFloat()
        bounds.set(left, top, left + pill.width, top + pill.height)
        return true
    }

    private fun px(dp: Float): Int = (dp * density).roundToInt()

    private inner class Target(val drop: PillDrop, label: Int, private val litFill: Int, private val litInk: Int) {
        private val fill = GradientDrawable().apply {
            cornerRadius = px(100f).toFloat()
            setColor(REST_FILL)
        }
        private val icon = ContextCompat.getDrawable(context, R.drawable.mochy_close)?.mutate()?.apply {
            val size = px(16f)
            setBounds(0, 0, size, size)
            setTint(Color.WHITE)
        }
        private val colors = ArgbEvaluator()
        private var amount = 0f
        private var animator: ValueAnimator? = null

        val view = TextView(context).apply {
            text = context.getString(label)
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setCompoundDrawablesRelative(icon, null, null, null)
            compoundDrawablePadding = px(6f)
            setPaddingRelative(px(16f), px(12f), px(18f), px(12f))
            background = fill
        }

        fun light(on: Boolean) {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(amount, if (on) 1f else 0f).apply {
                duration = if (on) 240L else 160L
                interpolator = if (on) OvershootInterpolator(2.2f) else DecelerateInterpolator()
                addUpdateListener { paint(it.animatedValue as Float) }
                start()
            }
        }

        fun stop() {
            animator?.cancel()
            animator = null
        }

        fun reset() {
            stop()
            view.animate().cancel()
            paint(0f)
        }

        private fun paint(k: Float) {
            amount = k
            val shade = k.coerceIn(0f, 1f)
            fill.setColor(colors.evaluate(shade, REST_FILL, litFill) as Int)
            val ink = colors.evaluate(shade, Color.WHITE, litInk) as Int
            view.setTextColor(ink)
            icon?.setTint(ink)
            val scale = 1f + 0.1f * k
            view.scaleX = scale
            view.scaleY = scale
        }
    }
}
