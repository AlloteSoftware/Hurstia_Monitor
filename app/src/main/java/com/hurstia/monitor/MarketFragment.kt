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

/** «Рынок»: режим, четыре показателя, фраза, итог недели, мейджоры. Нажатие на карточку — что это значит. */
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
        b.tvRegime.text = regimeName(d.regimeCode) ?: d.regimeName
        val t = d.threshold
        b.boxThreshold.visibility = if (t == null) View.GONE else View.VISIBLE
        if (t != null) {
            b.pbThreshold.progress = (t.closeness * 1000).roundToInt()
            b.tvThreshold.text = getString(R.string.threshold, getString(if (t.isUnison) R.string.unison else R.string.fission), Fmt.num(t.at))
            b.tvDistance.text = getString(R.string.threshold_left, Fmt.num(t.left))
        }

        tile(b.tileBreadth, R.string.breadth, "${d.breadthPct}%", d.breadthWord)
        tile(b.tileFission, R.string.fission, Fmt.num(d.fission.value), d.fission.word)
        tile(b.tileUnison, R.string.unison, Fmt.num(d.unison.value), d.unison.word)
        tile(b.tileBreakaway, R.string.breakaway, d.breakaway?.let { Fmt.num(it.value) } ?: getString(R.string.dash), d.breakaway?.word)

        b.tvPhrase.text = phrase(d)

        val m = s.momentum
        val end = s.weekEnd
        b.cardMomentum.visibility = if (m == null || end == null) View.GONE else View.VISIBLE
        if (m != null && end != null) {
            b.tvMomentumLabel.text = getString(R.string.momentum_label, Fmt.date(requireContext(), end))
            b.tvMomentumNorm.text = if (m.norm == null) getString(R.string.momentum_no_norm) else getString(R.string.momentum_norm, Fmt.pctSigned(m.norm))
            b.tvMomentum.text = Fmt.pctSigned(m.value)
        }

        b.listMajors.removeAllViews()
        d.majors.forEach {
            val r = ItemMajorBinding.inflate(layoutInflater, b.listMajors, true)
            r.tvSymbol.text = it.symbol
            r.tvRank.text = if (it.rank == null) getString(R.string.dash) else getString(R.string.rank, it.rank)
            r.tvDelta.text = if (it.delta7 == null) "" else Fmt.intSigned(it.delta7)
        }
    }

    private fun tile(t: ItemTileBinding, name: Int, value: String, word: String?) {
        t.tvLabel.setText(name)
        t.tvValue.text = value
        t.tvWord.text = when (word) {
            "low" -> getString(R.string.word_low)
            "near" -> getString(R.string.word_near)
            "high" -> getString(R.string.word_high)
            else -> ""
        }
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

    private fun regimeName(code: String?): String? = when (code) {
        "trends_diverging" -> getString(R.string.regime_trends_diverging)
        "unison_market" -> getString(R.string.regime_unison_market)
        "mixed" -> getString(R.string.regime_mixed)
        else -> null
    }

    /** Фраза на языке приложения по ключам пакета, те же правила, что phrase_render в xpost.py. Незнакомый ключ — английский текст с сервера. */
    private fun phrase(d: Day): String {
        val k = d.phrase ?: return d.phraseEn
        val parts = mutableListOf<String>()
        if (k.regime != null) parts += getString(when (k.regime) {
            "trends_diverging" -> R.string.ph_trends_diverging
            "unison_market" -> R.string.ph_unison_market
            "mixed" -> R.string.ph_mixed
            else -> return d.phraseEn
        })
        if (k.pendingTo != null) parts += getString(R.string.ph_pending, regimeName(k.pendingTo) ?: return d.phraseEn, k.pendingDays, k.pendingOf)
        val breadth = getString(when (k.breadth) {
            "down" -> R.string.ph_breadth_down
            "balanced" -> R.string.ph_breadth_balanced
            "up" -> R.string.ph_breadth_up
            else -> return d.phraseEn
        })
        val majors = if (k.majorsPos == null) "" else "; " + getString(when (k.majorsPos) {
            "strongest" -> R.string.ph_majors_strongest
            "mid" -> R.string.ph_majors_mid
            "lag" -> R.string.ph_majors_lag
            else -> return d.phraseEn
        })
        val lag = k.majorsPos == "lag"
        val move = if (k.majorsPos == null || k.majorsMove == null) "" else getString(when (k.majorsMove) {
            "up" -> if (lag) R.string.ph_lag_up else R.string.ph_move_up
            "down" -> if (lag) R.string.ph_lag_down else R.string.ph_move_down
            "flat" -> R.string.ph_move_flat
            else -> return d.phraseEn
        })
        parts += "$breadth$majors$move."
        return parts.joinToString(" ")
    }
}
