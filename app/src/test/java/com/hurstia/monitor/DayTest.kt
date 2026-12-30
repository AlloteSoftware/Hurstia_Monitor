package com.hurstia.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Разбор пакета дня и ближайший порог. Запуск в Android Studio: правой кнопкой на файле → Run. */
class DayTest {
    private val sunday = """
      {"schema":"hurstia-package/1","method":"HM-v1","day":"2026-12-27","generated_at":"2026-12-28T08:20:52+00:00",
       "index":{"regime":{"code":"trends_diverging","name":"TRENDS DIVERGING","days":528,"since":"2025-07-18","changed":false,"prev":null},
        "pending":null,"breadth":{"value":0.41,"pct":41},"fission":{"value":0.4375,"word":"high"},"unison":{"value":0.5712,"word":"low"},
        "breakaway":{"value":1.7359,"norm":1.6042,"word":"near"}},
       "phrase":{"keys":{"regime":"trends_diverging","pending":null,"breadth":"balanced","majors_pos":"lag","majors_move":"flat"},"text_en":"x"},
       "majors":[{"symbol":"BTC","rank":75,"rank_7":80,"delta_7d":5,"hz":-0.32},{"symbol":"NEW","rank":12,"rank_7":null,"delta_7d":null,"hz":0.1}],
       "universe":{"size":100,"coins":[{"symbol":"BTC","turnover_rank":1},{"symbol":"1000PEPE","turnover_rank":9}]},
       "thresholds":{"fission_word":[0.14,0.24],"unison_word":[0.7,0.8],"breadth_word":[0.4,0.6],
        "regime":{"fission_entry":0.19,"unison_entry_low":0.75,"unison_entry_high":0.8,"unison_exit":0.77,"fission_exit":0.17,"mode":"hyst"}},
       "week":{"momentum":{"value":-0.1504,"top_n":20,"days":7,"norm":{"mean":0.0167,"pos":0.5768,"weeks":121}},
        "groups":{"window_days":40,"rows":[{"name":"DeFi+L2","share":0.05,"delta_7d_pp":null,"coins":["OP","LDO"]},{"name":"Majors","share":0.78,"delta_7d_pp":-1.55,"coins":["BTC","ETH"]}],"hidden":2,"moves":[]}}}"""

    private val lim = Limits(0.19, 0.17, 0.75, 0.80, 0.77)

    @Test fun turnoverOfAllCoins() {
        val d = Day.parse(sunday.replace("\"universe\":{", "\"universe\":{\"turnover\":{\"d30\":[\"BTC\",\"SCR\",\"1000BONK\",\"BONK\"]},"))
        assertEquals(mapOf("BTC" to 1, "SCR" to 2, "BONK" to 3), d.turnover)          // полный список главнее первых 100
    }

    @Test fun parsesSunday() {
        val d = Day.parse(sunday)
        assertEquals(LocalDate.of(2026, 12, 27), d.date)
        assertEquals(d.date, d.weekEnd)
        assertEquals(41, d.breadthPct)
        assertNull(d.breadthWord)
        assertEquals(-0.1504, d.momentum!!.value, 1e-9)
        assertEquals(0.0167, d.momentum!!.norm!!, 1e-9)
        assertEquals(75, d.majors[0].rank)
        assertEquals(9, d.turnover["PEPE"])
        assertNull(d.majors[1].delta7)
        assertNull(d.pending)
        assertEquals(4, d.groups!!.count)                                               // две в списке и две мелкие
        assertEquals(listOf("BTC", "ETH"), d.groups!!.top)                              // самая большая — по доле, а не первая
    }

    @Test fun groupsMayBeMissing() {
        assertNull(Day.parse(sunday.replace("\"groups\":{", "\"groups\":null,\"x\":{")).groups)
        assertNull(Day.parse(sunday.replace(Regex("\"rows\":\\[.*?}],\"hidden\":2"), "\"rows\":[],\"hidden\":0")).groups)
    }

    @Test fun pendingIsRead() {
        val p = Day.parse(sunday.replace("\"pending\":null,\"breadth\":\"bal", "\"pending\":{\"to\":\"mixed\",\"n\":2,\"of\":3},\"breadth\":\"bal")).pending!!
        assertEquals("mixed 2 3", "${p.to} ${p.days} ${p.of}")
    }

    @Test fun parsesWeekday() {
        val d = Day.parse(sunday.replace("2026-12-27\"", "2026-12-30\"").replace("\"week\"", "\"other\""))
        assertNull(d.momentum)
        assertNull(d.groups)
        assertEquals(LocalDate.of(2026, 12, 27), d.weekEnd)
    }

    @Test(expected = NewSchema::class) fun refusesNewSchema() { Day.parse(sunday.replace("package/1", "package/2")) }

    @Test fun thresholdOfTrends() {
        val t = Day.parse(sunday).threshold!!
        assertTrue(t.isUnison)
        assertEquals(0.77, t.at, 1e-9)
        assertEquals(0.1988, t.left, 1e-4)
        assertFalse(Day.nearest("trends_diverging", 0.18, 0.40, lim)!!.isUnison)
    }

    @Test fun thresholdOfUnisonAndMixed() {
        val u = Day.nearest("unison_market", 0.10, 0.84, lim)!!
        assertEquals(0.07, u.left, 1e-9)
        val toUnison = Day.nearest("mixed", 0.10, 0.79, lim)!!
        assertEquals(0.80, toUnison.at, 1e-9)
        val toTrends = Day.nearest("mixed", 0.185, 0.60, lim)!!
        assertFalse(toTrends.isUnison)
        assertEquals(0.005, toTrends.left, 1e-9)
        assertNull(Day.nearest("warming_up", 0.1, 0.1, lim))
    }

    @Test fun regimeChangeIsNoticedOnce() {
        val d = Day.parse(sunday)
        assertFalse(Notices.regimeChanged(null, null, d))                               // первый запуск — точка отсчёта
        assertFalse(Notices.regimeChanged("trends_diverging", "2026-12-20", d))
        assertTrue(Notices.regimeChanged("mixed", "2026-12-20", d))
        assertFalse(Notices.regimeChanged("mixed", "2026-12-27", d))                    // этот день уже видели
    }
}
