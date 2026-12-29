package com.hurstia.monitor

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.TextView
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

    private val tabs: List<TextView> get() = (0 until b.tabs.childCount).map { b.tabs.getChildAt(it) as TextView }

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
        tabs.forEachIndexed { i, t ->
            Fmt.press(t, 0.94f)
            t.setOnClickListener { show(i) }
        }
        vm.market.observe(this) { head() }
        show(savedInstanceState?.getInt(KEY_TAB) ?: intent.getIntExtra(OPEN, MARKET))
        Lang.remember(this)
        Notices.schedule(this)
        Terms.ask(this)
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
        tab = i
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        for (k in 0 until b.tabs.childCount) {
            val f = fm.findFragmentByTag("tab$k") ?: continue
            if (k == i) tx.show(f) else tx.hide(f)
        }
        if (fm.findFragmentByTag("tab$i") == null) tx.add(R.id.host, make(i), "tab$i")
        tx.commitNow()

        tabs.forEachIndexed { k, t ->
            t.isSelected = k == i
            t.setTypeface(Typeface.create(t.typeface, Typeface.NORMAL), if (k == i) Typeface.BOLD else Typeface.NORMAL)
            t.foreground = if (k == i) Fmt.raisedFg(this, 18f) else null
        }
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
            tab != MARKET -> tabs[tab].text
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

        /** Открыть вкладку в уже запущенном приложении или запустить его на ней: из карточки монеты, из уведомления. */
        fun intent(ctx: Context, tab: Int): Intent = Intent(ctx, MainActivity::class.java).putExtra(OPEN, tab)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
