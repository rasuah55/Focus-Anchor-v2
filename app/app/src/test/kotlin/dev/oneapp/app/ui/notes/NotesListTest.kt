package dev.oneapp.app.ui.notes

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Screen
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.NoteModel
import dev.oneapp.app.ui.note.NoteState
import dev.oneapp.app.ui.posts.IdeaItem
import dev.oneapp.app.ui.posts.PostIdeasState
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.today
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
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
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** PK-N21: the chips, the filter, the empty list, the kept ideas, and the rest of a note's More. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NotesListTest {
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

    private suspend fun note(id: String, filing: Filing = Filing.SURE, sensitive: Boolean = false, origin: NoteOrigin = NoteOrigin.TYPED) {
        clock.forward(minutes = 1)
        graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded"; put(Tables.note, Note(id = id, text = id, origin = origin, filing = filing, sensitive = sensitive, createdAt = now, updatedAt = now)) }
    }

    private fun NotesModel.await(ready: (NotesState) -> Boolean): NotesState = runBlocking { withTimeout(30_000) { state.first { !it.loading && ready(it) } } }
    private fun NotesState.ids() = months.flatMap { m -> m.notes.map { it.id } }.toSet()

    private fun ideaRow(id: String, state: PostIdeaState = PostIdeaState.NEW) = runBlocking {
        graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded"; put(Tables.postIdea, PostIdea(id = id, point = "Matte paper costs less", whyNow = "You decided", subject = "paper", state = state, createdAt = now)) }
    }

    @Test fun eachChipGivesOnlyItsNotes() {
        runBlocking {
            val secret = graph.runner.run(Action.AddProject("Health")).ids.single()
            graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded"; put(Tables.project, graph.store.get(Tables.project, secret)!!.copy(sensitive = true)) }
            note("plain")
            note("unsure", Filing.UNSURE)
            note("nowhere", Filing.NOWHERE)
            note("photo")
            graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded"; put(Tables.photo, Photo(id = "p1", noteId = "photo", sha = "abc", ext = "jpg", createdAt = now)) }
            note("tagged", sensitive = true)
            note("inTagged")
            graph.runner.run(Action.FileNote("inTagged", listOf(secret), emptyList(), Filing.BY_ME))
            note("kept", origin = NoteOrigin.POST_IDEA)
        }
        val model = NotesModel(graph)
        fun only(chip: NotesChip, vararg ids: String) {
            model.on(NotesEvent.Show(chip))
            assertEquals(ids.toSet(), model.await { it.chip == chip }.ids(), chip.label)
        }
        only(NotesChip.ALL, "plain", "unsure", "nowhere", "photo", "tagged", "inTagged", "kept")
        only(NotesChip.UNSURE, "unsure", "nowhere")
        only(NotesChip.PHOTOS, "photo")
        assertEquals("abc.jpg", model.state.value.months.single().notes.single().photo?.name)
        only(NotesChip.SENSITIVE, "tagged", "inTagged")
        only(NotesChip.IDEAS, "kept")
        assertEquals("Kept", model.state.value.months.single().name)
        assertEquals(listOf("All", "Not sure where", "Ideas for posts", "With photos", "Sensitive", "Archived"), NotesChip.entries.map { it.label })
    }

    @Test fun theFilterNarrowsAndItsUseIsKept() {
        val pid = runBlocking {
            val pid = graph.runner.run(Action.AddProject("Photo book")).ids.single()
            note("in"); note("out")
            graph.runner.run(Action.FileNote("in", listOf(pid), emptyList(), Filing.BY_ME))
            pid
        }
        val model = NotesModel(graph)
        model.await { it.ids().size == 2 }
        model.on(NotesEvent.SetFilter(Filter(projectId = pid)))
        assertEquals(setOf("in"), model.await { it.filter.any }.ids())
        model.await { it.use[FilterKey.PROJECT] == 1 }
        assertNotNull(runBlocking { graph.status.get("filter:project") })
        // Ideas for posts has no filter row, so nothing stays narrowed unseen.
        model.on(NotesEvent.Show(NotesChip.IDEAS))
        model.on(NotesEvent.Show(NotesChip.ALL))
        assertEquals(setOf("in", "out"), model.await { it.chip == NotesChip.ALL && !it.filter.any }.ids())
    }

    @Test fun theEmptyListShowsBothSentencesAndOpensBringThingsIn() {
        val events = mutableListOf<NotesEvent>()
        compose.shot("notes-list-empty") { NotesScreen(NotesState(loading = false)) { events += it } }
        compose.onNodeWithText("Everything you add lands here.").assertIsDisplayed()
        compose.onNodeWithText("Bring in my Keep notes").performClick()
        compose.onNodeWithText("Ideas for posts").performClick()
        assertEquals(listOf(NotesEvent.Import, NotesEvent.Show(NotesChip.IDEAS)), events)
        compose.checkRules()
    }

    @Test fun whileItIsReadNothingSaysItIsEmpty() {
        compose.shot("notes-list-loading") { NotesScreen(NotesState()) {} }
        compose.onNodeWithText("Everything you add lands here.").assertDoesNotExist()
        compose.onNodeWithText("Bring in my Keep notes").assertDoesNotExist()
    }

    private fun full(): NotesState {
        val picture = File(compose.activity.filesDir, "photos/none.jpg")
        return NotesState(loading = false, today = clock.today(), months = listOf(NoteMonth("January", listOf(
            NoteItem("1", "Printing guide", "Photo book · just now", false),
            NoteItem("2", "Compared two printers", "Photo book · 2 days ago", true),
            NoteItem("3", "Cover idea: the blue door", "Photo book · 3 days ago", false, picture),
        ))))
    }

    @Test fun light() { compose.shot("notes-list") { NotesScreen(full()) {} }; compose.checkRules() }
    @Test fun dark() = compose.shot("notes-list-dark", dark = true) { NotesScreen(full()) {} }
    @Test fun large() { compose.shot("notes-list-200", textSize = 2f) { NotesScreen(full()) {} }; compose.checkRules() }

    private val ideas = PostIdeasState(loading = false, any = true, ideas = listOf(
        IdeaItem("i", "You decided Printly instead of Inkhouse because its matte paper is better.", PostIdeaState.NEW, "why", "Any time", "X · thread · Any time")))
    private val kept = NotesState(loading = false, chip = NotesChip.IDEAS,
        months = listOf(NoteMonth("Kept", listOf(NoteItem("k", "About the mint plant", "Balcony garden · in December", false)))))

    @Test fun ideas() {
        compose.shot("notes-list-ideas") { NotesScreen(kept, ideas) {} }
        compose.onNodeWithText("About the mint plant").assertIsDisplayed()
        compose.checkRules()
    }
    @Test fun ideasDark() = compose.shot("notes-list-ideas-dark", dark = true) { NotesScreen(kept, ideas) {} }
    @Test fun ideasLarge() = compose.shot("notes-list-ideas-200", textSize = 2f) { NotesScreen(kept, ideas) {} }

    private fun NoteModel.await(ready: (NoteState) -> Boolean): NoteState = runBlocking { withTimeout(30_000) { state.first { !it.loading && ready(it) } } }

    @Test fun moreMakesAGoalFromTheNoteAndAsksForAPlan() {
        runBlocking { note("Learn bookbinding") }
        val model = NoteModel(graph, "Learn bookbinding")
        model.await { it.text.isNotEmpty() }
        model.on(NoteEvent.MakeGoal)
        model.await { it.undo != null }
        val goal = runBlocking { graph.db.daoOf(Tables.link).many(androidx.room.RoomRawQuery("SELECT * FROM link WHERE role = 'MADE_FROM'")) }.single()
        assertEquals(Kind.GOAL to "Learn bookbinding", goal.fromKind to goal.toId)
        model.on(NoteEvent.Plan(opportunities = true))
        val plan = model.await { it.plan != null }.plan!!
        assertEquals("Learn bookbinding", plan.sentence)
        model.on(NoteEvent.PlanClosed(null))
        model.await { it.plan == null }
    }

    @Test fun aSensitiveNoteGivesNoWordsToAPlan() {
        runBlocking { note("Blood test results", sensitive = true) }
        val model = NoteModel(graph, "Blood test results")
        model.await { it.askFirst }
        model.on(NoteEvent.Plan(opportunities = false))
        assertNull(model.await { it.plan != null }.plan!!.sentence)
        model.on(NoteEvent.LookFor("diet courses"))
        model.on(NoteEvent.NoWords)
        assertEquals("diet courses", model.await { it.plan?.sentence != null }.plan!!.sentence)
    }

    @Test fun aNoteWithoutWordsIsAskedForThem() {
        runBlocking { graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded"; put(Tables.note, Note(id = "empty", text = "", createdAt = now, updatedAt = now)) } }
        val model = NoteModel(graph, "empty")
        model.await { !it.gone }
        model.on(NoteEvent.Plan(opportunities = false))
        assertNull(model.await { it.plan != null }.plan!!.sentence)
    }

    private val went = mutableListOf<Route>()
    private fun show(route: Route) = compose.setContent { OneTheme { Screen(route, graph, Nav(go = { went += it }, back = {})) } }
    private fun waitFor(text: String) = compose.waitUntil(30_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun lookForOpportunitiesOnANoteShowsThePlanSheet() {
        runBlocking { note("Grants for photo books") }
        show(Route.NoteOf("Grants for photo books"))
        waitFor("More")
        compose.onNodeWithText("More").performClick()
        waitFor("Make it a topic")
        compose.onNodeWithText("Look for opportunities").performScrollTo().performClick()
        waitFor("Follow this")
        val link = runBlocking {
            withTimeout(30_000) {
                var found: Link? = null
                while (found == null) found = graph.db.daoOf(Tables.link).many(androidx.room.RoomRawQuery("SELECT * FROM link WHERE role = 'FOR'")).firstOrNull()
                found
            }
        }
        assertEquals(Kind.NOTE to "Grants for photo books", link!!.toKind to link.toId)
    }

    @Test fun theKeptNoteLeadsToItsIdeaWhereUsedItClosesIt() {
        ideaRow("i1")
        val noteId = runBlocking {
            graph.runner.run(Action.SetPostIdea("i1", PostIdeaState.KEPT))
            graph.store.get(Tables.postIdea, "i1")!!.noteId!!
        }
        show(Route.NoteOf(noteId))
        waitFor("The idea for a post")
        compose.onNodeWithText("The idea for a post").performClick()
        assertEquals(listOf<Route>(Route.OneThing(Kind.POST_IDEA, "i1")), went)
    }

    @Test fun usedItOnAKeptIdeaCard() {
        ideaRow("i1", PostIdeaState.KEPT)
        show(Route.OneThing(Kind.POST_IDEA, "i1"))
        waitFor("Used it")
        compose.onNodeWithText("Used it").performScrollTo().performClick()
        compose.waitUntil(30_000) { runBlocking { graph.store.get(Tables.postIdea, "i1")!!.state == PostIdeaState.USED } }
    }
}
