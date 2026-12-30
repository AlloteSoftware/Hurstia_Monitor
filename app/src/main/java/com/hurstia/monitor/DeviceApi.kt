package com.hurstia.monitor

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale

/** Отказ сервера с кодом из hurstia_monitor.md §3.5: token, other, devices, limit… */
class ApiFail(val status: Int, val code: String, val body: JSONObject) : IOException("$status $code")

/** Ключ устройства: на телефоне — Android Keystore (DeviceKey), в проверке на ПК — обычный. */
interface Signer {
    /** Открытый ключ, SPKI. */
    val spki: ByteArray

    /** SHA256withECDSA, подпись в DER. */
    fun sign(data: ByteArray): ByteArray
}

/** Привязка устройства и запросы с подписью; без аккаунта — описания нескольких монет (guestAbout), без подписи — только открытые монеты (hurstia_monitor.md §3.5). Вызывать не из главного потока. */
class DeviceApi(private val signer: Signer, private val base: String = SITE) {
    private val key = b64(signer.spki)

    /** Первые 32 знака sha256 открытого ключа: сервер считает так же. */
    val id: String = MessageDigest.getInstance("SHA-256").digest(signer.spki).joinToString("") { "%02x".format(it) }.take(32)

    @Volatile private var clock = 0L        // на сколько секунд часы сервера впереди наших

    /** Меняет одноразовый токен с сайта на привязку ключа. Ответ потерялся в дороге — спрашиваем /v1/me: вдруг привязка прошла. */
    fun bind(token: String, name: String, hw: String) {
        val t = token.uppercase(Locale.ROOT).filterNot { it.isWhitespace() || it == '-' }
        if (t.length != 12) throw ApiFail(400, "token", JSONObject())
        val body = JSONObject().put("token", t).put("name", name.take(60)).put("key", key).put("hw", hw)
            .put("sign", sign("HURSTIA1\nBIND\n$t\n$key\n$hw"))
        try {
            call(base, "POST", "/v1/device", emptyMap(), body.toString())
        } catch (e: ApiFail) {
            throw e
        } catch (e: IOException) {
            try { me() } catch (e2: Exception) { throw e }
        }
    }

    fun me(): Me = Me.parse(get("/v1/me"))

    fun about(coin: String, lang: String): JSONObject =
        get(aboutPath(coin, lang))

    /** Без аккаунта: сервер считает монеты по метке устройства [hw]; предел — отказ "guest". */
    fun guestAbout(coin: String, lang: String, hw: String): JSONObject {
        val path = aboutPath(coin, lang)
        return timed { t ->
            call(base, "GET", path, mapOf("X-Hurstia-Key" to key, "X-Hurstia-Hw" to hw, "X-Hurstia-Time" to t,
                "X-Hurstia-Sign" to sign("HURSTIA1\nGUEST\n$path\n$t\n$key\n$hw")), null)
        }
    }

    private fun get(path: String): JSONObject = timed { t ->
        call(base, "GET", path, mapOf("X-Hurstia-Device" to id, "X-Hurstia-Time" to t,
            "X-Hurstia-Sign" to sign("HURSTIA1\nGET\n$path\n$t\n$id")), null)
    }

    private fun timed(ask: (String) -> JSONObject): JSONObject {
        fun once() = ask((System.currentTimeMillis() / 1000 + clock).toString())
        return try {
            once()
        } catch (e: ApiFail) {
            if (e.code != "time") throw e
            clock = e.body.getLong("now") - System.currentTimeMillis() / 1000       // часы телефона ушли: берём время сервера
            once()
        }
    }

    private fun sign(text: String) = b64(signer.sign(text.toByteArray()))

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)

    companion object {
        private const val SITE = "https://hurstia.com"

        /** Описание монеты, открытой всем (Coin.isOpen): без ключа и лимита. */
        fun openAbout(coin: String, lang: String, base: String = SITE): JSONObject = call(base, "GET", aboutPath(coin, lang), emptyMap(), null)

        private fun aboutPath(coin: String, lang: String) = "/v1/about/" + URLEncoder.encode(coin, "UTF-8").replace("+", "%20") + "?lang=" + lang

        private fun call(base: String, method: String, path: String, headers: Map<String, String>, body: String?): JSONObject {
            val c = URL(base + path).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 15_000
                c.readTimeout = 20_000
                c.useCaches = false
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = c.responseCode
                val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                val o = try { JSONObject(text) } catch (e: JSONException) { throw ApiFail(code, "server", JSONObject()) }
                if (code != HttpURLConnection.HTTP_OK) throw ApiFail(code, o.optString("error", "server"), o)
                return o
            } finally {
                c.disconnect()
            }
        }
    }
}
