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

    @Test fun searchOrder() {
        assertEquals(listOf("BONK"), Coin.search(list, "kbonk").map { it.title })
        assertEquals(listOf("AVAX", "AAVE"), Coin.search(list, " av").map { it.title })
        assertEquals("CAT", Coin.search(list, "cat").first().title)
        assertEquals(listOf("SCR"), Coin.search(list, "scroll").map { it.title })
        assertEquals(0, Coin.search(list, "zzz").size)
        assertEquals(0, Coin.search(list, "  ").size)
    }

    @Test fun orderedByTurnover() {
        val o = Coin.ordered(list, mapOf("BNB" to 4, "BONK" to 30))
        assertEquals(listOf("BNB", "BONK", "AAVE", "AVAX", "CAT", "SCR"), o.map { it.title })
        assertNull(Coin.rank(list[0], emptyMap()))
    }

    @Test fun meRoundTrip() {
        val m = Me.parse(JSONObject("""{"email":"a@b.c","tier":"free","limits":{"about_day":60,"about_left":56},"device":{"id":"x","name":"Pixel"}}"""))
        val r = Me.parse(JSONObject(m.withLeft(55).json()))
        assertEquals(55, r.aboutLeft)
        assertEquals("Pixel", r.device)
    }
}
