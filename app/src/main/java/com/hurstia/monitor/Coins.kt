package com.hurstia.monitor

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

// Монеты: список для поиска (/v1/coins), карточка (/v1/about/…), аккаунт (/v1/me). Без Android-классов: проверяется тестом на ПК.

/** tickers — как монета называется на биржах: 1000BONK, BONK, kBONK; born — дата запуска: 2024-10 или 2024. */
class Coin(val tickers: List<String>, val name: String, val born: String? = null) {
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

        /** Страница монеты на TradingView. Биржа не указана: сайт сам берёт ту, где монета торгуется. Тикеров иероглифами там нет. */
        fun chartUrl(id: String, lang: String): String? =
            if (id.all { it.code < 128 }) "https://${chartSite[lang] ?: "www"}.tradingview.com/symbols/${id}USDT.P/" else null

        /** Язык приложения → их языковая версия (проверено 29.12.2026). Сербской и украинской у них нет: откроется английская. */
        private val chartSite = mapOf("ru" to "ru", "es" to "es", "fr" to "fr", "tr" to "tr", "de" to "de", "id" to "id",
            "pt" to "br", "vi" to "vn", "ko" to "kr", "zh" to "cn")

        fun parseList(text: String): List<Coin> {
            val a = JSONObject(text).getJSONArray("coins")
            return (0 until a.length()).map { i ->
                val c = a.getJSONObject(i)
                Coin(c.getJSONArray("tickers").strings(), c.getString("name"), c.optString("born").ifEmpty { null })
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

        /** Равные и без нужного числа — по алфавиту; монеты без числа всегда в конце. */
        fun ordered(all: List<Coin>, sort: Sort, turnover: Map<String, Int>): List<Coin> {
            val az = all.sortedBy { it.title.uppercase(Locale.ROOT) }
            return when (sort) {
                Sort.AZ -> az
                Sort.ZA -> az.reversed()
                Sort.NEW -> az.sortedWith(compareBy(nullsLast(reverseOrder())) { it.born })
                Sort.OLD -> az.sortedWith(compareBy(nullsLast(naturalOrder())) { it.born })
                Sort.BIG -> az.sortedWith(compareBy(nullsLast(naturalOrder())) { rank(it, turnover) })
                Sort.SMALL -> az.sortedWith(compareBy(nullsLast(reverseOrder())) { rank(it, turnover) })
            }
        }

        /** Монеты по сохранённым id, в том же порядке. id мог быть сохранён под другим тикером той же монеты. */
        fun pick(all: List<Coin>, ids: List<String>): List<Coin> {
            val by = HashMap<String, Coin>()
            all.forEach { c -> c.tickers.forEach { by.putIfAbsent(it, c) } }
            return ids.mapNotNull { by[it] }.distinct()
        }

        /** Ручной порядок: сначала расставленные, за ними остальные по обороту. */
        fun byHand(all: List<Coin>, hand: List<String>, turnover: Map<String, Int>): List<Coin> {
            val first = pick(all, hand)
            return first + ordered(all - first.toSet(), Sort.BIG, turnover)
        }

        /** Описание открыто без регистрации (на сервере тот же список — FREE_COINS). */
        private val OPEN = listOf("BTC", "ETH")

        fun isOpen(id: String): Boolean = id in OPEN

        /** Сколько своих монет даёт тариф сверх открытых всем; null — без лимита (hurstia_tiers.md §2.2). */
        fun ownLimit(bound: Boolean, tier: String?): Int? = when {
            !bound -> 1
            tier == null || tier == "free" -> 4
            tier == "5" -> 10
            else -> null
        }

        /** Без аккаунта отмеченная монета держится столько часов. */
        const val HOLD_HOURS = 24

        /** Сколько минут ещё держится монета, отмеченная в [since]; null — уже можно снять. */
        fun holdLeft(since: Long, now: Long): Int? {
            if (since > now) return null                                            // часы телефона перевели назад
            val left = since + HOLD_HOURS * 3_600_000L - now
            return if (left > 0) ((left + 59_999) / 60_000).toInt() else null
        }

        /** Сколько из отмеченных идёт в счёт лимита. */
        fun own(ids: List<String>): Int = ids.count { !isOpen(it) }

        fun rank(c: Coin, turnover: Map<String, Int>): Int? = c.plains.firstNotNullOfOrNull { turnover[it] }
    }
}

/** Порядок списка: алфавит, дата запуска, место по обороту — в обе стороны. */
enum class Sort { AZ, ZA, OLD, NEW, BIG, SMALL }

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
