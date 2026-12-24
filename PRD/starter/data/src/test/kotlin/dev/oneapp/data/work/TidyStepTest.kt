package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TidyStepTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions()))
    private val tidy = TidyStep(store, SettingsBook(store))

    @After fun close() = store.db.close()

    @Test fun theBinIsEmptiedAfterThirtyDaysAndNotBefore() = runTest {
        val id = runner.run(Action.AddNote("planters https://example.com/a", photoShas = listOf("ab.jpg"))).ids.single()
        val gone = runner.run(Action.Delete(Kind.NOTE, id))
        clock.forward(days = 29); tidy.run()
        assertNotNull(store.any(Tables.note, id))
        clock.forward(days = 2); tidy.run()
        assertNull(store.any(Tables.note, id))
        assertEquals(0, store.db.photo().many(RoomRawQuery("SELECT * FROM photo")).size)
        assertEquals(0, store.db.link().many(RoomRawQuery("SELECT * FROM link")).size)
        assertEquals(Undo.NEVER, store.any(Tables.log, gone.logId!!)!!.undo)
        assertEquals("That can't be undone any more", runner.run(Action.UndoEntry(gone.logId)).line)
    }

    @Test fun earlierWordingStaysThirtyDaysAndTheNoteForGood() = runTest {
        val made = runner.run(Action.AddNote("one")); val id = made.ids.single()
        val edit = runner.run(Action.EditNote(id, "two"))
        clock.forward(days = 31); tidy.run()
        assertEquals("two", store.get(Tables.note, id)!!.text)
        assertEquals(Undo.NEVER, store.any(Tables.log, edit.logId!!)!!.undo)
        assertEquals(Undo.CAN, store.any(Tables.log, made.logId!!)!!.undo)
    }

    @Test fun runningTwiceChangesNothingMore() = runTest {
        runner.run(Action.AddNote("stays")); tidy.run()
        val rev = store.db.counter().value("rev"); tidy.run()
        assertEquals(rev, store.db.counter().value("rev"))
    }
}
