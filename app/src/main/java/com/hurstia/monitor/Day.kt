package com.hurstia.monitor

import org.json.JSONException
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.max

// Пакет дня (/v1/today, /v1/day/<дата>), то, что нужно экрану «Рынок». Без Android-классов: проверяется тестом на ПК.

/** Сервер перешёл на новый формат, эта версия приложения его не знает. */
class NewSchema(found: String) : Exception(found)

class Metric(val value: Double, val word: String?)

class Major(val symbol: String, val rank: Int?, val delta7: Int?)

/** Итог недели: сильные минус слабые; norm — обычное значение для режима (доли, 0.017 = 1.7%). */
class Momentum(val value: Double, val norm: Double?)

/** Режим [to] ждёт подтверждения: [days] дней из [of]. */
class Pending(val to: String, val days: Int, val of: Int)

/** Группы монет, которые ходят вместе (раз в неделю): сколько их и главные монеты самой большой. */
class Groups(val count: Int, val top: List<String>)

class Limits(val fissionEntry: Double, val fissionExit: Double,
             val unisonEntryLow: Double, val unisonEntryHigh: Double, val unisonExit: Double)

/** Ближайший порог смены режима: at — порог, left — сколько до него, closeness — 0…1, у порога 1. */
class Threshold(val isUnison: Boolean, val at: Double, val left: Double, val closeness: Double)

class Day(
    val date: LocalDate,
    val method: String,
    val regimeCode: String,
    val regimeName: String,
    val regimeDays: Int,
    val breadthPct: Int,
    val breadthWord: String?,
    val fission: Metric,
    val unison: Metric,
    val breakaway: Metric?,
    val pending: Pending?,
    val phraseEn: String,
    val majors: List<Major>,
    val limits: Limits?,
    val momentum: Momentum?,        // есть только в пакете за воскресенье, как и groups
    val groups: Groups?,
    val turnover: Map<String, Int>, // монета (Coin.plain) → место по обороту за 30 дней среди всех монет
) {
    /** Воскресенье, которым кончилась последняя посчитанная неделя. */
    val weekEnd: LocalDate get() = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

    val threshold: Threshold? get() = limits?.let { nearest(regimeCode, fission.value, unison.value, it) }

    companion object {
        const val SCHEMA = "hurstia-package/1"

        @Throws(JSONException::class, NewSchema::class)
        fun parse(text: String): Day {
            val o = JSONObject(text)
            val schema = o.getString("schema")
            if (schema != SCHEMA) throw NewSchema(schema)
            val ix = o.getJSONObject("index")
            val rg = ix.getJSONObject("regime")
            val br = ix.getJSONObject("breadth")
            val th = o.optJSONObject("thresholds")
            val mj = o.getJSONArray("majors")
            return Day(
                date = LocalDate.parse(o.getString("day")),
                method = o.getString("method"),
                regimeCode = rg.getString("code"),
                regimeName = rg.getString("name"),
                regimeDays = rg.getInt("days"),
                breadthPct = br.getInt("pct"),
                breadthWord = th?.optJSONArray("breadth_word")?.let {
                    val v = br.getDouble("value")
                    if (v <= it.getDouble(0)) "low" else if (v >= it.getDouble(1)) "high" else null
                },
                fission = metric(ix.getJSONObject("fission")),
                unison = metric(ix.getJSONObject("unison")),
                breakaway = ix.optJSONObject("breakaway")?.takeIf { !it.isNull("value") }?.let { metric(it) },
                pending = o.optJSONObject("phrase")?.optJSONObject("keys")?.optJSONObject("pending")?.let { p ->
                    p.str("to")?.let { Pending(it, p.optInt("n"), p.optInt("of")) }
                },
                phraseEn = o.optJSONObject("phrase")?.str("text_en") ?: "",
                majors = (0 until mj.length()).map { i ->
                    val m = mj.getJSONObject(i)
                    Major(m.getString("symbol"), m.int("rank"), m.int("delta_7d"))
                },
                limits = th?.optJSONObject("regime")?.let {
                    Limits(it.getDouble("fission_entry"), it.getDouble("fission_exit"),
                        it.getDouble("unison_entry_low"), it.getDouble("unison_entry_high"), it.getDouble("unison_exit"))
                },
                momentum = o.optJSONObject("week")?.optJSONObject("momentum")?.takeIf { !it.isNull("value") }?.let { m ->
                    Momentum(m.getDouble("value"), m.optJSONObject("norm")?.takeIf { !it.isNull("mean") }?.getDouble("mean"))
                },
                groups = o.optJSONObject("week")?.optJSONObject("groups")?.let { groups(it) },
                turnover = o.optJSONObject("universe")?.let { turnover(it) } ?: emptyMap(),
            )
        }

        /** d30 — все монеты по порядку (пакеты с xpost 1.22.22, сайт 1.50); в прежних есть только первые 100. */
        private fun turnover(u: JSONObject): Map<String, Int> {
            val place = LinkedHashMap<String, Int>()
            val all = u.optJSONObject("turnover")?.optJSONArray("d30")?.strings()
            all?.forEachIndexed { i, s -> place.putIfAbsent(Coin.plain(s), i + 1) }
            if (all == null) u.optJSONArray("coins")?.let { a ->
                for (i in 0 until a.length()) a.getJSONObject(i).let { place[Coin.plain(it.getString("symbol"))] = it.getInt("turnover_rank") }
            }
            return place
        }

        private fun metric(o: JSONObject) = Metric(o.getDouble("value"), o.str("word"))

        /** hidden — мелкие группы, которых нет в rows. Самая большая — по доле оборота, порядок строк не важен. */
        private fun groups(o: JSONObject): Groups? {
            val a = o.optJSONArray("rows") ?: return null
            val rows = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("name") != "none" }
            val top = rows.maxByOrNull { it.optDouble("share", 0.0) }?.optJSONArray("coins")?.strings().orEmpty()
            return if (top.isEmpty()) null else Groups(rows.size + o.optInt("hidden"), top)
        }

        private fun JSONObject.str(name: String): String? = if (isNull(name)) null else getString(name)
        private fun JSONObject.int(name: String): Int? = if (isNull(name)) null else getInt(name)

        /**
         * Ближайший порог смены режима. Действующий режим держится по мягким порогам (exit), новый включается по жёстким (entry).
         * Fission и Unison в разных масштабах, поэтому «ближе» — по отношению показателя к порогу, а не по разности.
         */
        fun nearest(code: String, fission: Double, unison: Double, l: Limits): Threshold? {
            fun up(isU: Boolean, v: Double, at: Double) = Threshold(isU, at, max(at - v, 0.0), (v / at).coerceIn(0.0, 1.0))
            fun down(isU: Boolean, v: Double, at: Double) =
                Threshold(isU, at, max(v - at, 0.0), if (v <= at) 1.0 else (at / v).coerceIn(0.0, 1.0))
            return when (code) {
                "unison_market" -> down(true, unison, l.unisonExit)
                "trends_diverging" -> listOf(up(true, unison, l.unisonExit), down(false, fission, l.fissionExit)).maxBy { it.closeness }
                "mixed" -> {
                    // в TRENDS DIVERGING нужны оба условия сразу: считаем по тому, которое дальше
                    val trends = listOf(up(false, fission, l.fissionEntry), down(true, unison, l.unisonEntryLow)).minBy { it.closeness }
                    listOf(up(true, unison, l.unisonEntryHigh), trends).maxBy { it.closeness }
                }
                else -> null
            }
        }
    }
}
