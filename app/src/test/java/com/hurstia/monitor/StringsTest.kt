package com.hurstia.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Переводы: в каждом языке те же строки и те же подстановки, что в английском, языки совпадают со списком. Запускать после правки текстов. */
class StringsTest {
    private val res = File("src/main/res")

    private fun parse(f: File) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).documentElement

    private fun strings(folder: String): Map<String, String> {
        val all = parse(File(res, "$folder/strings.xml")).getElementsByTagName("string")
        return (0 until all.length).map { all.item(it) as Element }.filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private val folders = res.list()!!.filter { it.startsWith("values-") && File(res, "$it/strings.xml").exists() }.sorted()

    @Test fun everyLanguageIsComplete() {
        val en = strings("values")
        val arg = Regex("%\\d\\$[ds]")
        fun args(s: String) = arg.findAll(s).map { it.value }.sorted().toList()
        folders.forEach { f ->
            val t = strings(f)
            assertEquals(f, en.keys, t.keys)
            t.forEach { (k, v) ->
                assertTrue("$f/$k", v.isNotBlank())
                assertEquals("$f/$k", args(en.getValue(k)), args(v))
            }
        }
    }

    @Test fun languagesMatchTheList() {
        val list = parse(File(res, "xml/locales_config.xml")).getElementsByTagName("locale")
        val tags = (0 until list.length).map { (list.item(it) as Element).getAttribute("android:name").substringBefore('-') }
        assertEquals(tags.toSet() - "en", folders.map { strings(it).getValue("lang_tag") }.toSet())
        assertEquals(strings("values-sr"), strings("values-b+sr+Latn"))
    }

    @Test fun datesAreReadable() {
        (folders + "values").forEach { f ->
            val s = strings(f)
            val d = DateTimeFormatter.ofPattern(s.getValue("date_pattern"), Locale.forLanguageTag(s.getValue("lang_tag"))).format(LocalDate.of(2026, 12, 28))
            assertTrue("$f $d", "28" in d)
        }
    }
}
