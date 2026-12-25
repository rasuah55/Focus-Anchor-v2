package dev.oneapp.data

import dev.oneapp.core.assistant.DayAsk
import dev.oneapp.core.model.*
import dev.oneapp.core.tasks.Next
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One row of an answer about my day: a tap opens the thing. */
data class DayRow(val kind: Kind, val id: String, val title: String, val line: String?)

/** empty = what to say when there is no row. */
data class DayAnswer(val title: String, val rows: List<DayRow>, val empty: String)

private val DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
private val DAY_TIME = DateTimeFormatter.ofPattern("EEEE, d MMMM, HH:mm", Locale.ENGLISH)
private const val NEWS_ROWS = 10
private const val WEEK = 6L

/** "What should I do", "what's due" and the like, read straight from my things by rules: no AI, no cost. [short] = how long the short list is. */
suspend fun Store.dayAnswer(ask: DayAsk, short: Int): DayAnswer {
    var answer: DayAnswer? = null
    quiet {
        val today = clock.today()
        val zone = clock.zone()
        answer = when (ask) {
            DayAsk.NEXT, DayAsk.TASKS -> {
                val projects = rows(Tables.project).associateBy { it.id }
                val tasks = rows(Tables.task).filter { (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && (it.projectId == null || it.projectId in projects) }
                val list = Next.list(tasks.map { nextTask(it, zone) }, projects.values.map { nextProject(it, zone) }, today, short)
                val items = if (ask == DayAsk.NEXT) list.shown else list.shown + list.more
                val found = items.map { DayRow(if (it.taskId != null) Kind.TASK else Kind.PROJECT, it.taskId ?: it.projectId!!, it.text, it.reason) }
                if (ask == DayAsk.NEXT) DayAnswer("What to do next", found, "Nothing waiting to be done.")
                else DayAnswer("Your tasks", found, "No open tasks.")
            }
            DayAsk.DUE_TODAY -> due("Due today", "Nothing due today.") { !it.isAfter(today) }
            DayAsk.DUE_TOMORROW -> due("Due tomorrow", "Nothing due tomorrow.") { it == today.plusDays(1) }
            DayAsk.DUE_WEEK -> due("Due this week", "Nothing due this week.") { !it.isAfter(today.plusDays(WEEK)) }
            DayAsk.REMINDERS -> {
                val waiting = rows(Tables.timer).filter { it.kind == TimerKind.REMINDER && it.state == TimerState.WAITING }.sortedBy { it.fireAt ?: Long.MAX_VALUE }
                DayAnswer("Your reminders", waiting.map { t ->
                    val time = t.fireAt?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone).format(DAY_TIME) }
                    DayRow(Kind.TIMER, t.id, t.label, time)
                }, "No reminders waiting.")
            }
            DayAsk.NEW -> news()
        }
    }
    return answer!!
}

/** Open tasks and the opportunities I am after, with a deadline that [wanted] takes, soonest first. What is past is still due. */
private suspend fun Store.Tx.due(title: String, empty: String, wanted: (LocalDate) -> Boolean): DayAnswer {
    val today = java.time.Instant.ofEpochMilli(now).atZone(clock.zone()).toLocalDate()
    val projects = rows(Tables.project).map { it.id }.toSet()
    val tasks = rows(Tables.task).filter { (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && (it.projectId == null || it.projectId in projects) }
    // One with a dated task made from it is listed as the task.
    val tasked = tasks.filter { it.dueOn != null }.mapNotNull { it.fromId }.toSet()
    val findings = rows(Tables.finding).associateBy { it.id }
    val open = rows(Tables.opportunity).filter { (it.state == OppState.INTERESTED || it.state == OppState.IN_PROGRESS) && it.id !in tasked }
    val all = tasks.map { Triple(Kind.TASK, it.id, it.text) to it.dueOn } +
        open.mapNotNull { o -> findings[o.id]?.let { Triple(Kind.FINDING, o.id, it.title) to o.deadline } }
    val found = all.mapNotNull { (thing, iso) -> iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf(wanted)?.let { thing to it } }
        .sortedBy { it.second }
    return DayAnswer(title, found.map { (thing, day) ->
        val line = when {
            day.isBefore(today) -> "Was due ${day.format(DAY)}"
            day == today -> "Today"
            day == today.plusDays(1) -> "Tomorrow"
            else -> day.format(DAY)
        }
        DayRow(thing.first, thing.second, thing.third, line)
    }, empty)
}

/** What the newest digest brought, with the digest itself first. */
private suspend fun Store.Tx.news(): DayAnswer {
    val digest = rows(Tables.digest).maxByOrNull { it.builtAt } ?: return DayAnswer("New", emptyList(), "No digest yet.")
    val day = LocalDate.parse(digest.day).format(DAY)
    val found = digest.parts.flatMap { part -> part.entries.filter { it.kind == Kind.FINDING }.map { DayRow(it.kind, it.id, it.line, part.title) } }
        .distinctBy { it.id }.take(NEWS_ROWS)
    return DayAnswer("New on $day", listOf(DayRow(Kind.DIGEST, digest.day, "Open the digest", null)) + found, "Nothing new.")
}
