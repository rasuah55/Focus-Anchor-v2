package dev.oneapp.data.action

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.TestClock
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteActionsTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun project(id: String, title: String, state: ProjectState = ProjectState.ACTIVE) = store.write(By.ME, Action.AddProject(title)) {
        did = "Started $title"; put(Tables.project, Project(id = id, title = title, state = state, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
    }

    @Test fun aNoteIsKeptWordForWordAndWaitsForFiling() = runTest {
        val text = "Café idea:  two spaces, and\n- [ ] a box ₹300"
        val made = runner.run(Action.AddNote(text))
        val note = assertNotNull(store.get(Tables.note, made.ids.single()))
        assertEquals(text, note.text)
        assertEquals(Filing.WAITING, note.filing)
    }

    @Test fun theSameLinkIsKeptOnce() = runTest {
        runner.run(Action.AddNote("read https://example.com/a?utm_source=x"))
        runner.run(Action.AddNote("again", url = "https://www.example.com/a"))
        assertEquals(1, store.db.page().many(androidx.room.RoomRawQuery("SELECT * FROM page")).size)
    }

    @Test fun filingMovesANoteAndWakesTheProject() = runTest {
        project("p1", "Photo book"); project("p2", "Balcony garden", ProjectState.ASLEEP)
        val id = runner.run(Action.AddNote("planters", projectId = "p1")).ids.single()
        val out = runner.run(Action.FileNote(id, projectIds = listOf("p2")))
        assertEquals("Filed under Balcony garden", out.line)
        assertNull(store.get(Tables.link, linkId(id, "p1", LinkRole.IN)))
        assertEquals(ProjectState.ACTIVE, store.get(Tables.project, "p2")!!.state)
        runner.run(Action.UndoEntry(out.logId!!))
        assertNotNull(store.get(Tables.link, linkId(id, "p1", LinkRole.IN)))
        assertEquals(ProjectState.ASLEEP, store.get(Tables.project, "p2")!!.state)
    }

    @Test fun deletedAndBroughtBack() = runTest {
        val id = runner.run(Action.AddNote("x")).ids.single()
        runner.run(Action.Delete(Kind.NOTE, id))
        assertNull(store.get(Tables.note, id))
        runner.run(Action.BringBack(Kind.NOTE, id))
        assertNotNull(store.get(Tables.note, id))
    }

    @Test fun anEmptyNoteIsRefusedInPlainWords() = runTest {
        assertEquals("There's nothing to save yet.", assertFailsWith<CantDo> { runner.run(Action.AddNote("  ")) }.message)
    }

    @Test fun hindiAndCrLfComeBackCharacterForCharacter() = runTest {
        val text = "  बगीचा\r\nplants  "
        val id = runner.run(Action.AddNote(text)).ids.single()
        assertEquals(text, assertNotNull(store.get(Tables.note, id)).text)
    }

    @Test fun aLongTextBecomesThreeNotesThatJoinBackToTheOriginal() = runTest {
        val text = List(600) { "p".repeat(999) }.joinToString("\n\n").take(500_000)
        assertEquals(500_000, text.length)
        val ids = runner.run(Action.AddNote(text, id = "big")).ids
        assertEquals(3, ids.size)
        val notes = ids.map { assertNotNull(store.get(Tables.note, it)) }
        notes.forEachIndexed { i, note -> assertTrue(note.text.startsWith("${i + 1} of 3\n"), note.text.take(12)) }
        assertTrue(notes.all { it.text.length <= NOTE_LIMIT })
        assertEquals(text, notes.mapIndexed { i, note -> note.text.removePrefix("${i + 1} of 3\n") }.joinToString(""))
    }

    @Test fun aTextOfExactlyTheLimitIsOneNote() {
        assertEquals(1, splitForNotes("a".repeat(NOTE_LIMIT)).size)
        assertEquals(2, splitForNotes("a".repeat(NOTE_LIMIT + 1)).size)
    }

    @Test fun theSameIdTwiceLeavesOneNoteAndChangesNothing() = runTest {
        val first = runner.run(Action.AddNote("first", id = "n1"))
        val again = runner.run(Action.AddNote("second", id = "n1"))
        assertEquals("Saved", again.line)
        assertNull(again.logId)
        assertEquals(listOf("n1"), again.ids)
        assertNotNull(first.logId)
        assertEquals(1, store.db.note().many(androidx.room.RoomRawQuery("SELECT * FROM note")).size)
        assertEquals("first", assertNotNull(store.get(Tables.note, "n1")).text)
    }

    @Test fun anEditPastTheLimitIsRefused() = runTest {
        val id = runner.run(Action.AddNote("short")).ids.single()
        assertEquals("That's more than one note holds.", assertFailsWith<CantDo> { runner.run(Action.EditNote(id, "a".repeat(NOTE_LIMIT + 1))) }.message)
        assertEquals("short", assertNotNull(store.get(Tables.note, id)).text)
    }

    @Test fun aLineOnAFindingIsFiledUnderItsTopicAndSignalled() = runTest {
        store.quiet { put(Tables.finding, Finding(id = "f1", kind = FindingKind.NEWS, title = "Glue", what = "Glue is back", foundAt = 0, topicId = "t1")) }
        val id = runner.run(Action.AddNote("my line", aboutKind = Kind.FINDING, aboutId = "f1")).ids.single()
        val note = assertNotNull(store.get(Tables.note, id))
        assertEquals(Filing.BY_ME, note.filing)
        assertNotNull(store.get(Tables.link, linkId(id, "t1", LinkRole.IN)))
        val signals = store.db.signal().many(androidx.room.RoomRawQuery("SELECT * FROM signal"))
        assertEquals(1, signals.size)
        assertEquals(SignalKind.ADDED_LINE, signals.single().kind)
        assertEquals(Kind.FINDING, signals.single().itemKind)
        assertEquals("f1", signals.single().itemId)
        assertEquals("t1", signals.single().topicId)
    }
}
