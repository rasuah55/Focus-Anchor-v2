package dev.oneapp.data.action

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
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
class TaskFromNoteTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val store: Store = memoryStore(clock)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions(), TaskActions()))
    private val fromNote = TaskFromNote(runner, store, SettingsBook(store))

    @After fun close() = store.db.close()

    private suspend fun note(id: String, text: String, origin: NoteOrigin = NoteOrigin.TYPED): String {
        runner.run(Action.AddNote(text, origin = origin, id = id))
        return assertNotNull(store.get(Tables.note, id)).id
    }

    private suspend fun project(id: String, title: String, autoTasks: Boolean) = store.write(By.ME, Action.BackUp) {
        did = "Started $title"
        put(Tables.project, Project(id = id, title = title, stateSince = 0, lastWorkAt = 0, autoTasks = autoTasks, createdAt = 0, updatedAt = 0))
    }

    private suspend fun setAlone(value: String) = store.write(By.ME, Action.BackUp) {
        did = "Changed a setting"
        put(Tables.setting, SettingRow(Settings.aloneTasks.key, Settings.aloneTasks.write(value)))
    }

    private suspend fun liveTasks(): List<Task> {
        var out = emptyList<Task>()
        store.quiet { out = many(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL") }
        return out
    }

    private suspend fun allTasks(): List<Task> {
        var out = emptyList<Task>()
        store.quiet { out = many(Tables.task, "SELECT * FROM task") }
        return out
    }

    private suspend fun asks(): List<Ask> {
        var out = emptyList<Ask>()
        store.quiet { out = many(Tables.ask, "SELECT * FROM ask WHERE kind = ?", AskKind.ADD_TASK.name) }
        return out
    }

    private suspend fun logsAbout(id: String): List<LogEntry> {
        var out = emptyList<LogEntry>()
        store.quiet { out = many(Tables.log, "SELECT * FROM log WHERE aboutId = ?", id) }
        return out
    }

    @Test fun aDatedTypedLineWithAloneMakesATaskByTheApp() = runTest {
        val n = note("n1", "Send the form by 15 January")
        fromNote.run(n, listOf("Send the form by 15 January"))
        val task = liveTasks().single()
        assertEquals("Send the form", task.text)
        assertEquals("2027-01-15", task.dueOn)
        assertEquals(By.APP, task.by)
        assertEquals(Kind.NOTE, task.fromKind)
        assertEquals(n, task.fromId)
        assertEquals(0, asks().size)
    }

    @Test fun aSharedFileOrDesktopLineAsksOnceAndMakesNoTask() = runTest {
        for (origin in listOf(NoteOrigin.SHARED, NoteOrigin.FILE, NoteOrigin.DESKTOP)) {
            val n = note("n-${origin.name}", "Send the form by 15 January", origin)
            fromNote.run(n, listOf("Send the form by 15 January"))
            fromNote.run(n, listOf("Send the form by 15 January"))
        }
        assertEquals(0, liveTasks().size)
        assertEquals(3, asks().size)
        val ask = asks().first { it.aboutId == "n-SHARED" }
        assertEquals("Add “Send the form” as a task?", ask.title)
        assertEquals("Your note has a date: 15 January.", ask.why)
    }

    @Test fun aTaskIsNeverMadeAgainAfterUndo() = runTest {
        val n = note("n3", "Send the form by 15 January")
        fromNote.run(n, listOf("Send the form by 15 January"))
        val made = liveTasks().single()
        store.undo(logsAbout(made.id).single().id)
        assertEquals(0, liveTasks().size)
        fromNote.run(n, listOf("Send the form by 15 January"))
        assertEquals(0, liveTasks().size)
        assertEquals(1, allTasks().size)
    }

    @Test fun keepAndFocusAnchorNotesNeverMakeATaskOrAQuestion() = runTest {
        val keep = note("k1", "Send the form by 15 January", NoteOrigin.KEEP)
        val focus = note("f1", "Call the printer", NoteOrigin.FOCUSANCHOR)
        fromNote.run(keep, listOf("Send the form by 15 January"))
        fromNote.run(focus, listOf("Call the printer"))
        assertEquals(0, allTasks().size)
        assertEquals(0, asks().size)
    }

    @Test fun aDateThatHasPassedMakesNothing() = runTest {
        val n = note("n4", "Send the form by 3 January 2027")
        fromNote.run(n, listOf("Send the form by 3 January 2027"))
        assertEquals(0, allTasks().size)
        assertEquals(0, asks().size)
    }

    @Test fun aTypedLineWithoutADateAsksUnlessTheProjectAllowsTasks() = runTest {
        project("p1", "Photo book", autoTasks = true)
        val plain = note("n5", "Call the printer")
        fromNote.run(plain, listOf("Call the printer"))
        assertEquals(0, liveTasks().size)
        val ask = asks().single()
        assertEquals("Add “Call the printer” as a task?", ask.title)
        assertEquals("Your note reads like something to do.", ask.why)

        val withProject = note("n6", "Order paper #photo")
        fromNote.run(withProject, listOf("Order paper #photo"))
        val task = liveTasks().single { it.fromId == withProject }
        assertEquals("Order paper", task.text)
        assertEquals("p1", task.projectId)
        assertEquals(By.APP, task.by)
        assertEquals(1, asks().size)
    }

    @Test fun aDatedLineWithTheAskSettingAsks() = runTest {
        setAlone("ask")
        val n = note("n7", "Send the form by 15 January")
        fromNote.run(n, listOf("Send the form by 15 January"))
        assertEquals(0, liveTasks().size)
        assertEquals(1, asks().size)
    }

    @Test fun aDatedLineWithTheSettingOffMakesNothing() = runTest {
        setAlone("off")
        val n = note("n8", "Send the form by 15 January")
        fromNote.run(n, listOf("Send the form by 15 January"))
        assertEquals(0, allTasks().size)
        assertEquals(0, asks().size)
    }

    @Test fun aColonStaysInTheTaskAndTheNotesProjectIsTheTasks() = runTest {
        project("p1", "Photo book", autoTasks = true)
        runner.run(Action.AddNote("todo: call: Ravi", projectId = "p1", id = "c1"))
        fromNote.run("c1", listOf("todo: call: Ravi"))
        val task = liveTasks().single()
        assertEquals("call: Ravi", task.text)
        assertEquals("p1", task.projectId)
    }

    @Test fun aBinnedNoteMakesNothing() = runTest {
        val n = note("n9", "Send the form by 15 January")
        store.write(By.ME, Action.BackUp) { did = "Binned a note"; bin(Tables.note, assertNotNull(any(Tables.note, n))) }
        fromNote.run(n, listOf("Send the form by 15 January"))
        assertEquals(0, allTasks().size)
        assertEquals(0, asks().size)
        assertNull(store.get(Tables.note, n))
    }
}
