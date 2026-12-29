package com.hurstia.monitor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

// Общее для экранов: числа, даты, «стекло», нажатие. Приёмы из Terminal (Fmt.kt), слой кнопок тёплый — как в макете Monitor.
object Fmt {
    private const val MINUS = "\u2212"

    fun num(v: Double): String = String.format(Locale.US, "%.2f", v)

    /** Доля → проценты со знаком: 0.0167 → +1.7%. */
    fun pctSigned(v: Double): String {
        val s = String.format(Locale.US, "%.1f", abs(v) * 100)
        return if (s == "0.0") "0.0%" else (if (v < 0) MINUS else "+") + s + "%"
    }

    fun intSigned(v: Int): String = if (v == 0) "0" else (if (v < 0) MINUS else "+") + abs(v)

    /** «27 дек.» на языке текстов приложения (а не телефона: у испанского телефона тексты английские). */
    fun date(ctx: Context, d: LocalDate): String =
        DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag(ctx.getString(R.string.lang_tag))).format(d)

    fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density).toInt()

    /** Широкий экран: содержимое не шире 640dp, по центру. */
    fun sidePad(page: View) {
        val ctx = page.context
        val side = max(12f, (ctx.resources.configuration.screenWidthDp - 640) / 2f)
        page.setPaddingRelative(dp(ctx, side), page.paddingTop, dp(ctx, side), page.paddingBottom)
    }

    /** «Выпуклый» слой: сверху светлее, снизу темнее, внизу тонкая тёмная линия. */
    fun raisedFg(ctx: Context, radiusDp: Float, line: Boolean = true): Drawable {
        val r = radiusDp * ctx.resources.displayMetrics.density
        val body = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x33FFE18C, 0x385A2D00))
        body.cornerRadius = r
        if (!line) return body              // у круглых кнопок линия резала бы рамку
        val edge = GradientDrawable()
        edge.setColor(0x80462300.toInt())
        return LayerDrawable(arrayOf(body, edge)).apply {
            val side = (r * 0.8f).toInt()       // линия не заходит на скругления
            setLayerGravity(1, Gravity.BOTTOM)
            setLayerHeight(1, max(1, dp(ctx, 1f)))
            setLayerInsetLeft(1, side)
            setLayerInsetRight(1, side)
        }
    }

    /** Пока палец на виде, он слегка «вдавливается»; сам клик не перехватывается. */
    @SuppressLint("ClickableViewAccessibility")
    fun press(v: View, scale: Float = 0.97f) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(scale).scaleY(scale).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }

    /** Диалог «стекло» с рамкой, заголовок цветом акцента. Вызывать после show(). */
    fun glass(d: AlertDialog) {
        val ctx = d.context
        ContextCompat.getDrawable(ctx, R.drawable.bg_dialog_glass)?.let {
            d.window?.setBackgroundDrawable(InsetDrawable(it, dp(ctx, 16f)))
        }
        d.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
    }

    fun info(ctx: Context, title: Int, text: CharSequence) {
        glass(AlertDialog.Builder(ctx).setTitle(title).setMessage(text).setPositiveButton(android.R.string.ok, null).show())
    }
}
