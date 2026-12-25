package dev.oneapp.app.ui.opps

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.room.RoomRawQuery
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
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

/** O1.2: More on an opportunity, and Look for opportunities on the empty list. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class OppMoreTest {
    @get:Rule val compose = createComposeRule()
    private val graph = testGraph(TestClock())

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val grant = OppItem("o1", "Book grant", OppKind.FUNDING, OppState.NEW, url = "https://example.org/grant")

    @Test fun moreHoldsThreeLines() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-more") { OpportunityScreen(grant, null) { events += it } }
        fun pick(line: String) {
            compose.onNodeWithText("More").performScrollTo().performClick()
            compose.onNodeWithText(line).performClick()
        }
        pick("Make it a project")
        pick("Make it a goal")
        pick("Follow this")
        assertEquals(listOf(OppEvent.MakeProject("o1", "Book grant"), OppEvent.MakeGoal("o1", "Book grant"), OppEvent.Follow("https://example.org/grant")), events)
    }

    @Test fun aProjectAndAGoalAreMadeFromIt() {
        val model = OpportunitiesModel(graph)
        fun say(event: OppEvent, line: String) = runBlocking {
            model.on(event)
            withTimeout(30_000) { model.state.first { it.undo?.line == line } }
        }
        say(OppEvent.MakeProject("o1", "Book grant"), "Started Book grant")
        say(OppEvent.MakeGoal("o1", "Book grant"), "Added a goal: Book grant")
        val links = runBlocking { graph.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE role = 'MADE_FROM'")) }
        assertEquals(setOf(Kind.PROJECT, Kind.GOAL), links.map { it.fromKind }.toSet())
        assertEquals(setOf(Kind.FINDING to "o1"), links.map { it.toKind to it.toId }.toSet())
    }

    @Test fun theEmptyListAsksWhatToLookFor() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-empty-look") { OpportunitiesScreen(OppsState(loading = false)) { events += it } }
        compose.onNodeWithText("Nothing yet that fits you.").assertIsDisplayed()
        compose.onNodeWithText("Look for opportunities").performClick()
        compose.onNodeWithText("In a few words, what should I look for?").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("photo grants")
        compose.onNodeWithText("Look").performClick()
        assertEquals(listOf<OppEvent>(OppEvent.LookFor("photo grants")), events)
    }

    @Test fun noButtonWhileASearchRuns() {
        compose.shot("opps-empty-searching") { OpportunitiesScreen(OppsState(loading = false, searching = true)) {} }
        compose.onNodeWithText("Look for opportunities").assertDoesNotExist()
    }
}
