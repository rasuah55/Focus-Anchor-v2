package dev.oneapp.app.notify

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import androidx.room.RoomRawQuery
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoticeReceiverTest {
    // A Monday; the Friday after it is the 8th.
    private val clock = TestClock("2027-01-04T09:00")
    private val graph = testGraph(clock)
    private val manager get() = graph.context.getSystemService(NotificationManager::class.java)

    @After fun close() = graph.db.close()

    private fun shown(): Notification = shadowOf(manager).allNotifications.single()
    private fun title() = shown().extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun buttons(): List<String> = shown().actions.orEmpty().map { it.title.toString() }
    private fun intent(button: String): Intent = shadowOf(shown().actions.single { it.title == button }.actionIntent).savedIntent
    private suspend fun tap(button: String) = tapped(graph, intent(button))
    private suspend fun task(id: String) = graph.store.get(Tables.task, id)!!
    private suspend fun logs() = graph.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log"))

    private suspend fun addTask(projectId: String? = null): String =
        graph.runner.run(Action.AddTask("Order the paper", projectId = projectId, doOn = "2027-01-04", dueOn = "2027-01-08")).ids.single()

    private suspend fun announce(id: String, sensitive: Boolean = false) =
        graph.notifier.deadlines(listOf(Due(DueKind.TASK, id, "Order the paper", LocalDate.parse("2027-01-05"), sensitive)))

    @Test fun theReceiverIsNotExported() {
        val info = graph.context.packageManager.getReceiverInfo(ComponentName(graph.context, NoticeReceiver::class.java), 0)
        assertFalse(info.exported)
    }

    @Test fun doneTappedTwiceFinishesTheTaskOnceWithOneLogEntry() = runTest {
        val id = addTask()
        announce(id)
        assertEquals(listOf("Done", "Tomorrow"), buttons())
        val done = intent("Done")
        val before = logs().size

        tapped(graph, done)
        tapped(graph, done)

        assertEquals(TaskState.DONE, task(id).state)
        assertEquals(before + 1, logs().size)
        assertEquals("Done: Order the paper", title())
        assertEquals(listOf("Undo"), buttons())
        assertEquals(10_000L, shown().timeoutAfter)
    }

    @Test fun tomorrowMovesTheDayAndLeavesTheDeadlineAndUndoPutsItBack() = runTest {
        val id = addTask()
        announce(id)
        tap("Tomorrow")

        assertEquals("2027-01-05", task(id).doOn)
        assertEquals("2027-01-08", task(id).dueOn)
        assertEquals("Tomorrow: Order the paper", title())

        tap("Undo")
        assertEquals("2027-01-04", task(id).doOn)
        assertEquals("2027-01-08", task(id).dueOn)
        assertEquals("Undone", title())
        assertEquals(emptyList(), buttons())
        assertEquals(10_000L, shown().timeoutAfter)
    }

    @Test fun aTaskDeletedSinceChangesNothingAndSaysSo() = runTest {
        val id = addTask()
        announce(id)
        val done = intent("Done")
        val tomorrow = intent("Tomorrow")
        graph.runner.run(Action.Delete(Kind.TASK, id))
        val before = logs().size

        for (button in listOf(done, tomorrow)) {
            tapped(graph, button)
            assertEquals("That isn't there any more.", title())
            assertEquals(emptyList(), buttons())
        }
        assertEquals(before, logs().size)
        assertEquals(TaskState.OPEN, graph.store.any(Tables.task, id)!!.state)
    }

    @Test fun aTaskFinishedInTheAppIsNotMoved() = runTest {
        val id = addTask()
        announce(id)
        graph.runner.run(Action.SetTaskState(id, TaskState.DONE))
        tap("Tomorrow")

        assertEquals("2027-01-04", task(id).doOn)
        assertEquals("Done: Order the paper", title())
        assertEquals(emptyList(), buttons())
    }

    @Test fun onASensitiveTaskTheButtonsStayAndTheWordsDoNot() = runTest {
        graph.store.write(By.ME, Action.AddProject("Secret plan")) {
            did = "Started Secret plan"
            put(Tables.project, Project(id = "secret", title = "Secret plan", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        val id = addTask("secret")
        graph.runner.run(Action.TagSensitive(Kind.PROJECT, "secret", true))
        announce(id, sensitive = true)
        assertEquals(listOf("Done", "Tomorrow"), buttons())

        tap("Done")
        assertEquals("Done", title())
        assertNull(shown().extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(TaskState.DONE, task(id).state)
    }

    @Test fun eachThingHasItsOwnButtons() {
        fun button(press: Press, id: String) = noticeButton(graph.context, Tap(press, id, "due:TASK:$id"))
        assertNotEquals(button(Press.DONE, "a"), button(Press.DONE, "b"))
        assertNotEquals(button(Press.DONE, "a"), button(Press.TOMORROW, "a"))
    }

    @Test fun aHabitHasDoneForTheDayItWasRemindedOf() = runTest {
        val id = graph.runner.run(Action.AddHabit("Read 20 pages", remindAt = "21:00")).ids.single()
        clock.set("2027-01-04T21:00")
        graph.notifier.habit(id, "Read 20 pages", sensitive = false)
        assertEquals(listOf("Done"), buttons())
        val done = intent("Done")
        val before = logs().size

        clock.set("2027-01-05T00:30")
        tapped(graph, done)
        tapped(graph, done)

        assertEquals("2027-01-04", graph.store.get(Tables.habitDay, "$id:2027-01-04")!!.day)
        assertEquals(before + 1, logs().size)
        assertEquals("Done: Read 20 pages", title())
        tap("Undo")
        assertNull(graph.store.get(Tables.habitDay, "$id:2027-01-04"))
    }

    @Test fun aMissedReminderAboutATaskHasItsButtons() = runTest {
        val id = addTask()
        graph.notifier.missed("tm1", "Order the paper", clock.now() - 2 * 3_600_000, sensitive = false, taskId = id)
        assertEquals(listOf("Done", "Tomorrow"), buttons())
        tap("Done")
        assertEquals(TaskState.DONE, task(id).state)
        assertEquals("Done: Order the paper", title())
    }

    @Test fun aNoticeAboutSeveralDatesHasNoButtons() = runTest {
        val day = LocalDate.parse("2027-01-05")
        graph.notifier.deadlines(listOf(Due(DueKind.TASK, "a", "A", day), Due(DueKind.TASK, "b", "B", day)))
        assertEquals(emptyList(), buttons())
    }
}
