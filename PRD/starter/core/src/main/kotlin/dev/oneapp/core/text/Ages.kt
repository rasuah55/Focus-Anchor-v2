package dev.oneapp.core.text

import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How long ago something was, in the words of 07-screens.md: "just now", "20 minutes ago", "this morning", "yesterday", "on Friday", "3 weeks ago", "in July". */
fun ageWords(at: Long, now: Long, zone: ZoneId): String {
    val then = Instant.ofEpochMilli(at).atZone(zone); val here = Instant.ofEpochMilli(now).atZone(zone)
    val minutes = (now - at) / 60_000
    val days = ChronoUnit.DAYS.between(then.toLocalDate(), here.toLocalDate())
    return when {
        minutes < 2 -> "just now"
        minutes < 60 -> "$minutes minutes ago"
        days == 0L -> when (then.hour) { in 0..4 -> "last night"; in 5..11 -> "this morning"; in 12..16 -> "this afternoon"; else -> "this evening" }
        days == 1L -> "yesterday"
        days < 7 -> "on " + then.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        days < 14 -> "last week"
        days < 28 -> "${days / 7} weeks ago"
        then.year == here.year -> "in " + then.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        else -> "in " + then.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + then.year
    }
}
