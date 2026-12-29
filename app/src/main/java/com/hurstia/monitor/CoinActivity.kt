package com.hurstia.monitor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.hurstia.monitor.databinding.ActivityCoinBinding
import com.hurstia.monitor.databinding.ItemTagBinding

/** Карточка монеты: описание и метки (нужно подключённое устройство), место по обороту, график. */
class CoinActivity : AppCompatActivity() {
    private lateinit var b: ActivityCoinBinding
    private lateinit var id: String
    private val vm: CoinViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.edge(this)
        Account.init(this)
        super.onCreate(savedInstanceState)
        b = ActivityCoinBinding.inflate(layoutInflater)
        setContentView(b.root)
        Ui.insets(b.column, b.head.root)
        Fmt.sidePad(b.page)
        id = intent.getStringExtra(ID) ?: return finish()

        b.head.tvTitle.text = Coin.plain(id)
        b.head.tvSub.text = intent.getStringExtra(NAME)
        b.head.btnBack.visibility = View.VISIBLE
        b.head.btnBack.setOnClickListener { finish() }
        b.head.btnRight.visibility = View.VISIBLE
        val click = View.OnClickListener { Mine.toggle(this, id) }
        b.head.btnRight.setOnClickListener(click)
        b.btnMine.setOnClickListener(click)
        listOf(b.head.btnBack, b.head.btnRight, b.btnMine, b.btnToken).forEach { Fmt.press(it, 0.95f) }
        listOf(b.head.btnBack, b.head.btnRight).forEach { it.foreground = Fmt.raisedFg(this, 17f, line = false) }
        listOf(b.btnMine, b.btnToken).forEach { it.foreground = Fmt.raisedFg(this, 12f) }
        Mine.list(this).observe(this) {
            val on = Mine.has(this, id)
            Ui.star(b.head.btnRight, on)
            b.btnMine.setText(if (on) R.string.mine_remove else R.string.mine_add)
        }

        val rank = intent.getIntExtra(RANK, 0)
        b.rowTurnover.root.visibility = if (rank == 0) View.GONE else View.VISIBLE
        b.rowTurnover.tvInfoName.setText(R.string.turnover_place)
        b.rowTurnover.tvInfoValue.text = getString(R.string.of_100, rank)

        // у TradingView нет тикеров иероглифами
        b.rowChart.root.visibility = if (id.all { it.code < 128 }) View.VISIBLE else View.GONE
        b.sepChart.visibility = if (rank != 0 && b.rowChart.root.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        b.cardMore.visibility = if (rank == 0 && b.rowChart.root.visibility == View.GONE) View.GONE else View.VISIBLE
        b.rowChart.tvName.setText(R.string.chart_row)
        b.rowChart.tvRowValue.text = ""
        b.rowChart.root.setOnClickListener { startActivity(ChartActivity.intent(this, id)) }

        b.btnToken.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PROFILE, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        b.tvAboutState.setOnClickListener { if (Account.now.bound) load() }
        vm.state.observe(this) { bind(it) }
        Account.state.observe(this) { bind(vm.state.value ?: CoinState()) }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() = vm.load(id, getString(R.string.lang_tag))

    private fun bind(s: CoinState) {
        val a = s.about
        b.boxAbout.visibility = if (a == null) View.GONE else View.VISIBLE
        val note = when {
            a != null -> null
            s.loading -> getString(R.string.state_loading)
            !Account.now.bound -> getString(R.string.about_need_token)
            s.error != null -> Ui.error(this, s.error) + "\n" + getString(R.string.tap_retry)
            else -> null
        }
        b.tvAboutState.text = note
        b.tvAboutState.visibility = if (note == null) View.GONE else View.VISIBLE
        b.btnToken.visibility = if (a == null && !s.loading && !Account.now.bound) View.VISIBLE else View.GONE
        if (a == null) return

        b.tvAbout.text = a.text
        b.tvSector.text = if (a.born == null) a.sector else getString(R.string.sector_born, a.sector, a.born.take(4))
        b.listTags.removeAllViews()
        b.tvTagsTitle.visibility = if (a.tags.isEmpty()) View.GONE else View.VISIBLE
        a.tags.forEach {
            val t = ItemTagBinding.inflate(layoutInflater, b.listTags, true)
            t.tvTag.text = it.label
            t.tvTagText.text = listOfNotNull(it.text, it.note).joinToString(" ")
        }
    }

    companion object {
        private const val ID = "id"
        private const val NAME = "name"
        private const val RANK = "rank"

        fun intent(ctx: Context, c: Coin, rank: Int?): Intent =
            Intent(ctx, CoinActivity::class.java).putExtra(ID, c.id).putExtra(NAME, c.name).putExtra(RANK, rank ?: 0)
    }
}
