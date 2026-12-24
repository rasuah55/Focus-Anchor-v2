package dev.oneapp.app.ui.share

import dev.oneapp.app.AppGraph
import dev.oneapp.core.Ids
import dev.oneapp.core.model.Tables
import dev.oneapp.core.text.Urls
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import java.util.Locale

/** A day a task made on the sheet can have. */
data class DayChip(val label: String, val day: String)

/** The task made on the sheet (K1.2): the days to choose from, and the one it has (the day to do it, else its deadline). */
data class MadeTask(val days: List<DayChip>, val chosen: String?)

/** Today, Tomorrow, At the weekend, and the day my words named when it is another one. */
internal fun dayChips(today: LocalDate, named: String?): List<DayChip> {
    val usual = listOf(
        DayChip("Today", today.toString()), DayChip("Tomorrow", today.plusDays(1).toString()),
        DayChip("At the weekend", today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)).toString()),
    )
    val other = named?.takeIf { day -> usual.none { it.day == day } } ?: return usual
    return usual + DayChip(dayName(LocalDate.parse(other), today), other)
}

/** "Friday" in the week to come, else "18 January", with the year only when it isn't this one. */
private fun dayName(day: LocalDate, today: LocalDate): String {
    if (ChronoUnit.DAYS.between(today, day) in 1..6) return day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
}

/** A note's first line. mine = my words, so a day in them counts; a link or a page's title isn't. */
internal data class FirstLine(val text: String, val mine: Boolean)

/** The first line of a note; for a link, its title. Null when the note has no words. */
internal suspend fun firstLine(graph: AppGraph, note: String): FirstLine? {
    val line = note.lineSequence().map { it.trim().replace(MARKS, "") }.firstOrNull { it.isNotBlank() } ?: return null
    if (Urls.inText(line).singleOrNull() != line) return FirstLine(line, mine = true)
    val title = graph.store.get(Tables.page, Ids.from("page|" + Urls.canonical(line)))?.title
    return FirstLine(title?.takeIf { it.isNotBlank() } ?: line, mine = false)
}

/** A heading's, a list's or a box's mark at the start of a line. */
private val MARKS = Regex("""^(#+\s+|[-*+]\s+(\[[ xX]]\s+)?|\[[ xX]]\s+)""")
