package dev.oneapp.core.research

import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShiftTest {
    private val clock = TestClock()
    private val today = LocalDate.of(2026, 12, 22)

    private fun finding(id: String, what: String, publishedOn: String? = null) = Finding(
        id = id, kind = FindingKind.NEWS, title = "US card late payments", what = what, foundAt = clock.now(),
        publishedAt = publishedOn?.let { LocalDate.parse(it).atStartOfDay(clock.zone()).toInstant().toEpochMilli() },
    )

    // I3.1, 1: the two sentences, in order, whatever order the findings came in.
    @Test fun aNumberThatChangedBetweenMonthsGivesBothSentencesInOrder() {
        val findings = listOf(
            finding("dec", "Late payments reached 3.5% in December."),
            finding("nov", "Late payments were 3.2% in November."),
        )
        assertEquals(
            ShiftLine("US card late payments: 3.2% in November, 3.5% in December", listOf("Late payments were 3.2% in November.", "Late payments reached 3.5% in December.")),
            Shift.find("US card late payments", findings, today, clock),
        )
    }

    @Test fun aSameNumberInTwoMonthsIsNoShift() {
        val findings = listOf(
            finding("nov", "Late payments were 3.2% in November."),
            finding("dec", "Late payments were 3.2% in December."),
        )
        assertNull(Shift.find("US card late payments", findings, today, clock))
    }

    @Test fun aNumberOnAnotherSubjectIsNoShift() {
        val findings = listOf(
            finding("nov", "Late payments were 3.2% in November."),
            finding("dec", "Gold reached $2,000 in December."),
        )
        assertNull(Shift.find("US card late payments", findings, today, clock))
    }

    @Test fun aSentenceWithoutAMonthTakesTheMonthOfItsDate() {
        val findings = listOf(
            finding("nov", "Late payments were 3.2%.", publishedOn = "2026-11-05"),
            finding("dec", "Late payments reached 3.5%.", publishedOn = "2026-12-05"),
        )
        assertEquals(
            listOf("Late payments were 3.2%.", "Late payments reached 3.5%."),
            Shift.find("US card late payments", findings, today, clock)?.facts,
        )
    }

    @Test fun aMonthAfterTodayDoesNotCount() {
        val findings = listOf(
            finding("nov", "Late payments were 3.2% in November."),
            finding("dec", "Late payments reached 3.5% in December."),
        )
        assertNull(Shift.find("US card late payments", findings, LocalDate.of(2026, 11, 30), clock))
    }

    @Test fun aCountWithoutAUnitAndAnotherUnitAreNoShift() {
        val counts = listOf(finding("nov", "Late payments rose for 12 jobs in November."), finding("dec", "Late payments rose for 15 jobs in December."))
        assertNull(Shift.find("US card late payments", counts, today, clock))
        val units = listOf(finding("nov", "Late payments were 3.2% in November."), finding("dec", "Late payments were $5 bn in December."))
        assertNull(Shift.find("US card late payments", units, today, clock))
    }
}
