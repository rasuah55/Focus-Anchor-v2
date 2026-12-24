package dev.oneapp.app.work

import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.notify.Due
import dev.oneapp.app.notify.DueKind
import dev.oneapp.core.action.Action
import dev.oneapp.core.at
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.LocalTime

/**
 * What is due when an alarm goes off: timers, deadlines, "digest ready", habits and study. Everything is read from the database at that
 * moment and marked once it is said, so an alarm that comes twice says nothing twice.
 */
class DueWork(private val graph: AppGraph) {
    private val lock = Mutex()
    private val clock get() = graph.clock
    private val store get() = graph.store

    fun register(calls: AlarmCalls) {
        calls.on(Moment.RING) { ring() }
        calls.on(Moment.DEADLINES) { deadlines() }
        calls.on(Moment.DIGEST) { digestReady() }
        calls.on(Moment.HABIT) { habits(it) }
        calls.on(Moment.STUDY) { study(it) }
        calls.on(Moment.QUIET_END) { held() }
        calls.afterRestart("due") { held() }
        // Ongoing notifications don't survive a restart or an update.
        calls.afterRestart("running") { graph.runningNotes.show() }
    }

    /** What the quiet hours or a phone that was off held back. */
    private suspend fun held() {
        deadlines()
        digestReady()
    }

    /** Every timer whose time has come: under an hour late it rings, up to a day it is said without sound, later only marked as rung. */
    suspend fun ring() = lock.withLock {
        val now = clock.now()
        for (timer in graph.alarmPlanner.ringable()) {
            val at = timer.fireAt ?: continue
            val late = now - at
            if (late < 0) continue
            val sensitive = graph.sensitivity.of(Kind.TIMER, timer.id)
            if (late < HOUR_MS) graph.notifier.ringing(timer.id, timer.label, timer.kind == TimerKind.COUNTDOWN, sensitive)
                ?.let { graph.ring(timer.id, it) }
            else if (late <= DAY_MS) graph.notifier.missed(timer.id, timer.label, at, sensitive, timer.targetId.takeIf { timer.targetKind == Kind.TASK })
            // By the app: state RANG, and a countdown's time is counted.
            graph.runner.run(Action.StopTimer(timer.id), By.APP)
        }
    }

    /** Deadlines are said from 09:00, or from the end of the quiet hours when that is later. */
    suspend fun deadlines() = lock.withLock {
        val from = time(graph.settings.get(Settings.quietFrom), Settings.quietFrom.default)
        val until = time(graph.settings.get(Settings.quietUntil), Settings.quietUntil.default)
        if (clock.now() < clock.at(clock.today(), AlarmPlanner.deadlinesTime(from, until))) return@withLock
        graph.notifier.deadlines(dueTasks() + dueOpportunities())
        Unit
    }

    /** "Today's digest is ready", once a day, when its time has passed. Silent once I have opened it, and while I am away. */
    suspend fun digestReady() = lock.withLock {
        val today = clock.today()
        val readyAt = time(graph.settings.get(Settings.digestReadyAt), Settings.digestReadyAt.default)
        if (clock.now() < clock.at(today, readyAt)) return@withLock
        if (graph.status.get(DIGEST_MARK)?.detail == today.toString()) return@withLock
        val digest = store.get(Tables.digest, today.toString()) ?: return@withLock
        // A catch-up for today means I am away (05-rules, 12).
        if (digest.openedAt != null || store.get(Tables.digest, "back-$today") != null) return@withLock
        if (graph.notifier.digest(today, digest.standing)) graph.status.ok(DIGEST_MARK, today.toString())
    }

    private suspend fun habits(ids: List<String>) {
        for (id in ids) {
            val habit = store.get(Tables.habit, id)?.takeIf { it.remindAt != null } ?: continue
            graph.notifier.habit(habit.id, habit.title, graph.sensitivity.of(Kind.HABIT, habit.id))
        }
    }

    private suspend fun study(ids: List<String>) {
        for (id in ids) {
            val subject = store.get(Tables.studySubject, id)?.takeIf { it.remindAt != null && it.on } ?: continue
            val count = questions(subject)
            if (count == 0) continue
            val sensitive = subject.forKind?.let { kind -> subject.forId?.let { graph.sensitivity.of(kind, it) } } == true
            graph.notifier.study(subject.id, subject.title, count, sensitive)
        }
    }

    /** How many questions are still to be asked today: at most the subject's number a day, less those answered today. */
    private suspend fun questions(subject: StudySubject): Int {
        val start = clock.at(clock.today(), LocalTime.MIDNIGHT)
        val tomorrow = clock.at(clock.today().plusDays(1), LocalTime.MIDNIGHT)
        val cards = many(Tables.studyCard, "SELECT * FROM study_card WHERE subjectId = ? AND deletedAt IS NULL", subject.id)
        val answered = cards.count { (it.lastReviewAt ?: 0) >= start }
        val due = cards.count { it.state != CardState.SUSPENDED && it.dueAt < tomorrow && (it.lastReviewAt ?: 0) < start }
        return minOf(due, subject.perDay - answered).coerceAtLeast(0)
    }

    private suspend fun dueTasks(): List<Due> = many(
        Tables.task, "SELECT * FROM task WHERE state IN ('OPEN', 'STARTED') AND dueOn IS NOT NULL AND deletedAt IS NULL " +
            "AND (projectId IS NULL OR projectId IN (SELECT id FROM project WHERE deletedAt IS NULL))",
    ).mapNotNull { task ->
        val day = day(task.dueOn) ?: return@mapNotNull null
        Due(DueKind.TASK, task.id, task.text, day, graph.sensitivity.of(Kind.TASK, task.id), setOn = setOn(task))
    }

    private suspend fun dueOpportunities(): List<Due> {
        // One with a task made from it that has a date is announced by the task.
        val tasked = many(Tables.task, "SELECT * FROM task WHERE fromId IS NOT NULL AND dueOn IS NOT NULL AND deletedAt IS NULL")
            .mapNotNull { it.fromId }.toSet()
        return many(
            Tables.opportunity, "SELECT * FROM opportunity WHERE state IN ('INTERESTED', 'IN_PROGRESS') AND deadline IS NOT NULL AND deletedAt IS NULL",
        ).mapNotNull { opportunity ->
            val day = day(opportunity.deadline) ?: return@mapNotNull null
            val finding = store.get(Tables.finding, opportunity.id) ?: return@mapNotNull null
            Due(DueKind.OPPORTUNITY, opportunity.id, finding.title, day, graph.sensitivity.of(Kind.FINDING, opportunity.id),
                setOn = clock.dayOf(finding.foundAt), madeIntoTask = opportunity.id in tasked)
        }
    }

    /** The day the task got the date it has now, from the log; null when the log no longer says. */
    private suspend fun setOn(task: Task): LocalDate? {
        val changes = many(Tables.logChange, "SELECT * FROM log_change WHERE rowId = ? ORDER BY rev DESC", task.id)
        val set = changes.firstOrNull { dueIn(it.after) == task.dueOn && dueIn(it.before) != task.dueOn } ?: return null
        return store.get(Tables.log, set.logId)?.let { clock.dayOf(it.at) }
    }

    private fun dueIn(row: String?): String? = row?.let { Json.parseToJsonElement(it).jsonObject["dueOn"]?.jsonPrimitive?.contentOrNull }

    private fun day(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun time(text: String, default: String): LocalTime = AlarmPlanner.timeOf(text) ?: LocalTime.parse(default)

    private suspend fun <T : KeptRow> many(table: Table<T>, sql: String, arg: String? = null): List<T> =
        store.db.daoOf(table).many(RoomRawQuery(sql) { statement -> arg?.let { statement.bindText(1, it) } })

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val DIGEST_MARK = "notice:digest"
    }
}
