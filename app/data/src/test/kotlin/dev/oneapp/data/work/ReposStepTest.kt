package dev.oneapp.data.work

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.FakeNet
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.RestStore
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
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** N2.2: what changed last in the repositories tied to my projects, against a pretended GitHub. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReposStepTest {
    private val clock = TestClock("2026-12-29T10:00")
    private val store: Store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(status), clock) { })
    private var key: String? = null
    private val keys = object : Keys { override fun get(name: KeyName): String? = key.takeIf { name == KeyName.GITHUB_READ } }
    private val step = ReposStep(store, status, http, keys, Sensitivity(store.db))

    @After fun close() = store.db.close()

    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    private suspend fun project(
        id: String = "p", repo: String? = "https://github.com/me/tool", lastWork: String = "2026-12-01T10:00:00Z",
        state: ProjectState = ProjectState.ACTIVE, sensitive: Boolean = false,
    ) = store.db.daoOf(Tables.project).add(Project(id = id, title = "Tool $id", state = state, stateSince = at(lastWork), lastWorkAt = at(lastWork),
        repoUrl = repo, sensitive = sensitive, createdAt = 0, updatedAt = 0))

    private fun commit(message: String = "Fix export\\n\\nA longer story", date: String = "2026-12-25T12:00:00Z", code: Int = 200) {
        net.on("/commits", """[{"commit":{"message":"$message","committer":{"date":"$date"}}}]""", code)
    }

    private fun release(tag: String = "v2.0", code: Int = 200) {
        net.on("/releases/latest", """{"tag_name":"$tag","published_at":"2026-07-10T09:00:00Z"}""", code)
    }

    private suspend fun run(online: Boolean = true) = step.run(StepContext("2026-12-29", clock.now() + HOUR_MS, online, clock))
    private suspend fun lines(id: String = "p") = ReposStep.lines(status, store.get(Tables.project, id)!!, clock.now(), clock.zone())
    private suspend fun lastWork(id: String = "p") = store.get(Tables.project, id)!!.lastWorkAt
    private fun asked() = net.asked.map { it.url.encodedPath }

    private val unread = "Couldn't read the repository. A private one needs the reading key."

    @Test fun readsBothWithGetOnlyAndTheKeyOnlyInTheHeader() = runBlocking {
        project()
        commit()
        release()
        key = "github_pat_secret"
        run()
        assertEquals(listOf("GET", "GET"), net.asked.map { it.method })
        assertEquals(listOf("/repos/me/tool/commits", "/repos/me/tool/releases/latest"), asked())
        assertEquals("1", net.asked[0].url.queryParameter("per_page"))
        assertTrue(net.asked.all { it.header("Authorization") == "Bearer github_pat_secret" && "secret" !in it.url.toString() })
        assertEquals(listOf("Last change in the repository: Fix export, on Friday", "Last release: v2.0, in July"), lines())
        for (id in listOf("repo:p", "release:p")) assertFalse("secret" in status.get(id).toString())
        assertEquals(at("2026-12-25T12:00:00Z"), status.get("repo:p")!!.at)
        assertEquals(clock.now(), status.get("repo:p")!!.lastOkAt)
    }

    @Test fun aNewerCommitMovesLastWorkAndAnOlderOneDoesNot() = runBlocking {
        project("p", lastWork = "2026-12-01T10:00:00Z")
        project("q", repo = "github.com/me/other", lastWork = "2026-12-28T10:00:00Z")
        commit()
        run()
        assertEquals(at("2026-12-25T12:00:00Z"), lastWork("p"))
        assertEquals(at("2026-12-28T10:00:00Z"), lastWork("q"))
    }

    @Test fun a404KeepsTheEarlierReadingAndSaysSo() = runBlocking {
        project()
        commit()
        release()
        run()
        clock.forward(days = 1)
        commit(code = 404)
        release(code = 404)
        net.asked.clear()
        run()
        assertEquals(listOf("/repos/me/tool/commits"), asked())
        assertEquals(listOf("Last change in the repository: Fix export, on Friday", "Last release: v2.0, in July", unread), lines())
    }

    @Test fun neverReadShowsOnlyTheSentence() = runBlocking {
        project()
        commit(code = 404)
        run()
        assertEquals(listOf(unread), lines())
    }

    @Test fun anEmptyRepositoryAndOneWithoutAReleaseSayNothing() = runBlocking {
        project()
        commit(code = 409)
        release(code = 404)
        run()
        assertEquals(emptyList(), lines())
        assertTrue(status.get("repo:p")!!.ok && status.get("release:p")!!.ok)
    }

    @Test fun offlineKeepsTheLastReadingAndSaysNothingMore() = runBlocking {
        project()
        commit()
        release()
        run()
        clock.forward(days = 1)
        net.offline = true
        run()
        assertEquals(2, lines().size)
        net.asked.clear()
        run(online = false)
        assertEquals(emptyList(), asked())
    }

    @Test fun onceADayAndAtOnceForAnotherRepository() = runBlocking {
        project()
        commit()
        release()
        run()
        clock.forward(hours = 23)
        net.asked.clear()
        run()
        assertEquals(emptyList(), asked())
        clock.forward(hours = 1)
        run()
        assertEquals(2, asked().size)
        store.db.daoOf(Tables.project).change(store.get(Tables.project, "p")!!.copy(repoUrl = "github.com/me/new"))
        assertEquals(emptyList(), lines())
        net.asked.clear()
        run()
        assertEquals("/repos/me/new/commits", asked().first())
    }

    @Test fun onlyActiveProjectsThatAreNotSensitive() = runBlocking {
        project("a", repo = "github.com/me/asleep", state = ProjectState.ASLEEP)
        project("s", repo = "github.com/me/secret", sensitive = true)
        project("n", repo = null)
        project("g", repo = "https://gitlab.com/me/tool")
        run()
        assertEquals(emptyList(), asked())
    }

    @Test fun twentyARunWithoutTheKeyTheOldestCheckFirst() = runBlocking {
        for (i in 10..30) project("p$i", repo = "github.com/me/r$i")
        commit()
        release()
        run()
        assertEquals(40, asked().size)
        assertFalse("/repos/me/r30/commits" in asked())
        clock.forward(days = 1)
        net.asked.clear()
        run()
        assertEquals("/repos/me/r30/commits", asked().first())
        key = "k"
        clock.forward(days = 1)
        net.asked.clear()
        run()
        assertEquals(42, asked().size)
    }

    @Test fun aSpentQuotaStopsTheRunAndSaysNothing() = runBlocking {
        project("p")
        project("q", repo = "github.com/me/other")
        net.on("/commits", "{}", 403, mapOf("x-ratelimit-remaining" to "0"))
        run()
        assertEquals(1, asked().size)
        assertEquals(emptyList(), lines())
    }
}
