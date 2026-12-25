package dev.oneapp.app.ui.notes

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.oneapp.core.today
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.note.MoreContent
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.NoteModel
import dev.oneapp.app.ui.note.NoteScreen
import dev.oneapp.app.ui.note.NoteState
import dev.oneapp.app.ui.note.PlaceChip
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RO-N3 and RO-N4: pinned, archived and labels in the list and on a note; several notes chosen at once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NotesManyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val clock = TestClock()
    private lateinit var graph: AppGraph

    @Before fun open() {
        mainInPlace()
        graph = testGraph(clock)
    }

    @After fun close() {
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        endModels()
        graph.db.close()
    }

    private suspend fun note(id: String, tags: List<String> = emptyList(), filing: Filing = Filing.SURE) {
        clock.forward(minutes = 1)
        graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded"; put(Tables.note, Note(id = id, text = id, tags = tags, filing = filing, createdAt = now, updatedAt = now)) }
    }

    private fun NotesModel.await(ready: (NotesState) -> Boolean): NotesState = runBlocking { withTimeout(60_000) { state.first { !it.loading && ready(it) } } }
    private fun NotesState.ids() = months.flatMap { m -> m.notes.map { it.id } }

    @Test fun pinnedStandsFirstAndArchivedUnderItsChip() {
        runBlocking {
            note("pin", listOf("keep/pinned"))
            note("old", listOf("keep/archived"))
            note("live")
        }
        val model = NotesModel(graph)
        val all = model.await { it.ids().size == 2 }
        assertEquals(listOf("pin", "live"), all.ids())
        assertTrue(all.months.first().notes.single().pinned)
        assertTrue(all.archived)
        model.on(NotesEvent.Show(NotesChip.ARCHIVED))
        assertEquals(listOf("old"), model.await { it.chip == NotesChip.ARCHIVED }.ids())
    }

    // RO-N3, 3
    @Test fun aLabelIsFoundTogetherWithADateAndKeepMarksAreNoLabels() {
        runBlocking {
            note("earlier", listOf("Recipes"))
            clock.forward(days = 3)
            note("soup", listOf("Recipes", "Garden", "keep/pinned"))
            note("pots", listOf("Garden"))
            note("plain", listOf("Recipes of May"))
        }
        val model = NotesModel(graph)
        val state = model.await { it.ids().size == 4 }
        assertEquals(listOf("Garden", "Recipes", "Recipes of May"), state.places.labels)
        model.on(NotesEvent.SetFilter(Filter(label = "Recipes", from = clock.today())))
        assertEquals(listOf("soup"), model.await { it.filter.any }.ids())
    }

    @Test fun aNoteShowsItsLabelsAndCanBePinnedAndArchived() {
        runBlocking { note("soup", listOf("Recipes", "Garden", "keep/archived")) }
        val model = NoteModel(graph, "soup")
        fun await(ready: (NoteState) -> Boolean) = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && ready(it) } } }
        val state = await { it.text.isNotEmpty() }
        assertEquals(listOf("Recipes", "Garden"), state.labels)
        assertTrue(state.archived && !state.pinned)
        model.on(NoteEvent.Pin(true))
        assertEquals("Pinned", await { it.pinned && it.undo != null }.undo?.line)
        model.on(NoteEvent.Archive(false))
        await { !it.archived }
        compose.shot("note-labels") { NoteScreen(state) {} }
        compose.onNodeWithText("Labels: Recipes, Garden").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun moreOffersPinAndArchiveOrTheirWayBack() {
        compose.shot("note-more-pin", textSize = 2f) { OneTheme { MoreContent(false, pinned = true, archived = true) {} } }
        compose.onNodeWithText("Unpin").assertExists()
        compose.onNodeWithText("Take out of the archive").assertExists()
    }

    // RO-N4, 1
    @Test fun threeOfFiveChosenAreFiledWithOneLineAndOneUndo() = runBlocking {
        val garden = graph.runner.run(Action.AddProject("Balcony garden")).ids.single()
        val old = graph.runner.run(Action.AddProject("Photo book")).ids.single()
        for (i in 1..5) note("n$i")
        graph.runner.run(Action.FileNote("n1", listOf(old)))
        val model = NotesModel(graph)
        model.await { it.ids().size == 5 }
        for (id in listOf("n1", "n2", "n3")) model.on(NotesEvent.Toggle(id))
        model.on(NotesEvent.FileChosen)
        val sheet = model.await { it.filing != null && it.chosen.size == 3 }.filing!!
        model.on(NotesEvent.Filing(NoteEvent.FileTo(sheet.places.single { it.id == garden })))
        val done = model.await { it.undo != null }
        assertEquals("Filed 3 notes under Balcony garden", done.undo!!.line)
        assertTrue(done.chosen.isEmpty() && done.filing == null)
        suspend fun under(id: String) = graph.db.noteQueries().filedUnder(id).first().map { it.id }
        assertEquals(listOf(listOf(garden), listOf(garden), listOf(garden), emptyList(), emptyList()), (1..5).map { under("n$it") })
        assertEquals(List(3) { Filing.BY_ME }, (1..3).map { graph.store.get(Tables.note, "n$it")!!.filing })
        assertEquals(1, graph.db.logEntry().many(androidx.room.RoomRawQuery("SELECT * FROM log WHERE did LIKE 'Filed 3%'")).size)
        model.on(NotesEvent.Undo)
        model.await { it.undo?.line == "Undone" }
        assertEquals(listOf(listOf(old), emptyList(), emptyList()), (1..3).map { under("n$it") })
        assertEquals(Filing.SURE, graph.store.get(Tables.note, "n2")!!.filing)
    }

    // RO-N4, 2
    @Test fun threeThousandAreMarkedSensitiveUnderOneUndo() = runBlocking {
        graph.store.write(By.ME, Action.AddNote("seed")) {
            did = "Seeded"
            for (i in 1..3000) put(Tables.note, Note(id = "n$i", text = "Note $i about the balcony", filing = Filing.NOWHERE, createdAt = now - i, updatedAt = now))
        }
        val model = NotesModel(graph, NotesChip.UNSURE)
        model.await { it.ids().size == 50 }
        model.on(NotesEvent.Toggle("n1"))
        model.on(NotesEvent.ChooseAll)
        model.await { it.chosen.size == 3000 }
        val from = System.currentTimeMillis()
        model.on(NotesEvent.SensitiveChosen)
        val done = model.await { it.undo != null }
        val took = System.currentTimeMillis() - from
        println("3,000 notes marked in $took ms")
        assertTrue(took < 20_000, "took $took ms")
        assertEquals("Marked 3000 notes as sensitive", done.undo!!.line)
        suspend fun marked() = graph.db.noteQueries().ids(androidx.room.RoomRawQuery("SELECT id FROM note WHERE sensitive = 1")).size
        assertEquals(3000, marked())
        assertEquals(1, graph.db.logEntry().many(androidx.room.RoomRawQuery("SELECT * FROM log WHERE did LIKE 'Marked%'")).size)
        val back = System.currentTimeMillis()
        model.on(NotesEvent.Undo)
        model.await { it.undo?.line == "Undone" }
        println("and taken back in ${System.currentTimeMillis() - back} ms")
        assertEquals(0, marked())
    }

    // RO-N4, 3 and what TalkBack is told
    @Test fun aLongPressChoosesATapAddsAndBackLetsGoWithoutLeaving() {
        runBlocking { note("Paper samples"); note("Cover idea") }
        val model = NotesModel(graph)
        model.await { it.ids().size == 2 }
        compose.shot("notes-choose") { val state by model.state.collectAsState(); NotesScreen(state) { model.on(it) } }
        compose.onNodeWithText("Paper samples").performTouchInput { longClick() }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("1 chosen").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cover idea").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("2 chosen").fetchSemanticsNodes().isNotEmpty() }
        // Turning the phone keeps the model, and with it what is chosen.
        assertEquals(2, model.state.value.chosen.size)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(10_000) { model.state.value.chosen.isEmpty() }
        assertTrue(!compose.activity.isFinishing)
    }

    private val choosing = NotesState(loading = false, chosen = setOf("1", "3"), months = listOf(
        NoteMonth("", listOf(NoteItem("1", "Printing guide", "Photo book · just now", false, pinned = true))),
        NoteMonth("January", listOf(NoteItem("2", "Compared two printers", "Photo book · 2 days ago", true), NoteItem("3", "Cover idea: the blue door", "Photo book · 3 days ago", false)))))

    @Test fun theBarAndItsWords() {
        val events = mutableListOf<NotesEvent>()
        compose.shot("notes-chosen") { NotesScreen(choosing) { events += it } }
        for (word in listOf("2 chosen", "All", "Cancel", "File under", "Sensitive", "More", "Delete")) compose.onNodeWithText(word).assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Compared two printers").performClick()
        assertEquals(listOf(NotesEvent.DeleteChosen, NotesEvent.Toggle("2")), events)
        compose.checkRules()
    }

    @Test fun theBarAtTwiceTheSize() {
        compose.shot("notes-chosen-200", textSize = 2f) { NotesScreen(choosing) {} }
        compose.onNodeWithText("Delete").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun theArchivedChipIsThereOnlyWhenSomethingIsArchived() {
        compose.shot("notes-archived", dark = true) { NotesScreen(choosing.copy(chosen = emptySet(), archived = true)) {} }
        compose.onNodeWithText("Archived").assertExists()
    }
}
