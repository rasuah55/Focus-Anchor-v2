package dev.oneapp.app.notify

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words of each notification, as the PRD's table gives them. Pure: no Android in here. */
object Words {
    const val SENSITIVE_TITLE = "Reminder about something you marked as sensitive"
    const val SENSITIVE_IN_LIST = "something sensitive"
    const val SENSITIVE_BIG_NEWS = "Something on a topic you follow"
    const val DIGEST_TITLE = "Today's digest is ready"
    const val TIMES_UP = "Time's up"
    const val REMINDER = "Reminder"
    const val HABIT_TEXT = "Your reminder."
    const val DONE = "Done"
    const val TOMORROW = "Tomorrow"
    const val UNDO = "Undo"
    const val ADD_LINE = "Add a line"
    const val STOPPED = "Stopped"
    /** Said for what is tapped while a copy is brought back (N3.2). */
    const val WAITS = "Bringing a copy back. This is saved once it's in."
    const val STOP = "Stop"
    const val FIVE_MORE = "5 more minutes"
    const val PAUSE = "Pause"
    const val RESUME = "Resume"
    const val GONE = "That isn't there any more."

    /** How near a date is: a week before, or the day before. */
    enum class Lead { WEEK, TOMORROW }

    fun dueTitle(opportunity: Boolean, lead: Lead): String = when {
        opportunity && lead == Lead.WEEK -> "Closes in a week"
        opportunity -> "Closes tomorrow"
        lead == Lead.WEEK -> "Due in a week"
        else -> "Due tomorrow"
    }

    /** "This was for 14:00.", "This was for yesterday, 14:00.", or with the date. */
    fun missed(at: LocalDateTime, today: LocalDate): String {
        val day = when (at.toLocalDate()) {
            today -> ""
            today.minusDays(1) -> "yesterday, "
            else -> "${date(at.toLocalDate())}, "
        }
        return "This was for $day${at.format(TIME)}."
    }

    fun date(day: LocalDate): String = day.format(DATE)

    fun many(count: Int): String = "$count dates are coming up"

    /** "Send the form, Print fellowship and 1 more": two names, then how many are left. */
    fun names(names: List<String>): String = when {
        names.size <= 2 -> names.joinToString(" and ")
        else -> names.take(2).joinToString(", ") + " and ${names.size - 2} more"
    }

    /** "Paused · 12 minutes left"; a work timer has nothing left, so it says what it has counted. */
    fun paused(minutes: Int, left: Boolean): String = "Paused · $minutes ${if (minutes == 1) "minute" else "minutes"}${if (left) " left" else ""}"

    fun studyTitle(count: Int): String = if (count == 1) "1 study question" else "$count study questions"

    private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val DATE = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
}
