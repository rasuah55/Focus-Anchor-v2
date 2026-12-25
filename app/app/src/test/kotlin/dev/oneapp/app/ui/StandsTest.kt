package dev.oneapp.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.oneapp.app.AppGraph
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** No tap in the app ends on "This comes later.": every kind of thing leads to a page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class StandsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var graph: AppGraph

    @Before fun open() {
        mainInPlace()
        graph = testGraph()
    }

    @After fun close() {
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        endModels()
        graph.db.close()
    }

    @Test fun aKindWithoutAPageOfItsOwnLeadsToThePageItStandsOn() = runBlocking {
        graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded";
            put(Tables.project, Project(id = "pr", title = "Photo book", stateSince = 1, lastWorkAt = 1, createdAt = 1, updatedAt = 1))
            put(Tables.goal, Goal(id = "go", title = "Print it", createdAt = 1, updatedAt = 1))
            put(Tables.milestone, Milestone(id = "mi", goalId = "go", title = "Pick paper"))
            put(Tables.habit, Habit(id = "ha", title = "Walk", createdOn = "2027-01-01"))
            put(Tables.studySubject, StudySubject(id = "su", title = "Paper", createdAt = 1))
            put(Tables.studyCard, StudyCard(id = "ca", subjectId = "su", question = "Q", answer = "A", dueAt = 1))
            put(Tables.timeEntry, TimeEntry(id = "te", projectId = "pr", day = "2027-01-01", minutes = 5, createdAt = 1))
            put(Tables.note, Note(id = "no", text = "A note", createdAt = 1, updatedAt = 1))
            put(Tables.photo, Photo(id = "ph", noteId = "no", sha = "a", ext = "jpg", createdAt = 1))
            put(Tables.profileFact, ProfileFact(id = "fa", key = "city", label = "City", value = "Pune", updatedAt = 1))
        }
        suspend fun on(kind: Kind, id: String, route: Route) = assertEquals(Stands.On(route), standsOn(graph, kind, id), kind.name)
        on(Kind.MILESTONE, "mi", Route.GoalOf("go"))
        on(Kind.HABIT, "ha", Route.Projects)
        on(Kind.STUDY_CARD, "ca", Route.Study("su"))
        on(Kind.TIME_ENTRY, "te", Route.ProjectOf("pr"))
        on(Kind.PHOTO, "ph", Route.NoteOf("no"))
        on(Kind.PROFILE_FACT, "fa", Route.Profile)
        on(Kind.NOTE, "no", Route.NoteOf("no"))
        on(Kind.SETTING, Settings.aiOn.key, Route.LogStatus("AI and money"))
        on(Kind.LOG, "any", Route.LogStatus())
        // What a thing stood on was deleted: the thing was too.
        graph.store.write(By.ME, Action.AddNote("seed")) { did = "Seeded"; put(Tables.goal, graph.store.get(Tables.goal, "go")!!.copy(deletedAt = 2)) }
        assertEquals(Stands.Gone, standsOn(graph, Kind.MILESTONE, "mi"))
    }

    @Test fun whatIsNotThereSaysSoAndNothingSaysItComesLater() {
        var kind by mutableStateOf<Kind?>(null)
        val went = mutableListOf<Route>()
        compose.setContent { OneTheme { kind?.let { k -> key(k) { Screen(Route.OneThing(k, "nothing-$k"), graph, Nav(go = { went += it }, back = {})) } } } }
        fun saysDeleted() = compose.onAllNodes(hasText("This was deleted.")).fetchSemanticsNodes().isNotEmpty()
        for (next in Kind.entries) {
            // Nothing of the kind before stays on screen, so each one is waited for on its own.
            compose.runOnUiThread { kind = null }
            compose.waitUntil(30_000) { !saysDeleted() }
            went.clear()
            compose.runOnUiThread { kind = next }
            // A setting and the log are pages whatever the id; a timer that is gone goes to Today, as before.
            val goes = next == Kind.SETTING || next == Kind.LOG || next == Kind.TIMER
            compose.waitUntil("$next", 30_000) { if (goes) { compose.waitForIdle(); went.isNotEmpty() } else saysDeleted() }
            compose.onNode(hasText("This comes later.")).assertDoesNotExist()
        }
    }
}
