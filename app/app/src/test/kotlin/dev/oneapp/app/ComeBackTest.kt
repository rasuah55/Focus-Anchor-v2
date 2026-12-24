package dev.oneapp.app

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Shell
import dev.oneapp.app.ui.Where
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.app.ui.whereIWas
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Kind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** K2.5: I come back to where I was on the same day, also after Android closed the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ComeBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val restoration = StateRestorationTester(compose)
    private val clock = TestClock()
    private lateinit var graph: AppGraph
    private lateinit var where: Where

    @Before fun open() {
        graph = testGraph(clock)
        runBlocking { graph.status.ok("first:end") }   // past the first start, which shows until then
    }

    @After fun close() {
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }   // ends the models before their database closes
        graph.db.close()
    }

    private fun projects(count: Int) = runBlocking {
        (1..count).map { graph.runner.run(Action.AddProject("Project $it")).ids.first().also { clock.forward(minutes = 1) } }
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = compose.waitUntil(10_000) { shown(text) }

    /** As when Android closed the app: the saved state comes back, the models are gone. */
    private fun closedAndReopened() {
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        restoration.emulateSavedInstanceStateRestore()
    }

    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    /** The box and a screen with a line to type in, as the shell holds them. */
    private fun typingApp() = restoration.setContent {
        OneTheme {
            where = whereIWas(graph)
            val here = where.trail.here
            Shell(here, { where.show(where.trail.go(it)) }, box = { Typed("box") }, content = { where.pages.SaveableStateProvider(here.toString()) { Typed("search") } })
        }
    }

    @Composable private fun Typed(tag: String) {
        var line by rememberSaveable { mutableStateOf("") }
        TextField(line, { line = it }, Modifier.testTag(tag), label = { Text(tag) })
    }

    @Test fun aProjectIsStillOpenBackLeadsToProjectsAndTheListStandsWhereItStood() {
        projects(30)
        restoration.setContent { App(graph) }
        compose.onNode(hasText("Projects") and isSelectable()).performClick()
        waitFor("Project 30")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Project 5"))
        compose.onNodeWithText("Project 5").performClick()
        waitFor("Add a line")

        closedAndReopened()
        waitFor("Add a line")
        compose.onNodeWithText("Project 5").assertIsDisplayed()

        back()
        compose.onNode(hasText("Projects") and isSelectable()).assertIsSelected()
        waitFor("Project 5")
        compose.onNodeWithText("Project 5").assertIsDisplayed()
        compose.onNodeWithText("Project 30").assertDoesNotExist()
    }

    @Test fun aHalfTypedLineInTheBoxAndInANotesScreenIsStillThere() {
        typingApp()
        compose.runOnUiThread { where.show(where.trail.go(Route.Notes)) }
        compose.onNodeWithTag("box").performTextInput("call the pri")
        compose.onNodeWithTag("search").performTextInput("phot")

        closedAndReopened()
        compose.onNodeWithTag("box").assertTextContains("call the pri")
        compose.onNodeWithTag("search").assertTextContains("phot")
        assertEquals(Route.Notes, where.trail.here)
    }

    @Test fun restoredOnTheNextDayTheAppShowsToday() {
        val id = projects(1).single()
        typingApp()
        compose.runOnUiThread { where.show(where.trail.go(Route.Projects).go(Route.ProjectOf(id))) }
        compose.waitForIdle()
        clock.forward(days = 1)
        closedAndReopened()
        compose.waitForIdle()
        assertEquals(listOf<Route>(Route.Today), where.trail.routes)
    }

    @Test fun comingBackTheNextDayToAnAppStillRunningShowsTodayToo() {
        typingApp()
        compose.runOnUiThread { where.show(where.trail.go(Route.Notes)) }
        compose.waitForIdle()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(Route.Notes, where.trail.here, "the same day: it hasn't moved")

        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        clock.forward(days = 1)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(Route.Today, where.trail.here)
    }

    @Test fun whatWasDeletedMeanwhileIsLeftOutAndTheScreenBeforeItShows() {
        val id = projects(1).single()
        typingApp()
        compose.runOnUiThread { where.show(where.trail.go(Route.Projects).go(Route.ProjectOf(id))) }
        compose.waitForIdle()
        runBlocking { graph.runner.run(Action.Delete(Kind.PROJECT, id)) }
        closedAndReopened()
        compose.waitUntil(10_000) { where.trail.here == Route.Projects }
    }
}
