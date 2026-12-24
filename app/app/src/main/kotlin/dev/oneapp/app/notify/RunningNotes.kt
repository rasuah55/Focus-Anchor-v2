package dev.oneapp.app.notify

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.room.RoomRawQuery
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.openIntent
import dev.oneapp.app.ui.routeTo
import dev.oneapp.core.AppClock
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The ongoing notification of each countdown and work timer. Worked out from the table, so undo and a restart put it right. */
class RunningNotes(
    private val context: Context, private val store: Store, private val settings: SettingsBook, private val sensitivity: Sensitivity,
    private val notifier: Notifier, private val clock: AppClock,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val lock = Mutex()

    /** Posts those that count or are paused, and takes away the others. */
    suspend fun show() = lock.withLock {
        val timers = if (!settings.get(Settings.notifyTimers)) emptyList() else store.db.daoOf(Tables.timer).many(RoomRawQuery(
            "SELECT * FROM timer WHERE kind IN ('COUNTDOWN', 'WORK') AND state IN ('RUNNING', 'PAUSED') AND deletedAt IS NULL",
        ))
        val wanted = timers.map { TAG + it.id }.toSet()
        manager.activeNotifications.mapNotNull { it.tag }.filter { it.startsWith(TAG) && it !in wanted }.forEach { manager.cancel(it, 0) }
        timers.forEach { post(it) }
    }

    fun follow(changed: SharedFlow<Set<String>>, scope: CoroutineScope) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            changed.collect { tables -> if (tables.any { it in WATCHED }) runCatching { show() } }
        }
        // A forced stop takes them away without a restart of the phone.
        scope.launch { runCatching { show() } }
    }

    private suspend fun post(timer: Timer) {
        val tag = TAG + timer.id
        val paused = timer.state == TimerState.PAUSED
        val route = timer.targetKind?.let { kind -> timer.targetId?.let { routeTo(kind, it) } } ?: Route.Today
        val open = PendingIntent.getActivity(context, tag.hashCode(), openIntent(context, route),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val note = notifier.timerNote()
            .setContentTitle(if (sensitivity.of(Kind.TIMER, timer.id)) Words.SENSITIVE_TITLE else timer.label)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setRequestPromotedOngoing(true)
        val work = timer.kind == TimerKind.WORK
        if (paused) {
            val ms = timer.leftMs ?: 0
            // What is left is rounded up, what has been counted down.
            note.setContentText(Words.paused(((if (work) ms else ms + MINUTE_MS - 1) / MINUTE_MS).toInt(), left = !work)).setShowWhen(false)
        } else {
            val from = if (work) (timer.startedAt ?: clock.now()) - (timer.leftMs ?: 0) else timer.fireAt ?: clock.now()
            note.setWhen(from).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(!work)
        }
        val (word, press) = if (paused) Words.RESUME to Press.RESUME else Words.PAUSE to Press.PAUSE
        note.addAction(0, word, noticeButton(context, Tap(press, timer.id, tag)))
        note.addAction(0, Words.STOP, noticeButton(context, Tap(Press.STOP, timer.id, tag)))
        manager.notify(tag, 0, note.build())
    }

    private companion object {
        const val TAG = "run:"
        const val MINUTE_MS = 60_000L
        val WATCHED = listOf(Tables.timer, Tables.setting, Tables.task, Tables.project, Tables.note, Tables.topic).map { it.name }.toSet()
    }
}
