package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.FakeNet
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.data.RestStore
import dev.oneapp.data.SearchMemoryStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P2.2: the outside check, against a fake news search. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OutsideRunTest {
    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(status), clock) { })
    private val noKeys = object : Keys { override fun get(name: KeyName): String? = null }
    private val noPaid = object : SearchMeter {
        override suspend fun freeLeftToday(name: String) = 100
        override suspend fun order(): List<String> = listOf("exa")
        override suspend fun mayPay(usd: Double) = true
        override suspend fun used(name: String, usd: Double) = 0.0
        override suspend fun down(name: String, why: String?) {}
    }
    private var online = true
    private val check = OutsideRun(store, SearchDesk(http, noKeys, noPaid, SearchMemoryStore(status), clock), JudgeStep(store), SettingsBook(store),
        status, Sensitivity(store.db), { online })

    @After fun close() = store.db.close()

    private fun feed(vararg titles: String) = """<?xml version="1.0"?><rss version="2.0"><channel><title>News</title>""" +
        titles.mapIndexed { i, t -> "<item><title>$t</title><link>https://news.example/a$i</link><pubDate>Mon, 04 Jan 2027 0$i:00:00 GMT</pubDate></item>" }
            .joinToString("") + "</channel></rss>"

    private fun news(vararg titles: String) {
        net.on("news.google.com", feed(*titles))
        net.on("bing.com", feed())
    }

    private suspend fun project(state: ProjectState = ProjectState.ACTIVE, sensitive: Boolean = false, id: String = "p", leansOn: List<String> = listOf("Printly")) {
        val now = clock.now()
        store.db.daoOf(Tables.project).add(Project(id = id, title = "Balcony garden", state = state, stateSince = now, lastWorkAt = now,
            sensitive = sensitive, createdAt = now, updatedAt = now))
        store.db.daoOf(Tables.decision).add(Decision(id = "d-$id", projectId = id, choice = "Printly", leansOn = leansOn, decidedAt = now))
    }

    private suspend fun findings() = store.db.daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding"))
    private suspend fun changes() = store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE role = 'CHANGES' AND deletedAt IS NULL"))
    private suspend fun lines() = store.db.logQueries().let { store.db.projectQueries().linesAbout("p") }

    @Test fun aPriceRiseCountsAndASponsoredFairDoesNot() = runBlocking {
        project()
        news("Printly raises its price", "Printly sponsors a fair")
        check.opened("p")
        assertEquals(listOf("Printly raises its price"), findings().map { it.title })
        assertEquals("d-p", changes().single().toId)
        val line = lines().single()
        assertEquals("Found 1 change for Balcony garden", line.did)
        assertEquals(Undo.NEVER, line.undo)
    }

    @Test fun reopeningWithinSevenDaysSendsNothing() = runBlocking {
        project()
        news("Printly sponsors a fair")
        check.opened("p")
        val sent = net.asked.size
        assertTrue(sent > 0)
        clock.forward(days = 7)
        check.opened("p")
        assertEquals(sent, net.asked.size)
        clock.forward(minutes = 1)
        check.opened("p")
        assertTrue(net.asked.size > sent)
    }

    @Test fun nothingPaidIsAsked() = runBlocking {
        project()
        news()
        check.opened("p")
        assertTrue(net.asked.all { "google" in it.url.host || "bing" in it.url.host })
    }

    @Test fun aSensitiveProjectSendsNothing() = runBlocking {
        project(sensitive = true, state = ProjectState.ASLEEP)
        check.opened("p")
        check.run(StepContext("2027-01-04", clock.now() + 60_000, true, clock))
        assertEquals(0, net.asked.size)
    }

    @Test fun offlineSendsNothingAndAFailedCheckIsNotCounted() = runBlocking {
        project()
        online = false
        check.opened("p")
        assertEquals(0, net.asked.size)
        online = true
        net.offline = true
        check.opened("p")
        assertNull(status.get("outside:p")?.lastOkAt)
        net.offline = false
        news("Printly raises its price")
        clock.forward(hours = 25)
        check.opened("p")
        assertEquals(1, findings().size)
        assertEquals(clock.now(), status.get("outside:p")?.lastOkAt)
    }

    @Test fun offlineSaysSinceWhenNothingWasChecked() = runBlocking {
        project()
        news()
        check.opened("p")
        val checked = clock.now()
        clock.forward(days = 8)
        assertNull(check.missedSince("p"))
        online = false
        assertEquals(checked, check.missedSince("p"))
    }

    @Test fun twoFindingsAName() = runBlocking {
        project()
        news("Printly raises its price", "Printly launches a new version", "Printly is shutting down")
        check.opened("p")
        assertEquals(2, findings().size)
        assertEquals("Found 2 changes for Balcony garden", lines().single().did)
    }

    @Test fun whatIsLinkedAlreadyIsNotLinkedOrSaidAgain() = runBlocking {
        project()
        news("Printly raises its price")
        check.opened("p")
        clock.forward(days = 8)
        check.opened("p")
        assertEquals(1, findings().size)
        assertEquals(1, changes().size)
        assertEquals(1, lines().size)
    }

    @Test fun theNightChecksSleepingProjectsEveryThirtyDays() = runBlocking {
        project(state = ProjectState.ASLEEP)
        project(id = "q", leansOn = listOf("Blurb"))
        news("Printly sponsors a fair")
        fun night() = StepContext("2027-01-04", clock.now() + 60_000, true, clock)
        check.run(night())
        val sent = net.asked.size
        assertTrue(sent > 0)
        assertNull(status.get("outside:q"), "an awake project is checked when it is opened")
        clock.forward(days = 29)
        check.run(night())
        assertEquals(sent, net.asked.size)
        clock.forward(days = 1)
        check.run(night())
        assertTrue(net.asked.size > sent)
    }
}
