package com.hurstia.monitor

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.hurstia.monitor.databinding.FragmentMarketBinding
import com.hurstia.monitor.databinding.ItemMajorBinding
import com.hurstia.monitor.databinding.ItemTileBinding
import kotlin.math.roundToInt

/** «Рынок»: режим с фразой, четыре показателя, крупные монеты, прошлые лидеры. Нажатие на карточку — что это значит. */
class MarketFragment : Fragment() {
    private val vm: MainViewModel by activityViewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b = FragmentMarketBinding.inflate(inflater, container, false)
        Fmt.sidePad(b.page)
        b.refresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.accent))
        b.refresh.setProgressBackgroundColorSchemeResource(R.color.bg_surface)
        b.refresh.setOnRefreshListener { vm.load(force = true) }

        info(b.cardRegime, R.string.info_regime_title, R.string.info_regime)
        info(b.tileBreadth.root, R.string.breadth, R.string.info_breadth)
        info(b.tileFission.root, R.string.fission, R.string.info_fission)
        info(b.tileUnison.root, R.string.unison, R.string.info_unison)
        info(b.tileBreakaway.root, R.string.breakaway, R.string.info_breakaway)
        info(b.cardMomentum, R.string.info_momentum_title, R.string.info_momentum)
        info(b.cardMajors, R.string.info_majors_title, R.string.info_majors)

        vm.market.observe(viewLifecycleOwner) { bind(b, it) }
        return b.root
    }

    private fun info(v: View, title: Int, text: Int) {
        Fmt.press(v)
        v.setOnClickListener { Fmt.info(requireContext(), title, getText(text)) }
    }

    private fun bind(b: FragmentMarketBinding, s: MarketState) {
        val d = s.day
        if (!s.loading) b.refresh.isRefreshing = false
        val note = stateText(s)
        b.tvState.text = note
        b.tvState.visibility = if (note == null) View.GONE else View.VISIBLE
        b.content.visibility = if (d == null) View.GONE else View.VISIBLE
        if (d == null) return

        b.tvRegimeLabel.text = getString(R.string.regime_label, d.method)
        b.tvRegimeDay.text = getString(R.string.regime_day, d.regimeDays)
        b.tvRegime.text = Ui.regime(requireContext(), d.regimeCode) ?: d.regimeName
        val t = d.threshold
        b.boxThreshold.visibility = if (t == null) View.GONE else View.VISIBLE
        if (t != null) {
            b.pbThreshold.progress = (t.closeness * 1000).roundToInt()
            b.tvThreshold.text = getString(R.string.threshold, getString(if (t.isUnison) R.string.unison else R.string.fission), Fmt.num(t.at))
            b.tvDistance.text = getString(R.string.threshold_left, Fmt.num(t.left))
        }

        tile(b.tileBreadth, R.string.breadth, "${d.breadthPct}%", say(d.breadthWord ?: "near".takeIf { d.limits != null }, R.string.say_breadth_low, R.string.say_breadth_mid, R.string.say_breadth_high))
        tile(b.tileFission, R.string.fission, Fmt.num(d.fission.value), say(d.fission.word, R.string.say_fission_low, R.string.say_fission_mid, R.string.say_fission_high))
        tile(b.tileUnison, R.string.unison, Fmt.num(d.unison.value), say(d.unison.word, R.string.say_unison_low, R.string.say_unison_mid, R.string.say_unison_high))
        tile(b.tileBreakaway, R.string.breakaway, d.breakaway?.let { Fmt.num(it.value) } ?: getString(R.string.dash),
            say(d.breakaway?.word, R.string.say_breakaway_low, R.string.say_breakaway_mid, R.string.say_breakaway_high))

        b.tvPhrase.text = phrase(d, s.groups)

        val m = s.momentum
        val end = s.weekEnd
        b.cardMomentum.visibility = if (m == null || end == null) View.GONE else View.VISIBLE
        if (m != null && end != null) {
            b.tvMomentumLabel.text = getString(R.string.momentum_label, Fmt.date(requireContext(), end))
            val fact = getString(if (m.value < 0) R.string.mo_behind else R.string.mo_ahead, Fmt.pct(m.value))
            val norm = m.norm?.let { getString(if (it < 0) R.string.mo_norm_behind else R.string.mo_norm_ahead, Fmt.pct(it)) }
            b.tvMomentum.text = listOfNotNull(fact, norm).joinToString(" ")
        }

        b.listMajors.removeAllViews()
        d.majors.forEach {
            val r = ItemMajorBinding.inflate(layoutInflater, b.listMajors, true)
            r.tvSymbol.text = it.symbol
            r.tvRank.text = if (it.rank == null) getString(R.string.dash) else getString(R.string.rank, it.rank)
            r.tvDelta.text = if (it.delta7 == null) "" else Fmt.intSigned(it.delta7)
        }
    }

    private fun tile(t: ItemTileBinding, name: Int, value: String, say: String) {
        t.tvLabel.setText(name)
        t.tvValue.text = value
        t.tvSay.text = say
    }

    /** Слово сервера → ответ для человека; незнакомое слово — пусто. */
    private fun say(word: String?, low: Int, mid: Int, high: Int): String = when (word) {
        "low" -> getString(low)
        "near" -> getString(mid)
        "high" -> getString(high)
        else -> ""
    }

    /** Строка над карточками; null — всё в порядке, показывать нечего. */
    private fun stateText(s: MarketState): String? {
        val day = s.day?.let { Fmt.date(requireContext(), it.date) }
        return when {
            s.problem == Problem.UPDATE -> getString(R.string.state_update)
            s.loading && day == null -> getString(R.string.state_loading)
            s.problem == Problem.OFFLINE -> if (day == null) getString(R.string.state_offline_empty) else getString(R.string.state_offline, day)
            s.problem == Problem.SERVER -> if (day == null) getString(R.string.state_server_empty) else getString(R.string.state_server, day)
            else -> null
        }
    }

    /** Факты под режимом, каждый с новой строки. Незнакомый режим — английский текст с сервера. */
    private fun phrase(d: Day, g: Groups?): String {
        val regime = getString(Ui.regimePhrase(d.regimeCode) ?: return d.phraseEn)
        val out = mutableListOf<String>()
        // в UNISON MARKET почти всё идёт вместе: группы там ничего не объясняют
        if (g == null || d.regimeCode != "trends_diverging") out += regime
        if (g != null && d.regimeCode != "unison_market") {
            out += when (g.count) {
                1 -> getString(R.string.gr_one)
                in 2..4 -> getString(R.string.gr_few, g.count)
                else -> getString(R.string.gr_many, g.count)
            }
            out += getString(R.string.gr_top, g.top.joinToString(", "))
            if (d.regimeCode == "trends_diverging") out += getString(R.string.gr_rest)
        }
        d.pending?.let { p -> Ui.regime(requireContext(), p.to)?.let { out += getString(R.string.ph_pending, it, p.days, p.of) } }
        out += getString(R.string.ph_breadth, d.breadthPct)
        d.majors.find { it.symbol == "BTC" }?.rank?.let { out += getString(R.string.ph_btc, it) }
        return out.joinToString("\n")
    }
}
