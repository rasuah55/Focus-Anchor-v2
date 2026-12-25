package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.Store
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Goals and habits (H1, H2). Every change is one log line that Undo takes back. Study actions belong to another package and come back null here. */
class GrowthActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.AddGoal -> addGoal(action, ctx)
        is Action.EditGoal -> editGoal(action, ctx)
        is Action.AddMilestone -> addMilestone(action, ctx)
        is Action.TickMilestone -> tickMilestone(action, ctx)
        is Action.EditMilestone -> editMilestone(action, ctx)
        is Action.PutUnderGoal -> putUnder(action, ctx)
        is Action.AddHabit -> addHabit(action, ctx)
        is Action.EditHabit -> editHabit(action, ctx)
        is Action.TickHabit -> tickHabit(action, ctx)
        is Action.BreakHabit -> breakHabit(action, ctx)
        else -> null
    }

    private suspend fun addGoal(a: Action.AddGoal, ctx: Ctx): Outcome {
        if (a.title.isBlank()) throw CantDo("A goal needs a title.")
        val id = Ids.new()
        val milestones = a.milestones.filter { it.isNotBlank() }
        val line = "Added a goal: ${a.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.GOAL to id
            put(Tables.goal, Goal(id = id, title = a.title, why = a.why?.takeIf { it.isNotEmpty() }, targetOn = a.targetOn?.takeIf { it.isNotEmpty() }, createdAt = now, updatedAt = now))
            milestones.forEachIndexed { i, title -> put(Tables.milestone, Milestone(id = Ids.new(), goalId = id, title = title, position = i)) }
            val madeKind = a.madeFromKind; val madeId = a.madeFromId
            if (madeKind != null && madeId != null) link(Kind.GOAL to id, madeKind to madeId, LinkRole.MADE_FROM, ctx.by)
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun editGoal(a: Action.EditGoal, ctx: Ctx): Outcome {
        val goal = ctx.store.get(Tables.goal, a.goalId) ?: throw CantDo("That goal is gone.")
        if (a.title?.isBlank() == true) throw CantDo("A goal needs a title.")
        val next = goal.copy(
            title = a.title ?: goal.title,
            why = textOrKeep(a.why, goal.why),
            targetOn = textOrKeep(a.targetOn, goal.targetOn),
            state = a.state ?: goal.state,
        )
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = "Changed a goal"; about = Kind.GOAL to goal.id
            if (next != goal) put(Tables.goal, next.copy(updatedAt = now))
        }
        return Outcome("Changed a goal", log, listOf(goal.id))
    }

    private suspend fun addMilestone(a: Action.AddMilestone, ctx: Ctx): Outcome {
        ctx.store.get(Tables.goal, a.goalId) ?: throw CantDo("That goal is gone.")
        if (a.title.isBlank()) throw CantDo("A milestone needs a title.")
        val id = Ids.new()
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = "Added a milestone"; about = Kind.MILESTONE to id
            val last = many(Tables.milestone, "SELECT * FROM milestone WHERE goalId = ? AND deletedAt IS NULL", a.goalId).maxOfOrNull { it.position } ?: -1
            put(Tables.milestone, Milestone(id = id, goalId = a.goalId, title = a.title, position = last + 1))
        }
        return Outcome("Added a milestone", log, listOf(id))
    }

    private suspend fun tickMilestone(a: Action.TickMilestone, ctx: Ctx): Outcome {
        val milestone = ctx.store.get(Tables.milestone, a.milestoneId) ?: throw CantDo("That milestone is gone.")
        val line = if (a.done) "Done: ${milestone.title}" else "Not done yet: ${milestone.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.MILESTONE to milestone.id
            val current = get(Tables.milestone, milestone.id) ?: return@write
            if ((current.doneAt != null) != a.done) put(Tables.milestone, current.copy(doneAt = if (a.done) now else null))
        }
        return Outcome(line, log, listOf(milestone.id))
    }

    private suspend fun editMilestone(a: Action.EditMilestone, ctx: Ctx): Outcome {
        val milestone = ctx.store.get(Tables.milestone, a.milestoneId) ?: throw CantDo("That milestone is gone.")
        if (a.title.isBlank()) throw CantDo("A milestone needs a title.")
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = "Changed a milestone"; about = Kind.MILESTONE to milestone.id
            val current = get(Tables.milestone, milestone.id) ?: return@write
            if (current.title != a.title) put(Tables.milestone, current.copy(title = a.title))
        }
        return Outcome("Changed a milestone", log, listOf(milestone.id))
    }

    private suspend fun putUnder(a: Action.PutUnderGoal, ctx: Ctx): Outcome {
        val goal = ctx.store.get(Tables.goal, a.goalId) ?: throw CantDo("That goal is gone.")
        if (a.kind !in UNDER_KINDS) throw CantDo("Only a project, a topic, a habit or a finding goes under a goal.")
        val title = ctx.store.titleOf(a.kind, a.id) ?: throw CantDo("That's gone.")
        val line = if (a.on) "Put $title under ${goal.title}" else "Took $title out of ${goal.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = a.kind to a.id
            if (!a.on) unlink(a.id, goal.id, LinkRole.UNDER)
            else if (get(Tables.link, linkId(a.id, goal.id, LinkRole.UNDER))?.state != LinkState.ACTIVE) putUnderGoal(a.kind to a.id, goal.id, ctx.by)
        }
        return Outcome(line, log, listOf(goal.id))
    }

    private suspend fun addHabit(a: Action.AddHabit, ctx: Ctx): Outcome {
        if (a.title.isBlank()) throw CantDo("A habit needs a name.")
        checkLimits(a.times, a.windowDays)
        a.goalId?.let { ctx.store.get(Tables.goal, it) ?: throw CantDo("That goal is gone.") }
        a.projectId?.let { ctx.store.get(Tables.project, it) ?: throw CantDo("That project is gone.") }
        val id = Ids.new()
        val createdOn = ctx.store.clock.today().toString()
        val line = "Added a habit: ${a.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.HABIT to id
            put(Tables.habit, Habit(id = id, title = a.title, times = a.times, windowDays = a.windowDays, remindAt = a.remindAt?.takeIf { it.isNotEmpty() }, createdOn = createdOn))
            a.goalId?.let { putUnderGoal(Kind.HABIT to id, it, ctx.by) }
            a.projectId?.let { link(Kind.HABIT to id, Kind.PROJECT to it, LinkRole.UNDER, ctx.by) }
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun editHabit(a: Action.EditHabit, ctx: Ctx): Outcome {
        val habit = ctx.store.get(Tables.habit, a.habitId) ?: throw CantDo("That habit is gone.")
        if (a.title?.isBlank() == true) throw CantDo("A habit needs a name.")
        val times = a.times ?: habit.times
        val windowDays = a.windowDays ?: habit.windowDays
        checkLimits(times, windowDays)
        val next = habit.copy(title = a.title ?: habit.title, times = times, windowDays = windowDays, remindAt = textOrKeep(a.remindAt, habit.remindAt))
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = "Changed a habit"; about = Kind.HABIT to habit.id
            if (next != habit) put(Tables.habit, next)
        }
        return Outcome("Changed a habit", log, listOf(habit.id))
    }

    /** One row per habit and day: ticking it again changes nothing, unticking bins the row, ticking brings it back. */
    private suspend fun tickHabit(a: Action.TickHabit, ctx: Ctx): Outcome {
        val habit = ctx.store.get(Tables.habit, a.habitId) ?: throw CantDo("That habit is gone.")
        val day = parseDay(a.day)
        val today = ctx.store.clock.today()
        if (day.isAfter(today) || day.isBefore(today.minusDays(7))) throw CantDo("You can tick today and the 7 days before.")
        val rowId = "${habit.id}:$day"
        val line = if (a.done) "Ticked ${habit.title}" else "Unticked ${habit.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.HABIT to habit.id
            if (a.done) {
                put(Tables.habitDay, HabitDay(id = rowId, habitId = habit.id, day = day.toString()))
            } else {
                val row = get(Tables.habitDay, rowId)
                if (row != null) bin(Tables.habitDay, row)
            }
        }
        return Outcome(line, log, listOf(habit.id))
    }

    private suspend fun breakHabit(a: Action.BreakHabit, ctx: Ctx): Outcome {
        val habit = ctx.store.get(Tables.habit, a.habitId) ?: throw CantDo("That habit is gone.")
        val from = parseDay(a.fromDay); val until = parseDay(a.untilDay)
        if (until.isBefore(from)) throw CantDo("A break can't end before it starts.")
        val id = Ids.from("break|${habit.id}|$from|$until")   // the same break tapped twice is one break
        val line = "Break until " + BREAK_DAY.format(until)
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.HABIT to habit.id
            put(Tables.habitBreak, HabitBreak(id = id, habitId = habit.id, fromDay = from.toString(), untilDay = until.toString()))
        }
        return Outcome(line, log, listOf(id))
    }

    /** A thing belongs to one goal at a time: putting it under another goal takes it out of the first. */
    private suspend fun Store.Tx.putUnderGoal(from: Pair<Kind, String>, goalId: String, by: By) {
        many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'UNDER' AND deletedAt IS NULL", from.second)
            .filter { it.toKind == Kind.GOAL && it.toId != goalId }
            .forEach { bin(Tables.link, it) }
        link(from, Kind.GOAL to goalId, LinkRole.UNDER, by)
    }

    private suspend fun Store.titleOf(kind: Kind, id: String): String? = when (kind) {
        Kind.PROJECT -> get(Tables.project, id)?.title
        Kind.TOPIC -> get(Tables.topic, id)?.title
        Kind.HABIT -> get(Tables.habit, id)?.title
        Kind.FINDING -> get(Tables.finding, id)?.title
        else -> null
    }

    private fun checkLimits(times: Int, windowDays: Int) {
        if (windowDays !in 1..30 || times !in 1..windowDays) throw CantDo("A habit counts 1 to 30 days, and asks for 1 up to all of them.")
    }

    private fun parseDay(text: String): LocalDate = runCatching { LocalDate.parse(text) }.getOrNull() ?: throw CantDo("That's not a day.")

    /** Null leaves the text as it is, "" empties it, anything else replaces it. */
    private fun textOrKeep(new: String?, old: String?): String? = when (new) {
        null -> old
        "" -> null
        else -> new
    }

    private companion object {
        val UNDER_KINDS = setOf(Kind.PROJECT, Kind.TOPIC, Kind.HABIT, Kind.FINDING)
        val BREAK_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    }
}
