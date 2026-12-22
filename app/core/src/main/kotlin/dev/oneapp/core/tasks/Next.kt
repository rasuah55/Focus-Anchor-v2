package dev.oneapp.core.tasks

import dev.oneapp.core.model.Energy
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.text.Words
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** A task as the short list reads it. Days are read by the caller from AppClock. */
data class NextTask(
    val id: String, val text: String, val projectId: String?, val parentId: String?, val position: Int, val state: TaskState,
    val doOn: LocalDate?, val dueOn: LocalDate?, val minutes: Int?, val energy: Energy?, val startedOn: LocalDate?,
    val createdOn: LocalDate, val createdAt: Long,
)

/** A project as the short list reads it. nextStep is only what I wrote; nextStepOn is the day I wrote it. */
data class NextProject(
    val id: String, val title: String, val state: ProjectState, val nextStep: String?, val nextStepOn: LocalDate?, val nextStepAt: Long,
)

/** One row of the list, or a thing in "more". key = the task id, or "step:<projectId>" for a written step that is no task. */
data class Item(
    val key: String, val taskId: String?, val projectId: String?, val text: String, val reason: String, val score: Double,
    val dueOn: String?, val minutes: Int?, val energy: Energy?, val createdAt: Long,
)

/** shown = the rows at the top, at most `short`; more = everything else that could be done. */
data class NextList(val shown: List<Item>, val more: List<Item>)

/** What to do next: the short list, and one pick for when I can't choose. Plain rules, no AI, no money. */
object Next {
    private const val SOON_AHEAD = 7L
    private const val SLEEPING_BACK = 14L
    private const val SLEEPING_AHEAD = 7L
    private const val STEP_BONUS = 2.0
    private const val ACTIVE_BONUS = 2.0
    private const val STARTED_BONUS = 4.0
    private const val DUE_OR_PLANNED_BONUS = 5.0
    private const val SHORT_TASK_BONUS = 1.5
    private const val HIGH_ENERGY_BONUS = 3.0

    /** Highest score first, then the older one. */
    private val BEST_FIRST: Comparator<Item> = compareByDescending<Item> { it.score }.thenBy { it.createdAt }

    /** A candidate task, with its project when the project is known; an unknown project counts as none. */
    private class Cand(val task: NextTask, val project: NextProject?) {
        val projectId: String? get() = project?.id
    }

    fun list(tasks: List<NextTask>, projects: List<NextProject>, today: LocalDate, short: Int): NextList {
        val byId = projects.associateBy { it.id }
        val pool = candidates(tasks, byId, today)
        val items: Map<Cand, Item> = pool.associateWith { item(it, today) }
        val ranked = Comparator<Cand> { a, b -> BEST_FIRST.compare(items.getValue(a), items.getValue(b)) }

        val eligible = pool.filter { eligible(it.task, today) }
        val soon = eligible.filter { c -> c.task.doOn != null || c.task.dueOn?.let { days(today, it) <= SOON_AHEAD } == true }
        val started = eligible.filter { it.task.state == TaskState.STARTED && it !in soon }
        val first = (soon.sortedWith(ranked) + started.sortedWith(ranked)).map { items.getValue(it) }

        val taken = (soon + started).map { it.projectId }.toSet()
        val rest = eligible.filter { it !in soon && it !in started }
        val steps = mutableListOf<Item>()
        for (p in projects.filter { it.state == ProjectState.ACTIVE && it.id !in taken }) {
            val own = rest.filter { it.projectId == p.id }
            val step = p.nextStep?.takeIf { it.isNotBlank() }
            if (step == null) {
                own.minWithOrNull(ranked)?.let { steps += items.getValue(it) }
                continue
            }
            val match = own.firstOrNull { Words.plain(it.task.text) == Words.plain(step) }
            // The step is a task I put off to a later day: it mustn't come back as a sentence.
            if (match == null && pool.any { it.projectId == p.id && Words.plain(it.task.text) == Words.plain(step) }) continue
            steps += if (match != null) items.getValue(match).let { it.copy(score = it.score + STEP_BONUS + age(p.nextStepOn, today)) }
            else stepItem(p, today)
        }
        if (null !in taken) rest.filter { it.projectId == null }.minWithOrNull(ranked)?.let { steps += items.getValue(it) }

        val rows = first + steps.sortedWith(BEST_FIRST)
        val shown = rows.take(max(0, short))
        val shownKeys = shown.map { it.key }.toSet()
        val rowKeys = rows.map { it.key }.toSet()
        val (later, now) = pool.filter { items.getValue(it).key !in rowKeys }.partition { !eligible(it.task, today) }
        val rest2 = rows.filter { it.key !in shownKeys } + now.map { items.getValue(it) }
        // What I put off to a later day stands last, by that day.
        return NextList(shown, rest2.sortedWith(BEST_FIRST) + later.sortedBy { it.task.doOn }.map { items.getValue(it) })
    }

    /** The one thing to do, for when I can't choose: drops what I swapped away, what is too long, and what is too much energy. */
    fun pick(items: List<Item>, minutes: Int?, energy: Energy?, skipped: Set<String>): Item? {
        val rank = { it: Item -> it.score + if (energy == Energy.HIGH && it.energy == Energy.HIGH) HIGH_ENERGY_BONUS else 0.0 }
        return items
            .filter { it.key !in skipped }
            .filter { minutes == null || it.minutes == null || it.minutes <= minutes }
            .filter { energy != Energy.LOW || it.energy == null || it.energy == Energy.LOW }
            .sortedWith(compareByDescending<Item>(rank).thenBy { it.createdAt })
            .firstOrNull()
    }

    /** Open and started tasks. A task with open sub-steps is replaced by its first sub-step. One level only. */
    private fun candidates(tasks: List<NextTask>, byId: Map<String, NextProject>, today: LocalDate): List<Cand> {
        val open = tasks.filter { it.state == TaskState.OPEN || it.state == TaskState.STARTED }
        val kids = open.filter { it.parentId != null }.groupBy { it.parentId }.mapValues { (_, v) -> v.sortedBy { it.position } }
        val chosen = open.filter { it.parentId == null }.map { parent ->
            // A step has its parent's days unless it has its own, so splitting something doesn't hide its deadline.
            kids[parent.id]?.firstOrNull()?.let {
                it.copy(projectId = it.projectId ?: parent.projectId, doOn = it.doOn ?: parent.doOn, dueOn = it.dueOn ?: parent.dueOn)
            } ?: parent
        }
        return chosen.map { t -> Cand(t, t.projectId?.let { byId[it] }) }
            .filter { c -> c.project == null || c.project.state == ProjectState.ACTIVE || inWindow(c.task, today) }
            .map { c -> if (c.project == null) Cand(c.task.copy(projectId = null), null) else c }
    }

    /** A sleeping, finished or dropped project shows only its dates from 14 days back to 7 ahead. */
    private fun inWindow(t: NextTask, today: LocalDate): Boolean =
        listOfNotNull(t.dueOn, t.doOn).any { days(today, it) in -SLEEPING_BACK..SLEEPING_AHEAD }

    /** A task that is not waiting for a day later than today. Later ones stay under "more". */
    private fun eligible(t: NextTask, today: LocalDate): Boolean = t.doOn == null || !t.doOn.isAfter(today)

    private fun item(c: Cand, today: LocalDate): Item {
        val t = c.task
        return Item(
            key = t.id, taskId = t.id, projectId = c.projectId, text = t.text, reason = reason(t, c.project, today),
            score = score(t, c.project, today), dueOn = t.dueOn?.toString(), minutes = t.minutes, energy = t.energy, createdAt = t.createdAt,
        )
    }

    private fun stepItem(p: NextProject, today: LocalDate): Item = Item(
        key = "step:${p.id}", taskId = null, projectId = p.id, text = p.nextStep.orEmpty(), reason = "Next in ${p.title}",
        score = ACTIVE_BONUS + STEP_BONUS + age(p.nextStepOn, today), dueOn = null, minutes = null, energy = null, createdAt = p.nextStepAt,
    )

    /** The first reason that fits, in the order of the spec. */
    private fun reason(t: NextTask, project: NextProject?, today: LocalDate): String {
        val due = t.dueOn
        val doOn = t.doOn
        return when {
            due != null && !due.isBefore(today) -> dueWords(due, today)
            due != null -> fromWords(due, today)
            doOn != null && doOn.isBefore(today) -> fromWords(doOn, today)
            doOn != null && doOn == today -> "Planned for today"
            t.startedOn != null -> startedWords(t.startedOn, today)
            project != null -> "Next in ${project.title}"
            else -> "Next on your list"
        }
    }

    private fun score(t: NextTask, project: NextProject?, today: LocalDate): Double {
        var s = 0.0
        t.dueOn?.let { s += dueScore(days(today, it)) }
        if (t.doOn != null && !t.doOn.isAfter(today)) s += DUE_OR_PLANNED_BONUS
        if (t.state == TaskState.STARTED) s += STARTED_BONUS
        if (project?.state == ProjectState.ACTIVE) s += ACTIVE_BONUS
        if (t.minutes != null && t.minutes in 1..15) s += SHORT_TASK_BONUS
        return s + age(t.createdOn, today)
    }

    /** x = days ahead of the deadline; negative = past. */
    private fun dueScore(x: Long): Double = when {
        x > 14 -> max(0.5, 2 - (x - 14) * 0.05)
        x >= 0 -> 2 + 10 * ((14 - x) / 14.0).pow(1.6)
        x >= -2 -> 12.0
        x >= -16 -> 12 - 10 * (-x - 2) / 14.0
        else -> 2.0
    }

    /** Up to 2 points, one per week waited. */
    private fun age(since: LocalDate?, today: LocalDate): Double =
        if (since == null) 0.0 else min(2.0, max(0L, days(since, today)) / 7.0)

    private fun days(from: LocalDate, to: LocalDate): Long = ChronoUnit.DAYS.between(from, to)

    private fun dueWords(due: LocalDate, today: LocalDate): String = when (days(today, due)) {
        0L -> "Due today"
        1L -> "Due tomorrow"
        in 2..6 -> "Due on ${weekday(due)}"
        else -> "Due on ${dayMonth(due)}"
    }

    private fun fromWords(day: LocalDate, today: LocalDate): String = when (days(day, today)) {
        1L -> "From yesterday"
        in 2..6 -> "From ${weekday(day)}"
        in 7..13 -> "From last week"
        else -> "From ${dayMonth(day)}"
    }

    private fun startedWords(day: LocalDate, today: LocalDate): String = when (days(day, today)) {
        0L -> "Started today"
        1L -> "Started yesterday"
        in 2..6 -> "Started on ${weekday(day)}"
        else -> "Started on ${dayMonth(day)}"
    }

    private fun weekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    private fun dayMonth(d: LocalDate): String = "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"
}
