package dev.oneapp.core.posts

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Urgency
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Tags how urgent an idea is. The first rule that holds counts; the table is the order of the rules. */
object Urgent {
    private val SEASONS = listOf("Diwali", "monsoon", "budget", "new year", "summer", "winter", "exam season")
    private val SEASON = Regex("""(?i)\b(${SEASONS.joinToString("|") { it.replace(" ", "\\s+") }})\b""")

    fun of(text: String, dates: List<LocalDate>, newsAt: Long?, findingNumber: Boolean, now: Long, today: LocalDate): Pair<Urgency, String?> {
        val next = dates.filterNot { it.isBefore(today) }.minOrNull()
        val days = next?.let { ChronoUnit.DAYS.between(today, it) }
        if (days != null && days <= 7) return Urgency.NOW to "After ${dayText(next, today)} it needs a new angle."
        if (newsAt != null && now - newsAt < 7 * DAY_MS) return Urgency.NOW to "Later it needs a new angle: this won't be news."
        if (days != null && days <= 30) return Urgency.SOON to "After ${dayText(next, today)} it needs a new angle."
        seasonIn(text)?.let { return Urgency.SOON to "It will work again next time $it comes round." }
        if (findingNumber) return Urgency.SOON to "The figure will be old: check it again."
        return Urgency.ANY_TIME to null
    }

    /** "29 December", with the year only when it isn't this year. */
    private fun dayText(day: LocalDate, today: LocalDate): String =
        day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))

    /** The first season word in the text, in the form the line uses. */
    private fun seasonIn(text: String): String? {
        val found = SEASON.find(text)?.value ?: return null
        val key = found.lowercase().split(Regex("""\s+""")).joinToString(" ")
        return SEASONS.first { it.lowercase() == key }
    }
}
