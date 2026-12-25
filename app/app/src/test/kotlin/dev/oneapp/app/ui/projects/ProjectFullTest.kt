package dev.oneapp.app.ui.projects

import androidx.compose.ui.test.onRoot
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Screen
import dev.oneapp.app.ui.log.ProjectDelete
import dev.oneapp.app.ui.tasks.TimeLine
import dev.oneapp.app.ui.tasks.TimeSection
import dev.oneapp.app.ui.tasks.TimeState
import dev.oneapp.app.ui.timerOpens
import dev.oneapp.app.ui.today.TimerView
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.action.linkId
import dev.oneapp.data.query.ProjectCounts
import kotlinx.coroutines.delay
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
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipFile
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P1.1, the project's page put together: its timer, growth, and More, as pictures and on a real graph. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ProjectFullTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2027-01-04T10:00")
    private val graph by lazy { testGraph(clock) }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val photoBook = ProjectPage(
        loading = false, id = "p1", title = "Photo book",
        lines = listOf("Last here 2 days ago", "Next: order paper", "Open problem: the export cuts the edges"),
        next = NextLine("order paper", "Next: order paper", null),
        problems = listOf(ProblemLine("n1", "the export cuts the edges")),
        counts = ProjectCounts(decisions = 3, oldDecisions = 0, openTasks = 4, doneTasks = 0, notes = 14, findings = 0, minutes = 40),
    )
    private val grown = MoreState(
        loading = false, today = LocalDate.of(2027, 1, 4),
        timers = listOf(TimerView("t1", "order paper", "Photo book · 5 minutes so far", paused = false)),
        goal = GrowthLine("g1", "Print the photo book", "3 of 5 done"), habits = listOf(GrowthLine("h1", "Sort ten photos")),
        subjects = listOf(GrowthLine("s1", "Colour printing")),
    )

    @Test fun theRunningTimerStandsWhereTheNextCardStood() {
        val events = mutableListOf<MoreEvent>()
        compose.shot("project-full-light") { ProjectScreen(photoBook, more = grown, onMore = { events += it }) {} }
        compose.onNodeWithText("Photo book · 5 minutes so far").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Start").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Next: order paper").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Pause").performClick()
        compose.onNodeWithText("Stop").performClick()
        assertEquals(listOf(MoreEvent.Pause("t1"), MoreEvent.Stop("t1")), events)
        compose.onNodeWithText("Goal: Print the photo book").assertExists()
        compose.onNodeWithText("Habit: Sort ten photos").assertExists()
        compose.onNodeWithText("Study: Colour printing").assertExists()
        compose.checkRules()
    }
    @Test fun dark() = compose.shot("project-full-dark", dark = true) { ProjectScreen(photoBook, more = grown) {} }
    @Test fun largeText() = compose.shot("project-full-200", textSize = 2f) { ProjectScreen(photoBook, more = grown) {} }

    @Test fun nothingFromGrowthShowsNoGoalOrHabitLine() {
        compose.shot("project-full-plain") { ProjectScreen(photoBook, more = MoreState(loading = false)) {} }
        listOf("Goal", "Habit", "Study").forEach { assertTrue(compose.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().isEmpty(), it) }
        compose.onNodeWithText("Start").assertIsDisplayed()
    }

    @Test fun nothingIsDrawnUntilBothHalvesAreRead() {
        compose.setContent { ProjectScreen(photoBook, more = MoreState()) {} }
        assertTrue(compose.onAllNodesWithText("Photo book").fetchSemanticsNodes().isEmpty())
    }

    @Test fun timeIsTheTasksSection() {
        val time = TimeState(loading = false, totals = "40 minutes this month, 2 hours in all", entries = listOf(TimeLine("e1", "Monday, 4 January · 40 min", 40)))
        compose.setContent { ProjectScreen(photoBook, more = MoreState(loading = false), time = { TimeSection(time, {}, titled = false) }) {} }
        compose.onNodeWithText("Time").performClick()
        compose.onNodeWithText("Monday, 4 January · 40 min").assertExists()
        compose.onNodeWithText("Add time").assertExists()
        assertEquals(1, compose.onAllNodesWithText("Time").fetchSemanticsNodes().size)
    }

    private fun openMore(events: MutableList<MoreEvent> = mutableListOf(), more: MoreState = grown, launched: MutableList<Intent> = mutableListOf()) {
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    launched += contract.createIntent(ApplicationProvider.getApplicationContext(), input)
                }
            }
        }
        compose.setContent {
            dev.oneapp.app.ui.theme.OneTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { ProjectScreen(photoBook, more = more, onMore = { events += it }) {} }
            }
        }
        compose.onNodeWithText("More").performClick()
    }

    /** Passes when: Download asks for a place to save. */
    @Test fun downloadAsksForAPlaceToSave() {
        val launched = mutableListOf<Intent>()
        openMore(launched = launched)
        compose.onNodeWithText("Download").performScrollTo().performClick()
        val ask = launched.single()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, ask.action)
        assertEquals("application/zip", ask.type)
        assertEquals("Photo book 2027-01-04.zip", ask.getStringExtra(Intent.EXTRA_TITLE))
    }

    @Test fun addToItIsFolded() {
        openMore()
        listOf("Rename", "What it's for", "Look for opportunities", "Put to sleep", "Finish", "Drop", "Download", "Delete", "Settings of this project")
            .forEach { compose.onNodeWithText(it).assertExists() }
        assertTrue(compose.onAllNodesWithText("New goal").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Add to it").performScrollTo().performClick()
        listOf("New goal", "New habit", "New study subject", "Check back").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Check back").performScrollTo().performClick()
        compose.onNodeWithText("In two weeks").assertExists()
    }

    @Test fun deleteAsksFirst() {
        val events = mutableListOf<MoreEvent>()
        openMore(events, grown.copy(delete = ProjectDelete("p1", "Photo book", 14, emptyList(), false)))
        compose.onNodeWithText("Delete Photo book?").assertExists()
        compose.onNodeWithText("Its 14 notes stay.").assertExists()
    }

    @Test fun theListHasNewGoalAndNewHabitUnderMore() {
        val events = mutableListOf<ProjectsEvent>()
        compose.shot("projects-more") { ProjectsScreen(ProjectsState(loading = false)) { events += it } }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("New habit").assertExists()
        compose.onNodeWithText("New goal").performClick()
        compose.onNodeWithText("Add goal").assertExists()
    }

    private suspend fun waitUntil(check: suspend () -> Boolean) = withTimeout(10_000) { while (!check()) delay(20) }
    private suspend fun project(name: String = "Photo book") = graph.runner.run(Action.AddProject(name)).ids.single()
    private suspend fun MoreModel.until(check: (MoreState) -> Boolean) = withTimeout(10_000) { state.first { !it.loading && check(it) } }
    private suspend fun under(from: String, goal: String) = graph.store.get(Tables.link, linkId(from, goal, LinkRole.UNDER))?.state == LinkState.ACTIVE

    @Test fun startTurnsIntoATimerThatPausesAndStops() = runBlocking {
        val pid = project()
        graph.runner.run(Action.StartWork(pid))
        val model = MoreModel(graph, pid)
        val going = model.until { it.timers.isNotEmpty() }.timers.single()
        model.on(MoreEvent.Pause(going.id))
        model.until { it.timers.singleOrNull()?.paused == true }
        model.on(MoreEvent.Stop(going.id))
        model.until { it.timers.isEmpty() }
        Unit
    }

    /** H1.1 check 2: a second goal replaces the first. Undo of New goal takes the goal and the link back. */
    @Test fun aNewGoalHasTheProjectUnderIt() = runBlocking {
        val pid = project()
        val model = MoreModel(graph, pid)
        model.on(MoreEvent.NewGoal("Goal A"))
        val a = model.until { it.goal?.title == "Goal A" && it.undo != null }.goal!!
        model.on(MoreEvent.NewGoal("Goal B"))
        val b = model.until { it.goal?.title == "Goal B" }.goal!!
        assertTrue(under(pid, b.id))
        assertTrue(!under(pid, a.id))
        model.on(MoreEvent.Undo)
        waitUntil { graph.db.growthQueries().goals().first().map { it.title } == listOf("Goal A") }
        // The undo put the project back under the first goal.
        model.until { it.goal?.id == a.id }
        model.on(MoreEvent.SetGoal(null))
        model.until { it.goal == null }
        model.on(MoreEvent.SetGoal(a.id))
        model.until { it.goal?.id == a.id }
        Unit
    }

    @Test fun aNewHabitAndSubjectBelongToTheProject_andCheckBackWaits() = runBlocking {
        val pid = project()
        graph.runner.run(Action.AddHabit("Elsewhere"))
        val model = MoreModel(graph, pid)
        model.on(MoreEvent.NewHabit("Sort ten photos", 4, 7, ""))
        model.on(MoreEvent.NewSubject("Colour printing"))
        val state = model.until { it.habits.isNotEmpty() && it.subjects.isNotEmpty() }
        assertEquals(listOf("Sort ten photos"), state.habits.map { it.title })
        assertEquals(listOf("Colour printing"), state.subjects.map { it.title })
        model.on(MoreEvent.CheckBack(LocalDate.of(2027, 1, 18)))
        waitUntil { graph.db.taskQueries().timers().first().any { it.kind == TimerKind.CHECK_BACK && it.targetId == pid && it.label == "Photo book" } }
    }

    @Test fun deletingTakesTheNotesOnlyWhenAsked_andUndoBringsAllBack() = runBlocking {
        val pid = project()
        graph.runner.run(Action.AddNote("Paper is 170 g", projectId = pid, id = "n1"))
        val model = MoreModel(graph, pid)
        model.until { true }
        model.on(MoreEvent.AskDelete)
        model.until { it.delete != null }
        model.on(MoreEvent.SetDeleteNotes(true))
        model.on(MoreEvent.ConfirmDelete)
        waitUntil { graph.store.get(Tables.note, "n1") == null && graph.store.get(Tables.project, pid) == null }
        model.until { it.undo?.logId != null }
        model.on(MoreEvent.Undo)
        waitUntil { graph.store.get(Tables.note, "n1") != null && graph.store.get(Tables.project, pid) != null }
    }

    @Test fun withTheSwitchOffTheNotesStay() = runBlocking {
        val pid = project()
        graph.runner.run(Action.AddNote("Paper is 170 g", projectId = pid, id = "n1"))
        val model = MoreModel(graph, pid)
        model.on(MoreEvent.AskDelete)
        assertEquals(1, model.until { it.delete != null }.delete?.notes)
        model.on(MoreEvent.ConfirmDelete)
        model.until { it.undo?.logId != null }
        assertNull(graph.store.get(Tables.project, pid))
        assertNotNull(graph.store.get(Tables.note, "n1"))
        Unit
    }

    /** The pictures of More, open and unfolded. */
    @Test fun moreAsAPicture() = morePicture("project-full-more", dark = false, textSize = 1f)
    @Test fun moreDark() = morePicture("project-full-more-dark", dark = true, textSize = 1f)
    @Test fun moreLarge() = morePicture("project-full-more-200", dark = false, textSize = 2f)

    private fun morePicture(name: String, dark: Boolean, textSize: Float) {
        compose.mainClock.autoAdvance = true
        compose.shot(name, dark = dark, textSize = textSize) {
            MoreSheets(photoBook, grown, OpenSheet.MORE, {}, {}, {}) {}
        }
        compose.onNodeWithText("Add to it").performScrollTo().performClick()
        compose.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().captureRoboImage("build/shots/$name.png")
    }

    @Test fun downloadWritesTheProjectAndSaysSo() = runBlocking {
        val pid = project()
        graph.runner.run(Action.AddNote("Paper is 170 g", projectId = pid))
        val file = File.createTempFile("book", ".zip")
        val model = MoreModel(graph, pid)
        model.until { true }
        model.on(MoreEvent.Download(Uri.fromFile(file)))
        assertEquals(null, model.until { it.undo?.line == "Saved the file." }.undo?.logId)
        ZipFile(file).use { zip -> assertTrue(zip.size() > 0) }
        file.delete()
        Unit
    }

    @Test fun newGoalAndNewHabitFromTheList() = runBlocking {
        val model = ProjectsModel(graph)
        model.on(ProjectsEvent.NewGoal("Print the photo book"))
        model.on(ProjectsEvent.NewHabit("Sort ten photos", 4, 7, ""))
        waitUntil { graph.db.growthQueries().goals().first().size == 1 && graph.db.growthQueries().habits("2026-12-01").first().size == 1 }
    }

    /** A timer's notice opens its task or its project; Today when it belongs to nothing or that is gone. */
    @Test fun aTimersNoticeOpensWhatItBelongsTo() = runBlocking {
        val pid = project()
        val task = graph.runner.run(Action.AddTask("Call the printer", projectId = pid)).ids.single()
        val work = graph.runner.run(Action.StartWork(pid)).ids.single()
        val onTask = graph.runner.run(Action.SetReminder(clock.now() + 60_000, "Call", Kind.TASK, task)).ids.single()
        val alone = graph.runner.run(Action.SetReminder(clock.now() + 60_000, "Water")).ids.single()
        assertEquals(Route.ProjectOf(pid), timerOpens(graph, work))
        assertEquals(Route.OneThing(Kind.TASK, task), timerOpens(graph, onTask))
        assertEquals(Route.Today, timerOpens(graph, alone))
        assertEquals(Route.Today, timerOpens(graph, "nothing"))
        graph.runner.run(Action.Delete(Kind.PROJECT, pid))
        assertEquals(Route.Today, timerOpens(graph, work))
    }

    @Test fun theNoticesRouteGoesOnAndDoesNotStayBehind() {
        val (pid, timer) = runBlocking { project().let { it to graph.runner.run(Action.StartWork(it)).ids.single() } }
        val steps = mutableListOf<Any>()
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { Screen(Route.OneThing(Kind.TIMER, timer), graph, Nav(go = { steps += it }, back = { steps += "back" })) } }
        compose.waitUntil(10_000) { steps.size == 2 }
        assertEquals(listOf("back", Route.ProjectOf(pid)), steps)
    }

    /** The route draws the whole page from a real graph: the timer, the goal, and Time under its fold. */
    @Test fun theRouteShowsThePagePutTogether() {
        val pid = runBlocking {
            project().also {
                graph.runner.run(Action.SetNextStep(it, "order paper"))
                graph.runner.run(Action.StartWork(it))
                val goal = graph.runner.run(Action.AddGoal("Print the photo book", milestones = listOf("Pick"))).ids.single()
                graph.runner.run(Action.PutUnderGoal(goal, Kind.PROJECT, it))
                graph.runner.run(Action.AddTime(it, 40, "2027-01-04"))
            }
        }
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { Screen(Route.ProjectOf(pid), graph, Nav({}, {})) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Goal: Print the photo book").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Pause").assertExists()
        compose.onNodeWithText("Stop").assertExists()
        compose.onNodeWithText("Time").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Monday, 4 January · 40 min").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aHabitsLineSaysHowItStandsThisWeek() = runBlocking {
        val pid = project()
        graph.runner.run(Action.AddHabit("Sort ten photos", 4, 7, projectId = pid))
        val habit = graph.db.growthQueries().habits("2026-12-01").first().single()
        val model = MoreModel(graph, pid)
        assertTrue(model.until { it.habits.isNotEmpty() }.habits.single().end!!.startsWith("0 of the last 7 days."))
        graph.runner.run(Action.TickHabit(habit.id, "2027-01-04", true))
        model.until { it.habits.single().end!!.startsWith("1 of the last 7 days.") }
        Unit
    }

    @Test fun aHabitsLineIsDrawnUnderItsName() {
        val more = grown.copy(habits = listOf(GrowthLine("h1", "Sort ten photos", "1 of the last 7 days.")))
        compose.shot("project-full-habit") { ProjectScreen(photoBook, more = more) {} }
        compose.onNodeWithText("1 of the last 7 days.").performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/shots/project-full-habit.png")
    }
}
