package com.hurstia.monitor

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CoinState(val about: About? = null, val loading: Boolean = false, val error: Exception? = null)

class CoinViewModel : ViewModel() {
    private val live = MutableLiveData(CoinState())
    val state: LiveData<CoinState> get() = live
    private var busy = false
    private var shown = ""          // язык показанного описания

    /** Открытое раньше показывается сразу и без запроса; свежее уже показано — ничего не делает. */
    fun load(coin: String, lang: String) {
        if (busy || (shown == lang && live.value?.about != null)) return
        busy = true
        live.value = CoinState(loading = true)
        viewModelScope.launch {
            var old: About? = null
            try {
                val saved = withContext(Dispatchers.IO) { Account.savedAbout(coin, lang) }
                old = saved?.first
                if (saved != null) shown = lang
                val ask = (Account.now.bound || Coin.isOpen(coin)) && (saved == null || saved.second)
                live.value = CoinState(old, loading = old == null && ask)
                if (ask) {
                    val fresh = withContext(Dispatchers.IO) { Account.fetchAbout(coin, lang) }
                    shown = lang
                    live.value = CoinState(fresh)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                live.value = CoinState(old, error = if (old == null) e else null)      // старое описание лучше ошибки
            } finally {
                busy = false
            }
        }
    }
}
