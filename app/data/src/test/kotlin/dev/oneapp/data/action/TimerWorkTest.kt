package dev.oneapp.data.action

import kotlin.test.assertFailsWith
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.at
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
import kotlin.test.assertTrue
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimerWorkTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(TaskActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun project(id: String, title: String) = store.write(By.ME, Action.AddProject(title)) {
        did = "Started $title"
        put(Tables.project, Project(id = id, title = title, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
    }

    private suspend fun timer(id: String): Timer = assertNotNull(store.any(Tables.timer, id))

    /** The time entry a timer makes: its id is fixed, so an undone one is found too. */
    private suspend fun entryOf(timerId: String): TimeEntry? = store.any(Tables.timeEntry, Ids.from("time|$timerId"))

    private suspend fun liveEntries(): List<TimeEntry> {
        var out = emptyList<TimeEntry>()
        store.quiet { out = many(Tables.timeEntry, "SELECT * FROM time_entry WHERE deletedAt IS NULL") }
        return out
    }

    @Test fun aPausedCountdownResumedAnHourLaterFiresTwelveMinutesAfterResume() = runTest {
        val id = runner.run(Action.StartCountdown(25, "Tea")).ids.single()
        clock.forward(minutes = 13)
        runner.run(Action.PauseTimer(id))
        assertEquals(TimerState.PAUSED, timer(id).state)
        assertEquals(12 * 60_000L, timer(id).leftMs)
        clock.forward(hours = 1)
        runner.run(Action.ResumeTimer(id))
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(clock.now() + 12 * 60_000L, timer(id).fireAt)
    }

    @Test fun workFromHalfPastElevenToHalfPastMidnightIsSixtyMinutesOnThatDay() = runTest {
        project("book", "Photo book")
        clock.set("2027-01-04T23:30")
        val id = runner.run(Action.StartWork("book")).ids.single()
        clock.forward(hours = 1)
        val stop = runner.run(Action.StopTimer(id))
        assertEquals("Stopped. 60 minutes on Photo book", stop.line)
        val entry = assertNotNull(entryOf(id))
        assertEquals(60, entry.minutes)
        assertEquals("2027-01-04", entry.day)
        assertEquals("book", entry.projectId)
        assertEquals(TimerState.DONE, timer(id).state)
    }

    @Test fun aStopAfterFortySecondsKeepsNoTime() = runTest {
        project("book", "Photo book")
        val id = runner.run(Action.StartWork("book")).ids.single()
        clock.set("2027-01-04T10:00:40")
        runner.run(Action.StopTimer(id))
        assertEquals(TimerState.DONE, timer(id).state)
        assertNull(entryOf(id))
        assertTrue(liveEntries().isEmpty())
    }

    @Test fun tickingATaskWithARunningCountdownStopsItAndKeepsTwelveMinutes() = runTest {
        project("photo", "Photo book")
        val task = runner.run(Action.AddTask("Send the form", projectId = "photo")).ids.single()
        val timerId = runner.run(Action.StartCountdown(25, "Form", Kind.TASK, task)).ids.single()
        clock.forward(minutes = 12)
        val tick = runner.run(Action.SetTaskState(task, TaskState.DONE))

        assertEquals(TaskState.DONE, assertNotNull(store.any(Tables.task, task)).state)
        assertEquals(TimerState.CANCELLED, timer(timerId).state)
        val entry = assertNotNull(entryOf(timerId))
        assertEquals(12, entry.minutes)
        assertEquals("photo", entry.projectId)
        assertEquals(task, entry.taskId)
        assertEquals(timerId, entry.timerId)
        assertEquals(12, liveEntries().single().minutes)

        runner.run(Action.UndoEntry(assertNotNull(tick.logId)))
        assertEquals(TaskState.STARTED, assertNotNull(store.any(Tables.task, task)).state)
        assertEquals(TimerState.RUNNING, timer(timerId).state)
        assertTrue(assertNotNull(entryOf(timerId)).deletedAt != null)
        assertTrue(liveEntries().isEmpty())
    }

    @Test fun tickingATaskWithAPausedCountdownKeepsTheFiveMinutesCountedBeforeThePause() = runTest {
        project("photo", "Photo book")
        val task = runner.run(Action.AddTask("Send the form", projectId = "photo")).ids.single()
        val timerId = runner.run(Action.StartCountdown(25, "Form", Kind.TASK, task)).ids.single()
        clock.forward(minutes = 5)
        runner.run(Action.PauseTimer(timerId))
        clock.forward(hours = 1)
        runner.run(Action.SetTaskState(task, TaskState.DONE))

        assertEquals(TimerState.CANCELLED, timer(timerId).state)
        assertEquals(5, assertNotNull(entryOf(timerId)).minutes)
    }

    @Test fun stoppingACountdownByHandKeepsTheMinutesAndUndoRunsItAgain() = runTest {
        project("book", "Photo book")
        val id = runner.run(Action.StartCountdown(25, "Tea", Kind.PROJECT, "book")).ids.single()
        clock.forward(minutes = 10)
        val stop = runner.run(Action.StopTimer(id))
        assertEquals(TimerState.DONE, timer(id).state)
        assertEquals(10, assertNotNull(entryOf(id)).minutes)
        assertEquals(10, liveEntries().single().minutes)

        runner.run(Action.UndoEntry(assertNotNull(stop.logId)))
        assertEquals(TimerState.RUNNING, timer(id).state)
        assertEquals(clock.now() + 15 * 60_000L, timer(id).fireAt)
        assertTrue(liveEntries().isEmpty())
    }

    @Test fun anEndedCountdownStoppedByTheAppRingsAndCannotBeUndone() = runTest {
        project("book", "Photo book")
        val id = runner.run(Action.StartCountdown(25, "Tea", Kind.PROJECT, "book")).ids.single()
        clock.forward(minutes = 25)
        val stop = runner.run(Action.StopTimer(id), by = By.APP)
        assertEquals(TimerState.RANG, timer(id).state)
        assertEquals(25, assertNotNull(entryOf(id)).minutes)

        val undo = runner.run(Action.UndoEntry(assertNotNull(stop.logId)))
        assertEquals("That can't be undone any more", undo.line)
        assertEquals(TimerState.RANG, timer(id).state)
        assertEquals(25, assertNotNull(entryOf(id)).minutes)
    }

    @Test fun aWorkTimerPausesAndOnlyItsRunningTimeCounts() = runTest {
        project("book", "Photo book")
        val start = runner.run(Action.StartWork("book"))
        assertEquals("Started timing Photo book", start.line)
        val id = start.ids.single()
        clock.forward(minutes = 10)
        assertEquals("Paused", runner.run(Action.PauseTimer(id)).line)
        assertNull(runner.run(Action.PauseTimer(id)).logId)
        clock.forward(hours = 1)
        assertEquals("Going again", runner.run(Action.ResumeTimer(id)).line)
        clock.forward(minutes = 5)
        assertEquals("Stopped. 15 minutes on Photo book", runner.run(Action.StopTimer(id)).line)
    }

    @Test fun doneOnARungTimerFinishesItAndKeepsItsTimeOnce() = runTest {
        project("book", "Photo book")
        val id = runner.run(Action.StartCountdown(25, "Tea", Kind.PROJECT, "book")).ids.single()
        clock.forward(minutes = 25)
        runner.run(Action.StopTimer(id), by = By.APP)
        runner.run(Action.StopTimer(id))
        assertEquals(TimerState.DONE, timer(id).state)
        assertEquals(25, liveEntries().single().minutes)
    }

    @Test fun theLinesAreTheTables() = runTest {
        project("book", "Photo book")
        assertEquals("Started 25 minutes on Tea", runner.run(Action.StartCountdown(25, "Tea")).line)
        assertEquals("Reminder set for Friday, 14:00", runner.run(Action.SetReminder(clock.at(LocalDate.of(2027, 1, 8), LocalTime.of(14, 0)), "Call")).line)
        assertEquals("Check back on 18 January", runner.run(Action.CheckBack("2027-01-18", Kind.PROJECT, "book")).line)
        val add = runner.run(Action.AddTime("book", 25, "2027-01-04"))
        assertEquals("Added 25 minutes to Photo book", add.line)
        assertEquals("Changed time to 40 minutes", runner.run(Action.EditTime(add.ids.single(), 40)).line)
    }

    @Test fun aCountdownOutOfRangeIsRefused() = runTest {
        val refused = runCatching { runner.run(Action.StartCountdown(0, "Tea")) }.exceptionOrNull()
        assertEquals("A countdown is 1 to 1440 minutes.", (refused as? CantDo)?.message)
    }

    @Test fun aStopIsNotTakenBackBesideANewWorkTimerOfTheSameProject() = runTest {
        project("book", "Photo book")
        val first = runner.run(Action.StartWork("book")).ids.single()
        clock.forward(minutes = 10)
        val stop = runner.run(Action.StopTimer(first)).logId!!
        val second = runner.run(Action.StartWork("book")).ids.single()
        assertEquals("Already counting.", assertFailsWith<CantDo> { runner.run(Action.UndoEntry(stop)) }.message)
        assertEquals(TimerState.DONE, timer(first).state)
        assertEquals(10, liveEntries().single().minutes)

        // With the new one stopped, the old Stop can be taken back.
        runner.run(Action.StopTimer(second))
        assertEquals("Undone", runner.run(Action.UndoEntry(stop)).line)
        assertEquals(TimerState.RUNNING, timer(first).state)
        assertEquals(emptyList(), liveEntries())
    }
}
