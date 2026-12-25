package dev.oneapp.data.action

import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.at
import dev.oneapp.core.dayOf
import dev.oneapp.core.today
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Countdowns, work time, reminders, check backs and the time they count (T2). */
class TimerActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.StartCountdown -> startCountdown(action, ctx)
        is Action.StartWork -> startWork(action, ctx)
        is Action.SetReminder -> setReminder(action, ctx)
        is Action.CheckBack -> checkBack(action, ctx)
        is Action.MoveReminder -> moveReminder(action, ctx)
        is Action.PauseTimer -> pause(action, ctx)
        is Action.ResumeTimer -> resume(action, ctx)
        is Action.StopTimer -> stop(action, ctx)
        is Action.AddTime -> addTime(action, ctx)
        is Action.EditTime -> editTime(action, ctx)
        else -> null
    }

    private suspend fun startCountdown(a: Action.StartCountdown, ctx: Ctx): Outcome {
        if (a.minutes !in 1..MAX_MINUTES) throw CantDo("A countdown is 1 to 1440 minutes.")
        val id = Ids.new()
        val line = "Started ${minutesWords(a.minutes)} on ${a.label}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line
            val task = if (a.targetKind == Kind.TASK) a.targetId?.let { get(Tables.task, it) ?: throw CantDo("That task is gone.") } else null
            val projectId = if (task != null) task.projectId else projectOf(a.targetKind, a.targetId)
            about = aboutOf(a.targetKind, a.targetId)
            if (task != null && task.state == TaskState.OPEN) put(Tables.task, task.copy(state = TaskState.STARTED, startedAt = now, updatedAt = now))
            val length = a.minutes * MINUTE_MS
            put(Tables.timer, Timer(id = id, kind = TimerKind.COUNTDOWN, label = a.label, targetKind = a.targetKind, targetId = a.targetId,
                projectId = projectId, state = TimerState.RUNNING, startedAt = now, fireAt = now + length, lengthMs = length, by = ctx.by, createdAt = now))
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun startWork(a: Action.StartWork, ctx: Ctx): Outcome {
        val id = Ids.new()
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val p = get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
            val counting = many(Tables.timer, "SELECT * FROM timer WHERE kind = 'WORK' AND state IN ('RUNNING', 'PAUSED') AND projectId = ? AND deletedAt IS NULL", a.projectId)
            if (counting.isNotEmpty()) throw CantDo("Already counting.")
            line = "Started timing ${p.title}"; did = line; about = Kind.PROJECT to p.id
            put(Tables.timer, Timer(id = id, kind = TimerKind.WORK, label = p.title, targetKind = Kind.PROJECT, targetId = p.id, projectId = p.id,
                state = TimerState.RUNNING, startedAt = now, leftMs = 0, by = ctx.by, createdAt = now))
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun setReminder(a: Action.SetReminder, ctx: Ctx): Outcome {
        if (a.at <= ctx.store.clock.now()) throw CantDo("That time has passed.")
        val id = Ids.new()
        val clock = ctx.store.clock
        val time = Instant.ofEpochMilli(a.at).atZone(clock.zone())
        val near = ChronoUnit.DAYS.between(clock.today(), time.toLocalDate()) < 7
        val line = "Reminder set for ${time.format(if (near) WEEKDAY else DATE_TIME)}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line
            about = aboutOf(a.targetKind, a.targetId)
            put(Tables.timer, Timer(id = id, kind = TimerKind.REMINDER, label = a.label, targetKind = a.targetKind, targetId = a.targetId,
                projectId = projectOf(a.targetKind, a.targetId), state = TimerState.WAITING, fireAt = a.at, by = ctx.by, createdAt = now))
        }
        return Outcome(line, log, listOf(id))
    }

    /** One waiting check back per thing: a new day moves the one there is. Noon of the day; it never rings. */
    private suspend fun checkBack(a: Action.CheckBack, ctx: Ctx): Outcome {
        val fireAt = ctx.store.clock.at(LocalDate.parse(a.day), NOON)
        var shown = ""
        val line = "Check back on ${LocalDate.parse(a.day).format(DATE)}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = aboutOf(a.targetKind, a.targetId)
            val waiting = many(Tables.timer, "SELECT * FROM timer WHERE kind = 'CHECK_BACK' AND state = 'WAITING' AND targetKind = ? AND targetId = ? AND deletedAt IS NULL",
                a.targetKind.name, a.targetId).firstOrNull()
            val row = waiting?.copy(fireAt = fireAt, label = a.label ?: waiting.label)
                ?: Timer(id = Ids.new(), kind = TimerKind.CHECK_BACK, label = a.label ?: "", targetKind = a.targetKind, targetId = a.targetId,
                    projectId = projectOf(a.targetKind, a.targetId), state = TimerState.WAITING, fireAt = fireAt, by = ctx.by, createdAt = now)
            shown = row.id
            put(Tables.timer, row)
        }
        return Outcome(line, log, listOf(shown))
    }

    /**
     * The same reminder or check back at another time. One that rang (a countdown too) waits again as a reminder. One that is done or taken
     * away stays so, and moving to where it is changes nothing.
     */
    private suspend fun moveReminder(a: Action.MoveReminder, ctx: Ctx): Outcome {
        val clock = ctx.store.clock
        val time = Instant.ofEpochMilli(a.at).atZone(clock.zone())
        var line = "Moved"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.timer, a.timerId) ?: throw CantDo("That reminder is gone.")
            val checkBack = t.kind == TimerKind.CHECK_BACK
            if (!checkBack && t.kind != TimerKind.REMINDER && !(t.kind == TimerKind.COUNTDOWN && t.state == TimerState.RANG)) throw CantDo("That can't be moved.")
            if (t.state == TimerState.DONE || t.state == TimerState.CANCELLED) return@write
            if (t.state == TimerState.WAITING && t.fireAt == a.at) return@write
            if (!checkBack && a.at <= now) throw CantDo("That time has passed.")
            val near = ChronoUnit.DAYS.between(clock.today(), time.toLocalDate()) < 7
            line = if (checkBack) "Check back on ${time.format(DATE)}" else "Reminder moved to ${time.format(if (near) WEEKDAY else DATE_TIME)}"
            did = line; about = aboutOf(t.targetKind, t.targetId)
            put(Tables.timer, t.copy(kind = if (checkBack) TimerKind.CHECK_BACK else TimerKind.REMINDER, state = TimerState.WAITING, fireAt = a.at, lengthMs = null))
        }
        return Outcome(line, log, listOf(a.timerId))
    }

    /** A countdown keeps what is left, a work timer what it has counted. Paused twice changes nothing. */
    private suspend fun pause(a: Action.PauseTimer, ctx: Ctx): Outcome {
        val line = "Paused"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.timer, a.timerId) ?: throw CantDo("That timer is gone.")
            if (t.state != TimerState.RUNNING) return@write
            did = line; about = aboutOf(t.targetKind, t.targetId)
            val paused = if (t.kind == TimerKind.WORK) t.copy(state = TimerState.PAUSED, leftMs = countedMs(t, now), startedAt = null)
                else t.copy(state = TimerState.PAUSED, leftMs = ((t.fireAt ?: now) - now).coerceAtLeast(0), fireAt = null)
            put(Tables.timer, paused)
        }
        return Outcome(line, log, listOf(a.timerId))
    }

    private suspend fun resume(a: Action.ResumeTimer, ctx: Ctx): Outcome {
        val line = "Going again"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.timer, a.timerId) ?: throw CantDo("That timer is gone.")
            if (t.state != TimerState.PAUSED) return@write
            did = line; about = aboutOf(t.targetKind, t.targetId)
            val running = if (t.kind == TimerKind.WORK) t.copy(state = TimerState.RUNNING, startedAt = now)
                else t.copy(state = TimerState.RUNNING, fireAt = now + (t.leftMs ?: 0), leftMs = null)
            put(Tables.timer, running)
        }
        return Outcome(line, log, listOf(a.timerId))
    }

    /**
     * Stop, by me: DONE, also for one that has rung ("Done" on Today). The app's own stop of a countdown that has run out: RANG, which can't be undone.
     * A countdown or work timer that is still counting ends with its time kept as a TimeEntry.
     */
    private suspend fun stop(a: Action.StopTimer, ctx: Ctx): Outcome {
        val byApp = ctx.by == By.APP
        val ends = if (byApp) TimerState.RANG else TimerState.DONE
        var line = "Stopped"
        var project: String? = null
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.timer, a.timerId) ?: throw CantDo("That timer is gone.")
            if (t.state in ENDED && (byApp || t.state != TimerState.RANG)) return@write
            if (byApp) undo = Undo.NEVER
            val entry = if (t.state in LIVE && (t.kind == TimerKind.COUNTDOWN || t.kind == TimerKind.WORK)) endTimer(t, ctx.store.clock, ends)
                else { put(Tables.timer, t.copy(state = ends)); null }
            val title = entry?.projectId?.let { get(Tables.project, it)?.title }
            project = entry?.projectId?.takeIf { title != null && !byApp }
            line = when {
                entry != null && title != null -> "Stopped. ${minutesWords(entry.minutes)} on $title"
                else -> "Stopped"
            }
            did = line
            about = t.targetKind?.let { k -> t.targetId?.let { k to it } }
        }
        return Outcome(line, log, listOf(a.timerId), project)
    }

    private suspend fun addTime(a: Action.AddTime, ctx: Ctx): Outcome {
        if (a.minutes !in 1..MAX_MINUTES) throw CantDo("By hand, 1 to 1440 minutes.")
        val day = LocalDate.parse(a.day)
        if (day.isAfter(ctx.store.clock.today())) throw CantDo("That day hasn't come yet.")
        val id = Ids.new()
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val p = get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
            line = "Added ${minutesWords(a.minutes)} to ${p.title}"; did = line; about = Kind.PROJECT to p.id
            put(Tables.timeEntry, TimeEntry(id = id, projectId = p.id, day = day.toString(), minutes = a.minutes, note = a.note, byHand = true, createdAt = now))
            workedOn(p.id)
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun editTime(a: Action.EditTime, ctx: Ctx): Outcome {
        if (a.minutes !in 1..MAX_MINUTES) throw CantDo("By hand, 1 to 1440 minutes.")
        val day = a.day?.let(LocalDate::parse)
        if (day != null && day.isAfter(ctx.store.clock.today())) throw CantDo("That day hasn't come yet.")
        val line = "Changed time to ${minutesWords(a.minutes)}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val old = get(Tables.timeEntry, a.timeEntryId) ?: throw CantDo("That time is gone.")
            did = line; about = Kind.TIME_ENTRY to old.id
            put(Tables.timeEntry, old.copy(minutes = a.minutes, day = day?.toString() ?: old.day))
        }
        return Outcome(line, log, listOf(a.timeEntryId))
    }

    private companion object {
        const val MAX_MINUTES = 1440
        const val MINUTE_MS = 60_000L
        /** Under a minute of counting is not kept. */
        const val MIN_KEPT_MS = 60_000L
        val NOON: LocalTime = LocalTime.NOON
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
        val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale.ENGLISH)
        val WEEKDAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, HH:mm", Locale.ENGLISH)
        val LIVE = setOf(TimerState.WAITING, TimerState.RUNNING, TimerState.PAUSED)
        val ENDED = setOf(TimerState.DONE, TimerState.RANG, TimerState.CANCELLED)

        fun minutesWords(m: Int): String = if (m == 1) "1 minute" else "$m minutes"
    }
}

/** The thing a timer is about, when both parts are known. */
private fun aboutOf(kind: Kind?, id: String?): Pair<Kind, String>? = if (kind != null && id != null) kind to id else null

/** The project a timer or reminder belongs to: a task's project, or the project itself. */
private suspend fun Store.Tx.projectOf(kind: Kind?, id: String?): String? = when {
    id == null -> null
    kind == Kind.PROJECT -> id
    kind == Kind.TASK -> get(Tables.task, id)?.projectId
    else -> null
}

/**
 * Ends a timer inside the caller's write. Its counted time is a countdown's length minus what is left, or a work timer's time so far.
 * A timer that counted a minute or more on a project keeps a TimeEntry on the day it was created, rounded to the nearest minute.
 * Only a timer that is still going is ended; returns the entry made, or null.
 */
suspend fun Store.Tx.endTimer(t: Timer, clock: AppClock, ends: TimerState = TimerState.DONE): TimeEntry? {
    if (t.state !in setOf(TimerState.WAITING, TimerState.RUNNING, TimerState.PAUSED)) return null
    val counted = countedMs(t, now)
    put(Tables.timer, if (t.kind == TimerKind.WORK) t.copy(state = ends, startedAt = null, leftMs = counted) else t.copy(state = ends))
    if (counted < 60_000L) return null
    val projectId = t.projectId ?: return null
    val entry = TimeEntry(id = Ids.from("time|${t.id}"), projectId = projectId, taskId = t.targetId.takeIf { t.targetKind == Kind.TASK },
        timerId = t.id, day = clock.dayOf(t.createdAt).toString(), minutes = ((counted + 30_000L) / 60_000L).toInt(), createdAt = now)
    put(Tables.timeEntry, entry)
    workedOn(projectId)
    return entry
}

private fun countedMs(t: Timer, now: Long): Long {
    val counted = when (t.kind) {
        TimerKind.COUNTDOWN -> {
            val length = t.lengthMs ?: 0L
            val left = when (t.state) {
                TimerState.RUNNING -> (t.fireAt ?: now) - now
                TimerState.PAUSED -> t.leftMs ?: length
                else -> length
            }
            length - left.coerceIn(0L, length)
        }
        TimerKind.WORK -> (t.leftMs ?: 0L) + if (t.state == TimerState.RUNNING) now - (t.startedAt ?: now) else 0L
        else -> 0L
    }
    return counted.coerceAtLeast(0L)
}
