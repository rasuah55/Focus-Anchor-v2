package dev.oneapp.data

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.action.ask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BooksTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val runs = RunBook(store.db, clock, status)

    @After fun close() = store.db.close()

    @Test fun aBrokenSettingGivesTheDefault() = runTest {
        val book = SettingsBook(store)
        assertEquals(5, book.get(Settings.digestTop))
        store.write(By.ME, Action.ChangeSetting("digest.top", "3")) { did = "x"; put(Tables.setting, SettingRow("digest.top", "3")) }
        assertEquals(3, book.flow(Settings.digestTop).first())
        store.write(By.ME, Action.ChangeSetting("digest.top", "99")) { did = "x"; put(Tables.setting, SettingRow("digest.top", "99")) }
        assertEquals(5, book.get(Settings.digestTop))
    }

    @Test fun oneFailingStepDoesntStopTheNext() = runTest {
        val ran = mutableListOf<String>()
        val run = runs.run(RunKind.NIGHT) {
            step("feeds", 1) { ran += "feeds" }
            step("looks", 1) { error("no answer") }
            step("cards", 1) { delay(120_000) }
            step("digest", 1) { ran += "digest" }
        }
        assertEquals(listOf("feeds", "digest"), ran)
        assertEquals(RunState.PARTIAL, run.state)
        assertEquals("looks: IllegalStateException\ncards: ran out of time", run.error)
        assertEquals(1, status.get("step:looks")!!.fails)
    }

    @Test fun aFailureKeepsItsKindAndOnlyOurOwnWords() = runTest {
        val run = runs.run(RunKind.NIGHT) {
            step("mail", 1) { throw java.io.IOException("Unable to reach imap.example.com for me@example.com") }
            step("looks", 1) { throw dev.oneapp.data.action.CantDo("That topic is gone.") }
        }
        assertEquals("mail: IOException\nlooks: That topic is gone.", run.error)
        assertEquals("IOException", status.get("step:mail")!!.detail)
        assertEquals("IOException", runs.run(RunKind.FEEDS) { throw java.io.IOException("https://example.com/secret") }.error)
    }

    @Test fun aRunThatWasCutOffGoesOnWhereItStopped() = runTest {
        val ran = mutableListOf<String>()
        suspend fun night(cutAt: String?) = runs.run(RunKind.NIGHT) { for (s in listOf("a", "b", "c")) step(s, 1) { ran += s; if (s == cutAt) throw CancellationException("killed") } }
        assertFailsWith<CancellationException> { night("b") }
        assertEquals(RunState.OK, night(null).state)
        assertEquals(listOf("a", "b", "b", "c"), ran)
        assertTrue(runs.done(RunKind.NIGHT, "2027-01-04"))
    }

    @Test fun aStepLeftOutTheSecondTimeDoesntHideTheOnesAfterIt() = runTest {
        val ran = mutableListOf<String>()
        assertFailsWith<CancellationException> { runs.run(RunKind.NIGHT) { step("alarm", 1) { ran += "alarm" }; step("looks", 1) { ran += "looks"; throw CancellationException("killed") } } }
        runs.run(RunKind.NIGHT) { step("alarm", 1) { ran += "alarm" }; step("digest", 1) { ran += "digest" } }      // started again without internet: no "looks"
        assertEquals(listOf("alarm", "looks", "digest"), ran)
    }

    @Test fun aStepThatIsCutOffTwiceIsLeftOut() = runTest {
        val ran = mutableListOf<String>()
        suspend fun night() = runs.run(RunKind.NIGHT) { step("bad", 1) { ran += "bad"; throw CancellationException("killed") }; step("digest", 1) { ran += "digest" } }
        repeat(2) { assertFailsWith<CancellationException> { night() } }
        assertEquals(RunState.PARTIAL, night().state)
        assertEquals(listOf("bad", "bad", "digest"), ran)
    }

    @Test fun nothingIsAskedTwiceAndASleepingProjectHoldsItsQuestions() = runTest {
        store.write(By.ME, Action.AddProject("Tax papers", asleep = true)) { did = "x"; put(Tables.project, Project(id = "p", title = "Tax papers", state = ProjectState.ASLEEP, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0)) }
        val add = Action.AddTask("Call the bank", projectId = "p")
        store.quiet { assertTrue(ask(AskKind.ADD_TASK, "Add “Call the bank”?", "It's in your note from today", add, projectId = "p")) }
        store.quiet { assertFalse(ask(AskKind.ADD_TASK, "Add “Call the bank”?", "Again", add, projectId = "p")) }
        val asked = store.db.ask().many(androidx.room.RoomRawQuery("SELECT * FROM ask")).single()
        assertEquals(AskState.HELD to "p", asked.state to asked.heldBy)
    }
}
