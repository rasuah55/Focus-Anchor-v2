package dev.oneapp.wake

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One night as written down: the wake-up, how late, and what the run did. Trial runs are kept apart from real nights. */
data class NightLine(
    val night: LocalDate,
    val woke: LocalTime,
    val minutesLate: Int,
    val connected: Boolean,
    val battery: Int,
    val ranMinutes: Int,
    val ranToEnd: Boolean,
    val trial: Boolean = false,
)

/** All lines, plus the night the app was first set up. A night with no line in the window counts as missed. */
data class WakeLog(val start: LocalDate?, val lines: List<NightLine>) {
    fun put(line: NightLine): WakeLog = copy(lines = lines.filterNot { it.night == line.night && it.trial == line.trial } + line)
}

data class Summary(val onTime: Int, val nights: Int)

/** Every rule of the test, with no Android classes, so it can be tested on the computer. */
object WakeRules {
    val WAKE_TIME: LocalTime = LocalTime.of(4, 50)
    const val ON_TIME_MINUTES = 5
    const val RUN_MINUTES = 3
    const val WINDOW_NIGHTS = 7
    const val TRIAL_MINUTES = 2L

    private val MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )

    /** The first 04:50 strictly after [now]. */
    fun nextAlarm(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate().atTime(WAKE_TIME)
        return if (now.isBefore(today)) today else today.plusDays(1)
    }

    /** The night whose 04:50 has passed most recently. */
    fun lastNight(now: LocalDateTime): LocalDate =
        if (now.toLocalTime() < WAKE_TIME) now.toLocalDate().minusDays(1) else now.toLocalDate()

    fun trialAt(now: LocalDateTime): LocalDateTime = now.plusMinutes(TRIAL_MINUTES)

    fun millisOf(local: LocalDateTime, zone: ZoneId): Long = local.atZone(zone).toInstant().toEpochMilli()

    fun localOf(millis: Long, zone: ZoneId): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    fun lateMinutes(planned: LocalDateTime, woke: LocalDateTime): Int =
        maxOf(0, Duration.between(planned, woke).toMinutes().toInt())

    /** The first night is set the first time the alarm is set. */
    fun begin(log: WakeLog, now: LocalDateTime): WakeLog =
        if (log.start != null) log else log.copy(start = nextAlarm(now).toLocalDate())

    /** Nights whose 04:50 has passed, from the first night on, newest first. */
    fun passedNights(log: WakeLog, now: LocalDateTime): List<LocalDate> {
        val start = log.start ?: return emptyList()
        val last = lastNight(now)
        if (start > last) return emptyList()
        return generateSequence(last) { it.minusDays(1) }.takeWhile { it >= start }.toList()
    }

    fun summary(log: WakeLog, now: LocalDateTime): Summary {
        val start = log.start ?: return Summary(0, 0)
        val last = lastNight(now)
        val from = maxOf(start, last.minusDays(WINDOW_NIGHTS - 1L))
        if (from > last) return Summary(0, 0)
        val nights = ChronoUnit.DAYS.between(from, last).toInt() + 1
        val onTime = log.lines.count { !it.trial && it.night in from..last && it.minutesLate <= ON_TIME_MINUTES }
        return Summary(onTime, nights)
    }

    fun summaryText(s: Summary): String =
        if (s.nights == 0) "The first night is tonight."
        else "Woke on time ${s.onTime} of ${s.nights} ${if (s.nights == 1) "night" else "nights"}"

    /** One line per night, newest first; a night without a line is "didn't wake". */
    fun rows(log: WakeLog, now: LocalDateTime): List<String> {
        val passed = passedNights(log, now).toSet()
        val trialNights = log.lines.filter { it.trial }.map { it.night }
        val dates = (passed + trialNights).distinct().sortedDescending()
        return dates.flatMap { night ->
            val real = log.lines.firstOrNull { !it.trial && it.night == night }
            val main = if (real != null) listOf(text(real)) else if (night in passed) listOf("${label(night)}: didn't wake") else emptyList()
            main + log.lines.filter { it.trial && it.night == night }.map { text(it) }
        }
    }

    /** The text for Copy: the summary, then the rows. */
    fun report(log: WakeLog, now: LocalDateTime): String =
        (listOf(summaryText(summary(log, now))) + rows(log, now)).joinToString("\n")

    fun text(line: NightLine): String {
        val timing = if (line.minutesLate <= ON_TIME_MINUTES) "on time"
        else "${line.minutesLate} ${plural(line.minutesLate, "minute")} late"
        val connection = if (line.connected) "connected" else "no connection"
        val ending = if (line.ranToEnd) "ran to the end"
        else "cut off after ${line.ranMinutes} ${plural(line.ranMinutes, "minute")}"
        return "${label(line.night)}: ${clock(line.woke)}, $timing, $connection, battery ${line.battery}%, $ending"
    }

    /** Lines are written as "date HH:mm late connected battery ran ended trial", with 1 or 0 for yes and no. */
    fun write(log: WakeLog): String = buildString {
        log.start?.let { appendLine("start $it") }
        log.lines.sortedWith(compareBy({ it.night }, { it.trial })).forEach { l ->
            appendLine("${l.night} ${clock(l.woke)} ${l.minutesLate} ${bit(l.connected)} ${l.battery} ${l.ranMinutes} ${bit(l.ranToEnd)} ${bit(l.trial)}")
        }
    }

    /** Reads what [write] wrote. A line that does not parse is skipped, not a fault. */
    fun parse(text: String): WakeLog {
        var start: LocalDate? = null
        val lines = mutableListOf<NightLine>()
        for (raw in text.lines()) {
            val parts = raw.trim().split(' ')
            if (parts.size == 2 && parts[0] == "start") {
                start = runCatching { LocalDate.parse(parts[1]) }.getOrNull() ?: start
                continue
            }
            runCatching {
                NightLine(
                    night = LocalDate.parse(parts[0]),
                    woke = LocalTime.parse(parts[1]),
                    minutesLate = parts[2].toInt(),
                    connected = parts[3] == "1",
                    battery = parts[4].toInt(),
                    ranMinutes = parts[5].toInt(),
                    ranToEnd = parts[6] == "1",
                    trial = parts[7] == "1",
                )
            }.getOrNull()?.let { lines += it }
        }
        return WakeLog(start, lines)
    }

    private fun label(d: LocalDate) = "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"

    private fun clock(t: LocalTime) = "%02d:%02d".format(Locale.ROOT, t.hour, t.minute)

    private fun bit(b: Boolean) = if (b) "1" else "0"

    private fun plural(n: Int, word: String) = if (n == 1) word else "${word}s"
}
