package dev.oneapp.core.digest

import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Form
import dev.oneapp.core.model.KeyFacts
import java.time.LocalDate
import org.junit.Test
import kotlin.test.assertEquals

/** D1.1 and D3.1: what carries from one digest to the next, the group line and the standing line. Today is Monday 4 January 2027. */
class CarryTest {
    private val monday = LocalDate.parse("2027-01-04")
    private fun day(n: Long) = monday.plusDays(n)

    private val gold = Finding(
        id = "gold", kind = FindingKind.NEWS, title = "India's central bank bought more gold",
        what = "India's central bank bought 12 tonnes of gold in December. Traders had expected half of that.", foundAt = 0,
        importance = 0.3, keep = KeyFacts(numbers = listOf("12 tonnes")),
    )
    private val fellowship = Finding(
        id = "fellowship", kind = FindingKind.OPPORTUNITY, title = "Fellowship for climate writers opens",
        what = "A fellowship for climate writers in India has opened. It pays ₹60,000 a month for six months.", foundAt = 0,
        importance = 0.63, deadline = "2027-01-29", keep = KeyFacts(numbers = listOf("₹60,000")),
    )

    // D1.1, A: Monday full, then two lines, one line, and rested on Thursday; the texts over the days it was opened.
    @Test fun aFindingOpenedEachDayShrinksAsItsSheetSays() {
        val tuesday = Carry.after(gold, opened = true)
        assertEquals("India's central bank bought 12 tonnes of gold in December.", Shorten.line(tuesday, tuesday.form, day(1)))
        val wednesday = Carry.after(tuesday, opened = true)
        assertEquals("India's central bank bought more gold · 12 tonnes", Shorten.line(wednesday, wednesday.form, day(2)))
        val thursday = Carry.after(wednesday, opened = true)
        assertEquals(Form.RESTED, thursday.form)
    }

    // D1.1, B: the important one keeps its full form on the second digest and goes to two lines on the third; the deadline and the number stay.
    @Test fun anImportantFindingStaysLongerAndKeepsItsDeadlineAndNumber() {
        val tuesday = Carry.after(fellowship, opened = true)
        assertEquals(Form.FULL, tuesday.form)
        assertEquals("A fellowship for climate writers in India has opened. It pays ₹60,000 a month for six months.", Shorten.line(tuesday, tuesday.form, day(1)))
        val wednesday = Carry.after(tuesday, opened = true)
        assertEquals("A fellowship for climate writers in India has opened · closes on 29 January · ₹60,000", Shorten.line(wednesday, wednesday.form, day(2)))
        val thursday = Carry.after(wednesday, opened = true)
        assertEquals(Form.TWO_LINES, thursday.form)
        val friday = Carry.after(thursday, opened = true)
        assertEquals("Fellowship for climate writers opens · closes on 29 January · ₹60,000", Shorten.line(friday, friday.form, day(4)))
    }

    // D1.1, C: as A, but Monday was never opened: Monday and Tuesday full, then two lines, one line, and rested on Friday.
    @Test fun cMondayNeverOpenedShiftsEverythingByADay() {
        val tuesday = Carry.after(gold, opened = false)
        assertEquals(Form.FULL, tuesday.form)
        val wednesday = Carry.after(tuesday, opened = true)
        assertEquals(Form.TWO_LINES, wednesday.form)
        val thursday = Carry.after(wednesday, opened = true)
        assertEquals("India's central bank bought more gold · 12 tonnes", Shorten.line(thursday, thursday.form, day(3)))
        val friday = Carry.after(thursday, opened = true)
        assertEquals(Form.RESTED, friday.form)
    }

    // D1.1, passes when 2: never opened, a finding is still full after ten digests and has been shown in none.
    @Test fun neverOpenedStaysFull() {
        val after = (1..10).fold(gold) { f, _ -> Carry.after(f, opened = false) }
        assertEquals(0, after.shown)
        assertEquals(Form.FULL, after.form)
    }

    @Test fun onlyNewFindingsMove() {
        val read = gold.copy(state = FindingState.READ)
        assertEquals(read, Carry.after(read, opened = true))
    }

    @Test fun mostlyNamesThePairThatMostTitlesShare() {
        assertEquals("central banks", Carry.mostly(listOf("Central banks buy gold", "Central banks buy more gold", "Rupee falls")))
    }

    @Test fun mostlyNeedsTwoTitlesThatShareIt() {
        assertEquals(null, Carry.mostly(listOf("Rupee falls", "Oil climbs")))
        assertEquals(null, Carry.mostly(emptyList()))
    }

    @Test fun mostlyNeverNamesTheTopicWord() {
        assertEquals("central banks", Carry.mostly(listOf("Central banks buy gold", "Central banks buy more gold", "Rupee falls"), setOf("gold")))
    }

    @Test fun groupLineWithAndWithoutAShare() {
        assertEquals("Three more on gold, mostly about central banks", Carry.groupLine(3, "gold", listOf("Central banks buy gold", "Central banks buy more gold", "Rupee falls")))
        assertEquals("Two more on gold", Carry.groupLine(2, "gold", listOf("Rupee falls", "Oil climbs")))
        assertEquals("12 more on gold", Carry.groupLine(12, "gold", emptyList()))
    }

    // D3.1, the standing lines: ordinary, busy and quiet, and the asks.
    @Test fun ordinaryDayHasOneDeadlineOnFriday() {
        assertEquals("Nothing urgent. One deadline on Friday.", Carry.standing(0, listOf(3), 0, 0, monday.plusDays(1)))
    }

    @Test fun busyDayHasUrgentDeadlinesAndLinksWaiting() {
        assertEquals(
            "One thing is urgent. Three deadlines this week. Two links are waiting for a yes.",
            Carry.standing(1, listOf(0, 2, 4, 6), 2, 0, monday.plusDays(1)),
        )
    }

    @Test fun quietDayAndAsks() {
        assertEquals("Nothing urgent.", Carry.standing(0, emptyList(), 0, 0, monday))
        assertEquals("Nothing urgent. One thing is waiting for a yes.", Carry.standing(0, emptyList(), 0, 1, monday))
        assertEquals("Two things are urgent.", Carry.standing(2, emptyList(), 0, 0, monday))
    }
}
