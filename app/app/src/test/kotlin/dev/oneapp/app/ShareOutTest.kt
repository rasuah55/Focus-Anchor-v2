package dev.oneapp.app

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.NoteModel
import dev.oneapp.app.ui.note.NoteScreen
import dev.oneapp.app.ui.note.NoteState
import dev.oneapp.app.ui.parts.CardTag
import dev.oneapp.app.ui.parts.FindingCard
import dev.oneapp.app.ui.parts.FindingCardState
import dev.oneapp.app.ui.parts.SourceLine
import dev.oneapp.app.ui.parts.plain
import dev.oneapp.app.ui.projects.DecisionCard
import dev.oneapp.app.ui.projects.DecisionItem
import dev.oneapp.app.ui.projects.NextLine
import dev.oneapp.app.ui.projects.ProjectPage
import dev.oneapp.app.ui.projects.ProjectScreen
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Project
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
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val GOLD = FindingCardState(sensitive = false, 
    id = "f-77", title = "Gold held near a two-week high", what = "It moved less than 1% on Monday.", muted = "livemint.com · yesterday",
    sources = listOf(SourceLine(1, "livemint.com", "the report", "yesterday", 3)), tags = listOf(CardTag("A guess", "why")),
    url = "https://livemint.com/gold", byAi = true,
)

/** K2.4: what goes out as plain text, and that a sensitive thing goes nowhere before Share. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ShareOutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** The text the share menu was opened with, or null when it was not opened. */
    private fun sent(): String? {
        compose.waitForIdle()
        val chooser = shadowOf(compose.activity).nextStartedActivity ?: return null
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("text/plain", send.type)
        return send.getStringExtra(Intent.EXTRA_TEXT)
    }

    @Test fun aFindingIsHeadlineSummaryAndLink() {
        assertEquals("Gold held near a two-week high\nIt moved less than 1% on Monday.\nhttps://livemint.com/gold", plain(GOLD))
        assertEquals("Gold held near a two-week high\nIt moved less than 1% on Monday.", plain(GOLD.copy(url = null)))
    }

    @Test fun aNoteIsWordForWord() {
        val words = "Paper: ask for 200 gsm.\n\n- [ ] ring  them  \nhttps://example.com/a?b=1"
        assertEquals(words, plain(NoteState(loading = false, text = words, summary = "Short")))
    }

    @Test fun aDecisionIsWhatIChoseAndWhy() {
        assertEquals("Matte paper\ninstead of glossy\nbecause it shows no fingers", plain(DecisionItem("d", "Matte paper", "instead of glossy", "because it shows no fingers", "3 May")))
        assertEquals("Matte paper", plain(DecisionItem("d", "Matte paper")))
    }

    @Test fun aProjectIsItsNamePurposeStandingAndNextStep() {
        val project = Project("p", "Photo book", purpose = "A present for May", nextStep = "Order paper", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0)
        val page = ProjectPage(
            loading = false, title = "Photo book", project = project, next = NextLine("Order paper", "Next: Order paper", null),
            lines = listOf("Last here 3 weeks ago", "Next: Order paper", "Open problem: the cover"),
        )
        assertEquals("Photo book\nA present for May\nLast here 3 weeks ago\nOpen problem: the cover\nNext: Order paper", plain(page))
        // A guessed step is not passed on, and a gap stays out.
        val guessed = ProjectPage(loading = false, title = "Balcony", next = NextLine("Sand it", "Maybe next: Sand it", "a guess, from your tasks"),
            lines = listOf("Maybe next: Sand it", "a guess, from your tasks"))
        assertEquals("Balcony", plain(guessed))
        assertEquals("Balcony", plain(ProjectPage(loading = false, title = "Balcony", lines = listOf("No next step written."))))
    }

    /** The note screen with its More sheet open; closing the sheet closes it, as the model does. */
    private fun sensitiveNote() {
        var state by mutableStateOf(NoteState(loading = false, text = "My bank's words", more = true, sensitive = true, askFirst = true))
        compose.setContent { OneTheme { NoteScreen(state) { if (it is NoteEvent.More) state = state.copy(more = it.on) } } }
        compose.onNodeWithText("Share").performScrollTo().performClick()
        compose.onNodeWithText("This is marked sensitive. Share it anyway?").assertExists()
        assertNull(sent())
    }

    @Test fun aSensitiveNoteGoesNowhereWhenISayNotNow() {
        sensitiveNote()
        compose.onNodeWithText("Not now").performClick()
        assertNull(sent())
        compose.onNodeWithText("This is marked sensitive. Share it anyway?").assertDoesNotExist()
    }

    @Test fun afterShareTheSensitiveNoteGoesOut() {
        sensitiveNote()
        compose.onNodeWithText("Share").performClick()
        assertEquals("My bank's words", sent())
        compose.onNodeWithText("This is marked sensitive. Share it anyway?").assertDoesNotExist()
    }

    @Test fun aNoteThatIsNotSensitiveGoesOutAtOnce() {
        compose.setContent { OneTheme { NoteScreen(NoteState(loading = false, text = "Buy stamps", more = true)) {} } }
        compose.onNodeWithText("Share").performScrollTo().performClick()
        assertEquals("Buy stamps", sent())
    }

    @Test fun theFindingCardHasShareInMore() {
        compose.setContent { OneTheme { FindingCard(GOLD, open = true, on = {}) } }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Share").performScrollTo().performClick()
        assertEquals(plain(GOLD), sent())
    }

    @Test fun theDecisionCardHasShareInMoreAndAsksForASensitiveProject() {
        compose.setContent { OneTheme { DecisionCard(DecisionItem("d", "Matte paper"), open = true, onTap = {}, on = {}, onChange = {}, onReplace = {}, sensitive = true) } }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Share").performClick()
        compose.onNodeWithText("This is marked sensitive. Share it anyway?").assertExists()
        assertNull(sent())
        compose.onAllNodesWithText("Share").onLast().performClick()
        assertEquals("Matte paper", sent())
    }

    @Test fun theProjectHasShareInMore() {
        compose.setContent { OneTheme { ProjectScreen(ProjectPage(loading = false, title = "Balcony")) {} } }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Share").performScrollTo().performClick()
        assertEquals("Balcony", sent())
    }
}

/** A note is sensitive by itself or by where it is filed: the real tags and the real model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareSensitiveNoteTest {
    private val graph = testGraph()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    @Test fun aNoteFiledUnderASensitiveProjectAsksFirstToo() = runBlocking {
        val project = graph.runner.run(Action.AddProject("Money")).ids.first()
        val id = graph.runner.run(Action.AddNote("Ring the bank", projectId = project)).ids.first()
        graph.runner.run(Action.TagSensitive(Kind.PROJECT, project, true))
        val state = withTimeout(30_000) { NoteModel(graph, id).state.first { !it.loading } }
        assertEquals(false, state.sensitive)
        assertEquals(true, state.askFirst)
    }
}
