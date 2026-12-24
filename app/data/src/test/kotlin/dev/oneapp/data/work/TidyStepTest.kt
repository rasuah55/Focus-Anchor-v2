package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import java.io.File
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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
    @get:Rule val folder = TemporaryFolder()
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

    @Test fun whatIsErasedIsGoneFromTheLogToo() = runTest {
        val id = runner.run(Action.AddNote("my secret plan")).ids.single()
        val edit = runner.run(Action.EditNote(id, "my secret plan, longer"))
        clock.forward(days = 31); tidy.run()           // the edit's changes are let go of before the note is binned
        runner.run(Action.Delete(Kind.NOTE, id))
        val kept = runner.run(Action.AddNote("stays as it is"))
        val before = store.any(Tables.log, edit.logId!!)!!
        clock.forward(days = 31); tidy.run()
        val lines = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log"))
        assertEquals(4, lines.size)
        assertEquals(0, lines.count { "secret" in it.action })
        val after = store.any(Tables.log, edit.logId!!)!!
        assertEquals(before.did to before.at, after.did to after.at)
        assertEquals("{\"type\":\"edit_note\"}", after.action)
        assertEquals("That can't be undone any more", runner.run(Action.UndoEntry(edit.logId!!)).line)
        assertEquals(Undo.CAN, store.any(Tables.log, kept.logId!!)!!.undo)
        assertTrue("stays as it is" in store.any(Tables.log, kept.logId!!)!!.action)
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

    @Test fun aPhotoFileNothingPointsToGoesAfterAWeekAndOnlyThat() = runTest {
        val dir = folder.newFolder("photos")
        fun file(name: String, daysAgo: Int) = File(dir, name).apply { writeText("x"); setLastModified(clock.now() - daysAgo * DAY_MS) }
        val used = "a".repeat(64) + ".jpg"
        val binned = "b".repeat(64) + ".jpg"
        runner.run(Action.AddNote("kept", photoShas = listOf(used)))
        val id = runner.run(Action.AddNote("in the bin", photoShas = listOf(binned))).ids.single()
        runner.run(Action.Delete(Kind.NOTE, id))
        val loose = file("c".repeat(64) + ".jpg", 8)
        val fresh = file("d".repeat(64) + ".jpg", 6)
        val others = listOf(file(used, 8), file(binned, 8), file("mine.txt", 8))
        TidyStep(store, SettingsBook(store), dir).run()
        assertFalse(loose.exists())
        assertTrue(fresh.exists() && others.all { it.exists() })
    }
}
