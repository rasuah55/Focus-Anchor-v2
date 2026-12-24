package dev.oneapp.core.growth

import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class HabitsTest {
    private val today = LocalDate.parse("2026-12-22")
    private val created = LocalDate.parse("2026-01-01")

    private fun days(vararg iso: String): Set<LocalDate> = iso.map { LocalDate.parse(it) }.toSet()
    private fun span(from: String, to: String): ClosedRange<LocalDate> = LocalDate.parse(from)..LocalDate.parse(to)

    // H2.1, 1: 4 in 7, nothing ticked
    @Test fun noTicksIsZeroOfFourAndDue() {
        val h = Habits.of(4, 7, emptySet(), emptyList(), created, today)
        assertEquals(HabitNow(done = 0, need = 4, dueToday = true, onBreakUntil = null, strength = 0), h)
    }

    // H2.1, 2: four ticks in the window, today among them
    @Test fun fourTicksIsFourOfFourNotDue() {
        val h = Habits.of(4, 7, days("2026-12-16", "2026-12-18", "2026-12-20", "2026-12-22"), emptyList(), created, today)
        assertEquals(HabitNow(done = 4, need = 4, dueToday = false, onBreakUntil = null, strength = 69), h)
    }

    // H2.1, 3: three ticks leave today due; ticking today too clears it
    @Test fun threeTicksIsDueThenTodayClearsIt() {
        val three = Habits.of(4, 7, days("2026-12-17", "2026-12-19", "2026-12-21"), emptyList(), created, today)
        assertEquals(HabitNow(done = 3, need = 4, dueToday = true, onBreakUntil = null, strength = 50), three)
        val four = Habits.of(4, 7, days("2026-12-17", "2026-12-19", "2026-12-21", "2026-12-22"), emptyList(), created, today)
        assertEquals(HabitNow(done = 4, need = 4, dueToday = false, onBreakUntil = null, strength = 76), four)
    }

    // H2.1, 4: a break from 18 to 21 takes those four days out of the window
    @Test fun breakTakesDaysOutOfTheWindow() {
        val h = Habits.of(4, 7, days("2026-12-16", "2026-12-17"), listOf(span("2026-12-18", "2026-12-21")), created, today)
        assertEquals(HabitNow(done = 2, need = 2, dueToday = false, onBreakUntil = null, strength = 42), h)
    }

    // A missed day in the middle does not lower the need; it only stays unticked.
    @Test fun missedDayChangesNothingButTheCount() {
        val h = Habits.of(4, 7, days("2026-12-16", "2026-12-18", "2026-12-19", "2026-12-20", "2026-12-21"), emptyList(), created, today)
        assertEquals(5, h.done)
        assertEquals(4, h.need)
        assertEquals(false, h.dueToday)
    }

    // The same day ticked twice is one day.
    @Test fun sameDayTwiceCountsOnce() {
        val ticks = listOf(LocalDate.parse("2026-12-17"), LocalDate.parse("2026-12-17")).toSet()
        val h = Habits.of(4, 7, ticks, emptyList(), created, today)
        assertEquals(1, h.done)
        assertEquals(true, h.dueToday)
    }

    // A break covering today: nothing is due, and the end of the break is shown.
    @Test fun breakOnTodayShowsItsEnd() {
        val h = Habits.of(4, 7, emptySet(), listOf(span("2026-12-20", "2026-12-25")), created, today)
        assertEquals(LocalDate.parse("2026-12-25"), h.onBreakUntil)
        assertEquals(false, h.dueToday)
        assertEquals(2, h.need)
    }

    // Nothing active in the window: need 0, never due.
    @Test fun whollyPausedWindowNeedsNothing() {
        val h = Habits.of(4, 7, emptySet(), listOf(span("2026-12-16", "2026-12-22")), created, today)
        assertEquals(0, h.need)
        assertEquals(false, h.dueToday)
    }

    // Rounding is half up: 5 in 6 with 3 active days is exactly 2.5, so it asks for 3.
    @Test fun needRoundsHalfUp() {
        val h = Habits.of(5, 6, emptySet(), listOf(span("2026-12-17", "2026-12-19")), created, today)
        assertEquals(3, h.need)
    }

    // The smallest window: one day, ticked today.
    @Test fun oneDayWindowAtTheEdge() {
        val ticked = Habits.of(1, 1, days("2026-12-22"), emptyList(), created, today)
        assertEquals(1, ticked.done)
        assertEquals(1, ticked.need)
        assertEquals(false, ticked.dueToday)
        val unticked = Habits.of(1, 1, emptySet(), emptyList(), created, today)
        assertEquals(true, unticked.dueToday)
        assertEquals(0, unticked.done)
    }

    // Window across a new year: 28 Dec 2026 to 3 Jan 2027.
    @Test fun windowCrossesNewYear() {
        val newYear = LocalDate.parse("2027-01-03")
        val h = Habits.of(4, 7, days("2026-12-31", "2027-01-01", "2027-01-02"), emptyList(), created, newYear)
        assertEquals(3, h.done)
        assertEquals(4, h.need)
        assertEquals(true, h.dueToday)
        val ticked = Habits.of(4, 7, days("2026-12-28", "2026-12-31", "2027-01-01", "2027-01-02", "2027-01-03"), emptyList(), created, newYear)
        assertEquals(5, ticked.done)
        assertEquals(false, ticked.dueToday)
    }

    // A window that started before the new year is not counted when it begins after it.
    @Test fun dayBeforeWindowIsNotCounted() {
        val h = Habits.of(4, 7, days("2026-12-15"), emptyList(), created, LocalDate.parse("2027-01-03"))
        assertEquals(0, h.done)
    }

    // The habit's times changed mid-window: the new times decide the need at once.
    @Test fun changedTimesApplyAtOnce() {
        val before = Habits.of(4, 7, days("2026-12-17"), emptyList(), created, today)
        val after = Habits.of(2, 7, days("2026-12-17"), emptyList(), created, today)
        assertEquals(4, before.need)
        assertEquals(2, after.need)
        assertEquals(true, after.dueToday)
        assertEquals(false, Habits.of(2, 7, days("2026-12-17", "2026-12-22"), emptyList(), created, today).dueToday)
    }

    // Strength does not count days before the 35-day look-back or before the habit existed.
    @Test fun strengthOnlyLooksBackThirtyFiveDays() {
        val recent = days("2026-12-16", "2026-12-18", "2026-12-20", "2026-12-22")
        val old = recent + days("2026-10-01", "2026-10-02")
        assertEquals(Habits.of(4, 7, recent, emptyList(), created, today).strength, Habits.of(4, 7, old, emptyList(), created, today).strength)
    }
}
