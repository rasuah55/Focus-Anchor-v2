package dev.oneapp.core.projects

import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.DecisionState
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.text.Words
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A finding that says something a decision relies on has changed. at = epoch ms of the finding. */
data class ChangedThing(val title: String, val site: String, val at: Long, val decisionId: String)

/** What the return summary is built from. Every list holds this project's rows only. checkedAt = the last outside check. */
data class ReturnFacts(
    val project: Project,
    val tasks: List<Task>,
    val decisions: List<Decision>,
    val notes: List<Note>,
    val changes: List<ChangedThing>,
    val checkedAt: Long? = null,
)

/** How long I have been away: NOW 0-2 days, SHORT 3-13, MEDIUM 14-59, LONG 60 and more. */
enum class Tier { NOW, SHORT, MEDIUM, LONG }

/** One thing the project could do next. guess = where a guess came from (null when I wrote it); taskId = the task it names, if any. */
data class NextStep(val text: String, val line: String, val guess: String?, val taskId: String?)

/** The lines to show on opening a project, in order. next = the step shown after [skipped] "Not this" taps. */
data class Summary(val tier: Tier, val lines: List<String>, val next: NextStep?)

private const val LINE_LIMIT = 110
private const val GUESS_DAYS = 30L
private const val SHORT_DUE_DAYS = 7L
private const val MEDIUM_DUE_DAYS = 14L
private const val LONG_DUE_DAYS = 30L
private const val OLD_STEP_DAYS = 30L
private const val MIN_SENTENCE_WORDS = 4
private val NOT_MINE = setOf(NoteOrigin.ANSWER, NoteOrigin.FINDING, NoteOrigin.POST_IDEA)
private val LINE_STARTS = listOf("next", "todo", "to do", "need to", "try", "check", "ask")

/** Days in words, as the return summary says them: "6 days ago", "3 weeks ago", "over a year ago". */
fun ago(days: Long): String = when {
    days <= 0 -> "today"
    days == 1L -> "1 day ago"
    days < 14 -> "$days days ago"
    days < 60 -> "${days / 7} weeks ago"
    days < 365 -> "${days / 30} months ago"
    else -> "over a year ago"
}

/** The lines shown when I open a project after being away. Pure: the same facts and day always give the same lines. */
fun summary(f: ReturnFacts, today: LocalDate, zone: ZoneId, skipped: Int = 0): Summary {
    val p = f.project
    val lastDay = dayOf(p.lastWorkAt, zone)
    val gap = maxOf(0L, ChronoUnit.DAYS.between(lastDay, today))
    val tier = when {
        gap < 3 -> Tier.NOW
        gap < 14 -> Tier.SHORT
        gap < 60 -> Tier.MEDIUM
        else -> Tier.LONG
    }
    val next = nextSteps(f, today, zone).getOrNull(skipped)
    val nextBlock = if (next == null) listOf("No next step written.") else listOfNotNull(next.line, next.guess)
    val changed = recentChanges(f)
    val lastHereWithDate = "Last here ${dateText(lastDay, today)}, ${ago(gap)}"
    val lines = when (tier) {
        Tier.NOW -> nextBlock
        Tier.SHORT -> {
            val named = changed.filter { c -> next != null && f.decisions.any { it.id == c.decisionId && Words.has(Words.of(next.text).toSet(), it.choice) } }
            listOf("Last here ${ago(gap)}") + changedLines(named, today, zone) + nextBlock + listOfNotNull(dueLine(f, today, SHORT_DUE_DAYS, next?.taskId))
        }
        Tier.MEDIUM -> listOf(lastHereWithDate) + leftOff(f, zone, today) + nextBlock + changedLines(changed, today, zone) +
            listOfNotNull(dueLine(f, today, MEDIUM_DUE_DAYS, next?.taskId)) + counts(f)
        Tier.LONG -> listOf(lastHereWithDate) + leftOff(f, zone, today) + nextBlock + listOfNotNull(forLine(f)) +
            longChanges(f, changed, today, zone) + decidedLines(f, changed, today, zone) +
            listOfNotNull(dueLine(f, today, LONG_DUE_DAYS, next?.taskId)) + counts(f)
    }
    return Summary(tier, lines.map(::clip), next)
}

/** Step ladder: a step I wrote wins alone; otherwise guesses, in order, from tasks, notes and changed decisions. */
private fun nextSteps(f: ReturnFacts, today: LocalDate, zone: ZoneId): List<NextStep> {
    writtenStep(f, today, zone)?.let { return listOf(it) }
    val open = f.tasks.filter { it.deletedAt == null && (it.state == TaskState.OPEN || it.state == TaskState.STARTED) }
    val dueSoon = open.filter { t -> parseDay(t.dueOn)?.let { !it.isBefore(today) && !it.isAfter(today.plusDays(GUESS_DAYS)) } == true }
        .sortedBy { parseDay(it.dueOn) }
    val guesses = mutableListOf<NextStep>()
    (dueSoon + open.sortedByDescending { it.updatedAt }).forEach { t -> guesses += guess(t.text, "a guess, from your tasks", t.id) }
    val mine = f.notes.filter { it.deletedAt == null && it.origin !in NOT_MINE }.sortedByDescending { it.createdAt }
    noteLine(mine) { it.startsWith("- [ ]") }?.let { (note, line) ->
        guesses += guess(line.removePrefix("- [ ]").trim(), "a guess, from your note of ${dateText(dayOf(note.createdAt, zone), today)}", null)
    }
    noteLine(mine) { line -> LINE_STARTS.any { line.lowercase().startsWith(it) } }?.let { (note, line) ->
        guesses += guess(line, "a guess, from your note of ${dateText(dayOf(note.createdAt, zone), today)}", null)
    }
    f.decisions.filter { it.deletedAt == null && it.state == DecisionState.STANDS && f.changes.any { c -> c.decisionId == it.id } }
        .forEach { guesses += guess("recheck your choice of ${it.choice}", "a guess, from an outside change", null) }
    return guesses.distinctBy { it.text }
}

private fun guess(text: String, source: String, taskId: String?) = NextStep(text, "Maybe next: $text", source, taskId)

/** The first line, in the newest notes first, that matches. */
private fun noteLine(notes: List<Note>, matches: (String) -> Boolean): Pair<Note, String>? =
    notes.asSequence().flatMap { n -> n.text.lines().map { it.trim() }.filter(matches).map { n to it } }.firstOrNull()

private fun writtenStep(f: ReturnFacts, today: LocalDate, zone: ZoneId): NextStep? {
    val p = f.project
    val text = p.nextStep?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val at = p.nextStepAt ?: 0L
    val doneLater = f.tasks.any { it.deletedAt == null && it.state == TaskState.DONE && (it.doneAt ?: 0L) > at && Words.has(Words.of(it.text).toSet(), text) }
    val decidedLater = f.decisions.any { it.deletedAt == null && it.decidedAt > at && Words.has(Words.of(it.choice).toSet(), text) }
    if (doneLater || decidedLater) return null
    val old = p.nextStepAt?.let { ChronoUnit.DAYS.between(dayOf(it, zone), today) > OLD_STEP_DAYS } == true
    val written = if (old) " · written ${dateText(dayOf(at, zone), today)}" else ""
    return NextStep(text, "Next: $text$written", null, null)
}

/** The newest thing I did: a decision, a finished task, a note, or an added task. On the newest day, decisions come first. */
private fun leftOff(f: ReturnFacts, zone: ZoneId, today: LocalDate): List<String> {
    val items = mutableListOf<Triple<Long, Int, String>>()
    f.decisions.filter { it.deletedAt == null }.forEach { items += Triple(it.decidedAt, 0, "You decided: \"${it.choice}\"") }
    f.tasks.filter { it.deletedAt == null && it.state == TaskState.DONE && it.doneAt != null }
        .forEach { items += Triple(it.doneAt!!, 1, "You finished: \"${it.text}\"") }
    f.notes.filter { it.deletedAt == null && it.origin !in NOT_MINE }.forEach { n ->
        n.text.lines().firstOrNull { it.isNotBlank() }?.trim()?.let { items += Triple(n.createdAt, 2, "You wrote: \"$it\"") }
    }
    f.tasks.filter { it.deletedAt == null }.forEach { items += Triple(it.createdAt, 3, "You added: \"${it.text}\"") }
    val best = items.sortedWith(compareByDescending<Triple<Long, Int, String>> { dayOf(it.first, zone) }.thenBy { it.second }).firstOrNull()
    return listOfNotNull(best?.third)
}

/** My purpose in a line, else the first sentence of my earliest note that has four words or more. */
private fun forLine(f: ReturnFacts): String? {
    f.project.purpose?.trim()?.takeIf { it.isNotEmpty() }?.let { return "For: $it" }
    val earliest = f.notes.filter { it.deletedAt == null && it.origin !in NOT_MINE }.minByOrNull { it.createdAt } ?: return null
    val sentence = Words.sentences(earliest.text).firstOrNull { it.split(Regex("\\s+")).size >= MIN_SENTENCE_WORDS } ?: return null
    return "For: $sentence"
}

private fun recentChanges(f: ReturnFacts): List<ChangedThing> = f.changes.filter { it.at > f.project.lastWorkAt }.sortedByDescending { it.at }

private fun changedLines(changes: List<ChangedThing>, today: LocalDate, zone: ZoneId): List<String> {
    val first = changes.firstOrNull() ?: return emptyList()
    val line = "Changed since: ${first.title} (${dateText(dayOf(first.at, zone), today)}, ${first.site})"
    return listOf(line) + listOfNotNull(if (changes.size > 1) "${changes.size - 1} more" else null)
}

/** LONG shows the changes, or says nothing changed and when it was last checked. */
private fun longChanges(f: ReturnFacts, changed: List<ChangedThing>, today: LocalDate, zone: ZoneId): List<String> {
    if (changed.isNotEmpty()) return changedLines(changed, today, zone)
    val checked = f.checkedAt?.let { " Checked ${dateText(dayOf(it, zone), today)}." } ?: ""
    return listOf("Nothing you rely on changed.$checked")
}

/** The two newest standing decisions, the ones that changed first. */
private fun decidedLines(f: ReturnFacts, changed: List<ChangedThing>, today: LocalDate, zone: ZoneId): List<String> {
    val changedIds = changed.map { it.decisionId }.toSet()
    return f.decisions.filter { it.deletedAt == null && it.state == DecisionState.STANDS }
        .sortedWith(compareByDescending<Decision> { it.id in changedIds }.thenByDescending { it.decidedAt })
        .take(2)
        .map { d ->
            val date = dateText(dayOf(d.decidedAt, zone), today)
            if (d.reason.isNullOrBlank()) "Decided: ${d.choice} ($date). No reason written."
            else "Decided: ${d.choice}, because ${d.reason} ($date)"
        }
}

/** The nearest open task dated within [days] days, unless it is the step already shown. */
private fun dueLine(f: ReturnFacts, today: LocalDate, days: Long, skipId: String?): String? {
    val limit = today.plusDays(days)
    val (task, day) = f.tasks.filter { it.deletedAt == null && (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && it.id != skipId }
        .mapNotNull { t -> parseDay(t.dueOn)?.let { t to it } }
        .filter { (_, d) -> !d.isBefore(today) && !d.isAfter(limit) }
        .minByOrNull { it.second } ?: return null
    return "Due ${dateText(day, today)}: ${task.text}"
}

private fun counts(f: ReturnFacts): List<String> {
    val live = f.tasks.filter { it.deletedAt == null }
    val open = live.count { it.state == TaskState.OPEN || it.state == TaskState.STARTED }
    val done = live.count { it.state == TaskState.DONE }
    return listOf("$open open ${if (open == 1) "task" else "tasks"}, $done done")
}

/** Cut at a word, with "…" at the end, so the line fits the limit. */
private fun clip(line: String): String {
    if (line.length <= LINE_LIMIT) return line
    val cut = line.take(LINE_LIMIT - 1)
    val space = cut.lastIndexOf(' ')
    return (if (space > 0) cut.take(space) else cut).trimEnd() + "…"
}

private fun parseDay(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

/** "24 July", with the year only when it is not this one. */
private fun dateText(day: LocalDate, today: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
