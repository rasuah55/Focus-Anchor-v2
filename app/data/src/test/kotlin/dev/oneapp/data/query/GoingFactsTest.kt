package dev.oneapp.data.query

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.status.going
import dev.oneapp.core.today
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlin.test.assertEquals

/** B3.3 · what "How it's going" counts, read from the rows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GoingFactsTest {
    private val clock = TestClock("2027-01-10T09:00")
    private val store = memoryStore(clock)

    @After fun close() = store.db.close()

    private fun at(text: String): Long = LocalDateTime.parse(text).atZone(clock.zone()).toInstant().toEpochMilli()
    private suspend fun facts() = store.db.appQueries().goingFacts(clock)

    private suspend fun finding(id: String, deadline: String, importance: Double = 0.6, shown: Int = 0, foundAt: String = "2027-01-02T09:00") = store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = id, what = id, foundAt = at(foundAt), deadline = deadline,
            importance = importance, shown = shown))
    }

    private suspend fun wake(at: String) {
        clock.set(at)
        store.write(By.APP, Action.SetProjectState("p1", ProjectState.ACTIVE), why = "You opened it") {
            did = "Woke Photo book"; about = Kind.PROJECT to "p1"
            put(Tables.project, Project(id = "p1", title = "Photo book", state = ProjectState.ACTIVE, stateSince = clock.now(), lastWorkAt = 0,
                createdAt = 0, updatedAt = clock.now()))
        }
    }

    private suspend fun doSomething(at: String, about: String) {
        clock.set(at)
        store.write(By.ME, Action.AddProject(about)) {
            did = "Did $about"; this.about = Kind.PROJECT to about
            put(Tables.setting, SettingRow("test.$about", at))
        }
    }

    @Test fun onlyImportantDeadlinesThatPassedUnseenAreMissed() = runBlocking {
        finding("missed", "2027-01-09")
        finding("today", "2027-01-10")
        finding("small", "2027-01-09", importance = 0.59)
        finding("seen", "2027-01-09", shown = 1)
        finding("over-when-found", "2027-01-01")
        assertEquals(1, facts().missedDeadlines)
    }

    @Test fun timeBackRunsFromTheWakeToMyFirstThingInThatProject() = runBlocking {
        wake("2027-01-05T10:00")
        doSomething("2027-01-05T10:01", "other")
        doSomething("2027-01-05T10:03", "p1")
        doSomething("2027-01-05T10:30", "p1")
        assertEquals(listOf(3), facts().backMinutes)
    }

    @Test fun openedDigestsAndQuestionsAreCounted() = runBlocking {
        StatusBook(store.db, clock).ok("opened", "2027-01-09,2027-01-10")
        store.quiet {
            put(Tables.digest, Digest(id = "2027-01-09", kind = DigestKind.DAILY, day = "2027-01-09", builtAt = at("2027-01-09T07:00"),
                openedAt = at("2027-01-09T08:00"), standing = "Quiet"))
            put(Tables.ask, Ask(id = "a1", kind = AskKind.LINK, title = "Link", why = "Because", action = "{}", createdAt = 0, fadesAt = Long.MAX_VALUE))
        }
        assertEquals(
            listOf("Opened on 2 of the last 30 days", "Digests read on 1 of the last 30 days. Important deadlines missed: 0",
                "Not counted yet", "Waiting for your yes now: 1"),
            going(facts(), clock.today()),
        )
    }
}
