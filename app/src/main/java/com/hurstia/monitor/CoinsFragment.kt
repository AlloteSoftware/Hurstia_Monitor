package com.hurstia.monitor

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListPopupWindow
import android.widget.ListView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hurstia.monitor.databinding.FragmentCoinsBinding
import com.hurstia.monitor.databinding.ItemCoinBinding
import com.hurstia.monitor.databinding.ItemHeaderBinding

/**
 * «Монеты»: вверху три режима — «Вручную», сортировка (меню), «Мои»; ниже поиск и плитки. Закреплённые булавкой стоят на месте
 * над остальными, в «Моих» и в поиске их нет. Долгое нажатие поднимает плитку: закреплённые двигаются между собой,
 * остальные — «Вручную» и в «Моих».
 */
class CoinsFragment : Fragment() {
    private enum class Mode { HAND, SORT, MINE }

    private val vm: MainViewModel by activityViewModels()
    private val top = Rows(pins = true)
    private val adapter = Rows(pins = false)
    private var view: FragmentCoinsBinding? = null
    private var popup: ListPopupWindow? = null
    private var query = ""
    private var mode = Mode.HAND
    private var sort = Sort.AZ
    private val prefs get() = requireContext().getSharedPreferences("coins", Context.MODE_PRIVATE)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val ctx = requireContext()
        val b = FragmentCoinsBinding.inflate(inflater, container, false)
        view = b
        Fmt.sidePad(b.page)
        mode = Mode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: Mode.HAND
        sort = Sort.entries.firstOrNull { it.name == prefs.getString("sort", null) } ?: Sort.AZ
        b.modes.btnHand.setOnClickListener { choose(Mode.HAND) }
        b.modes.btnMine.setOnClickListener { choose(Mode.MINE) }
        b.modes.btnSort.setOnClickListener {
            choose(Mode.SORT)
            menu(b.modes.btnSort)
        }
        listOf(b.modes.btnHand, b.modes.btnSort, b.modes.btnMine).forEach { Fmt.press(it, 0.94f) }

        b.pins.half = true
        for ((list, rows) in listOf(b.pins to top, b.list to adapter)) {
            list.layoutManager = LinearLayoutManager(ctx)
            list.adapter = rows
            list.recycledViewPool.setMaxRecycledViews(COIN, 20)      // по умолчанию 5: остальные плитки экрана создавались бы заново при каждом обновлении
            ItemTouchHelper(CoinTouch(list, rows::movable, rows::sameGroup, rows::move, rows::lift, rows::drop)).attachToRecyclerView(list)
        }
        // плитки уступают ползунку место, поэтому он не попадает на звёздочку; ширина у обоих списков одна
        val room = {
            val side = Fmt.dp(ctx, if (b.bar.shown || b.pinsBar.shown) 34f else 12f)
            listOf(b.pins, b.list).forEach { it.setPaddingRelative(it.paddingStart, it.paddingTop, side, it.paddingBottom) }
        }
        b.pinsBar.attach(b.pins, 1f, b.tvPinsBubble, top::place, room)
        b.bar.attach(b.list, 2f, b.tvBubble, adapter::place, room)
        b.etSearch.doAfterTextChanged {
            val q = it?.toString().orEmpty()
            if (q != query) {
                query = q
                bind()
                b.list.scrollToPosition(0)
            }
        }
        b.tvState.setOnClickListener { vm.loadCoins() }
        vm.coins.observe(viewLifecycleOwner) { bind() }
        vm.market.observe(viewLifecycleOwner) { bind() }           // места по обороту — из пакета дня
        listOf(Mine, Pins, Hand).forEach { s -> s.list(ctx).observe(viewLifecycleOwner) { bind() } }
        Account.state.observe(viewLifecycleOwner) { bind() }        // тариф — лимит «Моих»
        vm.loadCoins()
        return b.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        popup?.dismiss()
        top.cancel()
        adapter.cancel()
        view = null
    }

    private fun choose(m: Mode, s: Sort = sort) {
        val changed = m != mode || s != sort
        mode = m
        sort = s
        prefs.edit {
            putString("mode", mode.name)
            putString("sort", sort.name)
        }
        bind()
        if (changed) view?.list?.scrollToPosition(0)
    }

    /** Стрелка — о том, что видно на плитках: ↑ значения сверху вниз растут (2009 → 2026, место 1 → 510), ↓ убывают. */
    private fun label(s: Sort): String = when (s) {
        Sort.AZ -> "A–Z ↑"
        Sort.ZA -> "Z–A ↓"
        Sort.OLD -> getString(R.string.sort_launch) + " ↑"
        Sort.NEW -> getString(R.string.sort_launch) + " ↓"
        Sort.BIG -> getString(R.string.sort_turnover) + " ↑"
        Sort.SMALL -> getString(R.string.sort_turnover) + " ↓"
    }

    private fun menu(anchor: View) {
        val ctx = requireContext()
        val w = ListPopupWindow(ctx)
        w.anchorView = anchor
        w.width = Fmt.dp(ctx, 220f)
        w.horizontalOffset = (anchor.width - w.width) / 2
        w.verticalOffset = Fmt.dp(ctx, 6f)
        w.isModal = true
        w.setBackgroundDrawable(ContextCompat.getDrawable(ctx, R.drawable.bg_dialog_glass))
        w.setAdapter(ArrayAdapter(ctx, R.layout.item_language, Sort.entries.map { label(it) }))
        w.setOnItemClickListener { _, _, i, _ ->
            w.dismiss()
            choose(Mode.SORT, Sort.entries[i])
        }
        popup = w
        w.show()
        w.listView?.let {
            it.divider = null
            it.choiceMode = ListView.CHOICE_MODE_SINGLE
            it.setItemChecked(sort.ordinal, true)
        }
    }

    private fun bind() {
        val b = view ?: return
        if (top.lifted || adapter.lifted) return                  // плитка под пальцем; после отпускания список перерисуется сам
        val ctx = requireContext()
        mapOf<TextView, Mode>(b.modes.btnHand to Mode.HAND, b.modes.btnSort to Mode.SORT, b.modes.btnMine to Mode.MINE).forEach { (v, m) ->
            v.isSelected = m == mode
            v.foreground = if (m == mode) Fmt.raisedFg(ctx, 18f) else null
        }
        b.modes.btnSort.text = label(sort)
        val limit = Mine.limit()
        b.modes.btnMine.text = getString(R.string.sort_mine) + if (limit != null) " ${Coin.own(Mine.now(ctx))}/$limit" else ""

        val s = vm.coins.value ?: CoinsState()
        val turnover = vm.market.value?.day?.turnover.orEmpty()
        val rows = mutableListOf<Any>()             // Coin; Int — строка с подсказкой
        var pins = emptyList<Coin>()
        when {
            query.isNotBlank() -> rows.addAll(Coin.search(s.list, query))
            s.list.isEmpty() -> {}
            mode == Mode.MINE -> {
                if (Mine.now(ctx).isEmpty()) rows.add(R.string.mine_empty)
                rows.addAll(Coin.pick(s.list, Mine.now(ctx)))
            }
            else -> {
                pins = Coin.pick(s.list, Pins.now(ctx))
                val others = s.list - pins.toSet()
                if (mode == Mode.SORT) rows.addAll(Coin.ordered(others, sort, turnover)) else {
                    if (Hand.now(ctx).isEmpty()) rows.add(R.string.hand_hint)
                    rows.addAll(Coin.byHand(others, Hand.now(ctx), turnover))
                }
            }
        }
        val note = when {
            s.list.isEmpty() && s.loading -> getString(R.string.state_loading)
            s.list.isEmpty() && s.error != null -> Ui.error(ctx, s.error) + "\n" + getString(R.string.tap_retry)
            s.list.isNotEmpty() && rows.isEmpty() -> getString(R.string.not_found)
            else -> null
        }
        b.tvState.text = note
        b.tvState.visibility = if (note == null) View.GONE else View.VISIBLE
        b.boxList.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        b.boxPins.visibility = if (pins.isEmpty()) View.GONE else View.VISIBLE
        top.show(pins, turnover)
        adapter.show(rows, turnover)
    }

    private fun togglePin(c: Coin) {
        val ctx = requireContext()
        val saved = Pins.now(ctx).firstOrNull { it in c.tickers }
        if (saved != null) Hand.set(ctx, listOf(c.id) + Hand.now(ctx).filter { it !in c.tickers })      // откреплённая — первой среди остальных
        Pins.toggle(ctx, saved ?: c.id)
    }

    private inner class Rows(private val pins: Boolean) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private val rows = mutableListOf<Any>()
        private var turnover: Map<String, Int> = emptyMap()
        private var moved = false
        private var held = 0                        // плиток поднято: пока одна встаёт на место, могут взять вторую
        val lifted: Boolean get() = held > 0

        @Suppress("NotifyDataSetChanged")
        fun show(new: List<Any>, turnover: Map<String, Int>) {
            rows.clear()
            rows.addAll(new)
            this.turnover = turnover
            notifyDataSetChanged()
        }

        // ---------- перенос ----------
        fun movable(i: Int): Boolean = query.isBlank() && rows.getOrNull(i) is Coin && (pins || mode != Mode.SORT)

        fun sameGroup(a: Int, b: Int): Boolean = movable(a) && movable(b)

        fun move(from: Int, to: Int) {
            rows.add(to, rows.removeAt(from))
            moved = true
            notifyItemMoved(from, to)
        }

        fun lift() {
            held++
        }

        fun cancel() {
            held = 0
            moved = false
        }

        fun drop() {
            if (!lifted || view == null) return
            held--
            if (lifted) return
            val ctx = requireContext()
            val coins = rows.filterIsInstance<Coin>()
            if (moved) {
                moved = false
                val saved = if (pins) Pins else if (mode == Mode.MINE) Mine else Hand
                saved.order(ctx, coins)
            }
            bind()
        }

        /** Подсказка у ползунка: где сейчас список. Закреплённые стоят в своём порядке — у них всегда название. */
        fun place(i: Int): String? {
            val c = rows.getOrNull(i) as? Coin ?: return null
            return when (if (!pins && query.isBlank() && mode == Mode.SORT) sort else null) {
                Sort.AZ, Sort.ZA -> c.title.take(1).uppercase()
                Sort.NEW, Sort.OLD -> c.born?.take(4) ?: "—"
                Sort.BIG, Sort.SMALL -> Coin.rank(c, turnover)?.let { getString(R.string.rank, it) } ?: "—"
                null -> c.title
            }
        }

        // ---------- строки ----------
        override fun getItemCount() = rows.size
        override fun getItemViewType(position: Int) = if (rows[position] is Coin) COIN else NOTE

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return when (viewType) {
                COIN -> CoinHolder(ItemCoinBinding.inflate(inf, parent, false))
                else -> NoteHolder(ItemHeaderBinding.inflate(inf, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows[position]
            if (holder is NoteHolder && row is Int) holder.b.tvHeader.setText(row)
            if (holder is CoinHolder && row is Coin) tile(holder.b, row)
        }

        private fun tile(b: ItemCoinBinding, c: Coin) {
            val ctx = b.root.context
            val pin = Pins.now(ctx).any { it in c.tickers }
            val star = Mine.now(ctx).firstOrNull { it in c.tickers }           // могла быть отмечена под другим тикером той же монеты
            val rank = Coin.rank(c, turnover)
            b.root.setBackgroundResource(if (pin) R.drawable.bg_tile_pin else R.drawable.bg_glass_panel)
            b.tvTicker.text = c.title
            b.tvName.text = c.name

            val age = query.isBlank() && mode == Mode.SORT && (sort == Sort.NEW || sort == Sort.OLD)
            val side = if (age) c.born else rank?.let { getString(R.string.rank, it) }
            b.boxSide.visibility = if (side == null) View.GONE else View.VISIBLE
            b.tvSide.text = side
            b.tvSideName.setText(if (age) R.string.sort_launch else R.string.sort_turnover)

            Ui.pin(b.btnPin, pin)
            b.btnPin.setOnClickListener { togglePin(c) }
            Ui.star(b.btnStar, star != null, star == null && !Mine.canAdd(ctx, c.id))
            b.btnStar.setOnClickListener { Ui.toggleMine(requireActivity(), star ?: c.id) }
            Fmt.press(b.root, 0.98f)
            b.root.setOnClickListener {
                Ui.hideKeyboard(requireActivity())
                startActivity(CoinActivity.intent(requireContext(), c, rank, turnover.values.maxOrNull() ?: 0))
            }
        }
    }

    private class CoinHolder(val b: ItemCoinBinding) : RecyclerView.ViewHolder(b.root)
    private class NoteHolder(val b: ItemHeaderBinding) : RecyclerView.ViewHolder(b.root)

    private companion object {
        const val NOTE = 0
        const val COIN = 1
    }
}
