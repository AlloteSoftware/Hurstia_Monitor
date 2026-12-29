package com.hurstia.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset

/** Виды уведомлений: по каждому переключатель в «Профиле» и канал Android. Новый алерт — пункт сюда, тексты и правило в [Notices.find]. */
enum class Notice(val key: String, val title: Int, val text: Int) {
    REGIME("regime", R.string.notice_regime, R.string.notice_regime_text),
}

/** Готовое уведомление: что показать и что открыть по нажатию. */
class Note(val kind: Notice, val title: String, val text: String, val open: Intent)

/** Уведомления. Сейчас телефон сам несколько раз в день смотрит пакет дня; если понадобится доставка с сервера, она вызовет тот же [show]. */
object Notices {
    private const val JOB = 1
    private const val PERIOD_MS = 4 * 60 * 60 * 1000L
    private const val RETRY_MS = 10 * 60 * 1000L
    private const val REGIME_CODE = "seen_regime"
    private const val REGIME_NAME = "seen_regime_name"
    private const val REGIME_DAY = "seen_regime_day"

    /** Переключатель в приложении. */
    fun wanted(ctx: Context, n: Notice): Boolean = prefs(ctx).getBoolean(n.key, false)

    /** Не выключены ли в настройках телефона: все уведомления приложения или только этот вид. */
    fun allowed(ctx: Context, n: Notice): Boolean {
        val m = manager(ctx)
        return m.areNotificationsEnabled() && m.getNotificationChannel(n.key)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun set(ctx: Context, n: Notice, on: Boolean) {
        prefs(ctx).edit { putBoolean(n.key, on) }
        schedule(ctx)
    }

    fun settings(ctx: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)

    /** Проверка по расписанию нужна, только пока включён хотя бы один вид. Вызывается и при запуске: расписание могло пропасть. */
    fun schedule(ctx: Context) {
        val s = ctx.getSystemService(JobScheduler::class.java)
        val on = Notice.entries.filter { wanted(ctx, it) }
        if (on.isEmpty()) return s.cancel(JOB)
        on.forEach { channel(ctx, it) }
        if (s.getPendingJob(JOB)?.intervalMillis == PERIOD_MS) return
        s.schedule(JobInfo.Builder(JOB, ComponentName(ctx, CheckJob::class.java))
            .setPeriodic(PERIOD_MS)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setBackoffCriteria(RETRY_MS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .setPersisted(true)         // переживает перезагрузку телефона
            .build())
    }

    /** Не из главного потока. false — не было связи, стоит повторить. */
    fun check(ctx: Context): Boolean {
        if (Notice.entries.none { wanted(ctx, it) }) return true
        val store = Store(File(ctx.filesDir, "api"))
        val saved = store.saved(Store.TODAY, Day::parse)
        // новее вчерашнего дня (UTC) пакета не бывает: сеть не трогаем
        val day = if (saved != null && saved.date >= LocalDate.now(ZoneOffset.UTC).minusDays(1)) saved else try {
            store.fetch(Store.TODAY, Day::parse)
        } catch (e: IOException) {
            return false
        } catch (e: Exception) {
            return true                 // ответ не разобрался: повтор не поможет
        }
        val notes = find(Lang.context(ctx), day)
        seen(ctx, day)
        notes.filter { wanted(ctx, it.kind) }.forEach { show(ctx, it) }
        return true
    }

    /** Этот день человек уже видел (на экране или в уведомлении): о нём больше не сообщаем. */
    fun seen(ctx: Context, day: Day) {
        prefs(ctx).edit {
            putString(REGIME_CODE, day.regimeCode)
            putString(REGIME_NAME, Ui.regime(ctx, day.regimeCode) ?: day.regimeName)
            putString(REGIME_DAY, day.date.toString())
        }
    }

    private fun find(ctx: Context, day: Day): List<Note> {
        val p = prefs(ctx)
        val notes = mutableListOf<Note>()
        if (regimeChanged(p.getString(REGIME_CODE, null), p.getString(REGIME_DAY, null), day)) {
            val change = ctx.getString(R.string.notice_from_to, p.getString(REGIME_NAME, ""), Ui.regime(ctx, day.regimeCode) ?: day.regimeName)
            val meaning = Ui.regimePhrase(day.regimeCode)?.let { "\n" + ctx.getString(it) }.orEmpty()
            notes += Note(Notice.REGIME, ctx.getString(Notice.REGIME.title), change + meaning, MainActivity.intent(ctx, MainActivity.MARKET))
        }
        return notes
    }

    /** Только для сборки debug: сделать вид, что раньше режим был другим, и пройти обычную проверку. */
    fun rehearse(ctx: Context) {
        val other = if (prefs(ctx).getString(REGIME_CODE, null) == "mixed") "unison_market" else "mixed"
        prefs(ctx).edit {
            putString(REGIME_CODE, other)
            putString(REGIME_NAME, Ui.regime(ctx, other))
            putString(REGIME_DAY, "2026-01-01")
        }
        Thread { check(ctx.applicationContext) }.start()
    }

    /** Первый увиденный день — точка отсчёта, о нём не сообщаем. */
    fun regimeChanged(seenCode: String?, seenDay: String?, day: Day): Boolean =
        seenCode != null && seenDay != null && day.regimeCode != seenCode && day.date > LocalDate.parse(seenDay)

    fun show(ctx: Context, note: Note) {
        channel(ctx, note.kind)
        val id = note.kind.ordinal
        val open = PendingIntent.getActivity(ctx, id, note.open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager(ctx).notify(id, Notification.Builder(ctx, note.kind.key)
            .setSmallIcon(R.drawable.ic_market)
            .setColor(ContextCompat.getColor(ctx, R.color.accent))
            .setContentTitle(note.title)
            .setContentText(note.text)
            .setStyle(Notification.BigTextStyle().bigText(note.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }

    /** Повторный вызов только обновляет название: язык могли сменить. */
    private fun channel(ctx: Context, n: Notice) =
        manager(ctx).createNotificationChannel(NotificationChannel(n.key, Lang.context(ctx).getString(n.title), NotificationManager.IMPORTANCE_DEFAULT))

    private fun manager(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("notices", Context.MODE_PRIVATE)
}

/** Запускает Android по расписанию из [Notices.schedule], в том числе когда приложение закрыто. */
class CheckJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            val done = try { Notices.check(applicationContext) } catch (e: Exception) { true }
            jobFinished(params, !done)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true       // прервали — запустить ещё раз
}
