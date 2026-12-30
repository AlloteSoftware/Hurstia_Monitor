package com.hurstia.monitor

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.hurstia.monitor.databinding.IncludeHeadBinding
import org.json.JSONException
import java.io.IOException
import java.security.GeneralSecurityException

/** Общее для окон приложения: отступы под системные панели, звёздочка, тексты отказов. */
object Ui {
    /** Фон рисуется под системными панелями. Вызывать до super.onCreate(). */
    fun edge(a: ComponentActivity) = a.enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))

    /** Верхний отступ — заголовку, чтобы его полоса доходила до края экрана, остальные — всей колонке. */
    fun insets(column: View, head: View) {
        ViewCompat.setOnApplyWindowInsetsListener(column) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, 0, i.right, i.bottom)
            head.setPadding(0, i.top, 0, 0)
            WindowInsetsCompat.CONSUMED
        }
    }

    /** «Назад» у обоих краёв заголовка. */
    fun back(a: Activity, head: IncludeHeadBinding) = listOf(head.btnBack, head.btnBackRight).forEach {
        it.visibility = View.VISIBLE
        it.foreground = Fmt.raisedFg(a, 17f, line = false)
        it.setOnClickListener { a.finish() }
        Fmt.press(it, 0.95f)
    }

    /** [dim] — отметить нельзя, лимит занят: звёздочка тусклая, нажатие объясняет почему. */
    fun star(b: ImageView, on: Boolean, dim: Boolean) {
        b.setImageResource(if (on) R.drawable.ic_star_on else R.drawable.ic_star)
        b.imageAlpha = if (dim) 70 else 255
        b.contentDescription = b.context.getString(if (on) R.string.mine_remove else R.string.mine_add)
    }

    /** Звёздочка. Без аккаунта монета держится сутки, поэтому выбор подтверждается; где нельзя — окно с объяснением. */
    fun toggleMine(a: Activity, id: String) {
        val on = Mine.has(a, id)
        when {
            Coin.isOpen(id) -> Mine.toggle(a, id)
            on -> if (Mine.hold(a) == null) Mine.toggle(a, id) else explain(a, R.string.mine_remove)
            !Mine.canAdd(a, id) -> explain(a, R.string.mine_add)
            Account.now.bound -> Mine.add(a, id)
            else -> Fmt.dialog(a, R.string.mine_add, Fmt.textBody(a, a.getString(R.string.mine_confirm, Coin.plain(id), Coin.HOLD_HOURS)),
                ok = R.string.btn_mark, cancel = R.string.btn_cancel) { if (!Mine.has(a, id) && Mine.canAdd(a, id)) Mine.add(a, id) }
        }
    }

    private fun explain(a: Activity, title: Int) {
        val left = Mine.hold(a)
        val text = if (Account.now.bound) a.getString(R.string.mine_full, Mine.limit() ?: 0) else
            (if (left == null) a.getString(R.string.mine_change) else a.getString(R.string.mine_wait, left / 60, left % 60)) +
                "\n\n" + a.getString(R.string.mine_need_account)
        Fmt.dialog(a, title, Fmt.textBody(a, text), ok = R.string.btn_site, cancel = R.string.btn_cancel) { site(a) }
    }

    /** Сайт на языке приложения. */
    fun site(a: Activity) {
        val tag = a.getString(R.string.lang_tag)
        val page = Uri.parse("https://hurstia.com/" + if (tag == "en") "" else "$tag/")
        try { a.startActivity(Intent(Intent.ACTION_VIEW, page)) } catch (e: ActivityNotFoundException) { /* нет браузера */ }
    }

    fun pin(b: ImageView, on: Boolean) {
        b.setImageResource(if (on) R.drawable.ic_pin_on else R.drawable.ic_pin)
        b.contentDescription = b.context.getString(if (on) R.string.pin_remove else R.string.pin_add)
    }

    fun regime(ctx: Context, code: String?): String? = when (code) {
        "trends_diverging" -> ctx.getString(R.string.regime_trends_diverging)
        "unison_market" -> ctx.getString(R.string.regime_unison_market)
        "mixed" -> ctx.getString(R.string.regime_mixed)
        else -> null
    }

    /** Что режим значит, одной фразой. */
    fun regimePhrase(code: String?): Int? = when (code) {
        "trends_diverging" -> R.string.ph_trends_diverging
        "unison_market" -> R.string.ph_unison_market
        "mixed" -> R.string.ph_mixed
        else -> null
    }

    fun hideKeyboard(a: Activity) {
        val v = a.currentFocus ?: return
        v.clearFocus()
        (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
    }

    fun error(ctx: Context, e: Exception): String = when (e) {
        is ApiFail -> {
            val sec = e.body.optLong("retry")
            when (e.code) {
                "token" -> ctx.getString(R.string.err_token)
                "other" -> ctx.getString(R.string.err_other)
                "devices" -> ctx.getString(R.string.err_devices)
                "binds" -> ctx.getString(R.string.err_binds)
                "device" -> ctx.getString(R.string.err_device)
                "limit" -> ctx.getString(R.string.err_limit, (sec / 3600).toInt(), (sec % 3600 / 60).toInt())
                "wait" -> ctx.getString(R.string.err_wait, sec.toInt())
                "coin" -> ctx.getString(R.string.err_coin)
                "server", "setup" -> ctx.getString(R.string.err_server)
                else -> ctx.getString(R.string.err_other_code, e.code)
            }
        }
        is HttpFail, is JSONException -> ctx.getString(R.string.err_server)
        is IOException -> ctx.getString(R.string.err_offline)
        is GeneralSecurityException -> ctx.getString(R.string.err_key)
        else -> ctx.getString(R.string.err_other_code, e.javaClass.simpleName)
    }
}
