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
}
