package dev.oneapp.app.ui.projects

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Back
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.UpdateKind
import dev.oneapp.data.query.ProjectCounts
import dev.oneapp.data.work.InShort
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
import kotlin.test.assertEquals

/** P2.1, P2.3 and P3.1 as pictures and as words: the page of Photo book, the empty page, and the sample line on a real graph. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ProjectScreenTest {
    @get:Rule val compose = createComposeRule()

    private val graph by lazy { testGraph(TestClock()) }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val photoBook = ProjectPage(
        loading = false, id = "p1", title = "Photo book",
        lines = listOf("Last here 2 days ago", "Next: order paper", "Open problem: the export cuts the edges"),
        next = NextLine("order paper", "Next: order paper", null),
        problems = listOf(ProblemLine("n1", "the export cuts the edges")),
        counts = ProjectCounts(decisions = 3, oldDecisions = 0, openTasks = 4, doneTasks = 0, notes = 14, findings = 0, minutes = 0),
    )

    private fun page(lines: List<String>, next: NextLine) = ProjectPage(loading = false, id = "p3", title = "Balcony garden", lines = lines, next = next)

    /** P2.3, the block of the sheet: the four tiers, each with its lines in their order. */
    @Test fun nowTier() = picture("project-now", page(listOf("Next: order two more clay pots"), NextLine("order two more clay pots", "Next: order two more clay pots", null)))
    @Test fun shortTier() = picture("project-short", page(
        listOf("Last here 6 days ago", "Next: order two more clay pots", "Due 29 December: Order soil"),
        NextLine("order two more clay pots", "Next: order two more clay pots", null)))
    @Test fun mediumTier() = picture("project-medium", page(
        listOf("Last here 1 December, 3 weeks ago", "You finished: \"Line the planters\"", "Maybe next: Order soil", "a guess, from your tasks", "4 open tasks, 11 done"),
        NextLine("Order soil", "Maybe next: Order soil", "a guess, from your tasks")))
    @Test fun longTier() = picture("project-long", page(
        listOf("Last here 24 July, 5 months ago", "You wrote: \"Basil is fine, the mint died in the plastic pot\"", "Next: move the mint to clay · written 24 July",
            "For: herbs I can cook with all year", "Changed since: GreenDrop kit discontinued (3 October, greendrop.in)",
            "Decided: GreenDrop for watering (10 June). No reason written.", "Decided: Clay pots, not plastic, because it cracked (2 June)", "3 open tasks, 9 done"),
        NextLine("move the mint to clay", "Next: move the mint to clay · written 24 July", null)))

    private fun picture(name: String, page: ProjectPage) {
        compose.shot(name) { ProjectScreen(page) {} }
        page.lines.filterNot { it == page.next?.guess }.forEach { compose.onNodeWithText(it).assertExists() }
        compose.checkRules()
    }

    @Test fun theSideBranchIsOfferedWithItsTwoButtons() {
        val offer = SplitOffer("a1", "Make \"Drip irrigation\" its own project?", "24 notes here are about it.", "Drip irrigation", listOf("n1" to "drip irrigation kit"), emptyList())
        val events = mutableListOf<ProjectEvent>()
        compose.shot("project-split") { ProjectScreen(photoBook.copy(split = offer)) { events += it } }
        compose.onNodeWithText("24 notes here are about it.").assertIsDisplayed()
        compose.onNodeWithText("Keep it here").performClick()
        assertEquals(listOf<ProjectEvent>(ProjectEvent.KeepBranch("a1")), events)
    }

    @Test fun light() {
        compose.shot("project-light") { ProjectScreen(photoBook) {} }
        compose.checkRules()
    }
    @Test fun dark() = compose.shot("project-dark", dark = true) { ProjectScreen(photoBook) {} }
    @Test fun largeText() = compose.shot("project-200", textSize = 2f) { ProjectScreen(photoBook) {} }

    @Test fun theNextStepAndTheProblemHaveTheirWords() {
        compose.setContent { ProjectScreen(photoBook) {} }
        compose.onNodeWithText("Next: order paper").assertIsDisplayed()
        compose.onNodeWithText("Start").assertIsDisplayed()
        compose.onNodeWithText("Open problem: the export cuts the edges").assertIsDisplayed()
        compose.onNodeWithText("Solved").assertIsDisplayed()
        compose.onNodeWithText("Notes").assertExists()
    }

    /** P17: a cut line opens on a tap; "In short" says who wrote it. */
    @Test fun aCutLineOpensAndAiIsNamed() {
        val cut = "Open problem: the export cuts the…"
        val page = photoBook.copy(lines = listOf(cut), problems = emptyList(), next = null, whole = mapOf(cut to "Open problem: the export cuts the edges"),
            inShort = InShort(Back("You ordered paper.", "Order ink", true, null), offer = true))
        val events = mutableListOf<ProjectEvent>()
        compose.shot("project-in-short", textSize = 2f) { ProjectScreen(page) { events += it } }
        compose.onNodeWithText(cut).performClick()
        compose.onNodeWithText("Open problem: the export cuts the edges").assertIsDisplayed()
        compose.onNodeWithText("Written by AI").assertExists()
        compose.onNodeWithText("Maybe next: Order ink").assertExists()
        compose.onNodeWithText("Use AI for this").performClick()
        assertEquals(listOf<ProjectEvent>(ProjectEvent.UseAi), events)
        compose.checkRules()
    }

    @Test fun solvedSaysWhichProblem() {
        val events = mutableListOf<ProjectEvent>()
        compose.setContent { ProjectScreen(photoBook) { events += it } }
        compose.onNodeWithText("Solved").performClick()
        assertEquals(listOf<ProjectEvent>(ProjectEvent.Solved(ProblemLine("n1", "the export cuts the edges"))), events)
    }

    @Test fun anEmptyProjectSaysWhereToStart() {
        compose.shot("project-empty") { ProjectScreen(ProjectPage(loading = false, id = "p2", title = "Sell prints")) {} }
        compose.onNodeWithText("Nothing here yet. Add a line about where it stands.").assertIsDisplayed()
        compose.checkRules()
    }

    /** P3.1's sample on a real graph: one line, filed under the project; its effects are the problem and the finished task. */
    @Test fun theSampleLineShowsBothParts() = runBlocking {
        val pid = graph.runner.run(Action.AddProject("Photo book")).ids.single()
        graph.runner.run(Action.AddTask("Write the intro", projectId = pid))
        val model = ProjectModel(graph, pid)
        model.on(ProjectEvent.AddLine("finished the intro, stuck on the chart"))
        val page = withTimeout(5_000) { model.state.first { it.problems.isNotEmpty() && it.looksFinished.isNotEmpty() } }
        assertEquals(listOf("stuck on the chart"), page.problems.map { it.part })
        assertEquals(listOf("Write the intro"), page.looksFinished.map { it.text })
        val dao = graph.db.projectQueries()
        assertEquals(TaskState.OPEN, dao.tasks(pid).single().state)
        assertEquals(UpdateKind.PROBLEM, dao.notes(pid).single().updateKind)
        assertEquals(0, dao.decisions(pid).size)
        assertEquals(null, dao.project(pid)!!.nextStep)
    }

    /** P1.2 check 2 for the open: a sleeper that is opened wakes by the app, and the old "last here" date stays. */
    @Test fun openingASleeperWakesIt() = runBlocking {
        val pid = graph.runner.run(Action.AddProject("Balcony garden")).ids.single()
        graph.runner.run(Action.SetProjectState(pid, ProjectState.ASLEEP))
        val before = graph.db.projectQueries().project(pid)!!.lastWorkAt
        ProjectModel(graph, pid)
        withTimeout(5_000) { graph.db.projectQueries().page(pid).first { it?.state == ProjectState.ACTIVE } }
        assertEquals(before, graph.db.projectQueries().project(pid)!!.lastWorkAt)
    }
}
