package dev.oneapp.core.text

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.temporal.TemporalAdjusters

/** A day and/or time found in a line: "tomorrow", "by Friday", "at 5pm", "in 20 minutes". `fixed` is true after "by", "before", "due" or "deadline". `range` covers those words too. */
class DateHit(val day: LocalDate, val time: LocalTime?, val range: IntRange, val fixed: Boolean)

/** Finds the days and times a task line names. A text that is not a date stays text: no guessing. */
object DateReader {
    private val PRE = """(?:\b(?:by|before|due|deadline|on)\s+(?:(?:on|the)\s+)?)?"""
    private val MONTH = """(january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec)"""
    private val WEEKDAY = """(monday|tuesday|wednesday|thursday|friday|saturday|sunday)"""
    private val NUMBER = """(\d+|a|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)"""
    private val NUMBERS = mapOf("a" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12)
    private val FIXED = rx("""^(by|before|due|deadline)\b""")
    private val AFTER_DATE = rx("""^\s*(at\s|\d{1,2}(:\d{2})?\s*(am|pm)\b|\d{1,2}:\d{2})""")
    private val GAP = Regex("""[\s,]*""")

    private class When(val day: LocalDate?, val time: LocalTime? = null)
    private class Rule(val regex: Regex, val read: (MatchResult, String, LocalDateTime) -> When?)
    private class Hit(val range: IntRange, val day: LocalDate?, val time: LocalTime?, val fixed: Boolean)

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private fun MatchResult.g(i: Int): String? = groups[i]?.value
    private fun number(s: String): Int? = s.toIntOrNull() ?: NUMBERS[s.lowercase()]
    private fun month(s: String): Int = Month.values().first { it.name.take(3).equals(s.take(3), ignoreCase = true) }.value
    private fun weekday(s: String): DayOfWeek = DayOfWeek.values().first { it.name.take(3).equals(s.take(3), ignoreCase = true) }

    /** The date with this day and month in the next year it occurs, today included; a 29 February waits for a leap year. */
    private fun nextOn(month: Int, day: Int, today: LocalDate): LocalDate? {
        for (y in today.year..today.year + 8) {
            val d = exact(y, month, day) ?: continue
            if (!d.isBefore(today)) return d
        }
        return null
    }

    private fun exact(y: Int, month: Int, day: Int): LocalDate? = runCatching { LocalDate.of(y, month, day) }.getOrNull()

    private fun dayMonth(day: Int, month: Int, year: Int?, today: LocalDate): When? =
        (if (year != null) exact(year, month, day) else nextOn(month, day, today))?.let { When(it) }

    private fun clock(h: Int, min: Int, ampm: String?, at: Boolean): LocalTime? {
        if (min > 59) return null
        val hour = when {
            ampm != null -> if (h !in 1..12) return null else h % 12 + if (ampm.equals("pm", ignoreCase = true)) 12 else 0
            at && h in 1..7 -> h + 12
            else -> h
        }
        return if (hour in 0..23) LocalTime.of(hour, min) else null
    }

    private val RULES: List<Rule> = listOf(
        Rule(rx("""\b(\d{4})-(\d{2})-(\d{2})\b""")) { m, _, now ->
            exact(m.g(1)!!.toInt(), m.g(2)!!.toInt(), m.g(3)!!.toInt())?.let { When(it) }
        },
        Rule(rx("""$PRE\b(\d{1,2})\s+$MONTH\b(?:,?\s+(\d{4}))?""")) { m, _, now ->
            dayMonth(m.g(1)!!.toInt(), month(m.g(2)!!), m.g(3)?.toInt(), now.toLocalDate())
        },
        Rule(rx("""$PRE\b$MONTH\s+(\d{1,2})\b(?:,?\s+(\d{4}))?""")) { m, _, now ->
            dayMonth(m.g(2)!!.toInt(), month(m.g(1)!!), m.g(3)?.toInt(), now.toLocalDate())
        },
        // "4/1" is 4 January: day first. Only at the end, before a time, or after on, by, before, due or deadline.
        Rule(rx("""$PRE(\d{1,2})/(\d{1,2})(?:/(\d{4}|\d{2}))?\b""")) { m, text, now ->
            val prefixed = FIXED.containsMatchIn(m.value) || m.value.startsWith("on", ignoreCase = true)
            val rest = text.substring(m.range.last + 1)
            if (!prefixed && rest.isNotBlank() && !AFTER_DATE.containsMatchIn(rest)) return@Rule null
            val year = m.g(3)?.let { if (it.length == 2) 2000 + it.toInt() else it.toInt() }
            dayMonth(m.g(1)!!.toInt(), m.g(2)!!.toInt(), year, now.toLocalDate())
        },
        Rule(rx("""$PRE(?:next\s+)?\b$WEEKDAY\b""")) { m, _, now ->
            When(now.toLocalDate().with(TemporalAdjusters.next(weekday(m.g(1)!!))))
        },
        Rule(rx("""\b(?:on|by|before|due|next)\s+(mon|tues?|wed|thu(?:rs?)?|fri|sat|sun)\b""")) { m, _, now ->
            When(now.toLocalDate().with(TemporalAdjusters.next(weekday(m.g(1)!!))))
        },
        Rule(rx("""$PRE\bday after tomorrow\b""")) { _, _, now -> When(now.toLocalDate().plusDays(2)) },
        Rule(rx("""$PRE\btomorrow\b""")) { _, _, now -> When(now.toLocalDate().plusDays(1)) },
        Rule(rx("""$PRE\btoday\b""")) { _, _, now -> When(now.toLocalDate()) },
        Rule(rx("""$PRE\btonight\b""")) { _, _, now -> When(now.toLocalDate(), LocalTime.of(20, 0)) },
        Rule(rx("""$PRE\bnext week\b""")) { _, _, now -> When(now.toLocalDate().plusDays(7)) },
        Rule(rx("""$PRE\bnext month\b""")) { _, _, now -> When(now.toLocalDate().plusMonths(1)) },
        Rule(rx("""$PRE\bthis weekend\b""")) { _, _, now -> When(now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))) },
        Rule(rx("""$PRE\bend of the week\b""")) { _, _, now -> When(now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))) },
        Rule(rx("""$PRE\bend of the month\b""")) { _, _, now -> When(now.toLocalDate().with(TemporalAdjusters.lastDayOfMonth())) },
        Rule(rx("""$PRE\bend of the year\b""")) { _, _, now -> When(now.toLocalDate().withDayOfYear(1).plusYears(1).minusDays(1)) },
        Rule(rx("""$PRE\bin\s+$NUMBER\s+(days?|weeks?|months?)\b""")) { m, _, now ->
            val n = number(m.g(1)!!) ?: return@Rule null
            val today = now.toLocalDate()
            When(when (m.g(2)!!.take(1).lowercase()) {
                "d" -> today.plusDays(n.toLong())
                "w" -> today.plusWeeks(n.toLong())
                else -> today.plusMonths(n.toLong())
            })
        },
        Rule(rx("""\bin\s+$NUMBER\s+(minutes?|hours?)\b""")) { m, _, now ->
            val n = number(m.g(1)!!) ?: return@Rule null
            val at = if (m.g(2)!!.startsWith("h", ignoreCase = true)) now.plusHours(n.toLong()) else now.plusMinutes(n.toLong())
            When(at.toLocalDate(), at.toLocalTime())
        },
        Rule(rx("""\bat\s+(\d{1,2})(?::(\d{2}))?(?:\s*(am|pm))?\b""")) { m, _, _ ->
            clock(m.g(1)!!.toInt(), m.g(2)?.toInt() ?: 0, m.g(3), at = true)?.let { When(null, it) }
        },
        Rule(rx("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""")) { m, _, _ ->
            clock(m.g(1)!!.toInt(), m.g(2)?.toInt() ?: 0, m.g(3), at = false)?.let { When(null, it) }
        },
        Rule(rx("""\b(\d{1,2}):(\d{2})\b""")) { m, _, _ ->
            clock(m.g(1)!!.toInt(), m.g(2)!!.toInt(), null, at = false)?.let { When(null, it) }
        },
        Rule(rx("""\bnoon\b""")) { _, _, _ -> When(null, LocalTime.NOON) },
    )

    /** Every day and time in the text, in order. Times without a day are today, or tomorrow when that time has passed. */
    fun find(text: String, now: LocalDateTime): List<DateHit> {
        val found = mutableListOf<Hit>()
        for (rule in RULES) for (m in rule.regex.findAll(text)) {
            if (found.any { it.range.first <= m.range.last && m.range.first <= it.range.last }) continue
            val w = rule.read(m, text, now) ?: continue
            found += Hit(m.range, w.day, w.time, FIXED.containsMatchIn(m.value))
        }
        val sorted = found.sortedBy { it.range.first }
        val out = mutableListOf<DateHit>()
        var i = 0
        while (i < sorted.size) {
            val h = sorted[i]
            val next = sorted.getOrNull(i + 1)
            val day = h.day
            val time = h.time
            when {
                // "tomorrow 3pm", "Saturday at 5": a day and a time with only spaces or commas between
                day != null && time == null && next != null && next.day == null && next.time != null &&
                    GAP.matches(text.substring(h.range.last + 1, next.range.first)) -> {
                    out += DateHit(day, next.time, h.range.first..next.range.last, h.fixed)
                    i += 2
                    continue
                }
                day != null -> out += DateHit(day, time, h.range, h.fixed)
                time != null -> {
                    val today = now.toLocalDate()
                    val dayOfTime = if (time.isAfter(now.toLocalTime())) today else today.plusDays(1)
                    out += DateHit(dayOfTime, time, h.range, h.fixed)
                }
            }
            i++
        }
        return out
    }
}
