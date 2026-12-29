package com.hurstia.monitor

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

    fun star(b: ImageButton, on: Boolean) {
        b.setImageResource(if (on) R.drawable.ic_star_on else R.drawable.ic_star)
        b.contentDescription = b.context.getString(if (on) R.string.mine_remove else R.string.mine_add)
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
