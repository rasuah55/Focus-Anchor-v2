package dev.oneapp.app.ui.opps

import android.content.Intent
import android.provider.CalendarContract
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.digest.DigestEvent
import dev.oneapp.app.ui.digest.DigestModel
import dev.oneapp.app.ui.digest.DigestRow
import dev.oneapp.app.ui.digest.DigestState
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.app.ui.parts.calendarIntent
import dev.oneapp.app.ui.today.TodayModel
import dev.oneapp.app.ui.topic.TopicModel
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** An opportunity is the same card everywhere, and goes to its end: the real queries, the real actions. 4 January 2027, India. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OppEverywhereTest {
    private val clock = TestClock()
    private val graph = testGraph(clock)
    private val today = "2027-01-04"

    @Before fun main() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun offer(id: String, row: Opportunity, title: String = "Data writing fellowship", topic: String? = null) = runBlocking {
        graph.store.quiet {
            put(Tables.finding, Finding(id = id, kind = FindingKind.OPPORTUNITY, title = title, what = "Writing about data.", topicId = topic,
                url = "https://example.org/$id", foundAt = clock.now(), deadline = row.deadline))
            put(Tables.opportunity, row)
        }
    }

    private fun seeded() {
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) { did = "Put";
                put(Tables.topic, Topic(id = "t1", kind = TopicKind.OPPORTUNITY, title = "Writing", sentence = "Writing grants", state = TopicState.ACTIVE, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
                put(Tables.digest, Digest(id = today, kind = DigestKind.DAILY, day = today, builtAt = clock.now() - 60_000, standing = "",
                    parts = listOf(DigestPart("top", "Most important", listOf(DigestEntry(Kind.FINDING, "f1", Form.FULL, "A fellowship")), folded = false))))
            }
        }
        offer("f1", Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-02-01",
            conditions = listOf(Condition("A degree", Verdict.MET, "You have one."))), topic = "t1")
    }

    private fun <T> kotlinx.coroutines.flow.StateFlow<T>.until(ready: (T) -> Boolean): T = runBlocking { withTimeout(30_000) { first(ready) } }

    private fun DigestState.card() = sections.flatMap { it.rows }.filterIsInstance<DigestRow.Finding>().firstOrNull()?.view?.opp

    @Test fun theSameCardInTheDigestOnItsTopicAndOnTodayAndATapChangesItEverywhere() {
        seeded()
        val digest = DigestModel(graph, today)
        val topic = TopicModel(graph, "t1")
        val now = TodayModel(graph)
        fun inDigest(state: OppState) = digest.state.until { it.card()?.state == state }.card()!!
        fun onTopic(state: OppState) = topic.state.until { it.cards.firstOrNull()?.view?.opp?.state == state }.cards.first().view.opp!!
        fun onToday(state: OppState) = now.state.until { it.cards["f1"]?.opp?.state == state }.cards.getValue("f1").opp!!

        listOf(inDigest(OppState.NEW), onTopic(OppState.NEW), onToday(OppState.NEW)).forEach { assertEquals("You qualify", it.muted) }

        digest.on(DigestEvent.Card("f1", FindingEvent.Opp(OppEvent.Set("f1", OppState.INTERESTED))))

        listOf(inDigest(OppState.INTERESTED), onTopic(OppState.INTERESTED), onToday(OppState.INTERESTED))
            .forEach { assertEquals("You qualify · Interested", it.muted) }
    }

    @Test fun dontShowThisAgainThereIsNotForMeAndItLeavesTheDigest() {
        seeded()
        val digest = DigestModel(graph, today)
        digest.state.until { it.card() != null }
        digest.on(DigestEvent.Card("f1", FindingEvent.DontShowAgain))
        digest.state.until { it.card() == null }
        val model = OpportunitiesModel(graph)
        assertEquals(listOf("f1"), model.state.until { it.declined.isNotEmpty() }.declined.map { it.id })
    }

    @Test fun whatImOnSaysThatApplicationsClosedAndOffersDone() {
        offer("f1", Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2026-12-25", state = OppState.IN_PROGRESS))
        val item = runBlocking { oppCard(graph, "f1")!! }
        assertEquals("Applications closed on 25 December 2026.", item.line)
        assertNull(item.urgent)
    }

    @Test fun aClosedOneIWasInterestedInCanStillBeDone() {
        offer("f1", Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-02-01"))
        offer("f2", Opportunity(id = "f2", oppKind = OppKind.FUNDING, deadline = "2027-02-01"), title = "Other")
        runBlocking {
            graph.runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
            graph.runner.run(Action.SetOpportunity("f1", OppState.CLOSED))
            graph.runner.run(Action.SetOpportunity("f2", OppState.CLOSED))
            assertTrue(oppCard(graph, "f1")!!.wasOn)
            assertEquals(false, oppCard(graph, "f2")!!.wasOn)
        }
    }

    @Test fun anOnlineEventAt14UtcSays1930YourTime() {
        offer("e1", Opportunity(id = "e1", oppKind = OppKind.EVENT, remote = true, startsOn = "2027-03-12", startsAt = "19:30", where = "Online"), "Jam")
        offer("e2", Opportunity(id = "e2", oppKind = OppKind.EVENT, startsOn = "2027-03-12", startsAt = "18:30", where = "Mumbai"), "Meetup")
        runBlocking {
            assertEquals("12 March, 19:30 your time, Online", oppCard(graph, "e1")!!.facts.first())
            assertEquals("12 March, 18:30, Mumbai", oppCard(graph, "e2")!!.facts.first())
        }
    }

    @Test fun theCalendarGetsApplyForAllDayOnTheDeadlineAndAnEventItsStartAndPlace() {
        offer("f1", Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-02-01"))
        offer("e1", Opportunity(id = "e1", oppKind = OppKind.EVENT, startsOn = "2027-03-12", startsAt = "18:30", where = "Mumbai"), "Meetup")
        offer("g1", Opportunity(id = "g1", oppKind = OppKind.GAP), "A gap")
        val grant = calendarIntent(runBlocking { oppCard(graph, "f1")!!.calendar })
        assertEquals(Intent.ACTION_INSERT, grant.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, grant.data)
        assertEquals("Apply for Data writing fellowship", grant.getStringExtra(CalendarContract.Events.TITLE))
        assertTrue(grant.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
        assertEquals(LocalDate.parse("2027-02-01").atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            grant.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals("https://example.org/f1", grant.getStringExtra(CalendarContract.Events.DESCRIPTION))

        val event = calendarIntent(runBlocking { oppCard(graph, "e1")!!.calendar })
        assertEquals("Meetup", event.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(false, event.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true))
        assertEquals(LocalDate.parse("2027-03-12").atTime(18, 30).atZone(clock.zone()).toInstant().toEpochMilli(),
            event.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals("Mumbai", event.getStringExtra(CalendarContract.Events.EVENT_LOCATION))
        assertNull(runBlocking { oppCard(graph, "g1")!!.calendar })
    }

    @Test fun aSensitiveOneAsksFirst() {
        runBlocking { graph.store.write(By.ME, Action.CheckNow()) { did = "Put"; put(Tables.topic, Topic(id = "t1", kind = TopicKind.OPPORTUNITY, title = "Health", sentence = "Health", sensitive = true, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now())) } }
        offer("f1", Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-02-01"), topic = "t1")
        assertTrue(assertNotNull(runBlocking { oppCard(graph, "f1")!!.calendar }).sensitive)
    }

    @Test fun theProfileLineAsksForCityAndSkillsOnlyWhileBothAreEmpty() {
        val model = OpportunitiesModel(graph)
        assertTrue(model.state.until { !it.loading }.profileEmpty)
        runBlocking { graph.runner.run(Action.SetProfile("city", "City", "Mumbai")) }
        model.state.until { !it.profileEmpty }
    }
}
