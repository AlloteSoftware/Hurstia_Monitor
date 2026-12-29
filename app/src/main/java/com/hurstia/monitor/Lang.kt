package com.hurstia.monitor

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.ArrayAdapter
import android.widget.ListView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Выбор языка, как в Terminal. Новый язык: строка сюда, в locales_config.xml и папка values-xx.
 * Сербский лежит в двух одинаковых папках: b+sr+Latn — выбранный здесь, sr — для телефонов на сербской кириллице.
 */
object Lang {
    private val list = listOf(
        "" to R.string.lang_system,
        "en" to R.string.lang_en,
        "ru" to R.string.lang_ru,
        "es" to R.string.lang_es,
        "fr" to R.string.lang_fr,
        "tr" to R.string.lang_tr,
        "zh" to R.string.lang_zh,
        "sr-Latn" to R.string.lang_sr,
        "pt" to R.string.lang_pt,
        "vi" to R.string.lang_vi,
        "id" to R.string.lang_id,
        "ko" to R.string.lang_ko,
        "uk" to R.string.lang_uk,
        "de" to R.string.lang_de,
    )

    private fun current(): Int {
        val lang = chosen().substringBefore('-')
        return list.indexOfFirst { it.first.substringBefore('-') == lang }.coerceAtLeast(0)
    }

    /** Тег выбранного языка, "" — как в системе. Не Locale.language: у индонезийского там старый код in. */
    private fun chosen(): String = AppCompatDelegate.getApplicationLocales()[0]?.toLanguageTag().orEmpty()

    /** Запомнить выбор для [context]; вызывать из окна: до его создания AppCompat выбора ещё не знает. */
    fun remember(ctx: Context) = prefs(ctx).edit { putString(KEY, chosen()) }

    /** Контекст с языком приложения для работы без окна (уведомления). С Android 13 язык ставит сама система. */
    fun context(ctx: Context): Context {
        val tag = prefs(ctx).getString(KEY, "").orEmpty()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || tag.isEmpty()) return ctx
        return ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
    }

    private const val KEY = "tag"
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("lang", Context.MODE_PRIVATE)

    fun label(ctx: Context): String = ctx.getString(list[current()].second)

    /** Нажатие на строку только переставляет отметку, язык меняет «ОК». */
    fun choose(ctx: Context) {
        val old = current()
        val names = ListView(ctx)
        names.divider = null
        names.choiceMode = ListView.CHOICE_MODE_SINGLE
        // свои строки ниже стандартных 48dp: все языки помещаются на экран без прокрутки
        names.adapter = ArrayAdapter(ctx, R.layout.item_language, list.map { ctx.getString(it.second) })
        names.setItemChecked(old, true)
        Fmt.dialog(ctx, R.string.row_language, names, cancel = R.string.btn_cancel) {
            val new = names.checkedItemPosition
            if (new != old && new in list.indices) {
                val tag = list[new].first
                // экран пересоздастся сам, выбор запомнит AppCompat
                AppCompatDelegate.setApplicationLocales(
                    if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
            }
        }
    }
}
