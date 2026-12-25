package dev.oneapp.app.ui.parts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.tasks.NextModel
import dev.oneapp.app.ui.tasks.TaskDetail
import dev.oneapp.app.ui.tasks.TaskLink
import dev.oneapp.app.ui.tasks.TaskRow
import dev.oneapp.app.ui.tasks.TasksEvent
import dev.oneapp.app.ui.tasks.TasksModel
import dev.oneapp.app.ui.tasks.TasksScreen
import dev.oneapp.app.ui.tasks.TasksState
import dev.oneapp.app.ui.tasks.TimeEvent
import dev.oneapp.app.ui.tasks.TimeModel
import dev.oneapp.app.ui.timerOpens
import dev.oneapp.app.ui.today.CheckBackView
import dev.oneapp.app.ui.today.RungView
import dev.oneapp.app.ui.today.TodayEvent
import dev.oneapp.app.ui.today.TodayModel
import dev.oneapp.app.ui.today.TodayScreen
import dev.oneapp.app.ui.today.TodayState
import dev.oneapp.app.work.AlarmPlanner
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** RO-T1: reminders I can see, move and take away. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class RemindersTest {
    @get:Rule val compose = createComposeRule()
    private val clock = TestClock("2027-01-04T07:30")      // a Monday
    private val graph = testGraph(clock)

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun at(local: String) = TestClock(local).now()
    private fun run(action: Action) = runBlocking { graph.runner.run(action) }
    private fun put(block: suspend dev.oneapp.data.Store.Tx.() -> Unit) { runBlocking { graph.store.write(By.ME, Action.CheckNow()) { did = "Set up"; block() } } }
    private fun project(id: String, title: String, state: ProjectState = ProjectState.ACTIVE, lastWork: Long = 0) =
        Project(id = id, title = title, state = state, stateSince = 0, lastWorkAt = lastWork, createdAt = 0, updatedAt = 0)
    private fun finding(id: String, state: FindingState) = Finding(id = id, kind = FindingKind.NEWS, title = "Gold price rises", what = "It rose.", foundAt = clock.now(), state = state)
    private fun <T> await(flow: kotlinx.coroutines.flow.StateFlow<T>, met: (T) -> Boolean): T = runBlocking { withTimeout(30_000) { flow.first(met) } }
    private fun nextRing() = runBlocking { AlarmPlanner.times(dev.oneapp.app.work.PlanInput(clock.now(), clock.zone(), graph.alarmPlanner.ringable(), emptyList(), emptyList(),
        java.time.LocalTime.of(8, 0), 60, java.time.LocalTime.of(22, 0), java.time.LocalTime.of(7, 0))) }
        .firstOrNull { it.moment == dev.oneapp.app.work.Moment.RING }?.at

    @Test fun aReminderAboutNothingIsOnTasksMovedAndTakenAway() {
        run(Action.SetReminder(at("2027-01-08T09:00"), "call mum"))
        val model = TasksModel(graph)
        val one = await(model.state) { it.reminders.size == 1 }.reminders.single()
        assertEquals("call mum" to "Reminder on Friday at 09:00", one.label to one.line)
        model.on(TasksEvent.MoveReminder(one.timerId, at("2027-01-09T10:00")))
        await(model.state) { it.reminders.singleOrNull()?.line == "Reminder on Saturday at 10:00" }
        assertEquals(at("2027-01-09T10:00"), nextRing(), "it rings then and not on Friday")
        model.on(TasksEvent.TakeAway(one.timerId))
        await(model.state) { it.reminders.isEmpty() && it.undo != null }
        assertNull(nextRing())
        model.on(TasksEvent.Undo)
        await(model.state) { it.reminders.size == 1 }
        assertEquals(at("2027-01-09T10:00"), nextRing())
    }

    @Test fun remindMeOnANoteRingsOpensItAndGoesWithIt() {
        val note = run(Action.AddNote("Paint the shelf")).ids.first()
        val model = RemindersModel(graph, Kind.NOTE, note)
        model.on(ReminderEvent.RemindAt("Paint the shelf", at("2027-01-04T09:00")))
        val row = await(model.state) { it.rows.size == 1 }.rows.single()
        assertEquals("Reminder on Monday at 09:00", row.line)
        assertEquals(at("2027-01-04T09:00"), nextRing())
        assertEquals(Route.NoteOf(note), runBlocking { timerOpens(graph, row.timerId) })
        val deleted = assertNotNull(run(Action.Delete(Kind.NOTE, note)).logId)
        assertNull(nextRing())
        assertEquals(emptyList(), runBlocking { reminderViews(graph, graph.db.taskQueries().timers().first()) })
        run(Action.UndoEntry(deleted))
        assertEquals(at("2027-01-04T09:00"), nextRing())
        assertEquals(1, runBlocking { reminderViews(graph, graph.db.taskQueries().timers().first()) }.size)
    }

    @Test fun aCheckBackOnWhatIDismissedOrDeletedDoesNotStand() {
        put {
            put(Tables.finding, finding("f1", FindingState.DISMISSED))
            put(Tables.finding, finding("f2", FindingState.NEW))
        }
        listOf("f1", "f2", "nothing").forEach { run(Action.CheckBack("2027-01-04", Kind.FINDING, it, it)) }
        val model = TodayModel(graph)
        assertEquals(listOf("Check back: f2"), await(model.state) { !it.loading }.checkBacks.map { it.label })
    }

    @Test fun laterFromTodaySetsItAgain() {
        val id = run(Action.SetReminder(at("2027-01-04T09:00"), "call mum")).ids.single()
        clock.set("2027-01-04T14:20")
        runBlocking { graph.runner.run(Action.StopTimer(id), By.APP) }
        val model = TodayModel(graph)
        await(model.state) { it.rung.size == 1 }
        model.on(TodayEvent.Later(id, at("2027-01-04T15:20")))
        await(model.state) { !it.loading && it.rung.isEmpty() }
        assertEquals(at("2027-01-04T15:20"), nextRing())
    }

    @Test fun tenRungRemindersShowThreeAndSevenMore() {
        val rung = (1..10).map { RungView("r$it", "This was for 14:00: Thing $it") }
        compose.shot("today-rung") { TodayScreen(TodayState(loading = false, title = "Ten things rang.", rung = rung), {}, {}) }
        compose.onAllNodesWithText("Done").assertCountEquals(3)
        compose.onAllNodesWithText("Later").assertCountEquals(3)
        compose.onAllNodesWithText("Open").assertCountEquals(0)
        compose.checkRules()
        compose.onNodeWithText("7 more").performScrollTo().performClick()
        compose.onAllNodesWithText("Done").assertCountEquals(10)
    }

    @Test fun aRungReminderAboutSomethingOpensItAndCheckBacksFold() {
        var went: Route? = null
        val state = TodayState(loading = false, title = "One thing rang.", rung = listOf(RungView("r", "This was for 14:00: Shelf", Kind.NOTE, "n1")),
            checkBacks = (1..5).map { CheckBackView("c$it", "Check back: $it", null, null) })
        compose.shot("today-rung-200", textSize = 2f) { TodayScreen(state, {}, { went = it }) }
        compose.onNodeWithText("Open").performScrollTo().performClick()
        assertEquals<Route?>(Route.NoteOf("n1"), went)
        compose.onNodeWithText("2 more").assertExists()
    }

    @Test fun laterHasItsFourChoices() {
        val events = mutableListOf<TodayEvent>()
        val state = TodayState(loading = false, title = "One thing rang.", nowMs = at("2027-01-04T14:20"), zone = clock.zone(), rung = listOf(RungView("r", "This was for 14:00: Shelf")))
        compose.setContent { TodayScreen(state, { events += it }, {}) }
        compose.onNodeWithText("Later").performClick()
        listOf("This evening", "Tomorrow morning", "Pick a time").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("In an hour").performClick()
        assertEquals<List<TodayEvent>>(listOf(TodayEvent.Later("r", at("2027-01-04T15:20"))), events)
    }

    @Test fun inACatchUpOldRemindersAreOneLine() {
        val rung = (1..5).map { RungView("r$it", "This was for 1 January, 14:00: Thing $it", old = true) }
        compose.shot("today-rang-away", dark = true) { TodayScreen(TodayState(loading = false, title = "Welcome back.", catchUp = true, rung = rung), {}, {}) }
        compose.onAllNodesWithText("Done").assertCountEquals(0)
        compose.onNodeWithText("Five reminders rang while you were away").performClick()
        compose.onAllNodesWithText("Done").assertCountEquals(5)
    }

    @Test fun aThingsLineOpensMoveItAndTakeItAway() {
        val events = mutableListOf<ReminderEvent>()
        val state = RemindersState(listOf(ReminderView("t", false, "Reminder on Friday at 14:00", "Shelf", at("2027-01-08T14:00"))), at("2027-01-04T07:30"), clock.zone())
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { ThingReminders(state) { events += it } } }
        compose.onNodeWithText("Reminder on Friday at 14:00").performClick()
        compose.onNodeWithText("Move it").assertIsDisplayed()
        compose.onNodeWithText("Take it away").performClick()
        assertEquals<List<ReminderEvent>>(listOf(ReminderEvent.TakeAway("t")), events)
    }

    @Test fun tasksEndsWithTheReminders() {
        val state = TasksState(loading = false, nowMs = at("2027-01-04T07:30"), zone = clock.zone(), reminders = listOf(
            ReminderView("a", false, "Reminder on Friday at 09:00", "call mum", at("2027-01-08T09:00")),
            ReminderView("b", true, "Check back on 18 January", "Balcony garden", at("2027-01-18T12:00")),
            ReminderView("c", false, "Reminder on 1 February at 10:00", "Pay the rent", at("2027-02-01T10:00"))),
            open = "t", soon = listOf(TaskRow("t", "t", "p", "Send the form", "Due tomorrow", null, step = false, red = false)),
            detail = TaskDetail("t", "Send the form", false, emptyList(), emptyList(), from = TaskLink("From your note of 2 June", Kind.NOTE, "n"),
                project = TaskLink("Photo book", Kind.PROJECT, "p")))
        val went = mutableListOf<Route>()
        compose.shot("tasks-reminders") { TasksScreen(state, {}, go = { went += it }) }
        compose.onNodeWithText("From your note of 2 June").performClick()
        compose.onNodeWithText("Photo book").performClick()
        assertEquals(listOf(Route.NoteOf("n"), Route.ProjectOf("p")), went)
        compose.onNodeWithText("Reminders · 3").performScrollTo().performClick()
        compose.onNodeWithText("call mum").performScrollTo().assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun anOpenTaskSaysWhereItCameFrom() {
        put { put(Tables.project, project("p", "Photo book")) }
        val note = run(Action.AddNote("Send the form")).ids.first()
        val task = run(Action.AddTask("Send the form", projectId = "p", fromKind = Kind.NOTE, fromId = note)).ids.first()
        val model = TasksModel(graph, focus = task)
        val detail = assertNotNull(await(model.state) { it.detail != null }.detail)
        assertEquals("From your note of 4 January", detail.from?.text)
        assertEquals(TaskLink("Photo book", Kind.PROJECT, "p"), detail.project)
    }

    @Test fun theProjectListStartsWithThisWeeksAndAsleepIsFolded() {
        val projects = (1..40).map { project("p$it", "Project $it", lastWork = it.toLong()) } +
            project("s", "Sleeper", ProjectState.ASLEEP, lastWork = 99) + project("d", "Dropped", ProjectState.DROPPED, lastWork = 100) +
            project("f", "Finished", ProjectState.FINISHED, lastWork = 101)
        val choices = projectChoices(projects)
        assertEquals(listOf("p40", "p39", "p38"), choices.take(3).map { it.id })
        assertEquals("s", choices.last().id)
        assertEquals(41, choices.size)
        compose.shot("project-choices") {
            androidx.compose.foundation.layout.Column { ProjectChoices(choices) { some -> some.take(3).forEach { Line(it.title, {}) } } }
        }
        compose.onNodeWithText("Search").assertExists()
        compose.onAllNodesWithText("Sleeper").assertCountEquals(0)
        compose.onNodeWithText("Asleep").performClick()
        compose.onNodeWithText("Sleeper").assertExists()
    }

    @Test fun withAllProjectsAsleepAFindingCanStillBeLinked() {
        var linked: List<String>? = null
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { LinkSheet(emptyList(), {}, listOf("s" to "Balcony garden")) { linked = it } } }
        compose.onAllNodesWithText("Search").assertCountEquals(0)
        compose.onNodeWithText("Balcony garden").performClick()
        compose.onNodeWithText("Link it").performClick()
        assertEquals<List<String>?>(listOf("s"), linked)
        put { put(Tables.project, project("s", "Balcony garden", ProjectState.ASLEEP)); put(Tables.finding, finding("f", FindingState.NEW)) }
        run(Action.LinkFinding("f", listOf("s")))
        assertEquals(ProjectState.ASLEEP, runBlocking { graph.store.get(Tables.project, "s") }?.state)
    }

    @Test fun loggedTimeCanBeMovedToAnotherDay() {
        put { put(Tables.project, project("p", "Photo book")) }
        val entry = run(Action.AddTime("p", 30, "2027-01-04")).ids.single()
        val model = TimeModel(graph, "p")
        model.on(TimeEvent.Change(entry, 40, LocalDate.parse("2027-01-02")))
        runBlocking { withTimeout(30_000) { model.state.first { it.entries.singleOrNull()?.day == LocalDate.parse("2027-01-02") } } }
    }
}
