package com.hurstia.monitor

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** bound — устройство подключено к аккаунту; me — что известно об аккаунте с последнего ответа. */
class AccountState(val bound: Boolean, val me: Me?)

/** Аккаунт на этом устройстве, один на всё приложение: привязка, тариф, описания монет с памятью на диске. */
@SuppressLint("StaticFieldLeak")        // хранится только applicationContext
object Account {
    private const val KEEP_MS = 7 * 24 * 3600 * 1000L       // описание старше недели обновляется, если есть сеть
    private lateinit var app: Context
    private var api: DeviceApi? = null
    private val live = MutableLiveData<AccountState>()
    val state: LiveData<AccountState> get() = live

    @Volatile var now = AccountState(false, null)
        private set

    private val prefs get() = app.getSharedPreferences("account", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        now = AccountState(prefs.getBoolean("bound", false), prefs.getString("me", null)?.let {
            try { Me.parse(JSONObject(it)) } catch (e: Exception) { null }
        })
        live.value = now
    }

    // ── дальше — не из главного потока ──

    @SuppressLint("HardwareIds")            // метка «одно устройство — один аккаунт», hurstia_monitor.md §3.6
    fun bind(token: String) {
        val hw = Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val name = if (Build.MODEL.startsWith(maker, ignoreCase = true)) Build.MODEL else "$maker ${Build.MODEL}"
        api(create = true).bind(token, name, hw)
        set(AccountState(true, null))
        try { refresh() } catch (e: IOException) { /* привязка прошла, подробности подтянутся позже */ }
    }

    fun refresh() = signed { set(AccountState(true, it.me())) }

    /** Сохранённое описание и просится ли оно на обновление; null — ещё не открывали. */
    fun savedAbout(coin: String, lang: String): Pair<About, Boolean>? {
        val f = file(coin, lang)
        return try {
            About.parse(JSONObject(f.readText())) to (System.currentTimeMillis() - f.lastModified() > KEEP_MS)
        } catch (e: Exception) {
            null
        }
    }

    /** Открытые монеты — без подписи: ключ не нужен, лимит не тратится. */
    fun fetchAbout(coin: String, lang: String): About {
        val open = Coin.isOpen(coin)
        val o = if (open) DeviceApi.openAbout(coin, lang) else signed { it.about(coin, lang) }
        val a = About.parse(o)
        val f = file(coin, lang)
        val tmp = File(f.path + ".tmp")
        try {
            f.parentFile?.mkdirs()
            tmp.writeText(o.toString())
            if (!tmp.renameTo(f)) tmp.delete()
        } catch (e: IOException) {
            tmp.delete()                    // нет места — покажем без сохранения
        }
        if (!open) now.me?.let { set(AccountState(true, it.withLeft(a.left))) }
        return a
    }

    private fun <T> signed(run: (DeviceApi) -> T): T = try {
        run(api(create = false))
    } catch (e: ApiFail) {
        if (e.code == "device") set(AccountState(false, null))      // отключили на сайте: снова нужен токен
        throw e
    }

    /** Ключ пропал (сбросили блокировку экрана, очистили хранилище) — как будто устройство не подключено. */
    @Synchronized private fun api(create: Boolean): DeviceApi =
        api ?: DeviceApi(DeviceKey.load(create) ?: throw ApiFail(401, "device", JSONObject())).also { api = it }

    private fun set(s: AccountState) {
        now = s
        prefs.edit {
            putBoolean("bound", s.bound)
            putString("me", s.me?.json())
        }
        live.postValue(s)
    }

    private fun file(coin: String, lang: String) = File(app.filesDir, "about/${coin}_$lang.json")
}
