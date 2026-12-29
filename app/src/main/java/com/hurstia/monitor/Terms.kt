package com.hurstia.monitor

import android.app.Activity
import android.content.Context
import android.text.TextUtils
import androidx.core.content.edit

/** Условия использования: окно при первом запуске и строка в «Профиле». Полные тексты — на сайте. */
object Terms {
    /** Поднять, если условия изменились по существу: окно появится ещё раз у всех. */
    private const val VERSION = 1

    fun ask(a: Activity) {
        val prefs = a.getSharedPreferences("terms", Context.MODE_PRIVATE)
        if (prefs.getInt("accepted", 0) >= VERSION) return
        Fmt.dialog(a, R.string.terms_title, Fmt.textBody(a, text(a, R.string.terms_agree)),
            ok = R.string.terms_accept, cancel = R.string.terms_exit, must = true, onCancel = { a.finish() }) {
            prefs.edit { putInt("accepted", VERSION) }
        }
    }

    fun show(ctx: Context) = Fmt.info(ctx, R.string.row_terms, text(ctx, R.string.terms_docs))

    private fun text(ctx: Context, end: Int): CharSequence = TextUtils.concat(ctx.getText(R.string.terms_text), "\n\n", ctx.getText(end))
}
