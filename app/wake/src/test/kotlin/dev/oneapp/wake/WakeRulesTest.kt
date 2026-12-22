package dev.oneapp.wake

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WakeRulesTest {
    private val jan = { d: Int -> LocalDate.of(2027, 1, d) }
    private fun at(d: LocalDate, h: Int, m: Int, s: Int = 0): LocalDateTime = d.atTime(h, m, s)

    private fun line(night: LocalDate, late: Int = 0, ended: Boolean = true, connected: Boolean = true, battery: Int = 62, ran: Int = 3) =
        NightLine(night, LocalTime.of(4, 50).plusMinutes(late.toLong()), late, connected, battery, ran, ended)

    @Test
    fun nextAlarmIsTheFirst0450StrictlyAfterNow() {
        assertEquals(at(jan(4), 4, 50), WakeRules.nextAlarm(at(jan(4), 4, 49, 59)))
        assertEquals(at(jan(5), 4, 50), WakeRules.nextAlarm(at(jan(4), 4, 50, 0)))
        assertEquals(at(jan(5), 4, 50), WakeRules.nextAlarm(at(jan(4), 4, 50, 1)))
        assertEquals(at(jan(5), 4, 50), WakeRules.nextAlarm(at(jan(4), 23, 0)))
    }

    @Test
    fun nextAlarmCrossesTheClockChangeAtNight() {
        assertEquals(at(LocalDate.of(2027, 3, 14), 4, 50), WakeRules.nextAlarm(at(LocalDate.of(2027, 3, 13), 22, 0)))
        assertEquals(at(LocalDate.of(2027, 10, 31), 4, 50), WakeRules.nextAlarm(at(LocalDate.of(2027, 10, 30), 23, 59)))
    }

    @Test
    fun alarmMillisStayAt0450OnTheLocalClockAcrossDaylightSaving() {
        for (zone in listOf("America/New_York", "Europe/London")) {
            val z = ZoneId.of(zone)
            for (day in listOf(LocalDate.of(2027, 3, 14), LocalDate.of(2027, 3, 28), LocalDate.of(2027, 11, 7))) {
                val millis = WakeRules.millisOf(day.atTime(4, 50), z)
                assertEquals(LocalTime.of(4, 50), Instant.ofEpochMilli(millis).atZone(z).toLocalTime(), "$zone $day")
            }
        }
    }

    @Test
    fun lastNightIsTheOneWhose0450HasPassed() {
        assertEquals(jan(3), WakeRules.lastNight(at(jan(4), 4, 49)))
        assertEquals(jan(4), WakeRules.lastNight(at(jan(4), 4, 50)))
    }

    @Test
    fun trialIsTwoMinutesAhead() {
        assertEquals(at(jan(4), 14, 2), WakeRules.trialAt(at(jan(4), 14, 0)))
    }

    @Test
    fun lateMinutesNeverNegative() {
        assertEquals(31, WakeRules.lateMinutes(at(jan(4), 4, 50), at(jan(4), 5, 21)))
        assertEquals(0, WakeRules.lateMinutes(at(jan(4), 4, 50), at(jan(4), 4, 40)))
    }

    @Test
    fun beginSetsTheFirstNightOnce() {
        val first = WakeRules.begin(WakeLog(null, emptyList()), at(jan(4), 22, 0))
        assertEquals(jan(5), first.start)
        assertEquals(jan(5), WakeRules.begin(first, at(jan(9), 22, 0)).start)
    }

    @Test
    fun exactLinesForTheThreeExamples() {
        val on = NightLine(jan(5), LocalTime.of(4, 50), 0, true, 62, 3, true)
        val late = NightLine(jan(4), LocalTime.of(5, 21), 31, false, 40, 1, false)
        assertEquals("5 January: 04:50, on time, connected, battery 62%, ran to the end", WakeRules.text(on))
        assertEquals("4 January: 05:21, 31 minutes late, no connection, battery 40%, cut off after 1 minute", WakeRules.text(late))
        assertEquals("3 January: didn't wake", WakeRules.rows(WakeLog(jan(3), emptyList()), at(jan(4), 9, 0)).last())
    }

    @Test
    fun onTimeMeansAtMostFiveMinutesLate() {
        assertTrue(WakeRules.text(line(jan(5), late = 5)).contains(", on time, "))
        assertTrue(WakeRules.text(line(jan(5), late = 6)).contains(", 6 minutes late, "))
        assertTrue(WakeRules.text(line(jan(5), late = 1)).contains(", on time, "))
    }

    @Test
    fun cutOffMinutesAreSingularAndPlural() {
        assertTrue(WakeRules.text(line(jan(5), ended = false, ran = 1)).endsWith("cut off after 1 minute"))
        assertTrue(WakeRules.text(line(jan(5), ended = false, ran = 2)).endsWith("cut off after 2 minutes"))
    }

    @Test
    fun summaryCountsEveryNightAndMissingNightsAsMissed() {
        // Two weeks from 1 to 14 January: the 4th is missing, the 6th is 5 minutes late (still on time), the 9th 40 minutes.
        val lines = (1..14).filter { it != 4 }.map { d -> line(jan(d), late = when (d) { 6 -> 5; 9 -> 40; else -> 0 }) }
        val s = WakeRules.summary(WakeLog(jan(1), lines), at(jan(14), 9, 0))
        assertEquals(Summary(onTime = 12, nights = 14), s)
        assertEquals("Woke on time 12 of 14 nights", WakeRules.summaryText(s))
    }

    @Test
    fun theTrialSaysWhenItRings() {
        assertEquals("It should wake at 14:32. Lock your phone and leave it alone until then.", WakeRules.trialText(WakeRules.trialAt(at(jan(5), 14, 30))))
    }

    @Test
    fun summaryIsOneNightWhenOnlyOneHasPassed() {
        val log = WakeLog(jan(5), emptyList())
        assertEquals("Woke on time 0 of 1 night", WakeRules.summaryText(WakeRules.summary(log, at(jan(5), 5, 0))))
    }

    @Test
    fun firstNightIsTonightBeforeAnyNightHasPassed() {
        val log = WakeRules.begin(WakeLog(null, emptyList()), at(jan(6), 23, 0))
        assertEquals("The first night is tonight.", WakeRules.summaryText(WakeRules.summary(log, at(jan(6), 23, 0))))
        assertTrue(WakeRules.rows(log, at(jan(6), 23, 0)).isEmpty())
    }

    @Test
    fun rowsAreNewestFirstAndMissingNightsSayDidntWake() {
        val log = WakeLog(jan(3), listOf(
            NightLine(jan(5), LocalTime.of(4, 50), 0, true, 62, 3, true),
            NightLine(jan(4), LocalTime.of(5, 21), 31, false, 40, 1, false),
        ))
        assertEquals(
            listOf(
                "5 January: 04:50, on time, connected, battery 62%, ran to the end",
                "4 January: 05:21, 31 minutes late, no connection, battery 40%, cut off after 1 minute",
                "3 January: didn't wake",
            ),
            WakeRules.rows(log, at(jan(5), 9, 0)),
        )
    }

    @Test
    fun reportIsTheSummaryAndTheRows() {
        val log = WakeLog(jan(5), listOf(NightLine(jan(5), LocalTime.of(4, 50), 0, true, 62, 3, true)))
        assertEquals(
            "Woke on time 1 of 1 night\n5 January: 04:50, on time, connected, battery 62%, ran to the end",
            WakeRules.report(log, at(jan(5), 9, 0)),
        )
    }

    @Test
    fun putReplacesTheSameNightAndKeepsTrialsApart() {
        val real = line(jan(5))
        val log = WakeLog(null, emptyList()).put(real).put(real.copy(ranMinutes = 1, ranToEnd = false)).put(real.copy(trial = true))
        assertEquals(2, log.lines.size)
        assertEquals(1, log.lines.count { !it.trial && !it.ranToEnd })
    }

    @Test
    fun trialLinesDoNotCountInTheSummary() {
        val log = WakeLog(jan(4), listOf(line(jan(4)).copy(trial = true)))
        assertEquals(Summary(0, 1), WakeRules.summary(log, at(jan(4), 9, 0)))
    }

    @Test
    fun fileRoundTripKeepsEverythingAndSkipsBrokenLines() {
        val log = WakeLog(jan(3), listOf(
            NightLine(jan(4), LocalTime.of(5, 21), 31, false, 40, 1, false),
            NightLine(jan(5), LocalTime.of(4, 50), 0, true, 62, 3, true, trial = true),
        ))
        val text = WakeRules.write(log) + "not a line\n\n2027-01-06 xx\n"
        val back = WakeRules.parse(text)
        assertEquals(log.start, back.start)
        assertEquals(log.lines.sortedBy { it.night }, back.lines.sortedBy { it.night })
        assertFalse(back.lines.any { it.night == jan(6) })
    }
}
