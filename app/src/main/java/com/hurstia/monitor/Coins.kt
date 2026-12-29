package com.hurstia.monitor

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

// Монеты: список для поиска (/v1/coins), карточка (/v1/about/…), аккаунт (/v1/me). Без Android-классов: проверяется тестом на ПК.

/** tickers — как монета называется на биржах: 1000BONK, BONK, kBONK. */
class Coin(val tickers: List<String>, val name: String) {
    /** По нему монета хранится в «Моих» и запрашивается у сервера. */
    val id: String get() = tickers[0]

    /** Тикер для экрана: без множителя. */
    val title: String = plain(tickers[0])

    val plains: List<String> = tickers.map { plain(it) }.distinct()

    companion object {
        private val lead = Regex("^(10{3,}|1M|k)(?=[A-Z])")
        private val tail = Regex("(?<=[A-Z])1000$")

        /** 1000BONK, kBONK → BONK; 1000000BABYDOGE, 1MBABYDOGE → BABYDOGE; SHIB1000 → SHIB. */
        fun plain(ticker: String): String = ticker.replace(lead, "").replace(tail, "")

        fun parseList(text: String): List<Coin> {
            val a = JSONObject(text).getJSONArray("coins")
            return (0 until a.length()).map { i ->
                val c = a.getJSONObject(i)
                Coin(c.getJSONArray("tickers").strings(), c.getString("name"))
            }
        }

        /** Сначала точный тикер, затем начало тикера, начало названия, начало слова в названии, вхождение. */
        fun search(all: List<Coin>, query: String): List<Coin> {
            val q = query.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) return emptyList()
            fun place(c: Coin): Int {
                val t = (c.tickers + c.plains).map { it.lowercase(Locale.ROOT) }
                val n = c.name.lowercase(Locale.ROOT)
                return when {
                    q in t -> 0
                    t.any { it.startsWith(q) } -> 1
                    n.startsWith(q) -> 2
                    n.split(' ', '-', '.', '(').any { it.startsWith(q) } -> 3
                    t.any { q in it } || q in n -> 4
                    else -> 9
                }
            }
            return all.map { place(it) to it }.filter { it.first < 9 }.sortedWith(compareBy({ it.first }, { it.second.title })).map { it.second }
        }

        /** Весь список: топ-100 по обороту, дальше по алфавиту. */
        fun ordered(all: List<Coin>, turnover: Map<String, Int>): List<Coin> =
            all.sortedWith(compareBy({ rank(it, turnover) ?: Int.MAX_VALUE }, { it.title.uppercase(Locale.ROOT) }))

        fun rank(c: Coin, turnover: Map<String, Int>): Int? = c.plains.firstNotNullOfOrNull { turnover[it] }
    }
}

class Tag(val label: String, val text: String, val note: String?)

/** Карточка монеты на одном языке; left — сколько новых описаний осталось сегодня. */
class About(val name: String, val text: String, val sector: String, val born: String?, val tags: List<Tag>, val left: Int) {
    companion object {
        fun parse(o: JSONObject): About {
            val t = o.getJSONArray("tags")
            return About(o.getString("name"), o.getString("about"), o.getJSONObject("sector").getString("label"),
                if (o.isNull("born")) null else o.getString("born").ifBlank { null },
                (0 until t.length()).map { i ->
                    val x = t.getJSONObject(i)
                    Tag(x.getString("label"), x.getString("text"), if (x.isNull("note")) null else x.getString("note").ifBlank { null })
                }, o.optInt("left"))
        }
    }
}

class Me(val email: String, val tier: String, val aboutDay: Int, val aboutLeft: Int, val device: String) {
    fun withLeft(left: Int) = Me(email, tier, aboutDay, left, device)

    fun json(): String = JSONObject().put("email", email).put("tier", tier)
        .put("limits", JSONObject().put("about_day", aboutDay).put("about_left", aboutLeft))
        .put("device", JSONObject().put("name", device)).toString()

    companion object {
        fun parse(o: JSONObject): Me {
            val l = o.getJSONObject("limits")
            return Me(o.getString("email"), o.getString("tier"), l.getInt("about_day"), l.getInt("about_left"), o.getJSONObject("device").getString("name"))
        }
    }
}

fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
