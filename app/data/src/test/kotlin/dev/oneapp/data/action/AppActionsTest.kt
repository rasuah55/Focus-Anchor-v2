package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryDb
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppActionsTest {
    private val clock = TestClock()
    private val db = memoryDb()
    private val store = Store(db, clock)
    private val settings = SettingsBook(store)
    private val ran = mutableListOf<Action>()
    private var refuse: String? = null
    // Stands in for the other areas' handlers: LinkFinding makes the link ACTIVE itself, as the real one does.
    private val runner = ActionRunner(store, listOf(CommonActions(), AppActions { action, _, _ ->
        ran += action
        refuse?.let { throw CantDo(it) }
        if (action is Action.LinkFinding) store.write(By.ME, action) {
            did = "Linked"
            link(Kind.FINDING to action.findingId, Kind.PROJECT to action.projectIds.single(), LinkRole.HELPS, By.ME)
        }
        Outcome("Done", "log-${ran.size}")
    }))

    @After fun close() = db.close()

    private suspend fun question(title: String, action: Action, projectId: String? = null) = store.write(By.APP, action) {
        did = "Asked"
        ask(AskKind.ADD_TASK, title, "Because", action, projectId = projectId)
    }

    private suspend fun project(id: String, state: ProjectState) = store.write(By.APP, Action.AddProject("Garden")) {
        did = "Started Garden"
        put(Tables.project, Project(id = id, title = "Garden", state = state, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
    }

    private suspend fun askNamed(title: String) = db.ask().many(RoomRawQuery("SELECT * FROM ask WHERE title = '$title'")).single()

    private suspend fun onlyAsk() = db.ask().many(RoomRawQuery("SELECT * FROM ask")).single()

    @Test fun aQuestionPastItsFadeTimeFadesAndOneHeldByASleepingProjectDoesNot() = runTest {
        question("Add the task?", Action.SetTaskState("t1", TaskState.DONE))
        project("p1", ProjectState.ASLEEP)
        question("Held one", Action.SetTaskState("t2", TaskState.DONE), projectId = "p1")
        clock.forward(days = 15)
        fadeQuestions(store, settings)
        assertEquals(AskState.FADED, askNamed("Add the task?").state)
        assertEquals(AskState.HELD, askNamed("Held one").state)
        // Said once in the log, and Undo brings it back for another round.
        val line = db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE did = 'Let 1 question fade'")).single()
        runner.run(Action.UndoEntry(line.id))
        fadeQuestions(store, settings)
        assertEquals(AskState.WAITING, askNamed("Add the task?").state)
    }

    @Test fun aHeldQuestionReturnsToWaitingWhenItsProjectWakes() = runTest {
        project("p1", ProjectState.ASLEEP)
        question("Held one", Action.SetTaskState("t2", TaskState.DONE), projectId = "p1")
        store.write(By.APP, Action.SetProjectState("p1", ProjectState.ACTIVE)) {
            did = "You opened it"
            put(Tables.project, store.get(Tables.project, "p1")!!.copy(state = ProjectState.ACTIVE))
        }
        clock.forward(days = 2)
        fadeQuestions(store, settings)
        val held = askNamed("Held one")
        assertEquals(AskState.WAITING, held.state)
        assertEquals(clock.now() + 14 * DAY_MS, held.fadesAt)
    }

    @Test fun linkYesTwiceMakesOneLinkAndSaysAlreadyAnswered() = runTest {
        store.write(By.APP, Action.LinkFinding("f1", listOf("p1"))) {
            did = "Suggested a link"
            link(Kind.FINDING to "f1", Kind.PROJECT to "p1", LinkRole.HELPS, By.APP, LinkState.SUGGESTED)
        }
        val id = linkId("f1", "p1", LinkRole.HELPS)
        assertEquals("Done", runner.run(Action.AnswerAsk(listOf(id), yes = true)).line)
        assertEquals("Already answered", runner.run(Action.AnswerAsk(listOf(id), yes = true)).line)
        assertEquals(1, ran.size)
        assertEquals(LinkState.ACTIVE, assertNotNull(store.get(Tables.link, id)).state)
        assertEquals(1, db.link().many(RoomRawQuery("SELECT * FROM link WHERE fromId = 'f1' AND toId = 'p1'")).size)
    }

    @Test fun yesForAGoneTaskSaysSoAndFadesTheQuestion() = runTest {
        question("Finish the gone task?", Action.SetTaskState("gone", TaskState.DONE))
        refuse = "That task is gone."
        val id = onlyAsk().id
        assertEquals("That task is gone.", runner.run(Action.AnswerAsk(listOf(id), yes = true)).line)
        assertEquals(AskState.FADED, onlyAsk().state)
    }

    /** The real handler refuses from inside its own write: the question must still be faded, not rolled back with it. */
    @Test fun aRefusalFromARealHandlerStillFadesTheQuestion() = runTest {
        lateinit var real: ActionRunner
        real = ActionRunner(store, listOf(CommonActions(), AppActions { action, by, why -> real.run(action, by, why) }))
        question("Delete the gone task?", Action.Delete(Kind.TASK, "gone"))
        assertEquals("That's already gone for good.", real.run(Action.AnswerAsk(listOf(onlyAsk().id), yes = true)).line)
        assertEquals(AskState.FADED, onlyAsk().state)
    }

    @Test fun noSaysWhatWentAndCanBeUndone() = runTest {
        question("Mark it done?", Action.SetTaskState("t1", TaskState.DONE))
        val id = onlyAsk().id
        val out = runner.run(Action.AnswerAsk(listOf(id), yes = false))
        assertEquals("Said no: Mark it done?", out.line)
        assertEquals(AskState.NO, onlyAsk().state)
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(AskState.WAITING, onlyAsk().state)
    }
}
