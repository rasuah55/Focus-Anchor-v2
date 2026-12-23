package dev.oneapp.core.research

import dev.oneapp.core.AppClock
import dev.oneapp.core.SystemClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Finding
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** The account a resumed topic opens with: a title and the lines (I6.1). */
data class AccountText(val title: String, val body: String)

/** What happened while a topic was paused, in at most five sourced lines. */
object Account {
    private const val MAX_LINES = 5
    private const val NOTHING = "Nothing new happened while it was paused."

    /** Null when the pause has no days in it. A finding is dated by its publication, else by when it was found. */
    fun of(findings: List<Finding>, from: LocalDate, to: LocalDate, clock: AppClock = SystemClock): AccountText? {
        if (to.isBefore(from)) return null
        val lines = findings.asSequence().filter { it.deletedAt == null }
            .map { clock.dayOf(it.publishedAt ?: it.foundAt) to it }
            .filter { (day, _) -> !day.isBefore(from) && !day.isAfter(to) }
            .sortedByDescending { it.second.importance }
            .take(MAX_LINES)
            .sortedBy { it.first }
            .map { (day, f) -> "${dayAndMonth(day)}: ${f.what}" }
            .toList()
        return AccountText(
            title = "While it was paused (${dayAndMonth(from)} to ${dayAndMonth(to)})",
            body = if (lines.isEmpty()) NOTHING else lines.joinToString("\n"),
        )
    }

    /** "12 March". */
    private fun dayAndMonth(day: LocalDate): String = "${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"
}
