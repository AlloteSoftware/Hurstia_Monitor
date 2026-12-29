package com.hurstia.monitor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.URLSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.hurstia.monitor.databinding.DialogGlassBinding
import com.hurstia.monitor.databinding.DialogTextBinding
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
        DateTimeFormatter.ofPattern(ctx.getString(R.string.date_pattern), locale(ctx.getString(R.string.lang_tag))).format(d)

    /** У «sr» месяцы были бы кириллицей. */
    private fun locale(tag: String): Locale = Locale.forLanguageTag(if (tag == "sr") "sr-Latn" else tag)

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

    /**
     * Окно «стекло» с рамкой, заголовок цветом акцента, внизу выпуклые кнопки: слева [cancel] (если есть), справа [ok].
     * [must] — закрыть можно только кнопкой.
     */
    fun dialog(ctx: Context, title: Int, body: View, ok: Int = android.R.string.ok, cancel: Int? = null, must: Boolean = false,
               onCancel: () -> Unit = {}, onOk: () -> Unit = {}) {
        val b = DialogGlassBinding.inflate(LayoutInflater.from(ctx))
        b.boxBody.addView(body)
        val d = AlertDialog.Builder(ctx).setTitle(title).setView(b.root).setCancelable(!must).show()
        d.setCanceledOnTouchOutside(cancel == null)        // где есть выбор, случайное касание мимо окна его не сбросит
        ContextCompat.getDrawable(ctx, R.drawable.bg_dialog_glass)?.let {
            d.window?.setBackgroundDrawable(InsetDrawable(it, dp(ctx, 16f)))
        }
        d.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
        fun button(v: TextView, text: Int?, click: () -> Unit) {
            v.visibility = if (text == null) View.GONE else View.VISIBLE
            if (text == null) return
            v.setText(text)
            v.foreground = raisedFg(ctx, 12f)
            press(v, 0.95f)
            v.setOnClickListener {
                d.dismiss()
                click()
            }
        }
        button(b.btnCancel, cancel, onCancel)
        button(b.btnOk, ok, onOk)
    }

    /** Прокручиваемый текст для окна; ссылки в нём открываются в браузере. */
    fun textBody(ctx: Context, text: CharSequence): View {
        val b = DialogTextBinding.inflate(LayoutInflater.from(ctx))
        b.tvDialog.text = text
        if (text is Spanned && text.getSpans(0, text.length, URLSpan::class.java).isNotEmpty()) b.tvDialog.movementMethod = LinkMovementMethod.getInstance()
        return b.root
    }

    fun info(ctx: Context, title: Int, text: CharSequence) = dialog(ctx, title, textBody(ctx, text))
}
