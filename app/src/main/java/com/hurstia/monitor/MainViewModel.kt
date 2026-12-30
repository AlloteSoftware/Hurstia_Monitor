package com.hurstia.monitor

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.time.LocalDate

enum class Problem { OFFLINE, SERVER, UPDATE }

/** Что показать на «Рынке»: day — последние данные (сохранённые или свежие), momentum — за неделю до weekEnd, groups — на её конец. */
data class MarketState(
    val day: Day? = null,
    val momentum: Momentum? = null,
    val groups: Groups? = null,
    val weekEnd: LocalDate? = null,
    val loading: Boolean = false,
    val problem: Problem? = null,
)

class CoinsState(val list: List<Coin> = emptyList(), val loading: Boolean = false, val error: Exception? = null)

class ConnectState(val busy: Boolean = false, val error: Exception? = null)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(File(app.filesDir, "api"))
    private val state = MutableLiveData(MarketState())
    val market: LiveData<MarketState> get() = state

    private var busy = false
    private var freshAt = 0L        // когда последний раз получили ответ сервера (часы с загрузки телефона)

    /** Сначала сохранённое, затем свежее. Без [force] сервер спрашиваем не чаще раза в 10 минут: пакет выходит раз в сутки. */
    fun load(force: Boolean) {
        if (busy) return
        if (!force && freshAt != 0L && SystemClock.elapsedRealtime() - freshAt < FRESH_MS) return
        busy = true
        state.value = now().copy(loading = true)
        viewModelScope.launch {
            try {
                if (now().day == null) {
                    val day = withContext(Dispatchers.IO) { store.saved(Store.TODAY, Day::parse) }
                    if (day != null) {
                        state.value = now().copy(day = day)
                        week(day, savedOnly = true)
                    }
                }
                val day = withContext(Dispatchers.IO) { store.fetch(Store.TODAY, Day::parse) }
                state.value = now().copy(day = day, problem = null)
                freshAt = SystemClock.elapsedRealtime()
                Notices.seen(getApplication(), day)
                week(day, savedOnly = false)
                state.value = now().copy(loading = false)
            } catch (e: HttpFail) {
                fail(Problem.SERVER)
            } catch (e: IOException) {
                fail(Problem.OFFLINE)
            } catch (e: NewSchema) {
                fail(Problem.UPDATE)
            } catch (e: JSONException) {
                fail(Problem.SERVER)
            } catch (e: java.time.DateTimeException) {
                fail(Problem.SERVER)
            } finally {
                busy = false
            }
        }
    }

    /** Итог недели и группы есть только в пакете за воскресенье: если сегодняшний не такой, берём прошлое воскресенье. Не вышло — их на экране нет. */
    private suspend fun week(day: Day, savedOnly: Boolean) {
        val end = day.weekEnd
        var w = day.takeIf { day.date == end }
        if (w == null && end >= FIRST_DAY) {
            val path = "/v1/day/$end"
            w = withContext(Dispatchers.IO) {
                // прошедший день не правится: один раз получили — больше не спрашиваем
                val old = store.saved(path, Day::parse)
                if (old != null || savedOnly) old else try {
                    store.fetch(path, Day::parse).also { store.forgetDays(path) }
                } catch (e: Exception) {
                    null
                }
            }
        }
        // неделя та же, а получить её сейчас не удалось — прежнее значение остаётся
        if (w != null || now().weekEnd != end) state.value = now().copy(momentum = w?.momentum, groups = w?.groups, weekEnd = end)
    }

    // ── монеты ──

    private val coinsState = MutableLiveData(CoinsState())
    val coins: LiveData<CoinsState> get() = coinsState
    private var coinsBusy = false
    private var coinsFresh = false

    /** Список для поиска: сначала сохранённый, затем свежий — раз за запуск. */
    fun loadCoins() {
        if (coinsBusy || coinsFresh) return
        coinsBusy = true
        viewModelScope.launch {
            var list = coinsState.value?.list.orEmpty()
            coinsState.value = CoinsState(list, loading = true)
            try {
                if (list.isEmpty()) {
                    list = withContext(Dispatchers.IO) { store.saved(COINS, Coin::parseList) }.orEmpty()
                    coinsState.value = CoinsState(list, loading = true)
                }
                list = withContext(Dispatchers.IO) { store.fetch(COINS, Coin::parseList) }
                coinsFresh = true
                coinsState.value = CoinsState(list)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                coinsState.value = CoinsState(list, error = e)
            } finally {
                coinsBusy = false
            }
        }
    }

    // ── аккаунт ──

    private val connectState = MutableLiveData(ConnectState())
    val connect: LiveData<ConnectState> get() = connectState
    private var accountAt = 0L

    fun connect(token: String) {
        if (connectState.value?.busy == true) return
        connectState.value = ConnectState(busy = true)
        viewModelScope.launch {
            connectState.value = try {
                withContext(Dispatchers.IO) { Account.bind(token) }
                ConnectState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ConnectState(error = e)
            }
        }
    }

    /** Тариф и остаток описаний, не чаще раза в минуту. Не вышло — остаются прежние. */
    fun refreshAccount() {
        if (!Account.now.bound || (accountAt != 0L && SystemClock.elapsedRealtime() - accountAt < 60_000)) return
        accountAt = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { Account.refresh() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { /* нет сети; отключённое устройство Account отметил сам */ }
        }
    }

    private fun fail(p: Problem) { state.value = now().copy(loading = false, problem = p) }

    private fun now(): MarketState = state.value ?: MarketState()

    private companion object {
        const val COINS = "/v1/coins"
        const val FRESH_MS = 10 * 60 * 1000L
        val FIRST_DAY: LocalDate = LocalDate.of(2026, 12, 1)       // раньше на сервере файлов нет
    }
}
