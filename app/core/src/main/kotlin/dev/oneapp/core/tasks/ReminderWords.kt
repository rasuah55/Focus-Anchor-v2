package dev.oneapp.core.tasks

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What is said about a reminder or check back that waits, and the times **Later** offers (T2.1). */
object ReminderWords {
    /** "Reminder on Friday at 14:00" within a week, else with the date; "Check back on 8 January". */
    fun line(checkBack: Boolean, at: Long, today: LocalDate, zone: ZoneId): String {
        val time = Instant.ofEpochMilli(at).atZone(zone)
        if (checkBack) return "Check back on ${time.format(DATE)}"
        val near = ChronoUnit.DAYS.between(today, time.toLocalDate()) in 0..6
        return "Reminder on ${time.format(if (near) WEEKDAY else DATE)} at ${time.format(TIME)}"
    }

    /** In an hour; this evening at 18:00, not after 17:00; tomorrow morning at 09:00. */
    fun later(now: Long, zone: ZoneId): List<Pair<String, Long>> {
        val time = Instant.ofEpochMilli(now).atZone(zone)
        fun at(day: LocalDate, clock: LocalTime) = day.atTime(clock).atZone(zone).toInstant().toEpochMilli()
        return listOfNotNull(
            "In an hour" to now + 3_600_000L,
            ("This evening" to at(time.toLocalDate(), LocalTime.of(18, 0))).takeIf { !time.toLocalTime().isAfter(LocalTime.of(17, 0)) },
            "Tomorrow morning" to at(time.toLocalDate().plusDays(1), LocalTime.of(9, 0)),
        )
    }

    /** "Five reminders rang while you were away": words to nine. */
    fun rangAway(count: Int): String {
        val word = listOf("One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine").getOrNull(count - 1) ?: count.toString()
        return "$word ${if (count == 1) "reminder" else "reminders"} rang while you were away"
    }

    private val DATE = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
}
