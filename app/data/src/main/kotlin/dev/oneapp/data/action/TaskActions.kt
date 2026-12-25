package dev.oneapp.data.action

import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.dayOf
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Words
import dev.oneapp.data.Store
import java.time.LocalDate

/** Adding, editing, finishing and splitting tasks (T1). A tick is the one action with side effects: see [tick]. */
class TaskActions : ActionHandler {
    private val timers = TimerActions()

    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.AddTask -> add(action, ctx)
        is Action.EditTask -> edit(action, ctx)
        is Action.SetTaskState -> setState(action, ctx)
        is Action.SplitTask -> split(action, ctx)
        else -> timers.run(action, ctx)
    }

    /** The same task twice does nothing: the same thing from the same note, or the same text in the same project within five seconds. */
    private suspend fun add(a: Action.AddTask, ctx: Ctx): Outcome {
        val text = a.text.trim()
        if (text.isEmpty()) throw CantDo("There's nothing to save yet.")
        // What the app adds by itself says which; what I add I have just typed.
        val line = if (ctx.by == By.APP) "Added a task: $text" else "Added a task"
        var shown = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val twin = twinOf(a)
            if (twin != null) { shown = twin.id; return@write }
            val parentId = a.parentId
            val parent = parentId?.let { get(Tables.task, it) ?: throw CantDo("That task is gone.") }
            if (parent?.parentId != null) throw CantDo("That's already a small step.")
            val projectId = a.projectId ?: parent?.projectId
            val id = Ids.new()
            shown = id
            did = line; about = Kind.TASK to id
            val position = parentId?.let { many(Tables.task, "SELECT * FROM task WHERE parentId = ? AND deletedAt IS NULL", it).size } ?: 0
            put(Tables.task, Task(id = id, text = text, projectId = projectId, parentId = parentId, position = position, doOn = a.doOn, dueOn = a.dueOn,
                dueAt = a.dueAt, minutes = a.minutes, energy = a.energy, repeat = a.repeat, by = ctx.by, fromKind = a.fromKind, fromId = a.fromId,
                createdAt = now, updatedAt = now))
            // What I add is work on the project; what the app adds by itself is not.
            if (ctx.by == By.ME && projectId != null) workedOn(projectId)
        }
        return Outcome(line, log, listOf(shown))
    }

    private suspend fun Store.Tx.twinOf(a: Action.AddTask): Task? {
        val plain = Words.plain(a.text)
        val fromId = a.fromId
        if (fromId != null) many(Tables.task, "SELECT * FROM task WHERE fromId = ?", fromId).firstOrNull { Words.plain(it.text) == plain }?.let { return it }
        return many(Tables.task, "SELECT * FROM task WHERE createdAt >= ? AND deletedAt IS NULL", (now - DUPLICATE_MS).toString())
            .firstOrNull { it.projectId == a.projectId && Words.plain(it.text) == plain }
    }

    /**
     * A move of doOn to a later day adds one to putOff. At task.slipTimes the app asks once, for good, whether to make it smaller or let it go.
     */
    private suspend fun edit(a: Action.EditTask, ctx: Ctx): Outcome {
        var line = "Changed a task"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val old = get(Tables.task, a.taskId) ?: throw CantDo("That task is gone.")
            val text = a.text?.let { if (it.isBlank()) throw CantDo("There's nothing to save yet."); it } ?: old.text
            val doOn = keep(a.doOn, old.doOn)
            val before = old.doOn
            val movedLater = a.doOn != null && before != null && doOn != null && doOn > before
            val putOff = old.putOff + if (movedLater) 1 else 0
            val task = old.copy(text = text, projectId = keep(a.projectId, old.projectId), doOn = doOn, dueOn = keep(a.dueOn, old.dueOn),
                dueAt = keep(a.dueAt, old.dueAt), minutes = a.minutes ?: old.minutes, energy = a.energy ?: old.energy, repeat = a.repeat ?: old.repeat,
                putOff = putOff)
            if (task == old) return@write
            if (movedLater) line = "Moved: ${task.text}"
            did = line; about = Kind.TASK to old.id
            put(Tables.task, task.copy(updatedAt = now))
            if (movedLater && putOff >= slipLimit()) {
                ask(AskKind.SLIPPING_TASK, "“$text” has moved ${times(putOff)} times.", "Making it smaller often helps.",
                    Action.SetTaskState(task.id, TaskState.DROPPED), about = Kind.TASK to task.id,
                    projectId = task.projectId)
            }
        }
        return Outcome(line, log, listOf(a.taskId))
    }

    private suspend fun setState(a: Action.SetTaskState, ctx: Ctx): Outcome {
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val task = get(Tables.task, a.taskId) ?: throw CantDo("That task is gone.")
            if (task.state == a.state) return@write
            val today = ctx.store.clock.dayOf(now)
            when (a.state) {
                TaskState.DONE -> {
                    line = "Done: ${task.text}"; did = line; about = Kind.TASK to task.id
                    tick(task, today, ctx.store.clock)
                }
                else -> {
                        line = when (a.state) {
                        TaskState.STARTED -> "Started: ${task.text}"
                        TaskState.DROPPED -> "Let go: ${task.text}"
                        else -> "Opened again: ${task.text}"
                    }
                    did = line; about = Kind.TASK to task.id
                    put(Tables.task, task.copy(state = a.state, startedAt = if (a.state == TaskState.STARTED) task.startedAt ?: now else task.startedAt,
                        doneAt = null, updatedAt = now))
                }
            }
        }
        return Outcome(line, log, listOf(a.taskId))
    }

    /**
     * A tick: the task is done; its countdown stops and the time it counted is kept; a written next step for the same words is cleared; the project counts it as work.
     * A repeating task makes its next one, dated from the day it was due. The last sub-step ticks its parent the same way.
     */
    internal suspend fun Store.Tx.tick(task: Task, today: LocalDate, clock: AppClock) {
        put(Tables.task, task.copy(state = TaskState.DONE, doneAt = now, updatedAt = now))
        many(Tables.timer, "SELECT * FROM timer WHERE targetKind = 'TASK' AND targetId = ? AND kind = 'COUNTDOWN' " +
            "AND state IN ('WAITING', 'RUNNING', 'PAUSED') AND deletedAt IS NULL", task.id).forEach { endTimer(it, clock, TimerState.CANCELLED) }
        task.projectId?.let { projectId ->
            get(Tables.project, projectId)?.let { p ->
                val sameWords = p.nextStep?.let { Words.plain(it) == Words.plain(task.text) } == true
                if (sameWords) put(Tables.project, p.copy(nextStep = null, nextStepAt = null, updatedAt = now))
            }
            workedOn(projectId)
        }
        if (task.repeat != Repeat.NONE) {
            val next = nextRepeat(task, today, now)
            val there = any(Tables.task, next.id)
            // Ticked, reopened and ticked again: the next one is there already, with whatever I did to it since.
            if (there == null) put(Tables.task, next) else if (there.deletedAt != null) put(Tables.task, there.copy(deletedAt = null))
        }
        task.parentId?.let { parentId ->
            val siblings = many(Tables.task, "SELECT * FROM task WHERE parentId = ? AND deletedAt IS NULL", parentId)
            val parent = get(Tables.task, parentId)
            if (parent != null && parent.state != TaskState.DONE && siblings.all { it.state == TaskState.DONE || it.state == TaskState.DROPPED }) tick(parent, today, clock)
        }
        if (task.fromKind == Kind.FINDING) task.fromId?.let { appliedFor(it) }
    }

    /** The last task of an opportunity I was interested in is ticked: I'm on it now. Nothing is asked. */
    private suspend fun Store.Tx.appliedFor(findingId: String) {
        val opp = get(Tables.opportunity, findingId)?.takeIf { it.state == OppState.INTERESTED } ?: return
        val left = many(Tables.task, "SELECT * FROM task WHERE fromId = ? AND deletedAt IS NULL", findingId)
            .any { it.state != TaskState.DONE && it.state != TaskState.DROPPED }
        if (!left) put(Tables.opportunity, opp.copy(state = OppState.IN_PROGRESS))
    }

    /** Two to five smaller steps under the task. A step is not split again. */
    private suspend fun split(a: Action.SplitTask, ctx: Ctx): Outcome {
        val steps = a.steps.map { it.trim() }.filter { it.isNotEmpty() }
        if (steps.size !in 2..5) throw CantDo("Smaller steps come in two to five lines.")
        val ids = mutableListOf<String>()
        var line = "Already added"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val parent = get(Tables.task, a.taskId) ?: throw CantDo("That task is gone.")
            if (parent.parentId != null) throw CantDo("That's already a small step.")
            val there = many(Tables.task, "SELECT * FROM task WHERE parentId = ? AND deletedAt IS NULL", parent.id)
            // A second tap on "Add these" adds nothing that is there already.
            val fresh = steps.filter { step -> there.none { Words.plain(it.text) == Words.plain(step) } }
            if (fresh.isNotEmpty()) line = "Added ${fresh.size} smaller ${if (fresh.size == 1) "step" else "steps"}"
            did = line; about = Kind.TASK to parent.id
            fresh.forEachIndexed { i, text ->
                val id = Ids.new()
                ids += id
                put(Tables.task, Task(id = id, text = text, projectId = parent.projectId, parentId = parent.id, position = there.size + i, by = ctx.by,
                    createdAt = now, updatedAt = now))
            }
        }
        return Outcome(line, log, ids)
    }

    private suspend fun Store.Tx.slipLimit(): Int = Settings.taskSlipTimes.parse(get(Tables.setting, Settings.taskSlipTimes.key)?.value)

    private companion object {
        const val DUPLICATE_MS = 5_000L
        val WORDS = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

        /** Null = leave it as it is; "" = empty it. */
        fun keep(new: String?, old: String?): String? = if (new == null) old else new.ifEmpty { null }

        fun times(n: Int): String = WORDS.getOrNull(n) ?: n.toString()

        /** The next day of a repeat, counted from the day it was due, that is after today. Its id is fixed, so one tick makes one next task. */
        fun nextRepeat(t: Task, today: LocalDate, now: Long): Task {
            val base = (t.dueOn ?: t.doOn)?.let(LocalDate::parse) ?: today
            // Counted from the first day each time, so a month's end doesn't creep: 31 January, 28 February, 31 March.
            var times = 1L
            while (!advance(base, t.repeat, times).isAfter(today)) times++
            val day = advance(base, t.repeat, times)
            val delta = java.time.temporal.ChronoUnit.DAYS.between(base, day)
            return t.copy(id = Ids.from("repeat|${t.id}"), state = TaskState.OPEN, startedAt = null, doneAt = null, putOff = 0,
                dueOn = t.dueOn?.let { LocalDate.parse(it).plusDays(delta).toString() },
                doOn = (t.doOn?.let { LocalDate.parse(it).plusDays(delta) } ?: if (t.dueOn == null) day else null)?.toString(),
                createdAt = now, updatedAt = now, deletedAt = null)
        }

        fun advance(d: LocalDate, r: Repeat, times: Long): LocalDate = when (r) {
            Repeat.DAILY -> d.plusDays(times)
            Repeat.WEEKLY -> d.plusWeeks(times)
            Repeat.MONTHLY -> d.plusMonths(times)
            Repeat.NONE -> d
        }
    }
}
