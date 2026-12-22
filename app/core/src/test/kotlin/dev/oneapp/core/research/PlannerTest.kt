package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.model.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlannerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    // R1.1, 1: the night starts 180 minutes before the 08:00 digest.
    @Test fun theNightOfTheDayWhoseStartHasPassed() {
        val ready = LocalTime.of(8, 0)
        assertEquals(LocalDate.parse("2027-01-04"), Planner.night(at("2027-01-05T04:59"), ready, 180, zone))
        assertEquals(LocalDate.parse("2027-01-05"), Planner.night(at("2027-01-05T05:00"), ready, 180, zone))
    }

    // R1.2, 1: a look sends the next two queries of the plan, and wraps round to the start.
    @Test fun aLookTakesTheNextQueriesAndWrapsRound() {
        val queries = (0..4).map { PlanQuery("q$it") }
        fun texts(from: Int) = Planner.turn(queries, from, 2).map { it.text }
        assertEquals(listOf("q0", "q1"), texts(0))
        assertEquals(listOf("q2", "q3"), texts(2))
        assertEquals(listOf("q4", "q0"), texts(4))
    }

    // R1.2, 2: a question is never looked at again by itself; an interest that is due is.
    @Test fun aQuestionIsNotDueButAnInterestIs() {
        val now = at("2027-01-05T07:00")
        val question = topic("q", TopicKind.QUESTION, TopicState.ACTIVE, nextCheckAt = now)
        val interest = topic("i", TopicKind.INTEREST, TopicState.ACTIVE, nextCheckAt = now)
        val due = Planner.due(listOf(question, interest), emptyMap(), until = now + 30 * DAY_MS, idleWatches = emptySet())
        assertEquals(listOf("i"), due.map { it.id })
    }

    @Test fun aTopicIPausedIsLeftAloneAndOneTheAppPausedGetsItsLook() {
        val now = at("2027-01-05T07:00")
        val mine = topic("mine", TopicKind.INTEREST, TopicState.PAUSED, nextCheckAt = now).copy(stateBy = By.ME)
        val quiet = topic("quiet", TopicKind.INTEREST, TopicState.PAUSED, nextCheckAt = now).copy(stateBy = By.APP)
        assertEquals(listOf("quiet"), Planner.due(listOf(mine, quiet), emptyMap(), now, emptySet()).map { it.id })
    }

    // R1.3, 2: hourly failures: still active on day 6, broken on day 8.
    @Test fun hourlyFailuresBreakASourceAfterAWeekWithoutSuccess() {
        val start = at("2027-01-01T00:00")
        var s = Source(id = "s", kind = SourceKind.FEED, title = "Feed", address = "https://a.example/feed", everyMinutes = 60, createdAt = start)
        var day6: SourceState? = null
        for (h in 1..(8 * 24)) {
            s = Planner.sourceAfter(s, ok = false, now = start + h * HOUR_MS)
            if (h == 6 * 24) day6 = s.state
        }
        assertEquals(SourceState.ACTIVE, day6)
        assertEquals(SourceState.BROKEN, s.state)
        val back = Planner.sourceAfter(s, ok = true, now = start + 9 * DAY_MS)
        assertEquals(SourceState.ACTIVE, back.state)
        assertEquals(0, back.fails)
    }

    @Test fun aFailureWaitsLongerEachTimeButNeverMoreThanAWeek() {
        val start = at("2027-01-01T00:00")
        var s = Source(id = "s", kind = SourceKind.FEED, title = "Feed", address = "https://a.example/feed", everyMinutes = 60, createdAt = start)
        s = Planner.sourceAfter(s, ok = false, now = start)
        assertEquals(start + 2 * 60 * 60_000L, s.nextCheckAt)
        repeat(10) { s = Planner.sourceAfter(s, ok = false, now = start) }
        assertEquals(start + 60 * 32 * 60_000L, s.nextCheckAt)
        var long = Source(id = "t", kind = SourceKind.FEED, title = "Feed", address = "https://b.example/feed", everyMinutes = 360, createdAt = start)
        repeat(6) { long = Planner.sourceAfter(long, ok = false, now = start) }
        assertEquals(start + 7 * DAY_MS, long.nextCheckAt)
    }

    private fun topic(id: String, kind: TopicKind, state: TopicState, nextCheckAt: Long) = Topic(
        id = id, kind = kind, title = id, sentence = id, state = state, stateSince = 0, nextCheckAt = nextCheckAt, everyDays = 2.0, createdAt = 0, updatedAt = 0)
}
