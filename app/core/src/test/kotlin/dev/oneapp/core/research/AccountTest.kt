package dev.oneapp.core.research

import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountTest {
    private val clock = TestClock()

    private fun finding(id: String, what: String, on: String, deleted: Boolean = false) = Finding(
        id = id, kind = FindingKind.NEWS, title = "What moves gold", what = what, foundAt = clock.now(),
        publishedAt = LocalDate.parse(on).atStartOfDay(clock.zone()).toInstant().toEpochMilli(),
        deletedAt = if (deleted) clock.now() else null,
    )

    private val from = LocalDate.of(2026, 3, 12)
    private val to = LocalDate.of(2026, 5, 4)

    // I6.1: the title gives the pause, and the lines are dated.
    @Test fun anAccountGivesThePauseAndItsSourcedLines() {
        val account = Account.of(listOf(finding("a", "Rate talk moved.", "2026-04-03")), from, to, clock)
        assertEquals(AccountText("While it was paused (12 March to 4 May)", "3 April: Rate talk moved."), account)
    }

    @Test fun nothingNewInThePauseSaysSo() {
        assertEquals("Nothing new happened while it was paused.", Account.of(emptyList(), from, to, clock)?.body)
    }

    @Test fun findingsOutsideThePauseAndBinnedOnesDoNotCount() {
        val findings = listOf(
            finding("early", "Old news.", "2026-03-01"),
            finding("late", "Newer news.", "2026-05-09"),
            finding("gone", "Binned.", "2026-04-03", deleted = true),
        )
        assertEquals("Nothing new happened while it was paused.", Account.of(findings, from, to, clock)?.body)
    }

    @Test fun atMostFiveLinesInDateOrder() {
        val findings = (1..7).map { finding("f$it", "Item $it.", "2026-04-0$it") }
        val body = Account.of(findings, from, to, clock)?.body
        assertEquals((1..5).joinToString("\n") { "${it} April: Item $it." }, body)
    }

    @Test fun aPauseEndingBeforeItStartedHasNoAccount() {
        assertNull(Account.of(emptyList(), to, from, clock))
    }
}
