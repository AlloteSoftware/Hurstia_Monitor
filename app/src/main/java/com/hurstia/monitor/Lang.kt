package com.hurstia.monitor

import android.content.Context
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** Выбор языка, как в Terminal. Новый язык: строка сюда, в locales_config.xml и папка values-xx. */
object Lang {
    private val list = listOf("" to R.string.lang_system, "en" to R.string.lang_en, "ru" to R.string.lang_ru)

    private fun current(): Int {
        val set = AppCompatDelegate.getApplicationLocales()
        val lang = if (set.isEmpty) "" else set[0]?.language ?: ""
        return list.indexOfFirst { it.first == lang }.coerceAtLeast(0)
    }

    fun label(ctx: Context): String = ctx.getString(list[current()].second)

    fun choose(ctx: Context) {
        val checked = current()
        val names = list.map { ctx.getString(it.second) }.toTypedArray()
        Fmt.glass(AlertDialog.Builder(ctx)
            .setTitle(R.string.row_language)
            .setSingleChoiceItems(names, checked) { dialog, which ->
                dialog.dismiss()
                if (which != checked) {
                    val tag = list[which].first
                    // экран пересоздастся сам, выбор запомнит AppCompat
                    AppCompatDelegate.setApplicationLocales(
                        if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
                }
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .show())
    }
}
