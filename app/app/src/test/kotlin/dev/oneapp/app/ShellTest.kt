package dev.oneapp.app

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Shell
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.model.Kind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** B1.1 check 1 is ManifestTest's; S1.4 check 2 (every route three layers deep at most) is here. The shell: the four places, the Box above them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ShellTest {
    @get:Rule val compose = createComposeRule()

    /** One of each route. A new route must be added here too; the count check below says so. */
    private val every: List<Route> = listOf(
        Route.Today, Route.Projects, Route.Following, Route.Notes, Route.Tasks, Route.DigestOf("2027-01-05"), Route.Digests,
        Route.ProjectOf("p1"), Route.GoalOf("g1"), Route.TopicOf("t1"), Route.SourceOf("s1"), Route.Findings("t1", "new"), Route.Opportunities,
        Route.NoteOf("n1"), Route.OneThing(Kind.FINDING, "f1"), Route.LogStatus(null), Route.Profile, Route.Likes, Route.FineTuning,
        Route.Study("sub1"), Route.BoxScreen("Photo book"), Route.FirstStart(null), Route.Restore, Route.Import, Route.PostIdeas, Route.AddMany,
    )

    @Test fun everyRouteIsOneTwoOrThreeLayersDeep() {
        assertEquals(Route::class.java.permittedSubclasses.size, every.size, "a route is missing from the list in this test")
        every.forEach { assertTrue(it.layer in 1..3, "${it::class.simpleName} is in layer ${it.layer}") }
    }

    @Test fun theFourPlacesAreAlwaysThereAndATapOpensThem() {
        val went = mutableListOf<Route>()
        compose.setContent { OneTheme { Shell(Route.Today, go = { went += it }, box = {}, content = {}) } }
        compose.onNodeWithText("Today").assertIsDisplayed()
        compose.onNodeWithText("Following").assertIsDisplayed()
        compose.onNodeWithText("Notes").assertIsDisplayed()
        compose.onNodeWithText("Projects").assertIsDisplayed().performClick()
        assertEquals(listOf<Route>(Route.Projects), went)
    }

    @Test fun settingsAreOneTapAwayBesideTheBox() {
        val went = mutableListOf<Route>()
        compose.setContent { OneTheme { Shell(Route.Notes, go = { went += it }, box = {}, content = {}) } }
        compose.onNodeWithContentDescription("Settings").assertIsDisplayed().performClick()
        assertEquals(listOf<Route>(Route.LogStatus()), went)
    }

    @Test fun theBoxSitsAboveThePlaces() {
        compose.shot("shell-today") { Shell(Route.Today, go = {}, box = { Text("Add, find or ask anything") }, content = { Text("This comes later.") }) }
        compose.onNodeWithText("Add, find or ask anything").assertIsDisplayed()
    }

    @Test fun placesAtTwoHundredPercentStillReadAndTheBoxStillShows() {
        compose.shot("shell-200", textSize = 2f) { Shell(Route.Following, go = {}, box = { Text("Add, find or ask anything") }, content = { Text("Tell me what you want to keep up with.") }) }
        compose.onNodeWithText("Following").assertIsDisplayed()
        compose.onNodeWithText("Add, find or ask anything").assertIsDisplayed()
    }

    @Test fun noBoxInTheFirstStart() {
        compose.setContent { OneTheme { Shell(Route.FirstStart(null), go = {}, box = { Text("Add, find or ask anything") }, content = {}) } }
        compose.onNodeWithText("Add, find or ask anything").assertDoesNotExist()
        compose.onNodeWithText("Today").assertDoesNotExist()
    }
}
