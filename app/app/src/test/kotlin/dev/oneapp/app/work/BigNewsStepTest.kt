package dev.oneapp.app.work

import android.app.Notification
import android.app.NotificationManager
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.work.StepContext
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BigNewsStepTest {
    private val clock = TestClock("2027-02-10T12:00")
    private val graph = testGraph(clock)
    private val manager get() = graph.context.getSystemService(NotificationManager::class.java)

    @After fun close() = graph.db.close()

    private suspend fun run() = graph.taskFeeds.single { it.name == "bignews" }.run(StepContext("2027-02-10", clock.now() + 60_000, true, clock))
    private fun shown(): List<Notification> = shadowOf(manager).allNotifications
    private fun titles() = shown().map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }
    private fun texts() = shown().map { it.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() }.toSet()

    private fun ago(days: Double) = clock.now() - (days * 86_400_000).toLong()

    /** A topic with [new] items in the last day, [usual] on each of the 14 days before, and [history] days of it. */
    private suspend fun topic(id: String, new: Int, usual: Int = 0, history: Int = 30, sensitive: Boolean = false) {
        val seen = List(new) { ago(0.5) } + (1..14).filter { it < history }.flatMap { day -> List(usual) { ago(day + 0.5) } } + ago(history + 0.01)
        graph.store.write(By.APP, Action.CheckNow()) {
            did = "Set up"
            put(Tables.topic, Topic(id = id, kind = TopicKind.entries.first(), title = "Topic $id", sentence = id, stateSince = 0, sensitive = sensitive,
                createdAt = 0, updatedAt = 0))
        }
        seen.forEachIndexed { i, at ->
            graph.db.item().add(Item(id = "$id-$i", topicId = id, url = "https://x/$id/$i", canonicalUrl = "https://x/$id/$i", title = "t", seenAt = at))
        }
    }

    private suspend fun finding(id: String, topic: String?, sites: Int, trust: Int = 1, state: FindingState = FindingState.NEW) {
        graph.store.write(By.APP, Action.CheckNow()) {
            did = "Set up"
            put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Line $id", what = "w", topicId = topic, foundAt = ago(0.1),
                confirms = sites, trust = trust, state = state))
        }
    }

    @Test fun threeSitesAndThreeTimesTheUsualDayIsBigAndASecondRunPostsNothing() = runTest {
        topic("a", new = 9, usual = 3)
        finding("f", "a", sites = 3)
        run()
        assertEquals(listOf("Topic a"), titles())
        assertEquals(setOf<String?>("Line f"), texts())

        manager.cancelAll()
        run()
        assertEquals(emptyList(), titles())
    }

    @Test fun underThreeTimesUnderFiveNewOrTooFewSitesIsNotBig() = runTest {
        topic("a", new = 8, usual = 3)
        finding("under-three-times", "a", sites = 3)
        topic("b", new = 4)
        finding("under-five-new", "b", sites = 4)
        topic("c", new = 5, history = 3)
        finding("four-sites", "c", sites = 4)
        run()
        assertEquals(emptyList(), titles())

        finding("five-sites", "c", sites = 5)
        run()
        assertEquals(setOf<String?>("Line five-sites"), texts())
    }

    @Test fun oneSiteThatTouchesAStandingDecisionNeedsTrustFour() = runTest {
        graph.store.write(By.ME, Action.AddProject("Balcony")) {
            did = "Started Balcony"
            put(Tables.project, Project(id = "p", title = "Balcony", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
            put(Tables.decision, Decision(id = "d", projectId = "p", choice = "Drip", decidedAt = 0))
        }
        finding("trusted", null, sites = 1, trust = 4)
        finding("doubtful", null, sites = 1, trust = 3)
        graph.store.write(By.APP, Action.CheckNow()) {
            did = "Set up"
            for (id in listOf("trusted", "doubtful")) {
                put(Tables.link, Link(id = "l-$id", fromKind = Kind.FINDING, fromId = id, toKind = Kind.DECISION, toId = "d", role = LinkRole.CHANGES,
                    createdAt = 0))
            }
        }
        run()
        assertEquals(setOf<String?>("Line trusted"), texts())
    }

    @Test fun threeBigAndTwoADayGiveTwo() = runTest {
        topic("a", new = 5, history = 3)
        listOf("x", "y", "z").forEach { finding(it, "a", sites = 5) }
        run()
        assertEquals(2, shown().size)
        run()
        assertEquals(2, shown().size)
    }

    @Test fun quietHoursOnlyDelayAndWhatIRejectedIsNeverTold() = runTest {
        topic("a", new = 5, history = 3)
        clock.set("2027-02-10T23:00")
        finding("f", "a", sites = 5)
        finding("gone", "a", sites = 6, state = FindingState.DISMISSED)
        run()
        assertEquals(emptyList(), titles())

        clock.set("2027-02-11T08:00")
        run()
        assertEquals(setOf<String?>("Line f"), texts())
    }

    @Test fun aSensitiveTopicIsNotNamed() = runTest {
        topic("a", new = 5, history = 3, sensitive = true)
        finding("f", "a", sites = 5)
        run()
        assertEquals(listOf("Something on a topic you follow"), titles())
        assertEquals(setOf<String?>(null), texts())
    }
}
