package dev.oneapp.core.tasks

import dev.oneapp.core.model.Repeat
import dev.oneapp.core.text.DateReader
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/** A project as a typed line sees it: its id and its title. */
data class ProjectName(val id: String, val title: String, val names: List<String> = emptyList()) {
    /** The title and the other names, all of which count the same in tags and in the line. */
    val allNames: List<String> get() = listOf(title) + names
}

/** What one typed line means. Null means the line did not say it. `text` is the task's title. */
data class Quick(
    val text: String, val projectId: String?, val doOn: String?, val dueOn: String?, val dueAt: String?,
    val minutes: Int?, val repeat: Repeat, val steps: List<String>, val remindAt: String?,
)

/** Reads one typed line such as "call dentist tomorrow 3pm 15m". Only the first 500 characters are read. */
object QuickLine {
    private const val MAX_CHARS = 500
    private const val DEFAULT_REMIND_TIME = "09:00"

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private val TAG = rx("""(?<![\p{L}\p{N}_])#([\p{L}\p{N}_-]+)""")
    private val EVERY = rx("""(?<![\p{L}\p{N}])every\s+(day|week|month|monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tues?|wed|thu(?:rs?)?|fri|sat|sun)(?![\p{L}\p{N}])""")
    private val REPEAT_END = rx("""(?<![\p{L}\p{N}])(daily|weekly|monthly)\s*$""")
    private val HOURS_MINUTES = rx("""(?<![\p{L}\p{N}.])(\d{1,2})h\s?(\d{1,2})(?:\s*m(?:ins?|inutes?)?)?(?![\p{L}\p{N}])""")
    private val HOURS = rx("""(?<![\p{L}\p{N}.])(\d{1,3}(?:\.\d+)?)\s*(?:h|hrs?|hours?)(?![\p{L}\p{N}])""")
    private val MINUTES = rx("""(?<![\p{L}\p{N}.])(\d{1,4})\s*(?:m|mins?|minutes?)(?![\p{L}\p{N}])""")
    private val IN_BEFORE = rx("""(?:^|\s)in\s*$""")
    private val REMIND = rx("""(?<![\p{L}\p{N}])remind me to\s+""")
    private val TAIL_WORD = rx("""(?:^|\s)(for|in)\s+$""")
    private val SUB_STEPS = Regex(""":\s+""")

    /** The working text and what has been read from it. Each reading blanks what it used, so positions stay put. */
    private class Draft(var text: String) {
        var projectId: String? = null
        var repeat = Repeat.NONE
        var doOn: String? = null
        var dueOn: String? = null
        var dueAt: String? = null
        var minutes: Int? = null
        var remind = false

        fun blank(r: IntRange) {
            text = text.substring(0, r.first) + " ".repeat(r.last - r.first + 1) + text.substring(r.last + 1)
        }
    }

    /** The line as a task. Sub-steps are the part after "Text: " and split by ";". Nothing left after reading means the line is the text. */
    fun parse(line: String, now: LocalDateTime, projects: List<ProjectName>): Quick {
        val slice = line.take(MAX_CHARS)
        val colon = SUB_STEPS.find(slice)
        val steps = colon?.let { slice.substring(it.range.last + 1).split(';').map(String::trim).filter(String::isNotEmpty) } ?: emptyList()
        val draft = Draft(colon?.let { slice.substring(0, it.range.first) } ?: slice)
        takeTags(draft, projects)
        takeRepeat(draft, now)
        takeMinutes(draft)
        takeRemind(draft)
        takeProject(draft, projects)
        takeDates(draft, now)
        val title = draft.text.replace(Regex("""\s+"""), " ").replace(Regex("""\s+([,;])"""), "$1").trim { it.isWhitespace() || it in ",;:" }
        return Quick(
            text = title.ifEmpty { slice.trim() }, projectId = draft.projectId, doOn = draft.doOn, dueOn = draft.dueOn, dueAt = draft.dueAt,
            minutes = draft.minutes, repeat = draft.repeat, steps = steps, remindAt = if (draft.remind) draft.dueAt ?: DEFAULT_REMIND_TIME else null,
        )
    }

    /** "#photo" or "#balcony": a title without spaces, or a title word of 3+ letters. The tag is removed; an unknown tag stays. */
    private fun takeTags(d: Draft, projects: List<ProjectName>) {
        for (m in TAG.findAll(d.text)) {
            val project = projectWithTag(m.groupValues[1], projects) ?: continue
            if (d.projectId == null) d.projectId = project.id
            d.blank(m.range)
        }
    }

    private fun projectWithTag(word: String, projects: List<ProjectName>): ProjectName? =
        projects.firstOrNull { p -> p.allNames.any { it.replace(" ", "").equals(word, ignoreCase = true) } }
            ?: projects.firstOrNull { p -> p.allNames.any { n -> words(n).any { it.length >= 3 && it.equals(word, ignoreCase = true) } } }

    private fun words(name: String) = name.split(Regex("""[^\p{L}\p{N}]+""")).filter(String::isNotEmpty)

    /** "every day", "every week", "every month", "every monday" (the next one after today), and "daily", "weekly", "monthly" only at the end. */
    private fun takeRepeat(d: Draft, now: LocalDateTime) {
        EVERY.find(d.text)?.let { m ->
            val word = m.groupValues[1].lowercase()
            d.repeat = when (word) {
                "day" -> Repeat.DAILY
                "month" -> Repeat.MONTHLY
                else -> Repeat.WEEKLY
            }
            if (d.repeat == Repeat.WEEKLY && word != "week") {
                val weekday = DayOfWeek.values().first { it.name.take(3).equals(word.take(3), ignoreCase = true) }
                d.doOn = now.toLocalDate().with(TemporalAdjusters.next(weekday)).toString()
            }
            d.blank(m.range)
        }
        if (d.repeat == Repeat.NONE) REPEAT_END.find(d.text.trimEnd())?.let { m ->
            d.repeat = when (m.groupValues[1].lowercase()) {
                "daily" -> Repeat.DAILY
                "weekly" -> Repeat.WEEKLY
                else -> Repeat.MONTHLY
            }
            d.blank(m.range)
        }
    }

    /** "15m", "20 min", "1h", "1h30", "1.5 hours", 1 to 1440 minutes. A length after "in" is a time, not a length. */
    private fun takeMinutes(d: Draft) {
        val readers = listOf<Pair<Regex, (MatchResult) -> Int>>(
            HOURS_MINUTES to { m -> if (m.groupValues[2].toInt() < 60) m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() else 0 },
            HOURS to { m -> (m.groupValues[1].toDouble() * 60).roundToInt() },
            MINUTES to { m -> m.groupValues[1].toInt() },
        )
        for ((regex, minutesOf) in readers) for (m in regex.findAll(d.text)) {
            if (IN_BEFORE.containsMatchIn(d.text.substring(0, m.range.first))) continue
            val minutes = minutesOf(m)
            if (minutes !in 1..1440) continue
            d.minutes = minutes
            d.blank(m.range)
            return
        }
    }

    /** "remind me to …": the words are removed, and the task also gets a reminder time. */
    private fun takeRemind(d: Draft) {
        REMIND.find(d.text)?.let { m ->
            d.remind = true
            d.blank(m.range)
        }
    }

    /** A project's title in the line sets the project and stays in the title, except "for …" or "in …" at the end. The longest title wins; a tie sets none. */
    private fun takeProject(d: Draft, projects: List<ProjectName>) {
        if (d.projectId != null) return
        val hits = projects.flatMap { p -> p.allNames.flatMap { n -> nameRegex(n).findAll(d.text).map { p to it.range } } }
        val longest = hits.maxOfOrNull { it.second.last - it.second.first } ?: return
        val best = hits.filter { it.second.last - it.second.first == longest }
        if (best.map { it.first.id }.distinct().size != 1) return
        val (project, range) = best.first()
        d.projectId = project.id
        val tail = TAIL_WORD.find(d.text.substring(0, range.first))
        if (tail != null && d.text.substring(range.last + 1).isBlank()) d.blank(tail.groups[1]!!.range.first..range.last)
    }

    private fun nameRegex(name: String) = rx("(?<![\\p{L}\\p{N}])" + Regex.escape(name) + "(?![\\p{L}\\p{N}])")

    /** Days, times and deadlines, read by [DateReader]: "by" and "due" fill the deadline, other dates the day to do it. First of each. */
    private fun takeDates(d: Draft, now: LocalDateTime) {
        for (h in DateReader.find(d.text, now)) {
            if (h.fixed) {
                if (d.dueOn == null) d.dueOn = h.day.toString()
            } else if (d.doOn == null) {
                d.doOn = h.day.toString()
            }
            if (h.time != null && d.dueAt == null) d.dueAt = h.time.toString()
            d.blank(h.range)
        }
    }
}
