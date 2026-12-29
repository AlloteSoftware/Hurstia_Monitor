package com.hurstia.monitor

import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import org.json.JSONArray
import org.json.JSONException

/** «Мои монеты»: Coin.id в порядке добавления. Хранятся только на телефоне. */
object Mine {
    private const val KEY = "coins"
    private val live = MutableLiveData<List<String>>()
    private var ready = false

    fun list(ctx: Context): LiveData<List<String>> {
        if (!ready) {
            ready = true
            live.value = try {
                JSONArray(prefs(ctx).getString(KEY, null) ?: "[]").strings()
            } catch (e: JSONException) {
                emptyList()
            }
        }
        return live
    }

    fun has(ctx: Context, id: String): Boolean = id in list(ctx).value.orEmpty()

    fun toggle(ctx: Context, id: String) {
        val old = list(ctx).value.orEmpty()
        val new = if (id in old) old - id else old + id
        prefs(ctx).edit { putString(KEY, JSONArray(new).toString()) }
        live.value = new
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("mine", Context.MODE_PRIVATE)
}
