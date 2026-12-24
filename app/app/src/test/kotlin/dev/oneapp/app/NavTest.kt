package dev.oneapp.app

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Trail
import dev.oneapp.app.ui.openIntent
import dev.oneapp.app.ui.route
import dev.oneapp.app.ui.routeTo
import dev.oneapp.app.ui.thing
import dev.oneapp.core.model.Kind
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** Moving between screens: Back goes one step up, a place starts afresh, a notification opens its thing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NavTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val garden = Route.ProjectOf("p1")

    @Test fun backGoesOneStepUpAndFromAPlaceToToday() {
        val deep = Trail().go(Route.Projects).go(garden).go(Route.NoteOf("n1"))
        assertEquals(listOf(Route.Projects, garden, Route.NoteOf("n1")), deep.routes)
        assertEquals(garden, deep.back()!!.here)
        assertEquals(Trail(), deep.back()!!.back()!!.back())
        assertNull(Trail().back())
    }

    @Test fun openingWhatIsAlreadyOpenAddsNothing() {
        val twice = Trail().go(garden).go(Route.NoteOf("n1")).go(garden).go(garden)
        assertEquals(listOf(Route.Today, Route.NoteOf("n1"), garden), twice.routes)
    }

    @Test fun theTrailSurvivesAsText() {
        val trail = Trail().go(Route.Following).go(Route.Findings("t1", "new"))
        assertEquals(trail, Trail.of(trail.toText()))
        assertEquals(Trail(), Trail.of("something else"))
    }

    @Test fun everyThingHasAScreenAndTheScreenKnowsItsThing() {
        Kind.entries.filter { it != Kind.DIGEST }.forEach { assertEquals(it to "x", routeTo(it, "x").thing()) }
        assertEquals(Route.DigestOf("2027-01-05"), routeTo(Kind.DIGEST, "2027-01-05"))
    }

    @Test fun aNotificationOpensItsThing() {
        val app = RuntimeEnvironment.getApplication()
        val one = openIntent(app, Route.OneThing(Kind.FINDING, "f1")); val other = openIntent(app, Route.OneThing(Kind.FINDING, "f2"))
        assertEquals(Route.OneThing(Kind.FINDING, "f1"), one.route())
        assertNotEquals(true, one.filterEquals(other), "two notifications would share one PendingIntent")
        assertNull(Intent().putExtra("route", "{\"type\":\"nonsense\"}").route())
    }

    /** A restore empties the first start's end; arriving at Today opens what is left of it. */
    @Test fun comingToTodayWithTheFirstStartOpenShowsIt() {
        mainInPlace()
        val graph = testGraph()
        runBlocking { graph.status.ok("first:end") }
        compose.setContent { App(graph) }
        fun tab(name: String) = compose.onNode(hasText(name) and isSelectable())
        tab("Projects").performClick()
        tab("Projects").assertIsSelected()
        runBlocking {
            graph.db.openHelper.writableDatabase.execSQL("DELETE FROM status")
            listOf("what", "notify", "battery", "maker", "notes", "follow").forEach { graph.status.ok("first:$it", "done") }
        }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Pick a folder for backups. They stay if the app goes.")).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        endModels()
        graph.db.close()
    }

    @Test fun backWorksInTheApp() {
        mainInPlace()
        val graph = testGraph()
        runBlocking { graph.status.ok("first:end") }   // past the first start, which shows until then
        compose.setContent { App(graph) }
        fun tab(name: String) = compose.onNode(hasText(name) and isSelectable())   // the screen's own title says the same word once it has loaded
        tab("Projects").performClick()
        tab("Projects").assertIsSelected()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tab("Today").assertIsSelected()
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        endModels()
        graph.db.close()
    }
}
