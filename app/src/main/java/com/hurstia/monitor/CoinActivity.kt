package com.hurstia.monitor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.hurstia.monitor.databinding.ActivityCoinBinding
import com.hurstia.monitor.databinding.ItemTagBinding

/** Карточка монеты: описание и метки (без аккаунта — у нескольких монет, счёт ведёт сервер), место по обороту, ссылка на график. */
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
        Ui.back(this, b.head)
        b.head.imgStar.visibility = View.VISIBLE
        b.head.boxTitle.setOnClickListener { Ui.toggleMine(this, id) }       // значок мал, поэтому нажимается весь заголовок
        listOf(b.head.boxTitle, b.btnSite, b.btnToken).forEach { Fmt.press(it, 0.95f) }
        listOf(b.btnSite, b.btnToken).forEach { it.foreground = Fmt.raisedFg(this, 12f) }
        b.btnSite.setOnClickListener { Ui.site(this) }
        val star = { Ui.star(b.head.imgStar, Mine.has(this, id), !Mine.has(this, id) && !Mine.canAdd(this, id)) }
        Mine.list(this).observe(this) { star() }
        Account.state.observe(this) { star() }

        val rank = intent.getIntExtra(RANK, 0)
        b.rowTurnover.root.visibility = if (rank == 0) View.GONE else View.VISIBLE
        b.rowTurnover.tvInfoName.setText(R.string.turnover_place)
        b.rowTurnover.tvInfoValue.text = getString(R.string.place_of, rank, maxOf(rank, intent.getIntExtra(TOTAL, 0)))

        // график — ссылкой на их сайт: встроенный виджет в приложении с платными тарифами требует отдельного договора
        val chart = Coin.chartUrl(id, getString(R.string.lang_tag))
        b.rowChart.root.visibility = if (chart == null) View.GONE else View.VISIBLE
        b.sepChart.visibility = if (rank != 0 && b.rowChart.root.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        b.cardMore.visibility = if (rank == 0 && b.rowChart.root.visibility == View.GONE) View.GONE else View.VISIBLE
        b.rowChart.tvName.setText(R.string.chart_row)
        b.rowChart.tvRowValue.text = ""
        b.rowChart.imgNext.setImageResource(R.drawable.ic_open)
        b.rowChart.root.setOnClickListener {
            val page = Uri.parse(chart ?: return@setOnClickListener)
            try { startActivity(Intent(Intent.ACTION_VIEW, page)) } catch (e: ActivityNotFoundException) { /* нет браузера */ }
        }

        b.btnToken.setOnClickListener {
            startActivity(MainActivity.intent(this, MainActivity.PROFILE))
        }
        b.tvAboutState.setOnClickListener { load() }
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
        val end = (s.error as? ApiFail)?.takeIf { it.code == "guest" }          // без аккаунта монеты кончились
        val note = when {
            a != null -> null
            s.loading -> getString(R.string.state_loading)
            end != null -> getString(R.string.guest_end, end.body.optInt("limit"))
            s.error != null -> Ui.error(this, s.error) + "\n" + getString(R.string.tap_retry)
            else -> null
        }
        b.tvAboutState.text = note
        b.tvAboutState.visibility = if (note == null) View.GONE else View.VISIBLE
        b.btnSite.visibility = if (a == null && end != null) View.VISIBLE else View.GONE
        b.btnToken.visibility = b.btnSite.visibility
        val left = if (Account.now.bound || Coin.isOpen(id)) null else Account.now.guestLeft
        b.tvGuest.visibility = if (a == null || left == null) View.GONE else View.VISIBLE
        b.tvGuest.text = getString(R.string.guest_left, left ?: 0)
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
        private const val TOTAL = "total"

        fun intent(ctx: Context, c: Coin, rank: Int?, total: Int): Intent =
            Intent(ctx, CoinActivity::class.java).putExtra(ID, c.id).putExtra(NAME, c.name).putExtra(RANK, rank ?: 0).putExtra(TOTAL, total)
    }
}
