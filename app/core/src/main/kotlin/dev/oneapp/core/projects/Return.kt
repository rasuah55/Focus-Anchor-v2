package dev.oneapp.core.projects

import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.DecisionState
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.TimeEntry
import dev.oneapp.core.model.UpdateKind
import dev.oneapp.core.notes.kindsOf
import dev.oneapp.core.text.Words
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A finding that says something a decision relies on has changed. at = epoch ms of the finding. */
data class ChangedThing(val title: String, val site: String, val at: Long, val decisionId: String)

/** An opportunity linked to the project, and the day it closes. */
data class Closing(val title: String, val day: LocalDate)

/** A problem of one note that nothing says is solved. "Solved" adds a line about [noteId]. */
data class OpenProblem(val noteId: String, val part: String)

/**
 * What the return summary is built from. Every list holds this project's rows only; notes also holds the lines about them,
 * such as "Solved: …". checkedAt = the last outside check.
 */
data class ReturnFacts(
    val project: Project,
    val tasks: List<Task>,
    val decisions: List<Decision>,
    val notes: List<Note>,
    val changes: List<ChangedThing>,
    val checkedAt: Long? = null,
    val times: List<TimeEntry> = emptyList(),
    val closes: List<Closing> = emptyList(),
)

/** How long I have been away: NOW 0-2 days, SHORT 3-13, MEDIUM 14-59, LONG 60 and more. */
enum class Tier { NOW, SHORT, MEDIUM, LONG }

/** One thing the project could do next. guess = where a guess came from (null when I wrote it); taskId = the task it names, if any. */
data class NextStep(val text: String, val line: String, val guess: String?, val taskId: String?)

/** The lines to show on opening a project, in order. next = the step shown after [skipped] "Not this" taps; problems = those with a line. */
data class Summary(
    val tier: Tier, val lines: List<String>, val next: NextStep?, val problems: List<OpenProblem> = emptyList(),
    /** The same lines before any was cut: a tap on a cut one opens it. */
    val whole: List<String> = lines,
    /** What stands behind "N more": the problems without a line, and the changes. */
    val moreProblems: List<OpenProblem> = emptyList(),
    val moreChanges: List<String> = emptyList(),
)

private const val LINE_LIMIT = 110
private const val GUESS_DAYS = 30L
private const val SHORT_DUE_DAYS = 7L
private const val MEDIUM_DUE_DAYS = 14L
private const val LONG_DUE_DAYS = 30L
private const val OLD_STEP_DAYS = 30L
private const val MIN_SENTENCE_WORDS = 4
private const val SHOWN_PROBLEMS = 2
private val NOT_MINE = setOf(NoteOrigin.ANSWER, NoteOrigin.FINDING, NoteOrigin.POST_IDEA)
private val LINE_START = Regex("^(?:next|todo|to do|need to|try|check|ask)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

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
    val steps = nextSteps(f, today, zone)
    val next = steps.getOrNull(skipped)
    val open = openProblems(f.notes)
    val problems = open.take(SHOWN_PROBLEMS)
    val problemLines = problems.map { "Open problem: ${it.part}" } +
        listOfNotNull(if (open.size > problems.size) "${open.size - problems.size} more" else null)
    val sparse = if (steps.isEmpty()) sparseLines(f, zone, today) else null
    val hidden = open.drop(SHOWN_PROBLEMS)
    if (sparse != null) return (sparse + problemLines).let { Summary(tier, it.map(::clip), null, problems, it, hidden) }
    val nextBlock = if (next == null) listOf("No next step written.") else listOfNotNull(next.line, next.guess)
    val changed = recentChanges(f)
    val lastHereWithDate = "Last here ${dateText(lastDay, today)}, ${ago(gap)}"
    val lines = when (tier) {
        Tier.NOW -> nextBlock + problemLines
        Tier.SHORT -> {
            val named = changed.filter { c -> next != null && f.decisions.any { it.id == c.decisionId && Words.has(Words.of(next.text).toSet(), it.choice) } }
            listOf("Last here ${ago(gap)}") + changedLines(named, today, zone) + nextBlock + problemLines +
                listOfNotNull(dueLine(f, today, SHORT_DUE_DAYS, next?.taskId))
        }
        Tier.MEDIUM -> listOf(lastHereWithDate) + leftOff(f, zone, today) + nextBlock + problemLines + changedLines(changed, today, zone) +
            listOfNotNull(dueLine(f, today, MEDIUM_DUE_DAYS, next?.taskId)) + counts(f)
        Tier.LONG -> listOf(lastHereWithDate) + leftOff(f, zone, today) + nextBlock + listOfNotNull(forLine(f)) + problemLines +
            longChanges(f, changed, today, zone) + decidedLines(f, changed, today, zone) +
            listOfNotNull(dueLine(f, today, LONG_DUE_DAYS, next?.taskId)) + counts(f)
    }
    // A line I wrote after the last timed work says where it stands: it comes first. Further back, "You wrote" says it already.
    val top = if (tier == Tier.NOW || tier == Tier.SHORT) listOfNotNull(afterWork(f)) + lines else lines
    val moreChanges = changed.drop(1).map { changedLine(it, today, zone) }
    return Summary(tier, top.map(::clip), next, problems, top, hidden, moreChanges)
}

/** The newest line of mine, when it was written after the last work a timer counted here. */
private fun afterWork(f: ReturnFacts): String? {
    val stopped = f.times.filter { it.deletedAt == null && !it.byHand }.maxOfOrNull { it.createdAt } ?: return null
    val line = mine(f.notes).filter { it.aboutId == null && it.createdAt >= stopped }.maxByOrNull { it.createdAt } ?: return null
    return line.text.lines().firstOrNull { it.isNotBlank() }?.let { "You wrote: \"${it.trim()}\"" }
}

private fun mine(notes: List<Note>) = notes.filter { it.deletedAt == null && it.origin !in NOT_MINE }

/** The problem parts of my notes that no line about the note says are solved, newest first. */
private fun openProblems(notes: List<Note>): List<OpenProblem> {
    val about = notes.filter { it.deletedAt == null && it.aboutId != null }.groupBy { it.aboutId }
    return mine(notes).filter { it.aboutId == null }.sortedByDescending { it.createdAt }.flatMap { n ->
        kindsOf(n.text).filter { it.first == UpdateKind.PROBLEM }.map { it.second }
            .filterNot { part -> saysSolved(part) || about[n.id].orEmpty().any { solves(part, it.text) } }
            .map { OpenProblem(n.id, it) }
    }
}

private fun saysSolved(text: String) = text.startsWith("solved", ignoreCase = true) || text.startsWith("fixed", ignoreCase = true)

/** A line about a problem's note that says it is solved: "Solved: <part>", or "Solved" or "Fixed" naming no part. */
fun solves(problem: String, text: String): Boolean {
    val t = text.trim()
    val word = listOf("solved", "fixed").firstOrNull { t.startsWith(it, ignoreCase = true) } ?: return false
    val rest = t.substring(word.length).trim(' ', ':', '.', '-')
    return Words.of(rest).isEmpty() || Words.has(Words.of(rest).toSet(), problem)
}

/** All there is to say about a project with no step and at most one note to show for itself; null when there is more. */
private fun sparseLines(f: ReturnFacts, zone: ZoneId, today: LocalDate): List<String>? {
    if (f.decisions.any { it.deletedAt == null } || f.tasks.any { it.deletedAt == null } || f.times.any { it.deletedAt == null }) return null
    val notes = mine(f.notes)
    if (notes.size >= 2) return null
    if (notes.isEmpty() && f.project.outsideKey != null) {
        return listOf("Added from your list on ${dateText(dayOf(f.project.createdAt, zone), today)}. Nothing else yet.")
    }
    val note = notes.singleOrNull()?.let { " and one note from ${dateText(dayOf(it.createdAt, zone), today)}" }.orEmpty()
    return listOf("All I have is the name$note.", "No next step or decisions written.")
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
    noteLine(mine) { LINE_START.containsMatchIn(it) }?.let { (note, line) ->
        guesses += guess(line, "a guess, from your note of ${dateText(dayOf(note.createdAt, zone), today)}", null)
    }
    f.decisions.filter { d -> recentChanges(f).any { it.decisionId == d.id } }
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

/** The newest thing I did. On the newest day: a decision, a finished task, a note, something saved, an added task, time worked. */
private fun leftOff(f: ReturnFacts, zone: ZoneId, today: LocalDate): List<String> {
    class Did(val day: LocalDate, val rank: Int, val at: Long, val line: String)
    fun did(at: Long, rank: Int, line: String) = Did(dayOf(at, zone), rank, at, line)
    fun firstLine(n: Note) = n.text.lines().firstOrNull { it.isNotBlank() }?.trim()
    val notes = f.notes.filter { it.deletedAt == null }
    val tasks = f.tasks.filter { it.deletedAt == null }
    val items = f.decisions.filter { it.deletedAt == null }.map { did(it.decidedAt, 0, "You decided: \"${it.choice}\"") } +
        tasks.filter { it.state == TaskState.DONE && it.doneAt != null }.map { did(it.doneAt!!, 1, "You finished: \"${it.text}\"") } +
        notes.filter { it.origin !in NOT_MINE }.mapNotNull { n -> firstLine(n)?.let { did(n.createdAt, 2, "You wrote: \"$it\"") } } +
        notes.filter { it.origin in NOT_MINE }.mapNotNull { n -> (n.title ?: firstLine(n))?.let { did(n.createdAt, 3, "You saved: $it") } } +
        tasks.map { did(it.createdAt, 4, "You added: \"${it.text}\"") } +
        f.times.filter { it.deletedAt == null }.mapNotNull { t ->
            parseDay(t.day)?.let { day -> Did(day, 5, t.createdAt, "You worked on it for ${worked(f.times.filter { it.day == t.day })}") }
        }
    val best = items.sortedWith(compareByDescending<Did> { it.day }.thenBy { it.rank }.thenByDescending { it.at }).firstOrNull()
    return listOfNotNull(best?.line)
}

/** "1 h 20 minutes", "25 minutes", "2 h". */
private fun worked(entries: List<TimeEntry>): String {
    val total = entries.filter { it.deletedAt == null }.sumOf { it.minutes }
    val hours = total / 60
    val minutes = total % 60
    return listOfNotNull(if (hours > 0) "$hours h" else null, if (minutes > 0 || hours == 0) "$minutes minutes" else null).joinToString(" ")
}

/** My purpose in a line, else the first sentence of my earliest note that has four words or more. */
private fun forLine(f: ReturnFacts): String? {
    f.project.purpose?.trim()?.takeIf { it.isNotEmpty() }?.let { return "For: $it" }
    val earliest = f.notes.filter { it.deletedAt == null && it.origin !in NOT_MINE }.minByOrNull { it.createdAt } ?: return null
    val sentence = Words.sentences(earliest.text).firstOrNull { it.split(Regex("\\s+")).size >= MIN_SENTENCE_WORDS } ?: return null
    return "For: $sentence"
}

/** Changes since my last work to decisions that still stand, newest first. */
private fun recentChanges(f: ReturnFacts): List<ChangedThing> {
    val standing = f.decisions.filter { it.deletedAt == null && it.state == DecisionState.STANDS }.map { it.id }.toSet()
    return f.changes.filter { it.at > f.project.lastWorkAt && it.decisionId in standing }.sortedByDescending { it.at }
}

private fun changedLines(changes: List<ChangedThing>, today: LocalDate, zone: ZoneId): List<String> {
    val first = changes.firstOrNull() ?: return emptyList()
    return listOf(changedLine(first, today, zone)) + listOfNotNull(if (changes.size > 1) "${changes.size - 1} more" else null)
}

private fun changedLine(c: ChangedThing, today: LocalDate, zone: ZoneId) = "Changed since: ${c.title} (${dateText(dayOf(c.at, zone), today)}, ${c.site})"

/** LONG shows the changes, or says nothing changed and when it was checked. Never checked: nothing is claimed. */
private fun longChanges(f: ReturnFacts, changed: List<ChangedThing>, today: LocalDate, zone: ZoneId): List<String> {
    if (changed.isNotEmpty()) return changedLines(changed, today, zone)
    val checked = f.checkedAt ?: return emptyList()
    return listOf("Nothing you rely on changed. Checked ${dateText(dayOf(checked, zone), today)}.")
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

/** The nearest thing with a date within [days] days: an open task, unless it is the step shown, or a linked opportunity. */
private fun dueLine(f: ReturnFacts, today: LocalDate, days: Long, skipId: String?): String? {
    val tasks = f.tasks.filter { it.deletedAt == null && (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && it.id != skipId }
        .mapNotNull { t -> parseDay(t.dueOn)?.let { it to "Due ${dateText(it, today)}: ${t.text}" } }
    val closes = f.closes.map { it.day to "Closes ${dateText(it.day, today)}: ${it.title}" }
    return (tasks + closes).filter { (day, _) -> !day.isBefore(today) && !day.isAfter(today.plusDays(days)) }.minByOrNull { it.first }?.second
}

private fun counts(f: ReturnFacts): List<String> {
    val live = f.tasks.filter { it.deletedAt == null }
    val open = live.count { it.state == TaskState.OPEN || it.state == TaskState.STARTED }
    val done = live.count { it.state == TaskState.DONE }
    if (open + done == 0) return emptyList()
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
