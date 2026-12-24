package dev.oneapp.app.ui.notes

import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The example for testing a model: a real graph on a database in memory. Waits for the state it expects, with a limit. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotesModelTest {
    private val clock = TestClock()
    private val graph = testGraph(clock)
    private val model by lazy { NotesModel(graph) }

    // The test itself sits on the phone's main thread, so the model must not wait for that thread to be free.
    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun waitFor(what: (NotesState) -> Boolean): NotesState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }

    @Test fun showsNotesByMonthAndTakesADeleteBack() {
        runBlocking {
            clock.set("2026-12-30T10:00"); graph.runner.run(Action.AddNote("# Clay pots\ncrack less"))
            clock.set("2027-01-04T09:00"); graph.runner.run(Action.AddNote("Paper samples"))
        }
        val both = waitFor { it.months.size == 2 }
        assertEquals(listOf("January 2027", "December 2026"), both.months.map { it.name })
        assertEquals("Clay pots", both.months[1].notes.single().line)
        assertEquals("Not filed anywhere · on Wednesday", both.months[1].notes.single().muted)

        model.on(NotesEvent.Delete(both.months[0].notes.single().id))
        assertEquals("Deleted a note", waitFor { it.months.size == 1 && it.undo != null }.undo!!.line)
        model.on(NotesEvent.Undo)
        waitFor { it.months.size == 2 && it.undo?.line == "Undone" }
    }
}
