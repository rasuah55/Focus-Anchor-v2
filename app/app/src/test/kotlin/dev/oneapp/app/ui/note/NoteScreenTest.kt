package dev.oneapp.app.ui.note

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.model.Timer
import dev.oneapp.core.dayOf
import java.time.LocalDate
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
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

private val photo = PlaceChip(Kind.PROJECT, "photo", "Photo book")
private val balcony = PlaceChip(Kind.PROJECT, "balcony", "Balcony garden")
private val tax = PlaceChip(Kind.TOPIC, "tax", "Tax papers")
private val gold = PlaceChip(Kind.PROJECT, "gold", "What moves gold")

private val sure = NoteState(loading = false, day = "3 January", sensitive = false,
    text = "Compared two printers. Printly has better matte paper and is cheaper for five copies. Inkhouse is quicker.\n\nOrder the sample by 15 January.",
    filed = listOf(photo), photos = listOf(java.io.File("none-1"), java.io.File("none-2")), page = PageView(null, null, "Couldn't read that page. The link is saved."),
    summary = "Printly is cheaper for five copies and has better matte paper.",
    asks = listOf(TaskAsk("ask1", "Add “Order the sample” as a task?", "Your note has a date: 15 January.")),
    lines = listOf(LineItem("line1", "Asked the printer about the sample", "yesterday")))
private val unsure = NoteState(loading = false, day = "1 January", text = "Ask about matte paper before ordering.",
    filed = listOf(photo), nearby = listOf(balcony, tax), unsure = true)
private val where = FilingState(guesses = listOf(photo, balcony, tax), places = emptyList(), query = "", another = false, ticked = emptySet())
private val whereAll = FilingState(guesses = listOf(photo, balcony, tax), places = listOf(photo, balcony, gold), query = "", another = true, ticked = setOf(photo))

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NoteScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun light() { compose.shot("note-light") { NoteScreen(sure) {} }; compose.checkRules() }
    @Test fun dark() { compose.shot("note-dark", dark = true) { NoteScreen(sure) {} }; compose.checkRules() }
    @Test fun largeText() { compose.shot("note-200", textSize = 2f) { NoteScreen(sure) {} }; compose.checkRules() }
    @Test fun gone() { compose.shot("note-gone") { NoteScreen(NoteState(loading = false, gone = true)) {} }; compose.onNodeWithText("That note is gone.").assertIsDisplayed() }

    @Test fun aNoteIDeletedSaysSoAndKeepsUndo() {
        val events = mutableListOf<NoteEvent>()
        compose.shot("note-deleted") { NoteScreen(NoteState(loading = false, gone = true, deleted = true)) { events += it } }
        compose.onNodeWithText("You deleted this note.").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(listOf<NoteEvent>(NoteEvent.Undo), events)
    }

    @Test fun notSureShowsTheNearbyGuessesAndSomewhereElse() {
        compose.shot("note-unsure") { NoteScreen(unsure) {} }
        compose.checkRules()
        compose.onNodeWithText("Somewhere else").assertIsDisplayed()
        compose.onNodeWithText("Not sure").assertIsDisplayed()
    }

    @Test fun whereDoesThisBelong() { compose.shot("note-where") { Surface { FilingContent(where) {} } }; compose.checkRules() }
    @Test fun whereAllPlaces() { compose.shot("note-where-all") { Surface { FilingContent(whereAll) {} } }; compose.checkRules() }
    @Test fun more() { compose.shot("note-more") { Surface { MoreContent(false) {} } }; compose.checkRules() }

    @Test fun aTappedGuessIsAnEventWithItsPlace() {
        val events = mutableListOf<NoteEvent>()
        compose.shot("note-tap") { NoteScreen(unsure) { events += it } }
        compose.onNodeWithText("Balcony garden").performClick()
        assertEquals(listOf<NoteEvent>(NoteEvent.FileTo(balcony)), events)
    }

    @Composable private fun Surface(content: @Composable () -> Unit) {
        OneTheme { Box(Modifier.fillMaxSize().background(Look.colors.bg).padding(Look.space.side)) { Box(Modifier.padding(top = 24.dp)) { content() } } }
    }
}

/** The model on a real graph: a tapped guess files the note by me, and the words of the note are applied. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteModelFilingTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock)

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    @Test fun aTappedGuessFilesTheNoteByMe() = runBlocking {
        graph.store.write(By.ME, Action.BackUp) {
            did = "Started Photo book"
            put(Tables.project, Project(id = "photo", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        graph.runner.run(Action.AddNote("Paper for the photo book: 170 g, matte", id = "n1"))
        val model = NoteModel(graph, "n1")

        model.on(NoteEvent.FileTo(photo))

        val done = withTimeout(10_000) { model.state.first { it.undo != null } }
        assertEquals("Filed under Photo book", done.undo!!.line)
        assertEquals(Filing.BY_ME, graph.store.get(Tables.note, "n1")!!.filing)
        var links = emptyList<Link>()
        graph.store.quiet { links = many(Tables.link, "SELECT * FROM link WHERE fromId = 'n1' AND role = 'IN' AND deletedAt IS NULL") }
        assertEquals(listOf("photo"), links.map { it.toId })
    }

    @Test fun aFilingWhoseUpdateCantBeWrittenIsNotKeptByHalves(): Unit = runBlocking {
        graph.store.write(By.ME, Action.BackUp) {
            did = "Started Photo book"
            put(Tables.project, Project(id = "photo", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        graph.runner.run(Action.AddNote("going with matte paper instead of gloss", id = "n3"))
        val model = NoteModel(graph, "n3")
        // Binned while its chip was still on screen: the filing goes through, the decision can't be written.
        graph.runner.run(Action.Delete(Kind.PROJECT, "photo"))

        model.on(NoteEvent.FileTo(photo))

        val done = withTimeout(10_000) { model.state.first { it.undo != null } }
        assertEquals("That project is gone.", done.undo!!.line)
        assertEquals(Filing.WAITING, graph.store.get(Tables.note, "n3")!!.filing)
        var links = emptyList<Link>()
        graph.store.quiet { links = many(Tables.link, "SELECT * FROM link WHERE fromId = 'n3' AND role = 'IN' AND deletedAt IS NULL") }
        assertEquals(emptyList(), links)
    }

    @Test fun checkBackAsksForTheDayFirst() = runBlocking {
        graph.runner.run(Action.AddNote("# Balcony garden\nMeasure the ledge", id = "n2"))
        val model = NoteModel(graph, "n2")
        withTimeout(10_000) { model.state.first { !it.loading } }

        model.on(NoteEvent.CheckBack)

        val open = withTimeout(10_000) { model.state.first { it.checkBackFrom != null } }
        assertEquals(LocalDate.parse("2027-01-04"), open.checkBackFrom)
        assertEquals(emptyList<Timer>(), graph.db.taskQueries().timers().first())
        model.on(NoteEvent.CheckBackOn(LocalDate.parse("2027-01-11")))
        val timer = withTimeout(10_000) { graph.db.taskQueries().timers().first { it.isNotEmpty() } }.single()
        assertEquals("Balcony garden", timer.label)
        assertEquals("2027-01-11", clock.dayOf(timer.fireAt!!).toString())
    }

    @Test fun aDeletedNoteStaysOnItsScreenWithUndo(): Unit = runBlocking {
        graph.runner.run(Action.AddNote("Clay pots crack less", id = "n2"))
        val model = NoteModel(graph, "n2")
        model.on(NoteEvent.Delete)
        val gone = withTimeout(10_000) { model.state.first { it.gone && it.deleted } }
        model.on(NoteEvent.Undo)
        val back = withTimeout(10_000) { model.state.first { !it.loading && !it.gone && it.undo != null } }
        assertEquals("Clay pots crack less", back.text)
        assertEquals("Undone", back.undo!!.line)
    }
}
