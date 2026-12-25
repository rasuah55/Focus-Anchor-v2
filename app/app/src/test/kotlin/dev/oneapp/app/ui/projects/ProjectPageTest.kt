package dev.oneapp.app.ui.projects

import android.app.Notification
import android.app.NotificationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.notify.Press
import dev.oneapp.app.notify.Tap
import dev.oneapp.app.notify.noticeButton
import dev.oneapp.app.notify.tapped
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.digest.FindingsEvent
import dev.oneapp.app.ui.digest.FindingsModel
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.action.link
import dev.oneapp.data.action.linkId
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P1.1, P2.2 and X2.1: a project's page does what it shows. Real graph and handlers; only the clock is pretended. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ProjectPageTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock()
    private val graph by lazy { testGraph(clock) }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private suspend fun <T> StateFlow<T>.until(test: (T) -> Boolean): T = withTimeout(10_000) { first(test) }

    private suspend fun project(title: String, purpose: String? = null): String = graph.runner.run(Action.AddProject(title, purpose)).ids.single()

    private val page = ProjectPage(
        loading = false, id = "p", title = "Photo book", lines = listOf("Next: send the proof", "Open problem: the export cuts the edges", "1 more"),
        next = NextLine("send the proof", "Next: send the proof", null), problems = listOf(ProblemLine("n1", "the export cuts the edges")),
        moreProblems = listOf(ProblemLine("n2", "the spine is too thin")),
        decisions = listOf(DecisionItem("d", "matte", "instead of gloss", "because it hides marks", "2 June", instead = "gloss", why = "it hides marks",
            from = "From your note of 2 June", noteId = "n9")),
        tasks = listOf(TaskItem("t1", "Send the proof", "Due 8 January", "20 min")), doneTasks = listOf(TaskItem("t2", "Choose the paper", "")),
        findings = listOf(FindingItem("f", "Paper that hides fingerprints", "2 January", "Mentions matte paper.")),
    )

    /** Check 1, on screen: the box ticks, a ticked one opens it anew, the row opens the task's card. */
    @Test fun aTaskRowHasItsBoxAndOpensItsCard() {
        val events = mutableListOf<ProjectEvent>()
        val went = mutableListOf<Route>()
        compose.setContent { ProjectScreen(page, { went += it }) { events += it } }
        compose.onNodeWithText("Tasks").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Done: Send the proof").performScrollTo().performClick()
        compose.onNodeWithText("Done · 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Done: Choose the paper").performScrollTo().performClick()
        compose.onNodeWithText("Send the proof").performScrollTo().performClick()
        assertEquals(listOf(ProjectEvent.TickOff("t1"), ProjectEvent.Untick("t2")), events)
        assertEquals(listOf<Route>(Route.OneThing(Kind.TASK, "t1")), went)
    }

    @Test fun tickAndUntickDoIt() = runBlocking {
        val pid = project("Photo book")
        val task = graph.runner.run(Action.AddTask("Send the proof", projectId = pid)).ids.single()
        val model = ProjectModel(graph, pid)
        model.on(ProjectEvent.TickOff(task))
        model.state.until { it.doneTasks.size == 1 }
        model.on(ProjectEvent.Untick(task))
        model.state.until { it.tasks.size == 1 && it.doneTasks.isEmpty() }
        assertEquals(TaskState.OPEN, graph.store.get(Tables.task, task)!!.state)
    }

    /** Check 2: "send the proof by Friday 20 min". */
    @Test fun aTypedTaskIsReadAndShowsItsChips() = runBlocking {
        val pid = project("Photo book")
        val model = ProjectModel(graph, pid)
        model.state.until { !it.loading }
        assertEquals(listOf("Due Fri 8 Jan", "20 min"), model.chipsFor("send the proof by Friday 20 min"))
        model.on(ProjectEvent.AddTask("send the proof by Friday 20 min"))
        val id = model.state.until { it.tasks.size == 1 }.tasks.single().id
        val task = graph.store.get(Tables.task, id)!!
        assertEquals("send the proof", task.text)
        assertEquals("2027-01-08", task.dueOn)
        assertEquals(20, task.minutes)
        assertEquals(pid, task.projectId)
    }

    @Test fun theAddTaskSheetShowsTheChips() {
        compose.setContent { ProjectScreen(page, readLine = { if (it.isEmpty()) emptyList() else listOf("Reminder") }) {} }
        compose.onNodeWithText("Tasks").performScrollTo().performClick()
        compose.onNodeWithText("Add a task").performScrollTo().performClick()
        compose.onNodeWithText("Reminder").assertDoesNotExist()
        compose.onNodeWithText("Task").performTextInput("send the proof 20 min")
        compose.onNodeWithText("Reminder").assertIsDisplayed()
    }

    /** Check 3: the three parts, and it comes up in a similar project. */
    @Test fun aDecisionKeepsWhyAndComesUpAgain() = runBlocking {
        val pid = project("Photo book", "photo book printing on paper")
        val model = ProjectModel(graph, pid)
        model.on(ProjectEvent.AddDecision("matte instead of gloss because it hides marks"))
        val d = model.state.until { it.decisions.size == 1 }.decisions.single()
        assertEquals("matte", d.choice)
        assertEquals("gloss", d.instead)
        assertEquals("it hides marks", d.why)
        val other = project("Photo album", "photo book printing on paper")
        val taught = OffersModel(graph, other).state.until { it.taught.isNotEmpty() }.taught.single()
        assertTrue("chose matte because it hides marks" in taught.lines.single(), taught.lines.single())
        // Change: a new reason, and "Instead of" emptied.
        model.on(ProjectEvent.ChangeDecision(d.id, "matte", emptyList(), ""))
        val after = model.state.until { it.decisions.single().instead.isEmpty() }.decisions.single()
        assertNull(after.reason)
    }

    @Test fun changeShowsThreeFieldsAndTheNoteIsOneTap() {
        val events = mutableListOf<ProjectEvent>()
        val went = mutableListOf<Route>()
        compose.setContent { ProjectScreen(page, { went += it }) { events += it } }
        compose.onNodeWithText("Decisions").performScrollTo().performClick()
        compose.onNodeWithText("matte").performScrollTo().performClick()
        compose.onNodeWithText("From your note of 2 June").performScrollTo().performClick()
        compose.onAllNodesWithText("Change").onLast().performScrollTo().performClick()
        listOf("What you chose", "Instead of", "Because").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Change it").performClick()
        assertEquals(listOf<ProjectEvent>(ProjectEvent.ChangeDecision("d", "matte", null, "it hides marks")), events)
        assertEquals(listOf<Route>(Route.NoteOf("n9")), went)
    }

    @Test fun nMoreOpensTheRestWithSolved() {
        val events = mutableListOf<ProjectEvent>()
        compose.setContent { ProjectScreen(page) { events += it } }
        compose.onNodeWithText("Open problem: the spine is too thin").assertDoesNotExist()
        compose.onNodeWithText("1 more").performClick()
        compose.onNodeWithText("Open problem: the spine is too thin").assertIsDisplayed()
        compose.onAllNodesWithText("Solved")[1].performScrollTo().performClick()
        assertEquals(listOf<ProjectEvent>(ProjectEvent.Solved(ProblemLine("n2", "the spine is too thin"))), events)
    }

    private suspend fun linkedFinding(pid: String): String {
        graph.store.write(By.APP, Action.SaveFinding("f")) {
            did = "Found"
            put(Tables.finding, Finding(id = "f", kind = FindingKind.NEWS, title = "Paper that hides fingerprints", what = "A matte paper.", foundAt = now))
        }
        graph.store.write(By.APP, Action.LinkFinding("f", listOf(pid))) {
            did = "Suggested"
            link(Kind.FINDING to "f", Kind.PROJECT to pid, LinkRole.HELPS, By.APP, LinkState.SUGGESTED, "Mentions matte paper.", 4.0)
        }
        graph.runner.run(Action.LinkFinding("f", listOf(pid)))
        return "f"
    }

    /** Check 4: off the page, still found, not suggested again, and Undo puts it back. */
    @Test fun notForThisProjectTakesItOffAndUndoPutsItBack() = runBlocking {
        val pid = project("Photo book")
        linkedFinding(pid)
        val model = ProjectModel(graph, pid)
        assertEquals("Mentions matte paper.", model.state.until { it.findings.size == 1 }.findings.single().why)
        model.on(ProjectEvent.NotFor("f"))
        val undo = model.state.until { it.findings.isEmpty() && it.undo != null }.undo!!
        assertNotNull(graph.store.get(Tables.finding, "f"))
        // The row stays, so the night never suggests the pair again.
        assertNotNull(graph.store.any(Tables.link, linkId("f", pid, LinkRole.HELPS)))
        model.on(ProjectEvent.Undo)
        model.state.until { it.findings.size == 1 }
        assertNotNull(undo.logId)
        Unit
    }

    @Test fun theOpenedCardHasItUnderMore() = runBlocking {
        val pid = project("Photo book")
        linkedFinding(pid)
        val model = FindingsModel(graph, one = "f")
        val card = model.state.until { it.cards.singleOrNull()?.view?.card?.linked?.isNotEmpty() == true }.cards.single()
        assertEquals(listOf(pid to "Photo book"), card.view.card.linked)
        model.on(FindingsEvent.Card("f", FindingEvent.NotFor(pid)))
        withTimeout(10_000) { while (graph.store.get(Tables.link, linkId("f", pid, LinkRole.HELPS)) != null) kotlinx.coroutines.delay(20) }
    }

    @Test fun holdingARowOffersNotForThisProject() {
        val events = mutableListOf<ProjectEvent>()
        compose.setContent { ProjectScreen(page) { events += it } }
        compose.onNodeWithText("Findings").performScrollTo().performClick()
        compose.onNodeWithText("Mentions matte paper.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Paper that hides fingerprints").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("Not for this project").performClick()
        assertEquals(listOf<ProjectEvent>(ProjectEvent.NotFor("f")), events)
    }

    /** Check 5: 20 days on the lines are still there; gone after Unlink. */
    @Test fun whatALinkedProjectTaughtStaysUntilUnlinked() = runBlocking {
        val old = project("Balcony garden", "clay pots for balcony plants")
        graph.runner.run(Action.AddDecision(old, "clay pots", reason = "plastic cracked"))
        val new = project("Balcony herbs", "clay pots for balcony plants")
        graph.runner.run(Action.LinkProjects(old, new))
        clock.forward(days = 20)
        val model = OffersModel(graph, new)
        val learned = model.state.until { it.learned.isNotEmpty() }.learned.single()
        assertEquals("Balcony garden", learned.project)
        assertEquals(1, learned.lines.size)
        model.on(OffersEvent.Unlink(old))
        model.state.until { it.learned.isEmpty() }
        Unit
    }

    @Test fun theLearnedFoldHasItsLinesItsProjectAndUnlink() {
        val events = mutableListOf<OffersEvent>()
        val went = mutableListOf<Route>()
        val offers = OffersState(learned = listOf(Taught("o", "Balcony garden", listOf("Balcony garden, last spring: chose clay pots because plastic cracked."), true)))
        compose.setContent { OffersPart("Photo book", offers, { went += it }) { events += it } }
        compose.onNodeWithText("Learned from Balcony garden").performClick()
        compose.onNodeWithText("Balcony garden, last spring: chose clay pots because plastic cracked.").assertIsDisplayed()
        compose.onNodeWithText("Balcony garden").performClick()
        compose.onNodeWithText("Unlink").performClick()
        assertEquals(listOf<Route>(Route.ProjectOf("o")), went)
        assertEquals(listOf<OffersEvent>(OffersEvent.Unlink("o")), events)
        compose.checkRules()
    }

    /** Check 7: a stopped timer offers Add a line, and what I write there is first on the page. */
    @Test fun aStoppedTimerOffersALine() = runBlocking {
        val pid = project("Photo book")
        graph.runner.run(Action.StartWork(pid))
        val more = MoreModel(graph, pid)
        val timer = more.state.until { it.timers.size == 1 }.timers.single()
        clock.forward(minutes = 45)
        more.on(MoreEvent.Stop(timer.id))
        val undo = more.state.until { it.undo?.logId != null }.undo!!
        assertEquals("Stopped. 45 minutes on Photo book", undo.line)
        assertEquals(pid, undo.project)
        val model = ProjectModel(graph, pid)
        model.on(ProjectEvent.AddLine("cover is done, pages next"))
        model.state.until { it.lines.firstOrNull() == "You wrote: \"cover is done, pages next\"" }
        Unit
    }

    @Test fun aTimerWithoutAProjectOffersNone() = runBlocking {
        val id = graph.runner.run(Action.StartCountdown(5, "Tea")).ids.single()
        clock.forward(minutes = 5)
        assertNull(graph.runner.run(Action.StopTimer(id)).project)
    }

    @Test fun theStoppedNoticeHasAddALineBesideUndo() = runBlocking {
        val pid = project("Photo book")
        val timer = graph.runner.run(Action.StartWork(pid)).ids.single()
        clock.forward(minutes = 45)
        tapped(graph, shadowOf(noticeButton(graph.context, Tap(Press.STOP, timer, "run:$timer"))).savedIntent)
        val manager = graph.context.getSystemService(NotificationManager::class.java)
        val said = shadowOf(manager).allNotifications.single { n -> n.actions.orEmpty().any { it.title == "Add a line" } }
        assertEquals("Stopped. 45 minutes on Photo book", said.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(listOf("Add a line", "Undo"), said.actions.map { it.title.toString() })
    }

    @Test fun theStoppedLineHasAddALineBesideUndo() {
        var added = false
        compose.setContent { UndoLine("Stopped. 45 minutes on Photo book", {}, onAddLine = { added = true }) }
        compose.onNodeWithText("Undo").assertIsDisplayed()
        compose.onNodeWithText("Add a line").performClick()
        assertTrue(added)
        compose.checkRules()
    }

    @Test fun openedForALineTheSheetIsUp() {
        compose.setContent { ProjectScreen(page, addLine = true) {} }
        compose.onNodeWithText("Where it stands").assertIsDisplayed()
    }

    /** The tasks, what is done, and the findings, open: a picture of each look. */
    private fun rows(name: String, textSize: Float) {
        compose.shot(name, textSize = textSize) { ProjectScreen(page.copy(lines = emptyList(), next = null, problems = emptyList())) {} }
        compose.onNodeWithText("Tasks").performScrollTo().performClick()
        compose.onNodeWithText("Done · 1").performScrollTo().performClick()
        compose.onNodeWithText("Findings").performScrollTo().performClick()
        compose.onNodeWithText("Paper that hides fingerprints").performScrollTo()
        compose.onRoot().captureRoboImage("build/shots/$name.png")
        compose.checkRules()
    }

    @Test fun rowsLight() = rows("project-rows", 1f)
    @Test fun rowsLarge() = rows("project-rows-200", 2f)

    private fun change(name: String, dark: Boolean) {
        compose.shot(name, dark = dark) { ChangeDecisionSheet(page.decisions.single(), {}) { _, _, _ -> } }
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/$name.png")
    }

    @Test fun changeSheet() = change("decision-change", false)
    @Test fun changeSheetDark() = change("decision-change-dark", true)
}
