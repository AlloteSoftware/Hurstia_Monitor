package com.hurstia.monitor

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoinsTest {
    private val list = Coin.parseList("""{"coins":[
        {"tickers":["AAVE"],"name":"Aave"},{"tickers":["1000BONK","BONK","kBONK"],"name":"Bonk"},{"tickers":["BNB"],"name":"BNB"},
        {"tickers":["SCR"],"name":"Scroll"},{"tickers":["AVAX"],"name":"Avalanche"},{"tickers":["1000CAT","CAT"],"name":"Simon's Cat"}]}""")

    @Test fun plainTickers() {
        val want = mapOf("1000BONK" to "BONK", "kBONK" to "BONK", "1000000BABYDOGE" to "BABYDOGE", "1MBABYDOGE" to "BABYDOGE", "SHIB1000" to "SHIB",
            "1INCH" to "1INCH", "0G" to "0G", "2Z" to "2Z", "BROCCOLI714" to "BROCCOLI714", "KAVA" to "KAVA", "哈基米" to "哈基米", "10000SATS" to "SATS")
        want.forEach { (a, b) -> assertEquals(b, Coin.plain(a)) }
    }

    @Test fun chartLink() {
        assertEquals("https://www.tradingview.com/symbols/1000BONKUSDT.P/", Coin.chartUrl("1000BONK", "en"))
        assertEquals("https://br.tradingview.com/symbols/BTCUSDT.P/", Coin.chartUrl("BTC", "pt"))
        assertEquals(Coin.chartUrl("BTC", "en"), Coin.chartUrl("BTC", "sr"))
        assertNull(Coin.chartUrl("哈基米", "ru"))
    }

    @Test fun searchOrder() {
        assertEquals(listOf("BONK"), Coin.search(list, "kbonk").map { it.title })
        assertEquals(listOf("AVAX", "AAVE"), Coin.search(list, " av").map { it.title })
        assertEquals("CAT", Coin.search(list, "cat").first().title)
        assertEquals(listOf("SCR"), Coin.search(list, "scroll").map { it.title })
        assertEquals(0, Coin.search(list, "zzz").size)
        assertEquals(0, Coin.search(list, "  ").size)
    }

    @Test fun orderedByTurnover() {
        fun by(s: Sort) = Coin.ordered(list, s, mapOf("BNB" to 4, "BONK" to 30)).map { it.title }
        assertEquals(listOf("BNB", "BONK", "AAVE", "AVAX", "CAT", "SCR"), by(Sort.BIG))
        assertEquals(listOf("BONK", "BNB", "AAVE", "AVAX", "CAT", "SCR"), by(Sort.SMALL))      // без места — в конце и здесь
        assertNull(Coin.rank(list[0], emptyMap()))
    }

    @Test fun meRoundTrip() {
        val m = Me.parse(JSONObject("""{"email":"a@b.c","tier":"free","limits":{"about_day":60,"about_left":56},"device":{"id":"x","name":"Pixel"}}"""))
        val r = Me.parse(JSONObject(m.withLeft(55).json()))
        assertEquals(55, r.aboutLeft)
        assertEquals("Pixel", r.device)
    }

    @Test fun orderedByNameAndAge() {
        val l = Coin.parseList("""{"coins":[{"tickers":["OLD"],"name":"o","born":"2009-01"},{"tickers":["zNEW"],"name":"n","born":"2026-08"},
            {"tickers":["NONE"],"name":"x"},{"tickers":["YEAR"],"name":"y","born":"2017"},{"tickers":["ANEW"],"name":"a","born":"2026-08"}]}""")
        fun by(s: Sort) = Coin.ordered(l, s, emptyMap()).map { it.title }
        assertEquals(listOf("ANEW", "NONE", "OLD", "YEAR", "zNEW"), by(Sort.AZ))
        assertEquals(listOf("zNEW", "YEAR", "OLD", "NONE", "ANEW"), by(Sort.ZA))
        assertEquals(listOf("ANEW", "zNEW", "YEAR", "OLD", "NONE"), by(Sort.NEW))
        assertEquals(listOf("OLD", "YEAR", "ANEW", "zNEW", "NONE"), by(Sort.OLD))
        assertEquals(by(Sort.AZ), by(Sort.BIG))
    }

    @Test fun ownCoinsByTier() {
        assertEquals(listOf(1, 4, 4, 10, null, null), listOf(Coin.ownLimit(false, "15"), Coin.ownLimit(true, null), Coin.ownLimit(true, "free"),
            Coin.ownLimit(true, "5"), Coin.ownLimit(true, "10"), Coin.ownLimit(true, "15")))
        assertEquals(1, Coin.own(listOf("BTC", "SCR", "ETH")))
    }

    @Test fun holdForADay() {
        val hour = 3_600_000L
        val now = 1000 * hour
        assertEquals(null, Coin.holdLeft(0, now))                       // отмечена до появления срока
        assertEquals(1440, Coin.holdLeft(now, now))
        assertEquals(1439, Coin.holdLeft(now - 60_001, now))
        assertEquals(1, Coin.holdLeft(now - 24 * hour + 1, now))
        assertEquals(null, Coin.holdLeft(now - 24 * hour, now))
        assertEquals(null, Coin.holdLeft(now + hour, now))
    }

    @Test fun savedOrder() {
        // id мог быть сохранён под другим тикером той же монеты; незнакомые и повторные пропускаются
        assertEquals(listOf("SCR", "BONK", "BNB"), Coin.pick(list, listOf("SCR", "kBONK", "GONE", "1000BONK", "BNB")).map { it.title })
        val turnover = mapOf("BNB" to 4, "BONK" to 30)
        assertEquals(listOf("BNB", "BONK", "AAVE", "AVAX", "CAT", "SCR"), Coin.byHand(list, emptyList(), turnover).map { it.title })
        assertEquals(listOf("SCR", "AAVE", "BNB", "BONK", "AVAX", "CAT"), Coin.byHand(list, listOf("SCR", "AAVE"), turnover).map { it.title })
    }
}
