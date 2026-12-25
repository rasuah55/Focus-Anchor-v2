package dev.oneapp.app.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.RoomRawQuery
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.openIntent
import dev.oneapp.core.digest.Quiet
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The moments the phone is woken for (T2.1). RING is a timer's own time; the others come round every day. */
enum class Moment { RING, NIGHT, DIGEST, DEADLINES, HABIT, STUDY, QUIET_END }

/** One alarm: its moment, when, and the rows it is for. */
data class Planned(val moment: Moment, val at: Long, val ids: List<String> = emptyList())

/** What the alarms are worked out from. [timers] are only those that can still ring. */
data class PlanInput(
    val now: Long, val zone: ZoneId, val timers: List<Timer>, val habits: List<Habit>, val subjects: List<StudySubject>,
    val readyAt: LocalTime, val nightLead: Int, val quietFrom: LocalTime, val quietUntil: LocalTime,
)

/** Keeps one alarm per moment, worked out from the database and the settings, so undo, restore and a restart put them right by themselves. */
class AlarmPlanner(private val context: Context, private val store: Store, private val settings: SettingsBook) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    /** Sets the alarm of every moment that has one and takes away the others. */
    suspend fun plan() = lock.withLock {
        val planned = times(input()).associateBy { it.moment }
        for (moment in Moment.entries) {
            val next = planned[moment]
            if (next == null) cancel(moment) else set(next)
        }
    }

    /**
     * Plans in the background at the app's start, through WorkManager's queue like the small jobs: the start itself leaves the database
     * alone once it has opened it, so nothing reads it behind the back of whoever started the app.
     */
    fun planSoon() {
        // The app sets WorkManager up before its own start; a test that doesn't has no queue, and nothing is queued.
        if (!WorkManager.isInitialized()) return
        val request = OneTimeWorkRequest.Builder(PlanWorker::class.java).build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** Plans again whenever a table the alarms depend on changes: also a thing a reminder is about, so that binning it and Undo count. */
    fun follow(changed: SharedFlow<Set<String>>, scope: CoroutineScope) {
        // Undispatched: it listens from this line on, not from whenever a thread gets to it.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            changed.collect { tables -> if (tables.any { it in WATCHED }) runCatching { plan() } }
        }
    }

    /** The countdowns and reminders that can still ring. One whose thing is binned, gone or done is left as it is, so that Undo brings it back. */
    suspend fun ringable(): List<Timer> = rows(
        Tables.timer, "SELECT * FROM timer WHERE kind IN ('COUNTDOWN', 'REMINDER') AND state IN ('WAITING', 'RUNNING') AND fireAt IS NOT NULL AND deletedAt IS NULL",
    ).filterNot { over(it.targetKind, it.targetId) }

    private suspend fun over(kind: Kind?, id: String?): Boolean {
        if (kind == null || id == null) return false
        return when (kind) {
            // The tasks of a binned project are gone too, as on every screen.
            Kind.TASK -> store.get(Tables.task, id).let { task ->
                task == null || task.state == TaskState.DONE || task.state == TaskState.DROPPED ||
                    task.projectId?.let { store.get(Tables.project, it) == null } == true
            }
            Kind.PROJECT -> store.get(Tables.project, id).let { it == null || it.state == ProjectState.FINISHED || it.state == ProjectState.DROPPED }
            Kind.NOTE -> store.get(Tables.note, id) == null
            Kind.TOPIC -> store.get(Tables.topic, id) == null
            Kind.FINDING -> store.get(Tables.finding, id) == null ||
                store.get(Tables.opportunity, id)?.state.let { it == OppState.DONE || it == OppState.NOT_FOR_ME }
            else -> false
        }
    }

    private suspend fun input(): PlanInput = PlanInput(
        now = store.clock.now(), zone = store.clock.zone(), timers = ringable(),
        habits = rows(Tables.habit, "SELECT * FROM habit WHERE remindAt IS NOT NULL AND deletedAt IS NULL"),
        subjects = rows(Tables.studySubject, "SELECT * FROM study_subject WHERE remindAt IS NOT NULL AND \"on\" = 1 AND deletedAt IS NULL"),
        readyAt = time(Settings.digestReadyAt), nightLead = settings.get(Settings.nightLeadMinutes),
        quietFrom = time(Settings.quietFrom), quietUntil = time(Settings.quietUntil),
    )

    private suspend fun time(setting: Setting<String>): LocalTime = timeOf(settings.get(setting)) ?: LocalTime.parse(setting.default)

    private suspend fun <T : KeptRow> rows(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))

    private fun set(p: Planned) {
        val wake = intent(p.moment).putExtra(IDS, p.ids.toTypedArray())
        val pending = PendingIntent.getBroadcast(context, p.moment.ordinal, wake, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (p.moment != Moment.RING) return alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.at, pending)
        val show = PendingIntent.getActivity(context, p.moment.ordinal, openIntent(context, Route.Today),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarms.setAlarmClock(AlarmManager.AlarmClockInfo(p.at, show), pending)
    }

    private fun cancel(moment: Moment) {
        val pending = PendingIntent.getBroadcast(context, moment.ordinal, intent(moment), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            ?: return
        alarms.cancel(pending)
        pending.cancel()
    }

    private fun intent(moment: Moment) = Intent(context, AlarmReceiver::class.java).setAction(ACTION + moment.name)

    companion object {
        const val ACTION = "dev.oneapp.alarm."
        const val IDS = "ids"
        const val WORK = "alarms"
        private val NINE = LocalTime.of(9, 0)
        private val WATCHED = listOf(
            Tables.timer, Tables.task, Tables.habit, Tables.studySubject, Tables.setting, Tables.note, Tables.project, Tables.topic,
            Tables.finding, Tables.opportunity,
        ).map { it.name }.toSet()

        /** A time of day as kept in a setting or a row, or null when it isn't one. */
        fun timeOf(text: String?): LocalTime? = text?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

        /** 09:00, or the end of the quiet hours when 09:00 falls in them. */
        fun deadlinesTime(quietFrom: LocalTime, quietUntil: LocalTime): LocalTime =
            Quiet.until(LocalDate.of(1970, 1, 1).atTime(NINE), quietFrom, quietUntil)?.toLocalTime() ?: NINE

        /** When each moment comes next. A timer whose time has passed is planned for now. */
        fun times(input: PlanInput): List<Planned> {
            val now = Instant.ofEpochMilli(input.now).atZone(input.zone)
            fun next(at: LocalTime): Long {
                val today = now.toLocalDate().atTime(at).atZone(input.zone)
                val then = if (today.toInstant() > now.toInstant()) today else now.toLocalDate().plusDays(1).atTime(at).atZone(input.zone)
                return then.toInstant().toEpochMilli()
            }
            /** The rows whose own time of day comes first. */
            fun first(moment: Moment, rows: List<Pair<String, LocalTime>>): Planned? {
                val at = rows.minOfOrNull { next(it.second) } ?: return null
                return Planned(moment, at, rows.filter { next(it.second) == at }.map { it.first })
            }
            val ring = input.timers.mapNotNull { it.fireAt }.minOrNull()?.let { earliest ->
                val at = maxOf(earliest, input.now)
                Planned(Moment.RING, at, input.timers.filter { (it.fireAt ?: Long.MAX_VALUE) <= at }.map { it.id })
            }
            return listOfNotNull(
                ring,
                Planned(Moment.NIGHT, next(input.readyAt.minusMinutes(input.nightLead.toLong()))),
                Planned(Moment.DIGEST, next(input.readyAt)),
                Planned(Moment.DEADLINES, next(deadlinesTime(input.quietFrom, input.quietUntil))),
                first(Moment.HABIT, input.habits.mapNotNull { h -> timeOf(h.remindAt)?.let { h.id to it } }),
                first(Moment.STUDY, input.subjects.mapNotNull { s -> timeOf(s.remindAt)?.let { s.id to it } }),
                Planned(Moment.QUIET_END, next(input.quietUntil)).takeIf { input.quietFrom != input.quietUntil },
            )
        }
    }
}
