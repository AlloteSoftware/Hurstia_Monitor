package com.hurstia.monitor

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import org.json.JSONArray
import org.json.JSONException

/** Список монет (Coin.id) в своём порядке. Хранится только на телефоне. */
open class Saved(private val file: String, private val initial: List<String> = emptyList()) {
    private val live = MutableLiveData<List<String>>()
    private var ready = false

    fun list(ctx: Context): LiveData<List<String>> {
        if (!ready) {
            ready = true
            val text = prefs(ctx).getString(KEY, null)
            live.value = try {
                if (text == null) initial else JSONArray(text).strings()
            } catch (e: JSONException) {
                initial
            }
        }
        return live
    }

    fun now(ctx: Context): List<String> = list(ctx).value.orEmpty()

    fun has(ctx: Context, id: String): Boolean = id in now(ctx)

    fun toggle(ctx: Context, id: String) = set(ctx, if (has(ctx, id)) now(ctx) - id else now(ctx) + id)

    fun set(ctx: Context, ids: List<String>) {
        list(ctx)                                               // иначе первое чтение затёрло бы новое
        prefs(ctx).edit { putString(KEY, JSONArray(ids).toString()) }
        live.value = ids
    }

    /** Новый порядок [coins]; монеты, которых сейчас нет в списке сервера, остаются в конце. */
    fun order(ctx: Context, coins: List<Coin>) {
        val shown = coins.flatMap { it.tickers }.toSet()
        set(ctx, coins.map { it.id } + now(ctx).filter { it !in shown })
    }

    protected fun prefs(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE)

    private companion object {
        const val KEY = "coins"
    }
}

/** «Мои монеты» — звёздочка. Без аккаунта — одна, снять её можно через Coin.HOLD_HOURS. */
object Mine : Saved("mine") {
    /** Место по тарифу; null — без лимита. */
    fun limit(): Int? = Coin.ownLimit(Account.now.bound, Account.now.me?.tier)

    fun canAdd(ctx: Context, id: String): Boolean = Coin.isOpen(id) || limit()?.let { Coin.own(now(ctx)) < it } ?: true

    /** Без аккаунта: сколько минут ещё нельзя снять свою монету; null — можно. */
    fun hold(ctx: Context): Int? = if (Account.now.bound || Coin.own(now(ctx)) == 0) null else
        Coin.holdLeft(prefs(ctx).getLong("since", 0), System.currentTimeMillis())

    fun add(ctx: Context, id: String) {
        if (!Coin.isOpen(id)) prefs(ctx).edit { putLong("since", if (Account.now.bound) 0 else System.currentTimeMillis()) }
        toggle(ctx, id)
    }

    /** Только для отладочной сборки: монета остаётся, снять её можно сразу. */
    fun release(ctx: Context) = prefs(ctx).edit { putLong("since", 0) }
}

/** Закреплённые — булавка: стоят над остальными при любой сортировке. */
object Pins : Saved("pins", listOf("BTC", "ETH"))

/** Порядок остальных монет в режиме «Вручную»; пусто — ничего ещё не двигали, порядок по обороту. */
object Hand : Saved("hand")
