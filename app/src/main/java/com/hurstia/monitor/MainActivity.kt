package com.hurstia.monitor

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.hurstia.monitor.databinding.ActivityMainBinding

// Один экран, четыре вкладки внизу. Вкладки не пересоздаются при переключении: прокрутка остаётся на месте.
class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private val vm: MainViewModel by viewModels()
    private var tab = 0
    private var veiled = false          // запуск: ждём, пока готовы «Монеты», потом страница с фоном проявляется целиком

    private val toMarket = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = show(MARKET)       // «назад» с другой вкладки — на «Рынок», с него — выход
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.edge(this)
        Account.init(this)
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        Ui.insets(b.column, b.head.root)
        b.head.tvTitle.setText(R.string.wordmark)
        b.head.tvTitle.setTextAppearance(R.style.Wordmark)
        onBackPressedDispatcher.addCallback(this, toMarket)
        b.tabs.buttons.forEachIndexed { i, t ->
            Fmt.press(t, 0.94f)
            t.setOnClickListener { show(i) }
        }
        vm.market.observe(this) { head() }
        show(savedInstanceState?.getInt(KEY_TAB) ?: intent.getIntExtra(OPEN, MARKET))
        Lang.remember(this)
        Notices.schedule(this)
        Terms.ask(this)
        veiled = savedInstanceState == null
        if (veiled) {
            veil()
            b.root.postDelayed(::reveal, VEIL_MS)           // дольше не держим, даже если список монет ещё не пришёл
        }
        b.root.post(::prepareLater)
    }

    /** Android 12+: пока мы не рисуем, на экране стоит заставка системы; потом она растворяется прямо в готовую страницу. Раньше — из темноты. */
    private fun veil() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            b.root.alpha = 0f
            return
        }
        splashScreen.setOnExitAnimationListener { v ->
            v.animate().alpha(0f).setDuration(GLOW_MS).withEndAction { v.remove() }.start()
        }
        b.root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (veiled) return false
                b.root.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    private fun reveal() {
        if (!veiled) return
        veiled = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) b.root.animate().alpha(1f).setDuration(GLOW_MS).start()
        b.root.invalidate()
        b.root.postDelayed(::prepareLater, GLOW_MS + 150)   // не мешать появлению
    }

    private fun prepareLater() = Looper.myQueue().addIdleHandler(::prepare)

    /**
     * Остальные вкладки создаются заранее, по одной, когда приложению нечем заняться: иначе список монет строился бы во время сдвига,
     * и первый переход дёргался. До появления экрана — только «Монеты», они самые тяжёлые. false — больше не звать.
     */
    private fun prepare(): Boolean {
        if (isDestroyed) return false
        val fm = supportFragmentManager
        if (fm.isStateSaved) return true                    // свёрнуто: продолжим, когда вернутся
        val missing = (0 until b.tabs.childCount).filter { fm.findFragmentByTag("tab$it") == null }
        val next = if (COINS in missing) COINS else if (veiled) null else missing.firstOrNull()
        if (next != null) {
            val f = make(next)
            fm.beginTransaction().add(R.id.host, f, "tab$next").hide(f).commitNow()
        }
        if (veiled) {
            revealWithCoins()
            return false                                    // остальные — после появления
        }
        if (next == null) {
            layHidden()
            return false
        }
        b.root.post { }                                     // разбудить очередь: без новых сообщений нас больше не позовут
        return true
    }

    private fun revealWithCoins() {
        var done = false
        vm.coins.observe(this) {
            if (done || it?.list.isNullOrEmpty()) return@observe
            done = true
            b.root.post {                                   // после того, как список получит и сама вкладка
                layHidden()
                b.root.post(::reveal)
            }
        }
    }

    /** Скрытое окно Android не раскладывает, поэтому плитки создались бы только при показе. Раскладываем сами. */
    private fun layHidden() {
        if (isDestroyed || b.host.width == 0) return
        for (k in 0 until b.host.childCount) {
            val v = b.host.getChildAt(k)
            if (v.visibility != View.GONE) continue
            v.measure(View.MeasureSpec.makeMeasureSpec(b.host.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(b.host.height, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, b.host.width, b.host.height)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra(OPEN)) show(intent.getIntExtra(OPEN, MARKET))
    }

    override fun onResume() {
        super.onResume()
        vm.load(force = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, tab)
    }

    private fun show(i: Int) {
        Ui.hideKeyboard(this)
        val from = tab
        tab = i
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        // вкладки сдвигаются в ту сторону, где стоит кнопка; при запуске сдвигать нечего
        val slide = i != from && b.host.childCount > 0
        if (slide) {
            if (i > from) tx.setCustomAnimations(R.anim.tab_in_right, R.anim.tab_out_left)
            else tx.setCustomAnimations(R.anim.tab_in_left, R.anim.tab_out_right)
        }
        for (k in 0 until b.tabs.childCount) {
            val f = fm.findFragmentByTag("tab$k") ?: continue
            if (k == i) tx.show(f) else tx.hide(f)
        }
        if (fm.findFragmentByTag("tab$i") == null) tx.add(R.id.host, make(i), "tab$i")
        tx.commitNow()

        b.tabs.select(i, slide)
        toMarket.isEnabled = i != MARKET
        head()
    }

    private fun make(i: Int): Fragment = when (i) {
        MARKET -> MarketFragment()
        PROFILE -> ProfileFragment()
        COINS -> CoinsFragment()
        else -> SoonFragment()
    }

    /** Под заголовком: на «Рынке» — за какой день данные, на остальных — название вкладки. */
    private fun head() {
        val day = vm.market.value?.day
        b.head.tvSub.text = when {
            tab != MARKET -> b.tabs.buttons[tab].text
            day != null -> getString(R.string.data_for, Fmt.date(this, day.date))
            else -> ""
        }
    }

    companion object {
        const val MARKET = 0
        const val COINS = 1
        const val PROFILE = 3
        private const val OPEN = "open"
        private const val KEY_TAB = "tab"
        private const val VEIL_MS = 800L
        private const val GLOW_MS = 350L

        /** Открыть вкладку в уже запущенном приложении или запустить его на ней: из карточки монеты, из уведомления. */
        fun intent(ctx: Context, tab: Int): Intent = Intent(ctx, MainActivity::class.java).putExtra(OPEN, tab)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
