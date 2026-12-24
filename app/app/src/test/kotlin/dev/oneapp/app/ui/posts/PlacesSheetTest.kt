package dev.oneapp.app.ui.posts

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class PlacesSheetTest {
    @get:Rule val compose = createComposeRule()
    private val graph = testGraph(TestClock())

    @Before fun main() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val tweet = PostPlace("place-x-tweet", "X", "tweet", shape = "under 280 characters")
    private val thread = PostPlace("x2", "X", "thread", account = "balcony account", subjects = listOf("plants"), shape = "4 to 10 posts", on = false)
    private val state = PostIdeasState(loading = false, places = listOf(tweet, thread))

    @Test fun thePictureShowsTwoXRows() {
        compose.shot("places") { PlacesSheet(state, {}) {} }
        compose.onNodeWithText("Places and formats").assertIsDisplayed()
        compose.onNodeWithText("X · tweet").assertIsDisplayed()
        compose.onNodeWithText("X · thread · balcony account").assertIsDisplayed()
        compose.onNodeWithText("Add a place").assertIsDisplayed()
        // The sheet is a window of its own, so the whole screen is pictured.
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/places-screen.png")
    }

    @Test fun largeText() {
        compose.shot("places-200", textSize = 2f) { PlacesSheet(state, {}) {} }
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/places-200-screen.png")
    }

    @Test fun savingWithoutAFormatShowsTheLineAndSendsNothing() {
        val events = mutableListOf<PostEvent>()
        compose.shot("places-new") { PlacesSheet(state, { events += it }) {} }
        compose.onNodeWithText("Add a place").performClick()
        compose.onNode(hasSetTextAction() and hasText("Place")).performTextInput("Mastodon")
        compose.onNodeWithText("Save").performScrollTo().performClick()
        compose.onNodeWithText("Give it a name and a format.").performScrollTo().assertIsDisplayed()
        assertEquals(emptyList<PostEvent>(), events)
        compose.checkRules()
        compose.onNode(hasSetTextAction() and hasText("Format")).performTextInput("toot")
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(listOf<PostEvent>(PostEvent.SavePlace(Action.SetPostPlace(name = "Mastodon", format = "toot"))), events)
    }

    @Test fun aRowOpensItsFormAndRemoveSaysWhich() {
        val events = mutableListOf<PostEvent>()
        compose.shot("places-edit") { PlacesSheet(state, { events += it }) {} }
        compose.onNodeWithText("X · thread · balcony account").performClick()
        listOf("Place", "Format", "Account", "Only these subjects", "Usual length", "Use it", "Save").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/places-form.png")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("X · thread · balcony account").performClick()
        compose.onNodeWithText("Remove").performScrollTo().performClick()
        val same = Action.SetPostPlace("x2", "X", "thread", "balcony account", listOf("plants"), "4 to 10 posts", false)
        assertEquals(listOf(PostEvent.SavePlace(same), PostEvent.RemovePlace("x2")), events)
    }

    private fun PostIdeasModel.await(ready: (PostIdeasState) -> Boolean): PostIdeasState =
        runBlocking { withTimeout(30_000) { state.first { !it.loading && ready(it) } } }

    @Test fun openingSeedsThePlacesAndASavedOrRemovedOneStaysSo() = runBlocking {
        val model = PostIdeasModel(graph)
        model.await { it.places.isEmpty() }
        model.on(PostEvent.Places)
        val usual = model.await { it.places.isNotEmpty() }.places.size
        model.on(PostEvent.SavePlace(Action.SetPostPlace(name = "X", format = "thread", account = "balcony account", subjects = listOf("plants"))))
        val added = model.await { it.places.size == usual + 1 && it.undo != null }
        assertEquals("Added a place for posts", added.undo?.line)
        model.on(PostEvent.RemovePlace("place-linkedin"))
        model.await { s -> s.places.none { it.id == "place-linkedin" } }
        model.on(PostEvent.Places)
        model.on(PostEvent.Undo)
        model.await { s -> s.places.any { it.id == "place-linkedin" } }
        Unit
    }
}
