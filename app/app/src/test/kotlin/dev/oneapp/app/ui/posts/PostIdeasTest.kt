package dev.oneapp.app.ui.posts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.action.link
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
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.test.assertEquals

/** The real queries and actions for the model; drawn states for the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class PostIdeasTest {
    @get:Rule val compose = createComposeRule()
    private val clock = TestClock()
    private val graph = testGraph(clock)

    @Before fun main() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val card = IdeaItem(
        "i1", "You decided Printly instead of Inkhouse because its matte paper is better and five copies cost less.", PostIdeaState.NEW,
        "You did this on Tuesday.", "Soon", "X · thread · Soon", missing = "Only one source so far: check the number.",
        toWait = "After 12 March it needs a new angle.",
        sources = listOf(SourceItem(Kind.NOTE, "n", "Compared two printers", "note · 3 January"), SourceItem(Kind.DECISION, "d", "Print with Printly", "decision · 29 December 2026")),
        places = listOf("X thread · 4 to 10 posts: Go through the steps, one per post."),
    )
    private val full = PostIdeasState(
        loading = false, any = true,
        ideas = listOf(card, IdeaItem("i2", "12 tonnes: India’s central bank bought more gold.", PostIdeaState.NEW, "In the news this week.", "Now", "X · tweet · Now")),
    )

    @Composable private fun Page(state: PostIdeasState, on: (PostEvent) -> Unit = {}) {
        Box(Modifier.fillMaxSize().background(Look.colors.bg)) {
            PostIdeasList(state, on, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side))
        }
    }

    @Test fun aClosedCardShowsThePointPlaceFormatAndUrgency() {
        compose.shot("posts-full") { Page(full) }
        compose.onNodeWithText("X · thread · Soon").assertIsDisplayed()
        compose.onNodeWithText("X · tweet · Now").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun anOpenCardShowsEverythingAsWordedAndItsButtonsAnswer() {
        val events = mutableListOf<PostEvent>()
        compose.shot("posts-open") { Page(full) { events += it } }
        compose.onNodeWithText(card.point).performClick()
        listOf("You did this on Tuesday.", "Soon", "After 12 March it needs a new angle.", "Still missing: Only one source so far: check the number.",
            "Based on", "Compared two printers", "note · 3 January", "Print with Printly", "decision · 29 December 2026", "Where it could go",
            "X thread · 4 to 10 posts: Go through the steps, one per post.").forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        compose.checkRules()
        listOf("Keep", "Used it", "Not this one", "Compared two printers").forEach { compose.onNodeWithText(it).performScrollTo().performClick() }
        compose.onAllMore().performScrollTo().performClick()
        listOf("Make it a task", "Make it a project").forEach { compose.onNodeWithText(it).performScrollTo().performClick() }
        assertEquals(listOf(
            PostEvent.Set("i1", PostIdeaState.KEPT), PostEvent.Set("i1", PostIdeaState.USED), PostEvent.Set("i1", PostIdeaState.TURNED_DOWN),
            PostEvent.Open(Kind.NOTE, "n"), PostEvent.MakeTask("i1", card.point), PostEvent.MakeProject("i1", card.point),
        ), events)
    }

    @Test fun empty() {
        val events = mutableListOf<PostEvent>()
        compose.shot("posts-empty") { Page(PostIdeasState(loading = false)) { events += it } }
        compose.onNodeWithText("Ideas for posts will show up here.").assertIsDisplayed()
        compose.onNodeWithText("Give me ideas").performClick()
        assertEquals(listOf<PostEvent>(PostEvent.Suggest), events)
        compose.checkRules()
    }

    @Test fun nothingMatches() {
        compose.shot("posts-nomatch") { Page(PostIdeasState(loading = false, any = true, filter = IdeaFilter(field = "Garden"))) }
        compose.onNodeWithText("No ideas match.").assertIsDisplayed()
        compose.onNodeWithText("Clear filters").assertIsDisplayed()
    }

    @Test fun working() {
        compose.shot("posts-working") { Page(PostIdeasState(loading = false, working = true)) }
        compose.onNodeWithText("Looking through what you did.").assertIsDisplayed()
    }

    @Test fun oneIdeaOnItsOwnIsOpen() = compose.shot("posts-card") { PostIdeaScreen(full) {} }
    @Test fun dark() = compose.shot("posts-dark", dark = true) { PostIdeaScreen(full) {} }
    @Test fun largeText() = compose.shot("posts-200", textSize = 2f) { PostIdeaScreen(full) {} }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllMore() = onAllNodes(androidx.compose.ui.test.hasText("More"))[1]

    private suspend fun idea(id: String, fits: List<PostFit> = emptyList(), fields: List<String> = emptyList(), created: Long = 1) = graph.store.quiet {
        put(Tables.postIdea, PostIdea(id = id, point = "Point $id", whyNow = "From an old note.", fits = fits, fields = fields, subject = id, createdAt = created))
    }

    private fun PostIdeasModel.await(ready: (PostIdeasState) -> Boolean): PostIdeasState =
        runBlocking { withTimeout(30_000) { state.first { !it.loading && ready(it) } } }

    private suspend fun seedTwo(): String {
        dev.oneapp.data.action.seedPlaces(graph.store)
        idea("book", listOf(PostFit("place-substack", "Why.", "800 to 1,500 words")), listOf("Printing"), created = 2)
        idea("garden", fields = listOf("Plants"))
        val p = graph.runner.run(Action.AddProject("Photo book")).ids.first()
        graph.store.write(By.ME, Action.AddNote("Compared two printers")) {
            did = "Saved a note"
            put(Tables.note, Note(id = "n", text = "Compared two printers\nmore", createdAt = clock.now(), updatedAt = clock.now()))
            link(Kind.NOTE to "n", Kind.PROJECT to p, LinkRole.IN, By.ME)
            link(Kind.POST_IDEA to "book", Kind.NOTE to "n", LinkRole.BASED_ON, By.APP)
        }
        return p
    }

    @Test fun filteringByProjectShowsOnlyIdeasWithASourceInIt() = runBlocking {
        val p = seedTwo()
        val model = PostIdeasModel(graph)
        val all = model.await { it.ideas.size == 2 && it.ideas[0].sources.isNotEmpty() && it.choices.projects.isNotEmpty() && it.ideas[0].places.isNotEmpty() }
        val book = all.ideas[0]
        val date = clock.today().format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH))
        assertEquals(listOf(SourceItem(Kind.NOTE, "n", "Compared two printers", "note · $date")), book.sources)
        assertEquals("Substack · essay · Any time", book.muted)
        assertEquals(listOf("Substack essay · 800 to 1,500 words: Why."), book.places)
        assertEquals(listOf("Photo book"), all.choices.projects.map { it.name })

        fun shown(f: IdeaFilter): List<String> {
            model.on(PostEvent.Narrow(f))
            return model.await { it.filter == f }.ideas.map { it.id }
        }
        assertEquals(listOf("book"), shown(IdeaFilter(projectId = p)))
        assertEquals(listOf("book"), shown(IdeaFilter(placeId = "place-substack")))
        assertEquals(listOf("book"), shown(IdeaFilter(format = "essay")))
        assertEquals(listOf("garden"), shown(IdeaFilter(field = "Plants")))
        assertEquals(emptyList(), shown(IdeaFilter(field = "Plants", projectId = p)))
    }

    @Test fun answersGoThroughTheRunnerAndUndoBringsTheCardBack() = runBlocking {
        seedTwo()
        val model = PostIdeasModel(graph)
        model.await { it.ideas.size == 2 }
        model.on(PostEvent.Set("book", PostIdeaState.USED))
        assertEquals("Marked as used", model.await { it.ideas.size == 1 && it.undo != null }.undo?.line)
        // On its own screen a used idea is still there, with its source.
        val one = PostIdeasModel(graph, focus = "book").await { it.ideas.firstOrNull()?.sources?.isNotEmpty() == true }
        assertEquals(PostIdeaState.USED, one.ideas.single().state)
        model.on(PostEvent.Undo)
        model.await { it.ideas.size == 2 }
        Unit
    }

    @Test fun aTaskAndAProjectAreMadeFromTheIdea() = runBlocking {
        val model = PostIdeasModel(graph)
        val point = "A point that is longer than sixty letters so the project title has to be cut short"
        model.on(PostEvent.MakeTask("x", point))
        model.await { it.undo != null }
        model.on(PostEvent.MakeProject("x", point))
        model.await { it.undo?.line?.contains("roject") == true }
        val task = graph.store.db.openHelper.readableDatabase.query("SELECT text, fromKind, fromId FROM task")
        task.moveToFirst()
        assertEquals(listOf("Write: $point", "POST_IDEA", "x"), listOf(task.getString(0), task.getString(1), task.getString(2)))
        val project = graph.store.db.openHelper.readableDatabase.query("SELECT title FROM project")
        project.moveToFirst()
        assertEquals(point.take(60).trim(), project.getString(0))
    }

    @Test fun givingIdeasWithNothingDoneSaysSo() = runBlocking {
        val model = PostIdeasModel(graph)
        model.await { !it.any }
        model.on(PostEvent.Suggest)
        assertEquals("Nothing new worth posting about this week.", model.await { it.none != null && !it.working }.none)
    }
}
