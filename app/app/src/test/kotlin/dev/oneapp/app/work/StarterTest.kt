package dev.oneapp.app.work

import android.app.Notification
import android.app.Service
import android.content.Intent
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StarterTest {
    private val app: OneApp = ApplicationProvider.getApplicationContext()
    private val clock = TestClock("2027-01-05T15:00")
    private var online = true
    private lateinit var base: AppGraph
    private lateinit var graph: AppGraph

    @Before fun open() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        base = testGraph(clock)
        graph = object : AppGraph(base.context, clock, base.db, base.net) { override val connected: () -> Boolean = { online } }
        while (shadowOf(app).nextStartedService != null) Unit
    }

    @After fun close() = graph.db.close()

    private fun queued(work: Work, id: String?): List<WorkInfo> =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(Starter.name(work, id)).get()

    private fun started(): Intent? = shadowOf(app).nextStartedService

    private suspend fun topic(id: String, kind: TopicKind = TopicKind.INTEREST) = graph.store.write(By.ME, Action.CheckNow(id)) {
        did = "Started"
        put(Tables.topic, Topic(
            id = id, kind = kind, title = "Gold", sentence = "What moves gold?", plan = TopicPlan(), state = TopicState.ACTIVE,
            stateBy = By.ME, stateSince = clock.now(), nextCheckAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now(),
        ))
    }

    private suspend fun <T : KeptRow> all(table: Table<T>, sql: String): List<T> = graph.db.daoOf(table).many(RoomRawQuery(sql))

    @Test fun checkTwiceQueuesOnceAndRunningHasTheId(): Unit = runBlocking {
        graph.researchStarter.check("gold")
        graph.researchStarter.check("gold")
        val work = queued(Work.CHECK, "gold").single()
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertEquals(setOf("gold"), graph.researchStarter.running().first())
    }

    @Test fun rewritesAndOneOffLooksWaitForANetwork(): Unit = runBlocking {
        graph.researchStarter.once("question", dig = false)
        graph.researchStarter.redo("card")
        graph.researchStarter.check(null)
        for ((work, id) in listOf(Work.ONCE to "question", Work.REDO to "card", Work.CHECK to null)) {
            assertEquals(NetworkType.CONNECTED, queued(work, id).single().constraints.requiredNetworkType)
        }
        assertEquals(setOf("question", "card"), graph.researchStarter.running().first())
        assertNull(started())
    }

    @Test fun aDigStartsItsServiceWithANetwork(): Unit = runBlocking {
        graph.researchStarter.once("question", dig = true)
        assertEquals(DigService::class.java.name, assertNotNull(started()).component?.className)
        assertEquals(setOf("question"), graph.researchStarter.running().first())
        assertEquals(0, queued(Work.DIG, "question").size)
    }

    @Test fun aDigWithoutANetworkWaitsForOne(): Unit = runBlocking {
        online = false
        graph.researchStarter.dig(Kind.TOPIC, "gold")
        graph.researchStarter.dig(Kind.TOPIC, "gold")
        assertNull(started())
        assertEquals(NetworkType.CONNECTED, queued(Work.DIG, "gold").single().constraints.requiredNetworkType)
        assertEquals(setOf("gold"), graph.researchStarter.running().first())
    }

    @Test fun theDigsNoticeIsSilentAndSaysDigging() {
        val service = Robolectric.buildService(DigService::class.java).create().get()
        val result = service.onStartCommand(DigService.intent(app, Kind.TOPIC, "gone"), 0, 1)
        assertEquals(Service.START_REDELIVER_INTENT, result)
        val shown = shadowOf(service).lastForegroundNotification
        assertEquals("Digging", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(NightService.CHANNEL, shown.channelId)
    }

    @Test fun aCheckLooksAtTheTopicAndBuildsTheFirstDigestOnly(): Unit = runBlocking {
        topic("gold")
        checkNow(graph, "gold")
        assertEquals(1, all(Tables.topic, "SELECT * FROM topic WHERE id = 'gold'").size)
        assertEquals(1, graph.db.appQueries().runs(RunKind.ONCE, "2027-01-05").count { it.topicId == "gold" })
        assertEquals(listOf("2027-01-05"), all(Tables.digest, "SELECT * FROM digest").map { it.day })
        clock.forward(days = 1)
        checkNow(graph, null)
        assertEquals(1, all(Tables.digest, "SELECT * FROM digest").size)
    }

    @Test fun aOneOffQuestionIsAnsweredFromWhatWasKeptAndEnds(): Unit = runBlocking {
        topic("q", TopicKind.QUESTION)
        graph.store.quiet {
            put(Tables.finding, Finding(id = "f", kind = FindingKind.NEWS, title = "Gold rose", what = "Gold rose 2%.", topicId = "q",
                foundAt = clock.now(), importance = 0.5))
        }
        lookOnce(graph, "q", last = false)
        lookOnce(graph, "q", last = false)
        val answer = all(Tables.finding, "SELECT * FROM finding WHERE kind = 'ANSWER'").single()
        assertEquals("What moves gold?", answer.title)
        assertEquals(TopicState.ENDED, graph.store.get(Tables.topic, "q")?.state)
    }

    @Test fun aQuestionWithNothingFoundEndsToo(): Unit = runBlocking {
        topic("q", TopicKind.QUESTION)
        lookOnce(graph, "q", last = false)
        assertEquals(TopicState.ENDED, graph.store.get(Tables.topic, "q")?.state)
        assertEquals(1, all(Tables.log, "SELECT * FROM log WHERE did = 'Looked up Gold, and found nothing more'").size)
    }

    @Test fun lookNowOnAnAreaLooksAtItsTopicsAndNeverAtASleepingProjectsWatch(): Unit = runBlocking {
        topic("area", TopicKind.AREA)
        topic("child")
        topic("watch", TopicKind.PROJECT_WATCH)
        graph.store.write(By.ME, Action.CheckNow()) {
            did = "Moved"
            get(Tables.topic, "child")?.let { put(Tables.topic, it.copy(parentId = "area")) }
            get(Tables.topic, "watch")?.let { put(Tables.topic, it.copy(parentId = "no such project")) }
        }
        checkNow(graph, "area")
        checkNow(graph, "watch")
        assertEquals(listOf("child"), graph.db.appQueries().runs(RunKind.ONCE, "2027-01-05").map { it.topicId })
    }
}
