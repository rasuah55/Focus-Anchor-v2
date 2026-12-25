package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import kotlinx.coroutines.flow.first
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** RO-N4: many notes at once, in portions, under one line of the log. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteBatchTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions()))

    @After fun close() = db.close()

    private val ids = (1..450).map { "n$it" }

    private suspend fun seed() = store.write(By.ME, Action.AddNote("seed")) {
        did = "Seeded"
        for (id in ids) put(Tables.note, Note(id = id, text = id, createdAt = now, updatedAt = now))
    }

    private suspend fun count(where: String) = db.daoOf(Tables.note).many(RoomRawQuery("SELECT * FROM note WHERE $where")).size
    private suspend fun lines(start: String) = db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE did LIKE '$start%'")).map { it.did }

    @Test fun deletingManyIsOneLineAndOneUndo() = runTest {
        seed()
        val out = runner.run(Action.DeleteNotes(ids + "gone"))
        assertEquals("Deleted 450 notes", out.line)
        assertEquals(450, count("deletedAt IS NOT NULL"))
        assertEquals(listOf("Deleted 450 notes"), lines("Deleted"))
        assertEquals("Undone", runner.run(Action.UndoEntry(out.logId!!)).line)
        assertEquals(0, count("deletedAt IS NOT NULL"))
    }

    @Test fun stoppedHalfwayItLeavesWholeNotesAndTheUndoCoversThem() = runTest {
        seed()
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER stop BEFORE UPDATE ON note WHEN NEW.id = 'n300' BEGIN SELECT RAISE(ABORT, 'stop'); END")
        assertFailsWith<Exception> { runner.run(Action.MarkNotes(ids, sensitive = true)) }
        assertEquals(200, count("sensitive = 1"))
        assertEquals(listOf("Marked 200 notes as sensitive"), lines("Marked"))
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER stop")
        runner.run(Action.UndoEntry(db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE did LIKE 'Marked%'")).single().id))
        assertEquals(0, count("sensitive = 1"))
    }

    @Test fun theLineSaysWhatChangedAndForOneNoteNoNumber() = runTest {
        seed()
        assertEquals("Pinned", runner.run(Action.MarkNotes(listOf("n1"), pinned = true)).line)
        assertEquals("Pinned 2 notes", runner.run(Action.MarkNotes(listOf("n1", "n2", "n3"), pinned = true)).line)
        assertEquals("Archived 2 notes", runner.run(Action.MarkNotes(listOf("n1", "n2"), archived = true)).line)
        assertEquals(listOf("keep/pinned", "keep/archived"), store.get(Tables.note, "n1")!!.tags)
        assertEquals("Not filed anywhere", runner.run(Action.FileNotes(listOf("n1"))).line)
        assertFailsWith<CantDo> { runner.run(Action.DeleteNotes(listOf("gone"))) }
    }

    @Test fun notesDeletedTogetherAreInRecentlyDeleted() = runTest {
        seed()
        runner.run(Action.DeleteNotes(listOf("n1", "n2")))
        val listed = db.logQueries().deleted(clock.now() - 30 * DAY_MS).first()
        assertEquals(listOf("n1" to Kind.NOTE, "n2" to Kind.NOTE), listed.map { it.aboutId!! to it.aboutKind!! }.sortedBy { it.first })
        runner.run(Action.BringBack(Kind.NOTE, "n1"))
        assertEquals(listOf("n2"), db.logQueries().deleted(clock.now() - 30 * DAY_MS).first().map { it.aboutId })
    }
}
