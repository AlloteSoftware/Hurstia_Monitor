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

/** bound — устройство подключено к аккаунту; me — что известно об аккаунте с последнего ответа; guestLeft — сколько описаний осталось без аккаунта, null — ещё не открывали. */
class AccountState(val bound: Boolean, val me: Me?, val guestLeft: Int?)

/** Аккаунт на этом устройстве, один на всё приложение: привязка, тариф, описания монет с памятью на диске. */
@SuppressLint("StaticFieldLeak")        // хранится только applicationContext
object Account {
    private const val KEEP_MS = 7 * 24 * 3600 * 1000L       // описание старше недели обновляется, если есть сеть
    private lateinit var app: Context
    private var api: DeviceApi? = null
    private val live = MutableLiveData<AccountState>()
    val state: LiveData<AccountState> get() = live

    @Volatile var now = AccountState(false, null, null)
        private set

    private val prefs get() = app.getSharedPreferences("account", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        now = AccountState(prefs.getBoolean("bound", false), prefs.getString("me", null)?.let {
            try { Me.parse(JSONObject(it)) } catch (e: Exception) { null }
        }, prefs.getInt("guest_left", -1).takeIf { it >= 0 })
        live.value = now
    }

    /** Только для отладочной сборки: забыть, что описания без аккаунта кончились; сам счёт — на сервере, сбрасывается на сайте. */
    fun forgetGuestLeft() = set(AccountState(now.bound, now.me, null))

    // ── дальше — не из главного потока ──

    /** Метка устройства: одно устройство — один аккаунт, без аккаунта — счёт описаний (hurstia_monitor.md §3.6). */
    @SuppressLint("HardwareIds")
    private fun mark() = Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()

    fun bind(token: String) {
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val name = if (Build.MODEL.startsWith(maker, ignoreCase = true)) Build.MODEL else "$maker ${Build.MODEL}"
        api(create = true).bind(token, name, mark())
        set(AccountState(true, null, now.guestLeft))
        try { refresh() } catch (e: IOException) { /* привязка прошла, подробности подтянутся позже */ }
    }

    fun refresh() = signed { set(AccountState(true, it.me(), now.guestLeft)) }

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
        val bound = now.bound
        val o = if (open) DeviceApi.openAbout(coin, lang) else if (bound) signed { it.about(coin, lang) } else guest(coin, lang)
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
        if (!open && bound) now.me?.let { set(AccountState(true, it.withLeft(a.left), now.guestLeft)) }
        if (!open && !bound && !now.bound) set(AccountState(false, null, a.left))
        return a
    }

    private fun guest(coin: String, lang: String): JSONObject = try {
        api(create = true).guestAbout(coin, lang, mark())
    } catch (e: ApiFail) {
        if (e.code == "guest" && !now.bound) set(AccountState(false, null, 0))
        throw e
    }

    private fun <T> signed(run: (DeviceApi) -> T): T = try {
        run(api(create = false))
    } catch (e: ApiFail) {
        if (e.code == "device") set(AccountState(false, null, now.guestLeft))      // отключили на сайте: снова нужен токен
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
            putInt("guest_left", s.guestLeft ?: -1)
        }
        live.postValue(s)
    }

    private fun file(coin: String, lang: String) = File(app.filesDir, "about/${coin}_$lang.json")
}
