package dev.oneapp.app.ui.log

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class LogScreenTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock()
    private val graph = testGraph(clock)
    private val model by lazy { LogModel(graph) }

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun <T> run(block: suspend () -> T): T = runBlocking { block() }
    private fun waitFor(what: (LogState) -> Boolean): LogState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }

    // --- pictures of what the screen shows, made by hand

    private val group = DiaryDayBlock("Today", listOf(DiaryLine("Saved 3 notes", null, null, canUndo = true, never = false, done = false, ids = listOf("a", "b", "c"), group = true)))
    private val mixed = DiaryDayBlock("Yesterday", listOf(
        DiaryLine("Sent a search for photo books", "Asked by you", "in-app AI", canUndo = false, never = true, done = false, ids = listOf("x"), group = false),
        DiaryLine("Filed under Photo book", null, "by the app", canUndo = true, never = false, done = false, ids = listOf("y"), group = false),
    ))
    private val questions = WaitingState(shown = listOf(
        WaitingGroupView(AskKind.LINK, "Two links are waiting for a yes", listOf(WaitingItem("l1", "A suggested link", null), WaitingItem("l2", "A suggested link", null)), "Link", "Not this", yesToAll = true),
        WaitingGroupView(AskKind.REPEATED_UNDO, "You undid this twice, so I'll ask first from now on.", listOf(WaitingItem("u1", "You undid this twice, so I'll ask first from now on.", "Filed by the app")), "No, go on by yourself", "Fine", yesToAll = false),
    ))

    @Test fun aGroupOfThreeShowsItsWordsAndUndoAll() {
        compose.shot("log-group") { LogSection(LogState(loading = false, days = listOf(group)), {}) }
        compose.onNodeWithText("Saved 3 notes").assertIsDisplayed()
        compose.onNodeWithText("Undo all").assertIsDisplayed()
    }

    @Test fun anEntryThatCantBeUndoneHasNoButton() {
        compose.shot("log-never") { LogSection(LogState(loading = false, days = listOf(mixed)), {}) }
        compose.onNodeWithText("That can't be taken back.").assertIsDisplayed()
        assertEquals(1, compose.onAllNodesWithText("Undo").fetchSemanticsNodes().size)   // only the filing has one
    }

    @Test fun twoQuestionsAndTheirGroupOfLinks() {
        compose.shot("log-questions") { WaitingSection(questions, {}) }
        compose.onNodeWithText("Two links are waiting for a yes").performClick()
        compose.onNodeWithText("Yes to all").assertIsDisplayed()
        compose.onNodeWithText("You undid this twice, so I'll ask first from now on.").assertIsDisplayed()
    }

    @Test fun noQuestionsNoBlock() {
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { WaitingSection(WaitingState(), {}) } }
        assertEquals(0, compose.onAllNodesWithText("Waiting for a yes").fetchSemanticsNodes().size)
    }

    // --- the real books: the project sheet and the bin

    @Test fun deletingAProjectWithTheSwitchOffKeepsItsNotes() {
        val (project, note) = run { graph.runner.run(Action.AddProject("Photo book")).ids.first() to graph.runner.run(Action.AddNote("Paper for the photo book: 170 g, matte")).ids.first() }
        run { graph.runner.run(Action.FileNote(note, projectIds = listOf(project))) }
        model.on(LogEvent.AskDeleteProject(project, "Photo book"))
        val sheet = waitFor { it.projectDelete != null }.projectDelete!!
        assertEquals(listOf(note), sheet.onlyHere)
        assertFalse(sheet.deleteNotes)
        model.on(LogEvent.ConfirmDeleteProject)
        val after = waitFor { s -> s.deleted.any { it.kind == Kind.PROJECT } }
        assertTrue(after.deleted.none { it.kind == Kind.NOTE })
        assertEquals(null, after.projectDelete)
    }

    @Test fun deletingAProjectWithTheSwitchOnBinsItsOwnNotesToo() {
        val (project, note) = run { graph.runner.run(Action.AddProject("Photo book")).ids.first() to graph.runner.run(Action.AddNote("Paper for the photo book: 170 g, matte")).ids.first() }
        run { graph.runner.run(Action.FileNote(note, projectIds = listOf(project))) }
        model.on(LogEvent.AskDeleteProject(project, "Photo book"))
        waitFor { it.projectDelete != null }
        model.on(LogEvent.SetDeleteNotes(true))
        model.on(LogEvent.ConfirmDeleteProject)
        val after = waitFor { s -> s.deleted.any { it.kind == Kind.NOTE && it.id == note } }
        assertTrue(after.deleted.any { it.kind == Kind.NOTE && it.id == note })
    }

    @Test fun bringBackRestoresADeletedNote() {
        val note = run { graph.runner.run(Action.AddNote("Compared two printers")).ids.first() }
        run { graph.runner.run(Action.Delete(Kind.NOTE, note)) }
        val line = waitFor { s -> s.deleted.any { it.id == note } }.deleted.first { it.id == note }
        assertEquals("Deleted just now", line.muted)
        model.on(LogEvent.BringBack(Kind.NOTE, note))
        waitFor { s -> s.deleted.none { it.id == note } }
    }
}
