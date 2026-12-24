package dev.oneapp.core.opps

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * instant = the closing moment; day = that moment's day in my zone (YYYY-MM-DD); words = the line as shown ("closes 12 March");
 * written = the date, with its time and zone, as the page wrote them.
 */
data class Deadline(val instant: Long, val day: String, val words: String, val written: String = "")

/** Reads the closing date of a page. Rules only: a date with no deadline word is never a deadline. */
object Deadlines {
    private const val MONTH = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|" +
        "aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
    private const val YEAR = """(?:20\d{2}|'\s?\d{2})"""
    private const val NEAR = 40
    private val DATE = Regex(
        """(?i)\b(?:\d{1,2}(?!\d)(?:st|nd|rd|th)?[\s\-]+(?:of\s+)?(?:$MONTH)\.?(?!\p{L})(?:[\s,\-]*$YEAR)?""" +
            """|(?:$MONTH)\.?\s+\d{1,2}(?!\d)(?:st|nd|rd|th)?(?!\p{L})(?:,?\s*$YEAR)?""" +
            """|\d{1,2}[/.\-]\d{1,2}[/.\-]20\d{2}|20\d{2}-\d{2}-\d{2})""",
    )
    private val KEYWORD = Regex(
        """(?i)\b(?:last\s+date(?:\s+(?:to\s+apply|for\s+[a-z ]{0,40}?))?|deadline|closing\s+date|closes|apply\s+(?:by|before)|""" +
            """(?:applications?\s+(?:will\s+)?|and\s+)close[sd]?|close[sd]?\s+(?:on|by)|applications?\s+(?:will\s+)?(?:be\s+)?due|""" +
            """submit\s+by|due\s+(?:by|on))\b""",
    )
    private val SENTENCE_END = Regex("""(?<![ap]\.m)[.!?;]\s+(?=\p{Lu})""")
    /** A full stop before the deadline word: the date before it ended another sentence. */
    private val STOPPED = Regex("""(?<![ap]\.m)[.!?;](\s|$)""")
    /** Words between a deadline word and a date that say the date is about something else. */
    private val OTHER_MATTER = Regex("""(?i)\b(?:rolling|ongoing|no\s+(?:fixed\s+)?deadline|open\s+until|starts?|starting|begins?|beginning|results?)\b""")
    private val RANGE = Regex("""(?i)^\s*(?:-|–|—|to|till|until)\s*(?:the\s+)?$""")
    private val ZONE_WORD = Regex(
        """\b(?:AoE|[Aa]nywhere [Oo]n [Ee]arth|IST|BST|CEST|CET|JST|EST|EDT|ET|PST|PDT|PT|(?:UTC|GMT)(?:\s?[+\-−]\s?\d{1,2}(?::\d{2})?)?)(?!\p{L})""",
    )
    private val ISO_TIME = Regex("""^T([01]\d|2[0-3]):([0-5]\d)(?::\d{2}(?:\.\d+)?)?\s?(Z|[+\-]\d{2}:?\d{2})?""")
    private val TIME_AM_PM = Regex("""(?i)\b(1[0-2]|0?[1-9])(?:[:.]([0-5]\d))?\s*([ap])\.?m\b\.?""")
    private val TIME_24 = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val TIME_WORD = Regex("""(?i)\b(EOD|midnight|noon)\b""")
    private val ISO = Regex("""(20\d{2})-(\d{2})-(\d{2})""")
    private val NUMERIC = Regex("""(\d{1,2})[/.\-](\d{1,2})[/.\-](20\d{2})""")
    private val DAY = Regex("""(?<!\d)\d{1,2}(?!\d)""")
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
        val dates = DATE.findAll(text).toList()
        return KEYWORD.findAll(text).mapNotNull { k -> dateFor(text, k.range, dates) }.toList()
            .distinctBy { it.range.first }.sortedBy { it.range.first }
            .mapNotNull { m -> candidate(text, m, organiserCountry, mine, now) }
    }

    /** The date a deadline word speaks of: the next one in its sentence (the end of a range), else the one just before it. */
    private fun dateFor(text: String, word: IntRange, dates: List<MatchResult>): MatchResult? {
        val at = dates.indexOfFirst { it.range.first > word.last }
        if (at >= 0 && dates[at].range.first - word.last <= NEAR && sameMatter(text.substring(word.last + 1, dates[at].range.first))) {
            val next = dates.getOrNull(at + 1)
            return if (next != null && RANGE.matches(text.substring(dates[at].range.last + 1, next.range.first))) next else dates[at]
        }
        val before = dates.lastOrNull { it.range.last < word.first } ?: return null
        val between = text.substring(before.range.last + 1, word.first)
        return before.takeIf { between.length < NEAR && '\n' !in between && !STOPPED.containsMatchIn(between) && sameMatter(between) }
    }

    private fun sameMatter(between: String): Boolean = !SENTENCE_END.containsMatchIn(between) && !OTHER_MATTER.containsMatchIn(between)

    private fun candidate(text: String, m: MatchResult, country: String?, mine: ZoneId, now: Long): Deadline? {
        val parsed = parse(m.value, country?.trim()?.uppercase() in US) ?: return null
        val moment = moment(text, m.range)
        val zone = moment.zone ?: organiserZone(country) ?: mine
        val time = moment.time ?: LocalTime.of(23, 59)
        val nowYear = Instant.ofEpochMilli(now).atZone(mine).year
        val years = parsed.year?.let { listOf(it) } ?: listOf(nowYear, nowYear + 1)
        val instants = years.mapNotNull { y ->
            runCatching { ZonedDateTime.of(LocalDate.of(y, parsed.month, parsed.day), time, zone).toInstant().toEpochMilli() }.getOrNull()
        }
        val instant = (if (parsed.year != null) instants.firstOrNull() else instants.firstOrNull { it > now }) ?: return null
        val written = listOfNotNull(m.value.trim(), moment.written).joinToString(" ")
        val words = words(instant, time, zone, moment, mine, now) + if (parsed.year == null) ", no year given" else ""
        return Deadline(instant, Instant.ofEpochMilli(instant).atZone(mine).toLocalDate().toString(), words, written)
    }

    /** "closes 12 March"; with a time from the page also the time here, and the page's own when it differs. */
    private fun words(instant: Long, time: LocalTime, zone: ZoneId, moment: Moment, mine: ZoneId, now: Long): String {
        val here = Instant.ofEpochMilli(instant).atZone(mine)
        val today = Instant.ofEpochMilli(now).atZone(mine).toLocalDate()
        val day = here.toLocalDate()
        // A weekday stays right until it has closed, since it is used only within the coming week.
        val date = if (ChronoUnit.DAYS.between(today, day) in 0..6) {
            day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        } else {
            "${day.dayOfMonth} " + day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + if (day.year == today.year) "" else " ${day.year}"
        }
        if (moment.time == null) return "closes $date"
        val clock = DateTimeFormatter.ofPattern("HH:mm")
        if (here.toLocalDateTime() == instantIn(instant, zone)) return "closes $date at " + clock.format(here)
        return "closes $date at " + clock.format(here) + " your time (" + clock.format(time) + " " + (moment.zoneWord ?: "there") + ")"
    }

    private fun instantIn(instant: Long, zone: ZoneId) = Instant.ofEpochMilli(instant).atZone(zone).toLocalDateTime()

    private class Moment(val time: LocalTime?, val zone: ZoneId?, val zoneWord: String?, val written: String?)

    /** The time and zone that belong to a date: those of an ISO stamp, else those in the same sentence or line. */
    private fun moment(text: String, date: IntRange): Moment {
        ISO_TIME.find(text.substring(date.last + 1, min(text.length, date.last + 31)))?.let { m ->
            val offset = m.groupValues[3].ifEmpty { null }
            val zone = offset?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            val time = LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
            return Moment(time, zone, offset, m.value.trim().removePrefix("T"))
        }
        val left = text.substring(max(0, date.first - NEAR), date.first).split(SENTENCE_END).last().substringAfterLast('\n')
        val right = text.substring(date.last + 1, min(text.length, date.last + 1 + NEAR)).split(SENTENCE_END).first().substringBefore('\n')
        var zoneWord: String? = null
        var time: LocalTime? = null
        var timeText: String? = null
        // What follows the date is its own; what precedes it fills what is still missing.
        for (part in listOf(right, left)) {
            val zoneHit = ZONE_WORD.find(part)
            if (zoneWord == null) zoneWord = zoneHit?.value
            if (time == null) {
                val rest = if (zoneHit == null) part else part.removeRange(zoneHit.range)
                timeIn(rest)?.let { time = it.first; timeText = it.second }
            }
        }
        return Moment(time, zoneWord?.let(::zoneOf), zoneWord, listOfNotNull(timeText, zoneWord).joinToString(" ").ifEmpty { null })
    }

    private fun timeIn(part: String): Pair<LocalTime, String>? {
        TIME_AM_PM.find(part)?.let { m ->
            val hour = m.groupValues[1].toInt() % 12 + if (m.groupValues[3].equals("p", true)) 12 else 0
            return LocalTime.of(hour, m.groupValues[2].ifEmpty { "0" }.toInt()) to m.value
        }
        TIME_24.find(part)?.let { return LocalTime.of(it.groupValues[1].toInt(), it.groupValues[2].toInt()) to it.value }
        return TIME_WORD.find(part)?.let { (if (it.value.equals("noon", true)) LocalTime.NOON else LocalTime.of(23, 59)) to it.value }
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

    private fun zoneOf(word: String): ZoneId? = when (word) {
        "IST" -> ZoneId.of("Asia/Kolkata")
        "BST" -> ZoneId.of("Europe/London")
        "CET", "CEST" -> ZoneId.of("Europe/Paris")
        "JST" -> ZoneId.of("Asia/Tokyo")
        "ET", "EST", "EDT" -> ZoneId.of("America/New_York")
        "PT", "PST", "PDT" -> ZoneId.of("America/Los_Angeles")
        else -> if (word.startsWith("UTC") || word.startsWith("GMT")) {
            val offset = word.drop(3).replace(" ", "").replace('−', '-')
            if (offset.isEmpty()) ZoneOffset.UTC else runCatching { ZoneOffset.of(offset) }.getOrNull()
        } else {
            ZoneOffset.ofHours(-12)   // AoE, anywhere on earth
        }
    }

    private fun organiserZone(country: String?): ZoneId? = when (country?.trim()?.uppercase()) {
        "IN", "INDIA" -> ZoneId.of("Asia/Kolkata")
        "GB", "UK", "UNITED KINGDOM", "ENGLAND" -> ZoneId.of("Europe/London")
        "US", "USA", "UNITED STATES" -> ZoneId.of("America/New_York")
        "JP", "JAPAN" -> ZoneId.of("Asia/Tokyo")
        else -> null
    }
}
