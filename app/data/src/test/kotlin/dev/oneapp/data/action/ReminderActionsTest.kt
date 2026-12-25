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
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Moving a reminder or check back, taking it away, and Later (RO-T1). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderActionsTest {
    private val clock = TestClock("2027-01-04T14:20")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(TaskActions(), TimerActions(), CommonActions()))

    @After fun close() = db.close()

    private fun at(local: String) = TestClock(local).now()
    private suspend fun timer(id: String): Timer = assertNotNull(store.any(Tables.timer, id))
    private suspend fun reminder() = runner.run(Action.SetReminder(at("2027-01-08T09:00"), "call mum")).ids.single()
    private suspend fun refused(action: Action): String? = try { runner.run(action); null } catch (e: CantDo) { e.message }

    @Test fun aMoveIsOneLineWithUndoAndTwiceIsOnce() = runTest {
        val id = reminder()
        val moved = runner.run(Action.MoveReminder(id, at("2027-01-09T10:00")))
        assertEquals("Reminder moved to Saturday, 10:00", moved.line)
        assertEquals(at("2027-01-09T10:00"), timer(id).fireAt)
        assertNull(runner.run(Action.MoveReminder(id, at("2027-01-09T10:00"))).logId, "the same move again changes nothing")
        runner.run(Action.UndoEntry(assertNotNull(moved.logId)))
        assertEquals(at("2027-01-08T09:00"), timer(id).fireAt)
        runner.run(Action.MoveReminder(id, at("2027-01-09T10:00")))
        assertEquals(at("2027-01-09T10:00"), timer(id).fireAt)
    }

    @Test fun aPastTimeIsRefusedAndLeavesItAsItWas() = runTest {
        val id = reminder()
        assertEquals("That time has passed.", refused(Action.MoveReminder(id, clock.now())))
        assertEquals(at("2027-01-08T09:00"), timer(id).fireAt)
    }

    @Test fun laterMakesARungReminderWaitAgainAndUndoPutsItBack() = runTest {
        val id = reminder()
        clock.set("2027-01-08T09:00")
        runner.run(Action.StopTimer(id), By.APP)
        assertEquals(TimerState.RANG, timer(id).state)
        val later = runner.run(Action.MoveReminder(id, at("2027-01-08T10:00")))
        assertEquals(TimerState.WAITING to at("2027-01-08T10:00"), timer(id).state to timer(id).fireAt)
        runner.run(Action.UndoEntry(assertNotNull(later.logId)))
        assertEquals(TimerState.RANG, timer(id).state)
    }

    @Test fun laterOnACountdownThatRangMakesItAReminderAndARunningOneCantBeMoved() = runTest {
        val id = runner.run(Action.StartCountdown(5, "Tea")).ids.single()
        assertEquals("That can't be moved.", refused(Action.MoveReminder(id, at("2027-01-05T09:00"))))
        clock.forward(minutes = 5)
        runner.run(Action.StopTimer(id), By.APP)
        runner.run(Action.MoveReminder(id, at("2027-01-05T09:00")))
        assertEquals(TimerKind.REMINDER to TimerState.WAITING, timer(id).kind to timer(id).state)
    }

    @Test fun aReminderDoneMeanwhileStaysDone() = runTest {
        val id = reminder()
        runner.run(Action.StopTimer(id))
        assertNull(runner.run(Action.MoveReminder(id, at("2027-01-09T10:00"))).logId)
        assertEquals(TimerState.DONE, timer(id).state)
    }

    @Test fun takenAwayItIsGoneAndUndoSetsItAgain() = runTest {
        val id = reminder()
        val taken = runner.run(Action.Delete(Kind.TIMER, id))
        assertEquals("Took away the reminder", taken.line)
        assertNotNull(timer(id).deletedAt)
        assertEquals("That reminder is gone.", refused(Action.MoveReminder(id, at("2027-01-09T10:00"))))
        runner.run(Action.UndoEntry(assertNotNull(taken.logId)))
        assertNull(timer(id).deletedAt)
    }

    @Test fun aCheckBackMovesToAnotherDay() = runTest {
        store.write(By.ME, Action.AddProject("Photo book")) {
            did = "Started"
            put(Tables.project, Project(id = "book", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        val id = runner.run(Action.CheckBack("2027-01-18", Kind.PROJECT, "book", "Photo book")).ids.single()
        val moved = runner.run(Action.MoveReminder(id, at("2027-01-20T12:00")))
        assertEquals("Check back on 20 January", moved.line)
        assertEquals(TimerKind.CHECK_BACK to at("2027-01-20T12:00"), timer(id).kind to timer(id).fireAt)
    }
}
