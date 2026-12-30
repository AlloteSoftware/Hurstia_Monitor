package com.hurstia.monitor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt

/** Список плиток. Остановился — встаёт ровно по краю плитки; плитка, которую край режет, растворяется. */
class CoinList(ctx: Context, attrs: AttributeSet?) : RecyclerView(ctx, attrs) {
    /** Закреплённые занимают не больше половины свободной высоты и всегда целое число плиток, дальше прокручиваются внутри себя. */
    var half = false

    /** Плитка поднята. Палец за краем списка считается стоящим на краю: область прокручивается, а плитка идёт вместе с ней. */
    var dragging = false
        set(on) {
            field = on
            if (!on) post { settle() }
        }

    private val fade = Fmt.dp(ctx, 28f)

    init {
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(fade)
    }

    /** Высота строки вместе с промежутком под ней. */
    private fun step(v: View) = v.measuredHeight + (v.layoutParams as MarginLayoutParams).run { topMargin + bottomMargin }

    private fun edge(last: Boolean): View? = (layoutManager as? LinearLayoutManager)?.run {
        findViewByPosition(if (last) findLastVisibleItemPosition() else findFirstVisibleItemPosition())
    }

    /** Сила растворения: ноль, когда край списка совпал с краем плитки, поэтому на стыке списков рамки целые. */
    private fun strength(cut: Int, step: Int): Float = if (dragging) 0f else (minOf(cut, step - cut).toFloat() / fade).coerceIn(0f, 1f)

    override fun getTopFadingEdgeStrength(): Float = edge(false)?.let { strength(-it.top, step(it)) } ?: 0f

    override fun getBottomFadingEdgeStrength(): Float = edge(true)?.let { strength(it.top + step(it) - height, step(it)) } ?: 0f

    /** Довести до ближайшего края плитки; в самом конце списка — оставить как есть. */
    fun settle() {
        val v = edge(false) ?: return
        val cut = -v.top
        if (dragging || scrollState != SCROLL_STATE_IDLE || cut <= 0 || !canScrollVertically(1)) return
        smoothScrollBy(0, if (cut * 2 < step(v)) -cut else step(v) - cut)
    }

    override fun onScrollStateChanged(state: Int) {
        if (state == SCROLL_STATE_IDLE) post { settle() }
    }

    override fun onMeasure(w: Int, h: Int) {
        if (!half || MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED) return super.onMeasure(w, h)
        val max = MeasureSpec.getSize(h) / 2
        super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST))
        val step = getChildAt(0)?.let { step(it) } ?: return
        if (measuredHeight < max || step <= 0) return                         // поместились все
        super.onMeasure(w, MeasureSpec.makeMeasureSpec((max / step).coerceAtLeast(1) * step, MeasureSpec.AT_MOST))
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (!dragging) return super.dispatchTouchEvent(e)
        val inside = MotionEvent.obtain(e)
        inside.setLocation(e.x, e.y.coerceIn(0f, height.toFloat()))
        return super.dispatchTouchEvent(inside).also { inside.recycle() }
    }
}

/** Ползунок длинного списка на полоске у края. Тянуть — список летит, рядом подсказка, где он сейчас. Мимо ползунка касания идут списку. */
class FastBar(ctx: Context, attrs: AttributeSet?) : View(ctx, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slop = Fmt.dp(ctx, 10f)                 // взять ползунок можно и чуть выше или ниже него
    private val thumb: Int get() = minOf(Fmt.dp(context, 56f), height / 2)
    private var list: RecyclerView? = null
    private var bubble: TextView? = null
    private var label: (Int) -> String? = { null }
    private var top = 0f
    private var grab = 0f
    private var held = false
    private var screens = 1f
    private var onShown: () -> Unit = {}
    var shown = false
        private set

    /** [screens] — ползунок появляется, если список длиннее стольких своих высот; [onShown] — появился или пропал. */
    fun attach(list: RecyclerView, screens: Float, bubble: TextView? = null, label: (Int) -> String? = { null }, onShown: () -> Unit) {
        this.screens = screens
        this.onShown = onShown
        this.list = list
        this.bubble = bubble
        this.label = label
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) = follow()      // приходит и после каждой раскладки списка
        })
        list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { follow() } }
    }

    private fun follow() {
        val l = list ?: return
        val range = l.computeVerticalScrollRange()
        val hidden = range - l.computeVerticalScrollExtent()
        val was = shown
        shown = l.height > 0 && range > screens * l.height && hidden > 0
        if (!held) top = if (hidden > 0) (height - thumb) * (l.computeVerticalScrollOffset().toFloat() / hidden).coerceIn(0f, 1f) else 0f
        ViewCompat.setSystemGestureExclusionRects(this,         // у края экрана, иначе жест «назад» перехватит ползунок
            if (shown) listOf(Rect(0, top.toInt() - slop, width, top.toInt() + thumb + slop)) else emptyList())
        invalidate()
        if (was != shown) post { onShown() }           // не из раскладки: отступы, заданные внутри неё, могут не примениться
    }

    /** Высоту задаёт список: в обёртке по содержимому полоска сама места не просит. */
    override fun onMeasure(w: Int, h: Int) =
        setMeasuredDimension(MeasureSpec.getSize(w), if (MeasureSpec.getMode(h) == MeasureSpec.EXACTLY) MeasureSpec.getSize(h) else 0)

    override fun onDraw(c: Canvas) {
        if (!shown) return
        val w = Fmt.dp(context, 14f).toFloat()
        val left = (width - w) / 2
        paint.color = ContextCompat.getColor(context, R.color.track)
        c.drawRoundRect(left, 0f, left + w, height.toFloat(), w / 2, w / 2, paint)
        paint.color = ContextCompat.getColor(context, if (held) R.color.accent else R.color.accent_dark)
        c.drawRoundRect(left, top, left + w, top + thumb, w / 2, w / 2, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!shown || e.y < top - slop || e.y > top + thumb + slop) return false
                held = true
                grab = e.y - top
                list?.stopScroll()
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            MotionEvent.ACTION_MOVE -> {
                top = (e.y - grab).coerceIn(0f, (height - thumb).coerceAtLeast(1).toFloat())
                scroll()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                held = false
                bubble?.visibility = GONE
                follow()
                (list as? CoinList)?.settle()
            }
        }
        invalidate()
        return true
    }

    private fun scroll() {
        val l = list ?: return
        val m = l.layoutManager as? LinearLayoutManager ?: return
        val count = l.adapter?.itemCount ?: 0
        val range = l.computeVerticalScrollRange()
        if (count == 0 || range == 0) return
        val part = top / (height - thumb).coerceAtLeast(1)
        val row = range.toFloat() / count               // строки почти одной высоты
        val y = part * (range - l.computeVerticalScrollExtent()).coerceAtLeast(0)
        val first = (y / row).toInt().coerceIn(0, count - 1)
        m.scrollToPositionWithOffset(first, -(y - first * row).roundToInt())
        val b = bubble ?: return
        val text = label((part * (count - 1)).roundToInt())
        b.text = text
        b.visibility = if (text == null) GONE else VISIBLE
        b.translationY = (top + (thumb - b.height) / 2f).coerceAtLeast(0f)
    }
}
