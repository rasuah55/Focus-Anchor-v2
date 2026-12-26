package dev.oneapp.data.action

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.Ids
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
class TaskActionsTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(TaskActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun project(id: String, title: String, nextStep: String? = null) = store.write(By.ME, Action.AddProject(title)) {
        did = "Started $title"
        put(Tables.project, Project(id = id, title = title, stateSince = 0, lastWorkAt = 0, nextStep = nextStep, createdAt = 0, updatedAt = 0))
    }

    private suspend fun liveTasks(): List<Task> {
        var out = emptyList<Task>()
        store.quiet { out = many(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL") }
        return out
    }

    private suspend fun asksOf(kind: AskKind): List<Ask> {
        var out = emptyList<Ask>()
        store.quiet { out = many(Tables.ask, "SELECT * FROM ask WHERE kind = ?", kind.name) }
        return out
    }

    private suspend fun taskNow(id: String): Task = assertNotNull(store.any(Tables.task, id))

    @Test fun aDoubleAddMakesOneTask() = runTest {
        val first = runner.run(Action.AddTask("Send the form", projectId = null))
        val second = runner.run(Action.AddTask("Send the form", projectId = null))
        assertEquals(1, liveTasks().size)
        assertEquals(first.ids, second.ids)
        assertNull(second.logId)
    }

    @Test fun aTaskFromTheSameNoteIsNeverMadeAgain() = runTest {
        val made = runner.run(Action.AddTask("Send the form", fromKind = Kind.NOTE, fromId = "n1"))
        store.write(By.ME, Action.BackUp) { did = "Binned a task"; bin(Tables.task, taskNow(made.ids.single())) }
        clock.forward(hours = 2)
        runner.run(Action.AddTask("Send the form", fromKind = Kind.NOTE, fromId = "n1", doOn = "2027-01-05"))
        assertEquals(0, liveTasks().size)
    }

    @Test fun threeLaterMovesAskOnce() = runTest {
        val id = runner.run(Action.AddTask("Call the printer", doOn = "2027-01-05")).ids.single()
        runner.run(Action.EditTask(id, doOn = "2027-01-06"))
        runner.run(Action.EditTask(id, doOn = "2027-01-07"))
        assertEquals(2, taskNow(id).putOff)
        assertEquals(0, asksOf(AskKind.SLIPPING_TASK).size)
        runner.run(Action.EditTask(id, doOn = "2027-01-08"))
        runner.run(Action.EditTask(id, doOn = "2027-01-09"))
        val asks = asksOf(AskKind.SLIPPING_TASK)
        assertEquals(1, asks.size)
        assertEquals("“Call the printer” has moved three times.", asks.single().title)
        assertEquals(4, taskNow(id).putOff)
    }

    @Test fun aChangeCanBeUndoneAndNoChangeIsNotLogged() = runTest {
        val id = runner.run(Action.AddTask("Call the printer")).ids.single()
        val changed = runner.run(Action.EditTask(id, minutes = 15))
        assertNull(runner.run(Action.EditTask(id, minutes = 15)).logId)
        runner.run(Action.UndoEntry(assertNotNull(changed.logId)))
        assertNull(taskNow(id).minutes)
    }

    @Test fun aSecondTickKeepsTheNextOneAsILeftIt() = runTest {
        val id = runner.run(Action.AddTask("Water the plants", dueOn = "2027-01-04", repeat = Repeat.WEEKLY)).ids.single()
        runner.run(Action.SetTaskState(id, TaskState.DONE))
        val next = Ids.from("repeat|$id")
        runner.run(Action.EditTask(next, text = "Water the herbs"))
        runner.run(Action.SetTaskState(id, TaskState.OPEN))
        runner.run(Action.SetTaskState(id, TaskState.DONE))
        assertEquals("Water the herbs", taskNow(next).text)
    }

    @Test fun aMonthlyTaskDoesNotCreepFromTheMonthsEnd() = runTest {
        clock.forward(hours = 24 * 60)   // 5 March 2027
        val id = runner.run(Action.AddTask("Pay rent", dueOn = "2027-01-31", repeat = Repeat.MONTHLY)).ids.single()
        runner.run(Action.SetTaskState(id, TaskState.DONE))
        assertEquals("2027-03-31", taskNow(Ids.from("repeat|$id")).dueOn)
    }

    @Test fun addingTheSameStepsTwiceAddsThemOnce() = runTest {
        val parent = runner.run(Action.AddTask("Pack the boxes")).ids.single()
        runner.run(Action.SplitTask(parent, listOf("Tape", "Label")))
        assertNull(runner.run(Action.SplitTask(parent, listOf("Tape", "Label"))).logId)
        assertEquals(3, liveTasks().size)
    }

    /** The clock stands on 4 January: a task with a day and a time reminds, and its reminder goes where the task goes. */
    @Test fun aTaskWithATimeReminds() = runTest {
        suspend fun waiting() = db.timer().many(androidx.room.RoomRawQuery("SELECT * FROM timer WHERE state = 'WAITING' AND deletedAt IS NULL") {}).map { it.fireAt }
        fun at(day: String): Long? = java.time.LocalDate.parse(day).atTime(10, 0).atZone(clock.zone()).toInstant().toEpochMilli()
        val made = runner.run(Action.AddTask("Call the bank", doOn = "2027-01-05", dueAt = "10:00"))
        assertEquals("Added a task: Call the bank · tomorrow at 10:00 · I'll remind you", made.line)
        assertEquals(listOf(at("2027-01-05")), waiting())
        runner.run(Action.EditTask(made.ids.single(), doOn = "2027-01-08"))
        assertEquals(listOf(at("2027-01-08")), waiting())
        runner.run(Action.EditTask(made.ids.single(), doOn = ""))
        assertEquals(emptyList(), waiting())
        val other = runner.run(Action.AddTask("Send the form", doOn = "2027-01-06", dueAt = "10:00"))
        runner.run(Action.UndoEntry(other.logId!!))
        assertEquals(emptyList(), waiting())
        // A deadline has its own notices.
        runner.run(Action.AddTask("Pay the fee", dueOn = "2027-01-06", dueAt = "10:00"))
        assertEquals(emptyList(), waiting())
    }

    @Test fun theLinesSayWhatThePrdSays() = runTest {
        val mine = runner.run(Action.AddTask("Pack the boxes", doOn = "2027-01-05"))
        assertEquals("Added a task: Pack the boxes · tomorrow", mine.line)
        assertEquals("Added a task: Send the form", runner.run(Action.AddTask("Send the form"), By.APP).line)
        val id = mine.ids.single()
        assertEquals("Moved: Pack the boxes", runner.run(Action.EditTask(id, doOn = "2027-01-06")).line)
        assertEquals("Changed a task", runner.run(Action.EditTask(id, minutes = 15)).line)
        assertEquals("Added 2 smaller steps", runner.run(Action.SplitTask(id, listOf("Tape", "Label"))).line)
        assertEquals("Added 1 smaller step", runner.run(Action.SplitTask(id, listOf("Tape", "Stack"))).line)
        assertEquals("Already added", runner.run(Action.SplitTask(id, listOf("Tape", "Label"))).line)
    }

    @Test fun aSettingThatIsNonsenseIsRefused() = runTest {
        for (bad in listOf("\"a model\"", "\"\"")) assertFailsWith<CantDo> { runner.run(Action.ChangeSetting("ai.model", bad)) }
        assertFailsWith<CantDo> { runner.run(Action.ChangeSetting("desktop.repo", "\"just-a-name\"")) }
        runner.run(Action.ChangeSetting("desktop.repo", "\"asha/copies\""))
        runner.run(Action.ChangeSetting("desktop.repo", "\"\""))
        runner.run(Action.ChangeSetting("ai.model", "\"z-ai/glm-5.3-flash\""))
    }

    @Test fun movingEarlierDoesNotCountAsSlipping() = runTest {
        val id = runner.run(Action.AddTask("Call the printer", doOn = "2027-01-09")).ids.single()
        runner.run(Action.EditTask(id, doOn = "2027-01-05"))
        assertEquals(0, taskNow(id).putOff)
    }

    @Test fun tickOfAWeeklyTaskMakesOneNextOneDueOnTheNextWeek() = runTest {
        val id = runner.run(Action.AddTask("Water the plants", dueOn = "2026-12-14", repeat = Repeat.WEEKLY)).ids.single()
        val tick = runner.run(Action.SetTaskState(id, TaskState.DONE))
        assertEquals(TaskState.DONE, taskNow(id).state)
        val next = taskNow(Ids.from("repeat|$id"))
        assertEquals("2027-01-11", next.dueOn)
        assertEquals(TaskState.OPEN, next.state)
        assertEquals(2, liveTasks().size)

        runner.run(Action.UndoEntry(assertNotNull(tick.logId)))
        assertNotNull(store.any(Tables.task, Ids.from("repeat|$id")))
        assertTrue(store.any(Tables.task, Ids.from("repeat|$id"))!!.deletedAt != null)
        assertEquals(TaskState.OPEN, taskNow(id).state)
    }

    @Test fun aTickStopsItsCountdownClearsMatchingNextStepAndCountsAsWork() = runTest {
        project("photo", "Photo book", nextStep = "Send the form")
        val id = runner.run(Action.AddTask("Send the FORM", projectId = "photo")).ids.single()
        store.write(By.ME, Action.BackUp) {
            did = "Started a countdown"
            put(Tables.timer, Timer(id = "t1", kind = TimerKind.COUNTDOWN, label = "Form", targetKind = Kind.TASK, targetId = id,
                state = TimerState.RUNNING, createdAt = 0))
        }
        runner.run(Action.SetTaskState(id, TaskState.DONE))
        assertEquals(TimerState.CANCELLED, assertNotNull(store.any(Tables.timer, "t1")).state)
        val p = assertNotNull(store.any(Tables.project, "photo"))
        assertNull(p.nextStep)
        assertEquals(clock.now(), p.lastWorkAt)
    }

    @Test fun theLastSubStepTicksItsParent() = runTest {
        val parent = runner.run(Action.AddTask("Pack the boxes")).ids.single()
        val steps = runner.run(Action.SplitTask(parent, listOf("Tape", "Label"))).ids
        assertEquals(2, steps.size)
        runner.run(Action.SetTaskState(steps[0], TaskState.DONE))
        assertEquals(TaskState.OPEN, taskNow(parent).state)
        runner.run(Action.SetTaskState(steps[1], TaskState.DONE))
        assertEquals(TaskState.DONE, taskNow(parent).state)
    }

    @Test fun splitNeedsTwoToFiveStepsAndAStepIsNotSplitAgain() = runTest {
        val parent = runner.run(Action.AddTask("Pack the boxes")).ids.single()
        assertFailsWithMessage(Action.SplitTask(parent, listOf("Tape")))
        assertFailsWithMessage(Action.SplitTask(parent, listOf("a", "b", "c", "d", "e", "f")))
        val step = runner.run(Action.SplitTask(parent, listOf("Tape", "Label"))).ids.first()
        assertFailsWithMessage(Action.SplitTask(step, listOf("x", "y")))
    }

    private fun assertFailsWithMessage(action: Action) = runTest {
        val e = kotlin.runCatching { runner.run(action) }.exceptionOrNull()
        assertTrue(e is CantDo, "expected CantDo for $action, got $e")
    }
}
