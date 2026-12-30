package com.hurstia.monitor

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.animation.AnimationUtils
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlin.math.abs

/** Нижнее меню: золотая плашка переезжает к нажатой кнопке, надписи темнеют под ней по мере того, как она наезжает. */
class MenuBar(ctx: Context, attrs: AttributeSet?) : LinearLayout(ctx, attrs) {
    private val gold = ContextCompat.getColor(ctx, R.color.accent)
    private val dark = ContextCompat.getColor(ctx, R.color.on_accent)
    private val pill = listOf(GradientDrawable().apply {
        setColor(gold)
        cornerRadius = Fmt.dp(ctx, 18f).toFloat()
    }, Fmt.raisedFg(ctx, 18f))
    private val mix = ArgbEvaluator()
    private var run: ValueAnimator? = null
    private var at = 0f                 // где плашка: 1.5 — посередине между второй и третьей кнопкой

    val buttons: List<TextView> get() = (0 until childCount).map { getChildAt(it) as TextView }

    fun select(i: Int, smooth: Boolean) {
        buttons.forEachIndexed { k, t ->
            t.isSelected = k == i
            t.setTypeface(Typeface.create(t.typeface, Typeface.NORMAL), if (k == i) Typeface.BOLD else Typeface.NORMAL)
        }
        run?.cancel()
        if (!smooth) return move(i.toFloat())
        run = ValueAnimator.ofFloat(at, i.toFloat()).apply {
            duration = SLIDE_MS
            interpolator = AnimationUtils.loadInterpolator(context, android.R.interpolator.fast_out_slow_in)
            addUpdateListener { move(it.animatedValue as Float) }
            start()
        }
    }

    private fun move(x: Float) {
        at = x
        buttons.forEachIndexed { k, t ->
            val c = mix.evaluate((1f - abs(x - k)).coerceIn(0f, 1f), gold, dark) as Int
            t.setTextColor(c)
            t.compoundDrawableTintList = ColorStateList.valueOf(c)
        }
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        val k = at.toInt().coerceIn(0, childCount - 1)
        val a = getChildAt(k)
        val b = getChildAt((k + 1).coerceAtMost(childCount - 1))
        val part = at - k
        val left = (a.left + (b.left - a.left) * part).toInt()
        val right = (a.right + (b.right - a.right) * part).toInt()
        pill.forEach {
            it.setBounds(left, a.top, right, a.bottom)
            it.draw(canvas)
        }
        super.dispatchDraw(canvas)
    }

    companion object {
        /** Столько же длится сдвиг окон: res/anim/tab_*. */
        const val SLIDE_MS = 280L
    }
}
