package dev.oneapp.data.action

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Nothing I write gets lost, and what is undone comes back whole. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SafeKeepingTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions(), TaskActions()))

    @After fun close() = store.db.close()

    @Test fun anUndoThatTookSomethingBackNeverSaysItCouldNot() = runBlocking {
        val id = runner.run(Action.AddTask("Order paper")).ids.single()
        clock.forward(days = 1)
        val edit = runner.run(Action.EditTask(id, text = "Order card"))
        clock.forward(days = 1)
        runner.run(Action.SetTaskState(id, TaskState.STARTED))
        assertEquals("Undone, except what changed since", runner.run(Action.UndoEntry(edit.logId!!)).line)
        assertEquals("Order paper", store.get(Tables.task, id)!!.text)
    }

    @Test fun aNoteBroughtBackAfterAnUndoStillHasItsPhoto() = runBlocking {
        val made = runner.run(Action.AddNote("planters", photoShas = listOf("ab.jpg")))
        val id = made.ids.single()
        runner.run(Action.UndoEntry(made.logId!!))
        clock.forward(days = 1)
        runner.run(Action.BringBack(Kind.NOTE, id))
        var photos = 0
        store.quiet { photos = many(Tables.photo, "SELECT * FROM photo WHERE noteId = ? AND deletedAt IS NULL", id).size }
        assertEquals(1, photos)
    }

    @Test fun filingDoesNotPutBackTextEditedInTheSameMoment() = runBlocking {
        val id = runner.run(Action.AddNote("first wording")).ids.single()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val editing = launch(Dispatchers.IO) {
            store.write(By.ME, Action.EditNote(id, "second wording")) {
                did = "Edited a note"
                put(Tables.note, get(Tables.note, id)!!.copy(text = "second wording"))
                started.complete(Unit); release.await()
            }
        }
        started.await()
        val filing = async(Dispatchers.IO) { runner.run(Action.FileNote(id, filing = Filing.NOWHERE), By.APP) }
        delay(1_000)
        release.complete(Unit); editing.join(); filing.await()
        assertEquals("second wording", store.get(Tables.note, id)!!.text)
    }
}
