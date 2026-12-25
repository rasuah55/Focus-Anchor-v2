package dev.oneapp.app.ui.posts

import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.box.BoxCard
import dev.oneapp.app.ui.box.BoxModel
import dev.oneapp.app.ui.box.BoxScreen
import dev.oneapp.app.ui.box.BoxState
import dev.oneapp.app.ui.box.DoneLine
import dev.oneapp.app.ui.box.BoxEvent
import dev.oneapp.app.ui.projects.MoreEvent
import dev.oneapp.app.ui.projects.MoreModel
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.assistant.LineKind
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

/** Asked for in the box or on a project, the ideas come as cards right there. No key, no network. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class BestIdeasTest {
    @get:Rule val compose = createComposeRule()
    private val clock = TestClock()
    private val graph = testGraph(clock)

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private suspend fun note(id: String, text: String, project: String? = null) {
        val at = clock.now() - 86_400_000L
        graph.store.write(By.ME, Action.EditNote("x", "")) {
            did = "Added a test row"
            put(Tables.note, Note(id = id, text = text, updateKind = UpdateKind.PROGRESS, aboutKind = project?.let { Kind.PROJECT }, aboutId = project,
                createdAt = at, updatedAt = at))
        }
    }

    @Test fun whatCouldIPostAboutPhotoPrintingShowsCardsInTheBox() = runBlocking {
        note("n1", "Finished the photo printing test")
        val model = BoxModel(graph, null)
        model.on(BoxEvent.Type("what could I post about photo printing?"))
        withTimeout(30_000) { model.state.first { it.kind == LineKind.COMMAND && !it.busy } }
        model.on(BoxEvent.Go)
        val card = withTimeout(30_000) { model.state.first { it.card is BoxCard.Done && !it.busy } }.card as BoxCard.Done
        assertEquals(1, card.ideas.size)
        val ideas = PostIdeasModel(graph, only = card.ideas)
        val shown = withTimeout(30_000) { ideas.state.first { !it.loading } }
        assertEquals("You finished Finished the photo printing test. What it took, and what you'd do differently.", shown.ideas.single().point)
    }

    @Test fun onlyTheBestThreeOfWhatWasAskedFor() = runBlocking<Unit> {
        for (n in 1..5) note("n$n", "Finished part $n of the book")
        val ids = graph.runner.run(Action.SuggestPosts()).ids
        assertEquals(5, ids.size)
        val model = PostIdeasModel(graph, only = ids.drop(1))
        val three = withTimeout(30_000) { model.state.first { !it.loading } }.ideas.map { it.id }
        assertEquals(3, three.size)
        assertTrue(ids[0] !in three)
    }

    @Test fun aProjectsMoreBringsItsIdeasAndSaysWhenThereIsNothing() = runBlocking<Unit> {
        val project = graph.runner.run(Action.AddProject("Photo book")).ids.first()
        val empty = graph.runner.run(Action.AddProject("Balcony")).ids.first()
        note("n1", "Finished the cover", project)
        val model = MoreModel(graph, project)
        model.on(MoreEvent.Ideas)
        val up = withTimeout(30_000) { model.state.first { it.ideas?.working == false } }
        assertEquals(1, up.ideas?.ids?.size)

        val none = MoreModel(graph, empty)
        none.on(MoreEvent.Ideas)
        val said = withTimeout(30_000) { none.state.first { it.undo != null && it.ideas == null } }
        assertEquals("Nothing on Balcony to build an idea on yet.", said.undo?.line)
    }

    private val state = PostIdeasState(
        loading = false, any = true,
        ideas = listOf(
            IdeaItem("i1", "You finished the photo printing test. What it took, and what you'd do differently.", PostIdeaState.NEW,
                "You did this on Tuesday.", "Any time", "X · thread · Any time"),
            IdeaItem("i2", "12 tonnes: India’s central bank bought more gold.", PostIdeaState.NEW, "In the news this week.", "Now", "X · tweet · Now"),
        ),
    )
    private val asked = BoxState(earlier = emptyList(), card = BoxCard.Done(
        listOf(DoneLine("Came up with 2 ideas for posts", "what could I post?", "l1")), emptyList(), listOf("i1", "i2")))

    private fun draw(name: String, size: Float = 1f, dark: Boolean = false) {
        compose.shot(name, dark, size) { BoxScreen(asked, {}, ideas = { BestIdeas(state, {}, {}) }) }
        compose.checkRules()
    }

    @Test fun theBoxWithItsCards() {
        draw("box-ideas")
        compose.onNodeWithText("See all").performScrollTo().assertExists()
        compose.onNodeWithText("X · tweet · Now").performScrollTo().performClick()
    }

    @Test fun theBoxWithItsCardsLarge() = draw("box-ideas-200", size = 2f)

    @Test fun theBoxWithItsCardsDark() = draw("box-ideas-dark", dark = true)

    @Test fun giveMeIdeasStaysUnderMoreWhenThereAreSome() {
        val said = mutableListOf<PostEvent>()
        compose.shot("posts-more") { PostIdeasList(state, { said += it }) }
        compose.onNodeWithText("More").performClick()
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/shots/posts-more.png")
        compose.onNodeWithText("Give me ideas").performClick()
        assertEquals(listOf<PostEvent>(PostEvent.Suggest), said.toList())
    }
}
