package dev.oneapp.core.opps

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.math.min

/** instant = the closing moment; day = that moment's day in my zone (YYYY-MM-DD); words = the date as the page wrote it. */
data class Deadline(val instant: Long, val day: String, val words: String)

/** Reads the closing date of a page. Rules only: a date with no deadline word is never a deadline. */
object Deadlines {
    private const val MONTH = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|" +
        "aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
    private const val YEAR = """(?:20\d{2}|'\s?\d{2})"""
    private const val NEAR = 40
    private val DATE = Regex(
        """(?i)\b(?:\d{1,2}(?!\d)(?:st|nd|rd|th)?[\s\-]+(?:$MONTH)\.?(?!\p{L})(?:,?\s*$YEAR)?""" +
            """|(?:$MONTH)\.?\s+\d{1,2}(?!\d)(?:st|nd|rd|th)?(?!\p{L})(?:,?\s*$YEAR)?""" +
            """|\d{1,2}[/.\-]\d{1,2}[/.\-]20\d{2}|20\d{2}-\d{2}-\d{2})""",
    )
    private val KEYWORD = Regex(
        """(?i)\b(?:last\s+date(?:\s+(?:to\s+apply|for\s+[a-z ]{0,40}?))?|deadline|closing\s+date|closes?|apply\s+(?:by|before)|""" +
            """applications?\s+(?:will\s+)?(?:close[sd]?|due)|submit\s+by|due\s+(?:by|on))\b""",
    )
    private val ZONE_WORD = Regex("""\b(AoE|ET|PT|UTC|GMT)\b""")
    private val TIME_AM_PM = Regex("""(?i)\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""")
    private val TIME_24 = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val TIME_WORD = Regex("""(?i)\b(EOD|midnight|noon)\b""")
    private val ISO = Regex("""(20\d{2})-(\d{2})-(\d{2})""")
    private val NUMERIC = Regex("""(\d{1,2})[/.\-](\d{1,2})[/.\-](20\d{2})""")
    private val DAY = Regex("""\b\d{1,2}\b""")
    private val MONTH_WORD = Regex("""(?i)$MONTH""")
    private val YEAR_IN = Regex("""(20\d{2})|'\s?(\d{2})""")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val US = setOf("US", "USA", "UNITED STATES")

    /** The closing moment of the page, or null when no date sits next to a deadline word. [mine] is my zone; the organiser's
     *  country sets the zone when the page names none. */
    fun read(text: String, organiserCountry: String?, mine: ZoneId, now: Long): Deadline? {
        val all = all(text, organiserCountry, mine, now)
        return all.filter { it.instant > now }.minByOrNull { it.instant } ?: all.maxByOrNull { it.instant }
    }

    /** Every date that sits next to a deadline word, in the page's order. A round-up page has several. */
    fun all(text: String, organiserCountry: String?, mine: ZoneId, now: Long): List<Deadline> {
        val nowYear = Instant.ofEpochMilli(now).atZone(mine).year
        val keywords = KEYWORD.findAll(text).map { it.range }.toList()
        return DATE.findAll(text)
            .filter { m -> keywords.any { k -> near(k, m.range) } }
            .mapNotNull { m -> candidate(text, m, organiserCountry, mine, now, nowYear) }
            .toList()
    }

    private fun near(keyword: IntRange, date: IntRange): Boolean = date.first - keyword.last in 1..NEAR || keyword.first - date.last in 1..NEAR

    private fun candidate(text: String, m: MatchResult, country: String?, mine: ZoneId, now: Long, nowYear: Int): Deadline? {
        val parsed = parse(m.value, country?.trim()?.uppercase() in US) ?: return null
        val window = text.substring(max(0, m.range.first - NEAR), min(text.length, m.range.last + 1 + NEAR))
        val zone = zoneIn(window) ?: organiserZone(country) ?: mine
        val time = timeIn(window) ?: LocalTime.of(23, 59)
        val years = parsed.year?.let { listOf(it) } ?: listOf(nowYear, nowYear + 1)
        val instants = years.mapNotNull { y ->
            runCatching { ZonedDateTime.of(LocalDate.of(y, parsed.month, parsed.day), time, zone).toInstant().toEpochMilli() }.getOrNull()
        }
        val instant = (if (parsed.year != null) instants.firstOrNull() else instants.firstOrNull { it > now }) ?: return null
        val day = Instant.ofEpochMilli(instant).atZone(mine).toLocalDate().toString()
        return Deadline(instant, day, m.value.trim() + if (parsed.year == null) ", no year given" else "")
    }

    private class Parsed(val day: Int, val month: Int, val year: Int?)

    /** Numeric dates are day first (India, UK), month first for US sources. A year the page leaves out is null. */
    private fun parse(s: String, us: Boolean): Parsed? {
        val t = s.trim()
        ISO.matchEntire(t)?.let { return Parsed(it.groupValues[3].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toInt()) }
        NUMERIC.matchEntire(t)?.let {
            val a = it.groupValues[1].toInt()
            val b = it.groupValues[2].toInt()
            val y = it.groupValues[3].toInt()
            return if (us) Parsed(b, a, y) else Parsed(a, b, y)
        }
        val month = MONTH_WORD.find(t)?.value?.let { MONTHS.indexOf(it.lowercase().take(3)) + 1 } ?: return null
        val day = DAY.find(t) ?: return null
        val year = YEAR_IN.find(t.removeRange(day.range))?.let { m -> m.groupValues[1].ifEmpty { "20" + m.groupValues[2] }.toInt() }
        return Parsed(day.value.toInt(), month, year)
    }

    private fun zoneIn(window: String): ZoneId? = when (ZONE_WORD.find(window)?.value) {
        "AoE" -> ZoneOffset.ofHours(-12)
        "ET" -> ZoneId.of("America/New_York")
        "PT" -> ZoneId.of("America/Los_Angeles")
        "UTC", "GMT" -> ZoneOffset.UTC
        else -> null
    }

    private fun timeIn(window: String): LocalTime? {
        TIME_AM_PM.find(window)?.let { m ->
            val hour = m.groupValues[1].toInt() % 12 + if (m.groupValues[3].equals("pm", true)) 12 else 0
            return LocalTime.of(hour, m.groupValues[2].ifEmpty { "0" }.toInt())
        }
        TIME_24.find(window)?.let { return LocalTime.of(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
        return TIME_WORD.find(window)?.let { if (it.value.equals("noon", true)) LocalTime.NOON else LocalTime.of(23, 59) }
    }

    private fun organiserZone(country: String?): ZoneId? = when (country?.trim()?.uppercase()) {
        "IN", "INDIA" -> ZoneId.of("Asia/Kolkata")
        "GB", "UK", "UNITED KINGDOM", "ENGLAND" -> ZoneId.of("Europe/London")
        "US", "USA", "UNITED STATES" -> ZoneId.of("America/New_York")
        "JP", "JAPAN" -> ZoneId.of("Asia/Tokyo")
        else -> null
    }
}
