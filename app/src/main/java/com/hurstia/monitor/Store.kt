package com.hurstia.monitor

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Сервер ответил отказом. */
class HttpFail(val code: Int) : IOException("HTTP $code")

/**
 * Ответы https://hurstia.com/v1/… с памятью на диске: последний хороший ответ и его ETag лежат в одном файле
 * (первая строка — ETag, дальше тело). Файл меняется, только если новый ответ разобрался. Вызывать не из главного потока.
 */
class Store(private val dir: File, private val base: String = "https://hurstia.com") {

    /** Сохранённый ответ или null; испорченный файл удаляется. */
    fun <T> saved(path: String, parse: (String) -> T): T? {
        val body = read(path)?.second ?: return null
        return try {
            parse(body)
        } catch (e: Exception) {
            file(path).delete()
            null
        }
    }

    /** Свежий ответ. Нет сети — IOException, отказ сервера — HttpFail, не разобрался — исключение parse. */
    fun <T> fetch(path: String, parse: (String) -> T): T {
        val old = read(path)
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", "application/json")
            if (old != null && old.first.isNotEmpty()) c.setRequestProperty("If-None-Match", old.first)
            val code = c.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED && old != null) {
                return try {
                    parse(old.second)
                } catch (e: Exception) {
                    file(path).delete()     // следующий запрос уйдёт без ETag и получит тело целиком
                    throw e
                }
            }
            if (code != HttpURLConnection.HTTP_OK) throw HttpFail(code)
            val body = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val value = parse(body)
            write(path, c.getHeaderField("ETag").orEmpty(), body)
            return value
        } finally {
            c.disconnect()
        }
    }

    /** Удаляет сохранённые прошлые дни, кроме [keep]. */
    fun forgetDays(keep: String) {
        val name = file(keep).name
        dir.listFiles()?.filter { it.name.startsWith("v1_day_") && it.name != name }?.forEach { it.delete() }
    }

    private fun file(path: String) = File(dir, path.trim('/').replace('/', '_'))

    private fun read(path: String): Pair<String, String>? {
        val text = try { file(path).readText() } catch (e: IOException) { return null }
        val i = text.indexOf('\n')
        return if (i < 0) null else text.substring(0, i) to text.substring(i + 1)
    }

    /** Место на диске кончилось — живём без сохранения, ответ всё равно показываем. */
    private fun write(path: String, etag: String, body: String) {
        val f = file(path)
        val tmp = File(dir, f.name + ".tmp")
        synchronized(lock) { try {
            dir.mkdirs()
            tmp.writeText(etag + "\n" + body)
            if (!tmp.renameTo(f)) tmp.delete()
        } catch (e: IOException) {
            tmp.delete()
        } }
    }

    companion object {
        const val TODAY = "/v1/today"
        private val lock = Any()        // экран и проверка для уведомлений могут писать один файл
    }
}
