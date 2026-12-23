package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.model.TopicState
import dev.oneapp.core.model.PlanQuery
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TopicRulesTest {
    private fun topic(
        kind: TopicKind = TopicKind.INTEREST, title: String = "Phones", sentence: String = title, createdAt: Long = 0,
        state: TopicState = TopicState.ACTIVE, plan: TopicPlan = TopicPlan(), lastFoundAt: Long? = null,
    ) = Topic(
        id = title, kind = kind, title = title, sentence = sentence, plan = plan, state = state, stateSince = createdAt,
        createdAt = createdAt, updatedAt = createdAt, lastFoundAt = lastFoundAt,
    )

    // I6.2, 1: six empty looks over 46 days, at home: paused. With 20 of those days away (26 left): not.
    @Test fun sixEmptyLooksOverFortySixDaysPauseATopic() {
        val now = 400 * DAY_MS
        val old = topic(createdAt = now - 100 * DAY_MS)
        assertEquals("Paused: nothing new for six weeks", TopicRules.pause(old, PauseFacts(6, 46, 0, 0, 0), now))
        assertNull(TopicRules.pause(old, PauseFacts(6, 26, 0, 0, 0), now))
    }

    @Test fun aTopicYoungerThanSixtyDaysIsNeverPausedAndOnlyInterestsArePaused() {
        val now = 400 * DAY_MS
        assertNull(TopicRules.pause(topic(createdAt = now - 30 * DAY_MS), PauseFacts(6, 46, 0, 0, 0), now))
        for (kind in listOf(TopicKind.AREA, TopicKind.QUESTION, TopicKind.PROJECT_WATCH, TopicKind.OPPORTUNITY)) {
            assertNull(TopicRules.pause(topic(kind = kind, createdAt = now - 100 * DAY_MS), PauseFacts(6, 46, 0, 0, 0), now))
        }
    }

    @Test fun twoMonthsWithoutOpeningPausesWithItsWords() {
        val now = 400 * DAY_MS
        val facts = PauseFacts(emptyLooks = 0, quietDays = 0, idleDays = 60, digestsOpened = 20, shown = 10)
        assertEquals("Paused: you haven't opened anything on this in two months", TopicRules.pause(topic(createdAt = 0), facts, now))
    }

    // I3.1, 2: a decision on 2027-01-27 is due the evening before, then the morning after.
    @Test fun aDecisionDayIsDueTheEveningBeforeAndTheMorningAfter() {
        val clock = TestClock("2027-01-20T09:00")
        fun at(local: String): Long = LocalDateTime.parse(local).atZone(clock.zone()).toInstant().toEpochMilli()
        val later = at("2027-02-10T10:00")
        assertEquals(at("2027-01-26T18:00"), TopicRules.due(later, listOf("2027-01-27"), clock))
        clock.set("2027-01-26T18:00")
        assertEquals(at("2027-01-28T07:00"), TopicRules.due(later, listOf("2027-01-27"), clock))
    }

    @Test fun theEarlierOfTheDecisionTimeAndTheNextCheckIsDue() {
        val clock = TestClock("2027-01-20T09:00")
        val soon = LocalDateTime.parse("2027-01-21T09:00").atZone(clock.zone()).toInstant().toEpochMilli()
        assertEquals(soon, TopicRules.due(soon, listOf("2027-01-27"), clock))
        assertEquals(soon, TopicRules.due(soon, emptyList(), clock))
    }

    @Test fun aTopicEndsTheDayAfterItsUntilDate() {
        val clock = TestClock("2027-03-02T07:00")
        val plan = TopicPlan(untilDate = "2027-03-01")
        assertFalse(TopicRules.ends(topic(plan = plan), LocalDate.of(2027, 3, 1), clock))
        assertTrue(TopicRules.ends(topic(plan = plan), LocalDate.of(2027, 3, 2), clock))
    }

    @Test fun waitingForAnEventItEndsAfterTwentyOneQuietDaysAndOtherwiseNever() {
        val now = LocalDateTime.parse("2027-03-10T07:00").atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()
        val clock = TestClock("2027-03-10T07:00")
        val lastFound = now - 21 * DAY_MS
        val budget = TopicPlan(untilEvent = "the budget is passed")
        assertTrue(TopicRules.ends(topic(plan = budget, lastFoundAt = lastFound), LocalDate.of(2027, 3, 10), clock))
        assertFalse(TopicRules.ends(topic(plan = budget, lastFoundAt = now - 20 * DAY_MS), LocalDate.of(2027, 3, 10), clock))
        assertFalse(TopicRules.ends(topic(lastFoundAt = now - 90 * DAY_MS), LocalDate.of(2027, 3, 10), clock))
    }

    @Test fun anOpportunityIsNeverEnded() {
        val clock = TestClock("2027-03-10T07:00")
        assertFalse(TopicRules.ends(topic(kind = TopicKind.OPPORTUNITY, plan = TopicPlan(untilDate = "2027-01-01")), LocalDate.of(2027, 3, 10), clock))
    }

    @Test fun theShareOpenedNeedsFiveShownAndNotBeingAway() {
        assertNull(TopicRules.openedShare(shown = 4, opened = 4, away = false))
        assertNull(TopicRules.openedShare(shown = 10, opened = 5, away = true))
        assertEquals(0.5, TopicRules.openedShare(shown = 10, opened = 5, away = false))
    }

    // I1.1, 2: "Photo book", purpose "sort and print family photos": queries hold "photos", never "Photo book".
    @Test fun aProjectsSearchesHoldItsWordsNotItsTitle() {
        val plan = ProjectWatch.plan("Photo book", emptyList(), listOf("sort and print family photos"))
        val words = plan.queries.flatMap { it.text.split(' ') }
        assertTrue("photos" in words)
        assertFalse(plan.queries.any { it.text.contains("photo book") })
        assertEquals(7.0, plan.everyDays)
    }

    @Test fun aTitleWordOrNameNeverBecomesASearch() {
        val texts = listOf("sort and print family photos", "Photo book helper for book lovers", "Anna Rao sorts photos fast")
        val words = ProjectWatch.plan("Photo book", listOf("Anna Rao"), texts).queries.flatMap { it.text.split(' ') }
        assertFalse(words.any { it == "photo" || it == "book" || it == "anna" || it == "rao" })
        assertTrue("photos" in words)
    }

    // I5.1, 1: a phrase in 5 things: one suggestion; in 4: none.
    @Test fun aPhraseInFiveThingsIsSuggestedAndInFourIsNot() {
        val five = listOf(
            "Solar pumps for farms", "Notes on solar pumps", "Solar pumps cut costs", "Pumps are solar-powered: solar pumps", "Read about solar pumps today",
        )
        assertEquals(Found("solar pumps", 5), Suggest.of(five, emptyList(), emptyList()))
        assertNull(Suggest.of(five.take(4), emptyList(), emptyList()))
    }

    // I5.1, 2: matching a STOPPED topic: none. An asked phrase: none.
    @Test fun aStoppedTopicOrAnAskedPhraseIsNotSuggestedAgain() {
        val five = listOf(
            "Solar pumps for farms", "Notes on solar pumps", "Solar pumps cut costs", "Pumps are solar-powered: solar pumps", "Read about solar pumps today",
        )
        val stopped = topic(title = "Solar pumps", state = TopicState.STOPPED)
        assertNull(Suggest.of(five, listOf(stopped), emptyList()))
        assertNull(Suggest.of(five, emptyList(), listOf("solar pumps")))
    }

    // Every run of words in it has a stop word ("of", "in", "the") or a number: nothing to suggest.
    @Test fun aPhraseWithAStopWordOrNumberIsNeverSuggested() {
        assertNull(Suggest.of(List(5) { "Price of 3 pumps in the market" }, emptyList(), emptyList()))
    }
}
