package dev.oneapp.core.posts

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PostIdea
import dev.oneapp.core.model.PostIdeaState
import dev.oneapp.core.model.Urgency
import dev.oneapp.core.today
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UrgentTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val today = clock.today()
    private val now = clock.now()

    private fun of(
        text: String = "", dates: List<LocalDate> = emptyList(), newsAt: Long? = null, number: Boolean = false,
    ) = Urgent.of(text, dates, newsAt, number, now, today)

    private fun inDays(days: Long): LocalDate = today.plusDays(days)

    // A2.3 · "a finding published 6 days ago is NOW; 8 days ago with no number, ANY_TIME"
    @Test fun aFindingSixDaysOldIsNow() {
        assertEquals(Urgency.NOW to "Later it needs a new angle: this won't be news.", of(newsAt = now - 6 * DAY_MS))
    }

    @Test fun aFindingEightDaysOldWithNoNumberIsAnyTime() {
        assertEquals(Urgency.ANY_TIME to null, of(newsAt = now - 8 * DAY_MS))
    }

    // A2.3 · "a deadline 20 days off gives SOON with the date in the line"
    @Test fun aDeadlineTwentyDaysOffIsSoonWithTheDate() {
        assertEquals(Urgency.SOON to "After 24 January it needs a new angle.", of(dates = listOf(inDays(20))))
    }

    @Test fun theDateLineIsWrittenWithoutAYearWhenItIsThisYear() {
        assertEquals(Urgency.NOW to "After 6 January it needs a new angle.", of(dates = listOf(LocalDate.of(2027, 1, 6))))
        assertEquals(Urgency.SOON to "After 3 February it needs a new angle.", of(dates = listOf(inDays(30))))
    }

    @Test fun theYearIsWrittenWhenTheDateIsInAnotherYear() {
        val lateDecember = TestClock("2026-12-20T07:30")
        val day = lateDecember.today()
        assertEquals(
            Urgency.SOON to "After 10 January 2027 it needs a new angle.",
            Urgent.of("", listOf(LocalDate.of(2027, 1, 10)), null, false, lateDecember.now(), day),
        )
    }

    // A2.3 · "within 7 days" includes today and day 7, not day 8
    @Test fun todayAndDaySevenAreNowAndDayEightIsNotNow() {
        assertEquals(Urgency.NOW, of(dates = listOf(today)).first)
        assertEquals(Urgency.NOW, of(dates = listOf(inDays(7))).first)
        assertEquals(Urgency.SOON, of(dates = listOf(inDays(8))).first)
    }

    // A2.3 · "within 30 days" includes day 30 and not day 31
    @Test fun dayThirtyIsSoonAndDayThirtyOneIsAnyTime() {
        assertEquals(Urgency.SOON, of(dates = listOf(inDays(30))).first)
        assertEquals(Urgency.ANY_TIME to null, of(dates = listOf(inDays(31))))
    }

    @Test fun aDatePastIsIgnoredAndAnUpcomingOneIsUsed() {
        assertEquals(Urgency.ANY_TIME to null, of(dates = listOf(inDays(-1))))
        assertEquals(Urgency.NOW, of(dates = listOf(inDays(-30), inDays(3))).first)
    }

    @Test fun theEarliestUpcomingDateIsTheOneWritten() {
        assertEquals("After 24 January it needs a new angle.", of(dates = listOf(inDays(25), inDays(20))).second)
    }

    // A2.3 · "under 7 days ago" is now - newsAt < 7 * DAY_MS
    @Test fun newsSixDaysOldAndSevenDaysOldDiffer() {
        assertEquals(Urgency.NOW, of(newsAt = now - 7 * DAY_MS + 1).first)
        assertEquals(Urgency.ANY_TIME, of(newsAt = now - 7 * DAY_MS).first)
    }

    @Test fun newsWithinSevenDaysOutranksADateWithinThirty() {
        assertEquals(Urgency.NOW, of(dates = listOf(inDays(20)), newsAt = now - DAY_MS).first)
    }

    @Test fun seasonWordsGiveSoonWithTheWordWritten() {
        assertEquals(Urgency.SOON to "It will work again next time Diwali comes round.", of(text = "Ideas for diwali sales"))
        assertEquals(Urgency.SOON to "It will work again next time monsoon comes round.", of(text = "The MONSOON in Kolkata"))
        assertEquals(Urgency.SOON to "It will work again next time new year comes round.", of(text = "New  Year  plans"))
        assertEquals(Urgency.SOON to "It will work again next time exam season comes round.", of(text = "exam season tips"))
        assertEquals(Urgency.SOON to "It will work again next time budget comes round.", of(text = "Budget day"))
    }

    @Test fun seasonWordsAreWholeWords() {
        assertEquals(Urgency.ANY_TIME to null, of(text = "Summery plans and wintered ideas"))
        assertEquals(Urgency.ANY_TIME to null, of(text = "budgeting for a trip"))
    }

    @Test fun aNumberFromAFindingIsSoon() {
        assertEquals(Urgency.SOON to "The figure will be old: check it again.", of(number = true))
    }

    @Test fun theRulesCountInOrder() {
        assertEquals(Urgency.NOW, of(dates = listOf(inDays(2)), newsAt = now - DAY_MS, text = "summer", number = true).first)
        assertEquals(Urgency.NOW, of(newsAt = now - DAY_MS, dates = listOf(inDays(12)), text = "summer", number = true).first)
        assertEquals(Urgency.SOON, of(dates = listOf(inDays(12)), text = "summer", number = true).first)
        assertEquals(Urgency.SOON, of(text = "summer", number = true).first)
    }

    @Test fun nothingFoundIsAnyTimeWithNoLine() {
        assertEquals(Urgency.ANY_TIME to null, of(text = "a plain idea", dates = emptyList(), newsAt = null, number = false))
    }

    /** Noon on the day, in the clock's zone; the clock's own `at` is a field, so it is not used here. */
    private fun noon(day: LocalDate): Long = day.atTime(12, 0).atZone(clock.zone()).toInstant().toEpochMilli()

    // A1.3 · "a draft from the same source is refused for good; one on the same subject is refused on day 89 and allowed on day 91"
    private fun idea(id: String, state: PostIdeaState, subject: String, day: LocalDate = today, decided: Boolean = true) = PostIdea(
        id = id, point = "p", whyNow = "w", subject = subject, state = state, createdAt = noon(day),
        decidedAt = if (decided) noon(day) else null,
    )

    private fun draft(subject: String, vararg sources: String, type: String = "decision") = Draft(
        type = type, point = "point", whyNow = "why", missing = null, basedOn = sources.map { Kind.NOTE to it }, fields = listOf("Photos"), subject = subject,
    )

    @Test fun aSourceOfAUsedIdeaIsRefusedForGood() {
        val used = Past(idea("old", PostIdeaState.USED, "matte paper", today.minusDays(400)), listOf("n1", "n2"))
        assertFalse(ok(draft("wedding album", "n2"), listOf(used), today, 90, clock.zone()))
    }

    @Test fun aSourceOfATurnedDownIdeaIsRefused() {
        val turned = Past(idea("old", PostIdeaState.TURNED_DOWN, "cheap ink", today.minusDays(400)), listOf("n9"))
        assertFalse(ok(draft("wedding album", "n9"), listOf(turned), today, 90, clock.zone()))
    }

    @Test fun aSameSubjectIsRefusedOnDayEightyNineAndAllowedOnDayNinetyOne() {
        val used = Past(idea("u", PostIdeaState.USED, "matte paper photo book", today.minusDays(89)), listOf("x"))
        val subject = "photo book glossy"
        assertFalse(ok(draft(subject, "n5"), listOf(used), today, 90, clock.zone()))
        val usedOld = Past(idea("u", PostIdeaState.USED, "matte paper photo book", today.minusDays(91)), listOf("x"))
        assertTrue(ok(draft(subject, "n5"), listOf(usedOld), today, 90, clock.zone()))
    }

    @Test fun aSubjectStillRefusedOnDayNinetyItself() {
        val used = Past(idea("u", PostIdeaState.USED, "matte paper photo book", today.minusDays(90)), listOf("x"))
        assertFalse(ok(draft("photo book glossy", "n5"), listOf(used), today, 90, clock.zone()))
    }

    @Test fun aSubjectSharingLessThanHalfTheWordsIsAllowed() {
        val used = Past(idea("u", PostIdeaState.USED, "matte paper photo book", today.minusDays(3)), listOf("x"))
        assertTrue(ok(draft("photo cover design", "n5"), listOf(used), today, 90, clock.zone()))
        assertFalse(ok(draft("photo book glossy", "n5"), listOf(used), today, 90, clock.zone()))
    }

    @Test fun theUsedDayIsTheDecidedDayWhenThereIsOne() {
        val undecided = Past(idea("u", PostIdeaState.USED, "matte paper photo book", today.minusDays(200), decided = false), listOf("x"))
        assertTrue(ok(draft("photo book glossy", "n5"), listOf(undecided), today, 90, clock.zone()))
        val decidedRecently = PostIdea(
            id = "u", point = "p", whyNow = "w", subject = "matte paper photo book", state = PostIdeaState.USED,
            createdAt = noon(today.minusDays(200)), decidedAt = noon(today.minusDays(10)),
        )
        assertFalse(ok(draft("photo book glossy", "n5"), listOf(Past(decidedRecently, listOf("x"))), today, 90, clock.zone()))
    }

    @Test fun aFadedOrNewIdeaWithTheSameSourcesIsRefusedWhenOpen() {
        val open = Past(idea("o", PostIdeaState.NEW, "anything"), listOf("n1", "n2"))
        assertFalse(ok(draft("wedding album", "n1", "n2"), listOf(open), today, 90, clock.zone()))
        val kept = Past(idea("k", PostIdeaState.KEPT, "anything"), listOf("n1", "n2"))
        assertFalse(ok(draft("wedding album", "n2", "n1"), listOf(kept), today, 90, clock.zone()))
        val faded = Past(idea("f", PostIdeaState.FADED, "anything"), listOf("n1", "n2"))
        assertTrue(ok(draft("wedding album", "n1", "n2"), listOf(faded), today, 90, clock.zone()))
    }

    @Test fun anIdeaWithTheSameIdIsRefused() {
        val d = draft("wedding album", "n1")
        val same = Past(idea(d.id, PostIdeaState.FADED, "other"), listOf("zz"))
        assertFalse(ok(d, listOf(same), today, 90, clock.zone()))
    }

    @Test fun aDraftIdIsItsTypeAndItsSortedSources() {
        val a = draft("s", "b", "a", type = "solved")
        val b = draft("s", "a", "b", type = "solved")
        assertTrue(a.id.startsWith("post:solved:"))
        assertEquals(a.id, b.id)
    }

    @Test fun aDraftWithNothingBeforeIsAllowed() {
        assertTrue(ok(draft("wedding album", "n1"), emptyList(), today, 90, clock.zone()))
    }
}
