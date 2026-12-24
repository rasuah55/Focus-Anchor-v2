package dev.oneapp.app.ui.note

import androidx.lifecycle.ViewModelStore
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.tick
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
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
        runBlocking { applyLeftDrafts(graph) }
        assertEquals("Kept after the kill", noteText())
        assertEquals(false, draft.exists())
    }

    @Test fun aDraftWhoseNoteIsGoneBecomesANewNoteOnce() {
        drafts(graph.context).write("lost", "Typed into a note that is gone")
        var texts = emptyList<String>()
        runBlocking {
            applyLeftDrafts(graph)
            drafts(graph.context).write("lost", "Typed into a note that is gone")
            applyLeftDrafts(graph)
            graph.store.quiet { texts = many(Tables.note, "SELECT * FROM note").map { it.text } }
        }
        assertEquals(listOf("Typed into a note that is gone"), texts)
    }

    @Test fun aSecondDraftReplacesTheFirst() {
        val drafts = drafts(graph.context)
        drafts.write("n1", "one")
        drafts.write("n1", "one two")
        assertEquals("one two", drafts.read("n1"))
    }

    @Test fun aTextTheNoteCannotHoldIsKept() {
        runBlocking { graph.runner.run(Action.AddNote("Short", id = "n1")) }
        val long = "word ".repeat(50_000)
        val model = NoteModel(graph, "n1")
        model.on(NoteEvent.Typed(long))
        model.on(NoteEvent.Done)
        val drafts = drafts(graph.context)
        runBlocking { withTimeout(10_000) { while (drafts.read("n1") != long) delay(50) } }
        var all = ""
        runBlocking {
            applyLeftDrafts(graph)
            graph.store.quiet { all = many(Tables.note, "SELECT * FROM note WHERE id != 'n1'").joinToString("") { it.text.substringAfter('\n') } }
        }
        assertEquals(long, all)
        assertEquals("Short", noteText())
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

    @Test fun textTypedJustBeforeLeavingIsKeptWhenTheScreenIsGoneAtOnce() {
        runBlocking { graph.runner.run(Action.AddNote("Before", id = "n1")) }
        // The database is busy with something else, as it is while the night or a filing writes.
        val busy = CompletableDeferred<Unit>()
        val free = CompletableDeferred<Unit>()
        val other = CoroutineScope(Dispatchers.IO).launch { graph.store.quiet { busy.complete(Unit); free.await() } }
        runBlocking { busy.await() }
        val store = ViewModelStore()
        val model = NoteModel(graph, "n1")
        store.put("note", model)
        model.on(NoteEvent.Typed("Typed and left"))
        model.on(NoteEvent.Done)
        store.clear()
        free.complete(Unit)
        runBlocking { other.join(); delay(1_500); applyLeftDrafts(graph) }
        assertEquals("Typed and left", noteText())
    }
}
