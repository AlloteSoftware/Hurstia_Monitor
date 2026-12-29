package com.hurstia.monitor

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hurstia.monitor.databinding.FragmentCoinsBinding
import com.hurstia.monitor.databinding.ItemCoinBinding
import com.hurstia.monitor.databinding.ItemHeaderBinding

/** «Монеты»: поиск; без запроса — «Мои монеты» и весь список. Нажатие — карточка монеты, звёздочка — в «Мои». */
class CoinsFragment : Fragment() {
    private val vm: MainViewModel by activityViewModels()
    private val adapter = Rows()
    private var query = ""

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b = FragmentCoinsBinding.inflate(inflater, container, false)
        Fmt.sidePad(b.page)
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = adapter
        b.list.clipToOutline = true
        b.etSearch.doAfterTextChanged {
            val q = it?.toString().orEmpty()
            if (q != query) {
                query = q
                bind(b)
                b.list.scrollToPosition(0)
            }
        }
        b.tvState.setOnClickListener { vm.loadCoins() }
        vm.coins.observe(viewLifecycleOwner) { bind(b) }
        vm.market.observe(viewLifecycleOwner) { bind(b) }           // места по обороту — из пакета дня
        Mine.list(requireContext()).observe(viewLifecycleOwner) { bind(b) }
        vm.loadCoins()
        return b.root
    }

    private fun bind(b: FragmentCoinsBinding) {
        val s = vm.coins.value ?: CoinsState()
        val turnover = vm.market.value?.day?.turnover.orEmpty()
        val mine = Mine.list(requireContext()).value.orEmpty()
        val rows = mutableListOf<Any>()             // Coin или String — заголовок
        if (query.isBlank()) {
            if (s.list.isNotEmpty()) {
                rows.add(getString(R.string.mine_title))
                val my = mine.mapNotNull { id -> s.list.firstOrNull { id in it.tickers } }
                if (my.isEmpty()) rows.add(getString(R.string.mine_empty)) else rows.addAll(my)
                rows.add(getString(R.string.all_coins))
                rows.addAll(Coin.ordered(s.list, turnover))
            }
        } else {
            rows.addAll(Coin.search(s.list, query))
        }
        val note = when {
            s.list.isEmpty() && s.loading -> getString(R.string.state_loading)
            s.list.isEmpty() && s.error != null -> Ui.error(requireContext(), s.error) + "\n" + getString(R.string.tap_retry)
            s.list.isNotEmpty() && rows.isEmpty() -> getString(R.string.not_found)
            else -> null
        }
        b.tvState.text = note
        b.tvState.visibility = if (note == null) View.GONE else View.VISIBLE
        b.list.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        adapter.show(rows, mine, turnover)
    }

    private inner class Rows : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private var rows: List<Any> = emptyList()
        private var mine: List<String> = emptyList()
        private var turnover: Map<String, Int> = emptyMap()

        @Suppress("NotifyDataSetChanged")
        fun show(rows: List<Any>, mine: List<String>, turnover: Map<String, Int>) {
            this.rows = rows
            this.mine = mine
            this.turnover = turnover
            notifyDataSetChanged()
        }

        override fun getItemCount() = rows.size
        override fun getItemViewType(position: Int) = if (rows[position] is Coin) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 1) CoinHolder(ItemCoinBinding.inflate(inf, parent, false)) else HeadHolder(ItemHeaderBinding.inflate(inf, parent, false))
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows[position]
            if (holder is HeadHolder) holder.b.tvHeader.text = row as String
            if (holder is CoinHolder && row is Coin) {
                val b = holder.b
                b.tvTicker.text = row.title
                b.tvName.text = row.name
                Ui.star(b.btnStar, row.tickers.any { it in mine })
                b.btnStar.setOnClickListener { v ->
                    // добавленная раньше под другим тикером той же монеты убирается под ним же
                    Mine.toggle(v.context, row.tickers.firstOrNull { it in mine } ?: row.id)
                }
                b.root.setOnClickListener {
                    Ui.hideKeyboard(requireActivity())
                    startActivity(CoinActivity.intent(requireContext(), row, Coin.rank(row, turnover)))
                }
            }
        }
    }

    private class CoinHolder(val b: ItemCoinBinding) : RecyclerView.ViewHolder(b.root)
    private class HeadHolder(val b: ItemHeaderBinding) : RecyclerView.ViewHolder(b.root)
}
