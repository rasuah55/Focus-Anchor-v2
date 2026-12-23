package dev.oneapp.core.digest

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Form
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** D2.1: skipped important things come back in full, with the reason on top. Today is 4 January 2027 (a Monday). */
class ReturnsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.parse("2027-01-04")
    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private fun finding(
        id: String = "f", form: Form = Form.RESTED, shownAt: String? = "2026-12-10T09:00", deadline: String? = null,
        foundAt: String = "2026-12-09T09:00", confirms: Int = 1, importance: Double = 0.0, cameBack: Int = 0,
        state: FindingState = FindingState.NEW, topicId: String? = null,
    ) = Finding(
        id = id, kind = FindingKind.NEWS, title = "Gold price rule", what = "The rule changed.", foundAt = at(foundAt),
        lastShownAt = shownAt?.let(::at), form = form, deadline = deadline, confirms = confirms, importance = importance,
        cameBack = cameBack, state = state, topicId = topicId,
    )

    private fun facts(vararg per: Pair<String, FindingFacts>, topics: Map<String, TopicFacts> = emptyMap()) =
        ReturnFacts(zone = zone, perFinding = per.toMap(), perTopic = topics)

    // D2.1, 1: rested, found 9 December, last shown 10 December 2026, deadline 8 January: back because it closes on Friday.
    @Test fun aDeadlineSoonBringsBackWithTheDayItWasSkipped() {
        val back = returns(listOf(finding(id = "f", deadline = "2027-01-08")), facts(), today)
        assertEquals(listOf(Return("f", "Back because it closes on Friday. You skipped it on 10 December 2026.", null)), back)
    }

    // D2.1, 2: cameBack 2 is not brought back again; a dismissed one is never brought back.
    @Test fun aFindingBroughtBackTwiceAlreadyStaysOut() {
        assertTrue(returns(listOf(finding(deadline = "2027-01-05", cameBack = 2)), facts(), today).isEmpty())
    }

    @Test fun aDismissedFindingStaysOutEvenLongAfter() {
        val dismissed = finding(deadline = "2027-01-05", state = FindingState.DISMISSED, shownAt = "2027-01-01T09:00")
        assertTrue(returns(listOf(dismissed), facts(), today).isEmpty())
        assertEquals(1, returns(listOf(dismissed.copy(state = FindingState.NEW)), facts(), today).size)
    }

    // D2.1, 3: shown yesterday: a deadline in 6 days is nothing, in 2 days it is back.
    @Test fun aFindingShownYesterdayComesBackOnlyForADeadlineInTwoDays() {
        val shownYesterday = "2027-01-03T09:00"
        assertTrue(returns(listOf(finding(shownAt = shownYesterday, deadline = "2027-01-09", foundAt = "2027-01-01T09:00")), facts(), today).isEmpty())
        assertEquals(
            listOf(Return("f", "Back because it closes on Wednesday. You skipped it on 3 January.", null)),
            returns(listOf(finding(shownAt = shownYesterday, deadline = "2027-01-06", foundAt = "2027-01-01T09:00")), facts(), today),
        )
    }

    // D2.1, 4: one line, confirms 4, two sources published since shown: back; one: nothing.
    private val shownTenDaysAgo = "2026-12-25T09:00"
    private val twoNew = listOf(Published("Second paper", at("2027-01-02T10:00")), Published("Newest paper", at("2027-01-03T10:00")))

    @Test fun twoNewSourcesBringAFourSourceFindingBackWithTheNewest() {
        val f = finding(form = Form.ONE_LINE, confirms = 4, shownAt = shownTenDaysAgo, foundAt = "2026-12-28T09:00")
        assertEquals(
            listOf(Return("f", "Back because two more sources report it now.", "New: Newest paper")),
            returns(listOf(f), facts("f" to FindingFacts(sources = twoNew)), today),
        )
    }

    @Test fun oneNewSourceBringsNothingBack() {
        val f = finding(form = Form.ONE_LINE, confirms = 4, shownAt = shownTenDaysAgo, foundAt = "2026-12-28T09:00")
        assertTrue(returns(listOf(f), facts("f" to FindingFacts(sources = twoNew.take(1))), today).isEmpty())
    }

    // D2.1, 5: a finding found 31 days ago is nothing; over a pretend month each skipped deadline returns before it closes.
    @Test fun aFindingFoundThirtyOneDaysAgoIsNothing() {
        val old = finding(deadline = "2027-01-06", foundAt = "2026-12-04T09:00", shownAt = "2026-12-20T09:00")
        assertTrue(returns(listOf(old), facts(), today).isEmpty())
    }

    @Test fun everySkippedDeadlineReturnsBeforeItCloses() {
        val start = LocalDate.parse("2027-01-04")
        val deadline = LocalDate.parse("2027-01-30")
        val f = finding(deadline = deadline.toString(), foundAt = "2027-01-03T09:00", shownAt = "2027-01-04T09:00")
        val day = (0..30).firstOrNull { d -> returns(listOf(f), facts(), start.plusDays(d.toLong())).isNotEmpty() }
        assertTrue(day != null && !start.plusDays(day.toLong()).isAfter(deadline), "came back on day $day")
    }

    @Test fun aBusyTopicOfAnImportantFindingBringsItBack() {
        val f = finding(importance = 0.7, shownAt = shownTenDaysAgo, foundAt = "2026-12-28T09:00", topicId = "gold")
        val busy = facts(topics = mapOf("gold" to TopicFacts("What moves gold", 3.2)))
        assertEquals(listOf(Return("f", "Back because a lot is happening on What moves gold.", null)), returns(listOf(f), busy, today))
        val quiet = facts(topics = mapOf("gold" to TopicFacts("What moves gold", 2.9)))
        assertTrue(returns(listOf(f), quiet, today).isEmpty())
    }

    @Test fun aDecisionOrProjectSinceLastShownGivesItsReason() {
        val f = finding(shownAt = shownTenDaysAgo, foundAt = "2026-12-28T09:00")
        assertEquals(
            listOf(Return("f", "Back because it touches a decision in Photo book.", null)),
            returns(listOf(f), facts("f" to FindingFacts(decision = Touch("Photo book", at("2027-01-01T09:00")))), today),
        )
        assertEquals(
            listOf(Return("f", "Back because it could help Photo book.", null)),
            returns(listOf(f), facts("f" to FindingFacts(project = Touch("Photo book", at("2027-01-02T09:00")))), today),
        )
    }
}
