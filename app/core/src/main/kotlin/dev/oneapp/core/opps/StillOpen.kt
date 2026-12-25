package dev.oneapp.core.opps

import dev.oneapp.core.feeds.PageRead
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import dev.oneapp.core.model.Opportunity
import dev.oneapp.core.net.Got
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.min

/** Decides whether an opportunity is still open. Rules only: a fault (no page, a 500, a time-out) never closes it. */
object StillOpen {
    private val KOLKATA = ZoneId.of("Asia/Kolkata")
    private val THEY_SAY_SO = Regex(
        """(?i)\b(?:applications?\s+(?:are\s+|is\s+|now\s+)*closed|(?:registrations?|submissions?|entries)\s+(?:are\s+|is\s+|have\s+)?closed|""" +
            """no\s+longer\s+(?:accepting|available)|(?:position|role)\s+has\s+been\s+filled|deadline\s+has\s+passed|this\s+(?:job|internship|call|""" +
            """opportunity)\s+(?:has\s+expired|is\s+closed))\b""",
    )
    /** "closed for international journalists" limits the close to one group: that is for a person to check, not a close. */
    private val ONE_GROUP = Regex("""(?i)^\s+for\s+(?!(?:(?:this|the)\s+)?(?:20\d\d|current|year|cycle|season|round|session|call|now)\b)""")

    /** Why it is closed, or null while it stays open. [zone] is the organiser's zone: the deadline day is over from midnight after it. */
    fun check(o: Opportunity, page: Got?, read: PageRead?, now: Long, zone: ZoneId): String? {
        // What I'm on is mine to end: no date and no page closes it.
        if (o.state == OppState.IN_PROGRESS) return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        // The deadline, else the source's end date; an event with no end is over once its start has passed.
        val last = day(o.deadline)?.takeIf { today.isAfter(it) }
            ?: (day(o.endsOn) ?: day(o.startsOn).takeIf { o.oppKind == OppKind.EVENT })?.takeIf { today.isAfter(it) }
        if (last != null) return "Closed on " + dayWords(last, today) + "."
        if (page != null && (page.code == 404 || page.code == 410)) return "Closed: the page has gone."
        if (read != null && saysClosed(read, now)) return "Closed: they say so."
        return null
    }

    private fun day(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    /** The unknown things of an opportunity, by their plain names. Empty when everything is known. */
    fun unknown(o: Opportunity): List<String> = buildList {
        if (o.pay == null) add("pay")
        if (o.cost == null) add("cost")
        if (o.deadline == null) add("deadline")
        if (o.where == null) add("where")
        if (o.conditions.isEmpty()) add("who can apply")
    }

    private fun saysClosed(read: PageRead, now: Long): Boolean {
        read.jsonLd.forEach { obj ->
            val status = text(obj, "eventStatus")
            if (status != null && (status.contains("Cancel", true) || status.contains("Postpon", true))) return true
            val until = text(obj, "validThrough")?.let(::untilInstant)
            if (until != null && until < now) return true
        }
        return THEY_SAY_SO.findAll(read.text).any { m ->
            val after = read.text.substring(m.range.last + 1, min(read.text.length, m.range.last + 31))
            !ONE_GROUP.containsMatchIn(after)
        }
    }

    private fun text(obj: JsonObject, key: String): String? = (obj[key] as? JsonPrimitive)?.contentOrNull

    /** A time with no zone is read as India time. A date alone is valid through its whole day. */
    private fun untilInstant(s: String): Long? {
        val t = s.trim().replace(' ', 'T')
        return runCatching {
            val rest = t.substringAfter('T', "")
            when {
                t.length == 10 -> LocalDate.parse(t).plusDays(1).atStartOfDay(KOLKATA).toInstant().toEpochMilli()
                t.endsWith('Z') || rest.contains('+') || rest.contains('-') -> OffsetDateTime.parse(t).toInstant().toEpochMilli()
                else -> LocalDateTime.parse(t).atZone(KOLKATA).toInstant().toEpochMilli()
            }
        }.getOrNull()
    }

    /** "on Friday" for the last six days, else "12 March", with the year when it is not this year. */
    private fun dayWords(d: LocalDate, today: LocalDate): String {
        val ago = ChronoUnit.DAYS.between(d, today)
        if (ago in 1..6) return d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val month = d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return "${d.dayOfMonth} $month" + if (d.year == today.year) "" else " ${d.year}"
    }
}
