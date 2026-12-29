package com.hurstia.monitor

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.hurstia.monitor.databinding.ActivityChartBinding
import org.json.JSONObject

/**
 * График цены — бесплатный виджет TradingView с их знаком, как в Terminal. Биржа в символе не указана:
 * TradingView сам берёт ту, где монета торгуется. Ссылки из виджета открываются в браузере.
 */
class ChartActivity : AppCompatActivity() {
    private lateinit var b: ActivityChartBinding
    private var failed = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.edge(this)
        super.onCreate(savedInstanceState)
        b = ActivityChartBinding.inflate(layoutInflater)
        setContentView(b.root)
        Ui.insets(b.column, b.head.root)
        val id = intent.getStringExtra(ID) ?: return finish()
        b.head.tvTitle.text = Coin.plain(id)
        b.head.tvSub.setText(R.string.chart_row)
        b.head.btnBack.visibility = View.VISIBLE
        b.head.btnBack.foreground = Fmt.raisedFg(this, 17f, line = false)
        b.head.btnBack.setOnClickListener { finish() }
        Fmt.press(b.head.btnBack, 0.95f)
        b.tvError.setOnClickListener { load(id) }

        with(b.web) {
            setBackgroundColor(ContextCompat.getColor(context, R.color.bg_dark))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) { failed = false }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    // важны только сама страница и скрипт виджета, прочие запросы TradingView — нет
                    if (request?.isForMainFrame == true || request?.url?.path.orEmpty().contains("embed-widget")) showError(true)
                }

                override fun onPageFinished(view: WebView?, url: String?) { if (!failed) showError(false) }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    if (request?.isForMainFrame != true) return false       // внутренние кадры виджета
                    if (request.url.scheme == "https") {
                        try { startActivity(Intent(Intent.ACTION_VIEW, request.url)) } catch (e: Exception) { /* нет браузера */ }
                    }
                    return true
                }
            }
        }
        load(id)
    }

    private fun showError(on: Boolean) {
        failed = on
        b.tvError.visibility = if (on) View.VISIBLE else View.GONE
    }

    private fun load(id: String) {
        showError(false)
        val config = JSONObject().put("autosize", true).put("symbol", id + "USDT.P").put("interval", "60").put("timezone", "Etc/UTC")
            .put("theme", "dark").put("style", "1").put("locale", getString(R.string.lang_tag)).put("backgroundColor", "#0B0B0F")
            .put("allow_symbol_change", false).put("hide_side_toolbar", true).put("support_host", "https://www.tradingview.com")
        val html = """
            <!DOCTYPE html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>html,body{margin:0;height:100%;background:#0B0B0F}</style></head><body>
            <div class="tradingview-widget-container" style="height:100%;width:100%">
              <div class="tradingview-widget-container__widget" style="height:100%;width:100%"></div>
              <script type="text/javascript" src="https://s3.tradingview.com/external-embedding/embed-widget-advanced-chart.js" async>$config</script>
            </div></body></html>
        """.trimIndent()
        b.web.loadDataWithBaseURL("https://www.tradingview.com/", html, "text/html", "utf-8", null)
    }

    override fun onDestroy() {
        if (::b.isInitialized) b.web.destroy()
        super.onDestroy()
    }

    companion object {
        private const val ID = "id"
        fun intent(ctx: Context, id: String): Intent = Intent(ctx, ChartActivity::class.java).putExtra(ID, id)
    }
}
