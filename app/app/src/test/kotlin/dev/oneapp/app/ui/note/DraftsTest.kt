package dev.oneapp.app.ui.note

import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.tick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** N1.6: ticks, drafts after a kill, and leaving a note without changes. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DraftsTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock)

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun noteText(): String = runBlocking { graph.store.get(Tables.note, "n1")!!.text }

    /** Polls until the stored text is [text]; fails after 10 s. */
    private fun waitForText(text: String) = runBlocking {
        withTimeout(10_000) { while (noteText() != text) delay(50) }
    }

    @Test fun tickingTheSecondBoxFlipsOnlyThatLine() {
        assertEquals("- [ ] a\n- [x] b", tick("- [ ] a\n- [ ] b", 1))
        runBlocking { graph.runner.run(Action.AddNote("- [ ] a\n- [ ] b", id = "n1")) }
        NoteModel(graph, "n1").on(NoteEvent.ToggleBox(1))
        waitForText("- [ ] a\n- [x] b")
    }

    @Test fun typedTextSurvivesAKilledApp() {
        runBlocking { graph.runner.run(Action.AddNote("Before", id = "n1")) }
        val killed = NoteModel(graph, "n1")
        killed.on(NoteEvent.Typed("Kept after the kill"))
        val draft = File(graph.context.filesDir, "drafts/n1.txt")
        runBlocking { withTimeout(10_000) { while (!draft.exists()) delay(50) } }
        runBlocking { delay(1_000) }
        // The app is killed here: the model is dropped without Done. A new start saves the draft.
        NoteModel(graph, "n1")
        waitForText("Kept after the kill")
        assertEquals(false, draft.exists())
    }

    @Test fun openingAndLeavingWritesNothing() {
        runBlocking { graph.runner.run(Action.AddNote("Same text", id = "n1")) }
        var before = 0
        var after = 0
        runBlocking { graph.store.quiet { before = many(Tables.log, "SELECT * FROM log").size } }
        NoteModel(graph, "n1").on(NoteEvent.Done)
        runBlocking { graph.store.quiet { after = many(Tables.log, "SELECT * FROM log").size } }
        assertEquals(before, after)
        assertEquals("Same text", noteText())
    }

    @Test fun earlierWordingShowsTheTextsBeforeTheLastEdits() {
        runBlocking { graph.runner.run(Action.AddNote("First wording", id = "n1")) }
        val model = NoteModel(graph, "n1")
        model.on(NoteEvent.Typed("Second wording"))
        model.on(NoteEvent.Done)
        waitForText("Second wording")
        model.on(NoteEvent.ShowEarlier(true))
        val earlier = runBlocking { withTimeout(10_000) { model.state.first { it.earlier != null }.earlier!! } }
        assertEquals(listOf("First wording"), earlier.map { it.text })
    }
}
