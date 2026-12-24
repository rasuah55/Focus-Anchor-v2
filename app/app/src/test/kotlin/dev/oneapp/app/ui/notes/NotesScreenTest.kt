package dev.oneapp.app.ui.notes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.shot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NotesScreenTest {
    @get:Rule val compose = createComposeRule()
    private val full = NotesState(loading = false, months = listOf(
        NoteMonth("January", listOf(NoteItem("1", "Paper for the photo book: 170 g, matte", "Photo book · this morning", false), NoteItem("2", "Compared two printers, the cheaper one is fine", "Photo book · yesterday", true))),
        NoteMonth("December 2026", listOf(NoteItem("3", "बालकनी के लिए मिट्टी के गमले ₹300", "Not filed · 2 weeks ago", false)))))

    @Test fun light() = compose.shot("notes-light") { NotesScreen(full) {} }
    @Test fun dark() = compose.shot("notes-dark", dark = true) { NotesScreen(full) {} }
    @Test fun largeText() = compose.shot("notes-200", textSize = 2f) { NotesScreen(full) {} }
    @Test fun empty() { compose.shot("notes-empty") { NotesScreen(NotesState(loading = false)) {} }; compose.onNodeWithText("Everything you add lands here.").assertIsDisplayed() }

    @Test fun aTapOnARowAsksToOpenThatNoteAndTheRowHasNoDelete() {
        val events = mutableListOf<NotesEvent>()
        compose.shot("notes-open") { NotesScreen(full) { events += it } }
        compose.onNodeWithText("Paper for the photo book: 170 g, matte").performClick()
        compose.onNodeWithText("Compared two printers, the cheaper one is fine").performClick()
        assertEquals(listOf<NotesEvent>(NotesEvent.Open("1"), NotesEvent.Open("2")), events)
        assertEquals(0, compose.onAllNodesWithText("Delete").fetchSemanticsNodes().size)
        compose.onNodeWithText("Not sure").assertIsDisplayed()
    }
}
