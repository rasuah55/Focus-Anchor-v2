package dev.oneapp.app.ui.projects

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.DecisionState
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.TaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P1.3, P1.4 and P2.2 as pictures and as checks: the decision card, the sheets, and the "Passes when" of each, on a real graph. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ProjectSheetsTest {
    @get:Rule val compose = createComposeRule()

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() = Dispatchers.resetMain()

    private val standing = DecisionItem(
        "d1", "GreenDrop for watering", "instead of plastic", "because plastic cracked", "2 June",
        since = listOf("Since then: GreenDrop kit discontinued (3 October, greendrop.in)"),
    )

    @Test fun cardClosed() {
        compose.shot("decision-closed") { DecisionCard(standing, open = false, onTap = {}, on = {}, onChange = {}, onReplace = {}) }
        compose.onNodeWithText("GreenDrop for watering").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun cardOpenHasItsChangeAndSinceLine() {
        compose.setContent { DecisionCard(standing, open = true, onTap = {}, on = {}, onChange = {}, onReplace = {}) }
        compose.onNodeWithText("Since then: GreenDrop kit discontinued (3 October, greendrop.in)").assertIsDisplayed()
        compose.onNodeWithText("Replace").assertIsDisplayed()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Withdraw").assertIsDisplayed()
        compose.checkRules()
    }
    @Test fun cardDark() = compose.shot("decision-dark", dark = true) { DecisionCard(standing, open = true, onTap = {}, on = {}, onChange = {}, onReplace = {}) }
    @Test fun cardLarge() = compose.shot("decision-200", textSize = 2f) { DecisionCard(standing, open = true, onTap = {}, on = {}, onChange = {}, onReplace = {}) }

    @Test fun addSheetAsksOnlyWhatIChose() {
        compose.shot("sheet-add-decision") { DecisionSheet("Add a decision", "Save decision", onDismiss = {}) { } }
        compose.onNodeWithText("What did you choose?").assertIsDisplayed()
        compose.onNodeWithText("Save decision").performClick()
        compose.onNodeWithText("Write what you chose.").assertIsDisplayed()
    }

    @Test fun endSheetKeepsItOpenWithoutAReason() {
        compose.setContent { EndSheet("Finish Photo book", ProjectState.FINISHED, onDismiss = {}, onEnd = {}) }
        compose.onNodeWithText("Keep it open").assertIsDisplayed()
        compose.onNodeWithText("Finish it").assertIsDisplayed()
    }

    private suspend fun waitUntil(check: suspend () -> Boolean) = withTimeout(5_000) { while (!check()) delay(20) }

    /** P2.2 check 1: "Printly" alone is a decision, with no reason, and it leans on Printly. An empty choice is nothing. */
    @Test fun aChoiceNeedsOnlyItsWords() = runBlocking {
        val graph = testGraph(TestClock())
        val pid = graph.runner.run(Action.AddProject("Photo book")).ids.single()
        val dao = graph.db.projectQueries()
        val model = ProjectModel(graph, pid)
        model.on(ProjectEvent.AddDecision("Printly"))
        waitUntil { dao.decisions(pid).size == 1 }
        val d = dao.decisions(pid).single()
        assertEquals("Printly", d.choice)
        assertNull(d.reason)
        assertEquals(listOf("Printly"), d.leansOn)
        model.on(ProjectEvent.AddDecision(""))
        delay(100)
        assertEquals(1, dao.decisions(pid).size)
    }

    /** P2.2 check 2: a replacement keeps the old choice as replaced; withdrawing alone takes a choice back. */
    @Test fun replaceKeepsTheOldOne_andWithdrawTakesBackAlone() = runBlocking {
        val graph = testGraph(TestClock())
        val pid = graph.runner.run(Action.AddProject("Photo book")).ids.single()
        graph.runner.run(Action.AddDecision(pid, "Printly"))
        graph.runner.run(Action.AddDecision(pid, "Other"))
        val dao = graph.db.projectQueries()
        val old = dao.decisions(pid).first { it.choice == "Printly" }
        val model = ProjectModel(graph, pid)
        model.on(ProjectEvent.ReplaceDecision(old.id, "Blurb"))
        waitUntil { dao.decisions(pid).any { it.choice == "Blurb" } }
        val new = dao.decisions(pid).first { it.choice == "Blurb" }
        val replaced = dao.decisions(pid).first { it.id == old.id }
        assertEquals(DecisionState.REPLACED, replaced.state)
        assertEquals(new.id, replaced.replacedById)
        assertEquals(DecisionState.STANDS, new.state)

        val other = dao.decisions(pid).first { it.choice == "Other" }
        model.on(ProjectEvent.WithdrawDecision(other.id))
        waitUntil { dao.decisions(pid).first { it.id == other.id }.state == DecisionState.WITHDRAWN }
        assertEquals(DecisionState.STANDS, dao.decisions(pid).first { it.id == new.id }.state)
    }

    /** P1.4 checks 1 and 2: finishing with a reason writes the reason as a note, leaves tasks alone; opening again makes it active. */
    @Test fun finishKeepsTasksAndReopenMakesItActive() = runBlocking {
        val graph = testGraph(TestClock())
        val pid = graph.runner.run(Action.AddProject("Photo book")).ids.single()
        graph.runner.run(Action.AddTask("Write the intro", projectId = pid))
        val dao = graph.db.projectQueries()
        val model = ProjectModel(graph, pid)
        model.on(ProjectEvent.End(ProjectState.FINISHED, "Printed 20 copies"))
        waitUntil { dao.project(pid)?.state == ProjectState.FINISHED }
        val project = dao.project(pid)!!
        assertEquals("Printed 20 copies", project.endReason)
        assertTrue(dao.notes(pid).any { it.text.contains("Printed 20 copies") })
        assertEquals(TaskState.OPEN, dao.tasks(pid).single().state)

        model.on(ProjectEvent.Reopen)
        waitUntil { dao.project(pid)?.state == ProjectState.ACTIVE }
        assertTrue(dao.notes(pid).any { it.text.contains("Printed 20 copies") })
    }

    @Test fun splittingMovesWhatIsStillTicked() {
        val events = mutableListOf<ProjectEvent.Split>()
        val offer = SplitOffer("a1", "q", "why", "Drip irrigation", listOf("n1" to "first note", "n2" to "second note"), listOf("t1" to "drip irrigation timer"))
        compose.setContent { SplitSheet(offer, onDismiss = {}) { events += it } }
        compose.onNodeWithText("second note").performClick()
        compose.onNodeWithText("Make it a project").performClick()
        assertEquals(listOf(ProjectEvent.Split("Drip irrigation", listOf("n1"), listOf("t1"))), events)
    }

    /** P1.3 and P2.2: a changed purpose keeps what it was, and a withdrawn decision says when. */
    @Test fun thePageSaysWhatWasBefore() = runBlocking {
        val graph = testGraph(TestClock())
        val pid = graph.runner.run(Action.AddProject("Photo book", purpose = "Sell prints")).ids.single()
        graph.runner.run(Action.EditProject(pid, purpose = "A gift", purposeReason = "Nobody asked"))
        val decision = graph.runner.run(Action.AddDecision(pid, "Printly")).ids.single()
        graph.runner.run(Action.EditDecision(decision, state = DecisionState.WITHDRAWN))
        val page = withTimeout(5_000) { ProjectModel(graph, pid).state.first { !it.loading } }
        assertEquals(listOf("Before: Sell prints (until 4 January). Because nobody asked."), page.earlier)
        assertEquals("Withdrawn on 4 January.", page.decisions.single().note)
    }
}
