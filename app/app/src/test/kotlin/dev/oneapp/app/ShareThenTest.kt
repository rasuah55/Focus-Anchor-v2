package dev.oneapp.app

import android.content.Intent
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.ui.share.DayChip
import dev.oneapp.app.ui.share.MadeTask
import dev.oneapp.app.ui.share.ShareContent
import dev.oneapp.app.ui.share.ShareEvent
import dev.oneapp.app.ui.share.ShareModel
import dev.oneapp.app.ui.share.ShareState
import dev.oneapp.app.ui.share.Shared
import dev.oneapp.app.ui.share.dayChips
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.action.ResearchStarter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val app: OneApp get() = ApplicationProvider.getApplicationContext()

private suspend fun tasks(graph: AppGraph): List<Task> {
    var found = emptyList<Task>()
    graph.store.quiet { found = many(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL") }
    return found
}

/** K1.2: what to do with a note, on the real handlers. Monday, 4 January 2027. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareThenTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val looks = mutableListOf<String>()
    private val starter = object : ResearchStarter {
        override fun dig(kind: Kind, id: String) = Unit
        override fun check(topicId: String?) = Unit
        override fun once(topicId: String, dig: Boolean) { looks += topicId }
        override fun redo(findingId: String) = Unit
        override fun running() = emptyFlow<Set<String>>()
    }
    private val base = testGraph(clock, FakeNet())
    private val graph = object : AppGraph(base.context, clock, base.db, FakeNet().client()) { override val researchStarter: ResearchStarter = starter }
    private val main = TestCoroutineScheduler()
    private val sheets = mutableListOf<ShareModel>()

    @Before fun open() = Dispatchers.setMain(StandardTestDispatcher(main))

    @After fun close() {
        runBlocking { sheets.forEach { it.closeAndWait() } }
        Dispatchers.resetMain()
        graph.db.close()
    }

    private fun sheet(text: String, subject: String? = null, id: String = "n1", task: String? = null) =
        ShareModel(graph, id, Shared(text, subject, emptyList()), { null }, { false }, task).also { sheets += it }

    private suspend fun ShareModel.shows(that: (ShareState) -> Boolean = { !it.loading }): ShareState = withTimeout(30_000) { state.first(that) }
    private suspend fun ShareModel.closeAndWait() { on(ShareEvent.Close); shows { it.closed } }
    private suspend fun ShareModel.makes(): ShareState { shows(); on(ShareEvent.MakeTask); return shows { it.made != null } }

    @Test fun aTaskFromTheNoteForTomorrowAndTodayMovesTheSameOne() = runBlocking {
        val model = sheet("Call the printer")
        val made = model.makes().made!!
        assertEquals(listOf("Today", "Tomorrow", "At the weekend"), made.days.map { it.label })
        assertNull(made.chosen)
        model.on(ShareEvent.Day("2027-01-05"))
        model.shows { it.made?.chosen == "2027-01-05" }
        val task = tasks(graph).single()
        assertEquals(listOf("Call the printer", "2027-01-05", Kind.NOTE, "n1"), listOf(task.text, task.doOn, task.fromKind, task.fromId))
        model.on(ShareEvent.Day("2027-01-04"))
        model.shows { it.made?.chosen == "2027-01-04" }
        assertEquals(listOf(task.id to "2027-01-04"), tasks(graph).map { it.id to it.doOn })
        assertEquals("Call the printer", graph.store.get(Tables.note, "n1")!!.text)
        val did = graph.db.logQueries().page("", null, 50).first().map { it.did }
        assertTrue("Added a task" in did && "Saved a note" in did, "$did")
    }

    @Test fun theDayInMyWordsIsChosenAlready() = runBlocking {
        val made = sheet("Call the printer on Friday").makes().made!!
        assertEquals("2027-01-08", made.chosen)
        assertEquals(DayChip("Friday", "2027-01-08"), made.days.last())
        assertEquals(listOf("Call the printer" to "2027-01-08"), tasks(graph).map { it.text to it.doOn })
    }

    @Test fun theWeekendIsSaturdayAndALaterDayHasItsDate() {
        val monday = LocalDate.parse("2027-01-04")
        assertEquals("2027-01-09", dayChips(monday, null).last().day)
        assertEquals(3, dayChips(monday, "2027-01-05").size)
        assertEquals("18 January", dayChips(monday, "2027-01-18").last().label)
        assertEquals("4 January 2028", dayChips(monday, "2028-01-04").last().label)
    }

    @Test fun aDeadlineStaysAndItsDayIsChosen() = runBlocking {
        assertEquals("2027-01-08", sheet("Send the form by Friday").makes().made!!.chosen)
        assertEquals("2027-01-08", tasks(graph).single().dueOn)
    }

    @Test fun aLinksTaskIsItsTitleInTheNotesProject() = runBlocking {
        graph.store.write(By.ME, Action.BackUp) {
            did = "Started"
            put(Tables.project, Project(id = "p", title = "Photo book", stateSince = 0, lastWorkAt = 1, createdAt = 0, updatedAt = 0))
        }
        sheet("https://example.com/a", "Photo book: paper for Friday").makes()
        val task = tasks(graph).single()
        assertEquals("p", task.projectId)
    }

    @Test fun aLinkWithoutASubjectTakesThePagesTitle() = runBlocking {
        val model = sheet("https://example.com/a")
        model.shows()
        graph.store.quiet { }
        graph.store.write(By.APP, Action.BackUp) {
            did = "Read"
            val page = many(Tables.page, "SELECT * FROM page").single()
            put(Tables.page, page.copy(title = "Printing guide for tomorrow"))
        }
        model.makes()
        assertEquals(listOf("Printing guide for tomorrow" to null), tasks(graph).map { it.text to it.doOn })
    }

    @Test fun lookIntoItSaysWhatItLooksUpAndKeepsTheNote() = runBlocking {
        val model = sheet("Are clay pots frost safe")
        model.shows()
        model.on(ShareEvent.LookUp)
        assertEquals("Looking up: Are clay pots frost safe", model.shows { it.looked != null }.looked)
        assertEquals(1, looks.size)
        assertEquals("Are clay pots frost safe", graph.store.get(Tables.note, "n1")!!.text)
    }

    @Test fun nothingSensitiveIsLookedUp() = runBlocking {
        val model = sheet("Are clay pots frost safe")
        model.shows()
        model.on(ShareEvent.Sensitive(true))
        model.on(ShareEvent.LookUp)
        model.closeAndWait()
        assertNull(model.state.value.looked)
        assertEquals(emptyList(), looks)
    }

    @Test fun norWhatIsFiledUnderASensitiveProject() = runBlocking {
        graph.store.write(By.ME, Action.BackUp) {
            did = "Started"
            put(Tables.project, Project(id = "p", title = "Photo book", sensitive = true, stateSince = 0, lastWorkAt = 1, createdAt = 0, updatedAt = 0))
        }
        val model = sheet("Paper for the photo book")
        assertTrue(model.shows().inSensitive)
        model.on(ShareEvent.LookUp)
        model.closeAndWait()
        assertEquals(emptyList(), looks)
    }

    @Test fun aRestoredSheetShowsItsTaskAndMakesNoSecondOne() = runBlocking {
        val first = sheet("Call the printer")
        first.makes()
        val id = first.taskId!!
        first.closeAndWait()
        val again = sheet("Call the printer", task = id)
        again.shows { it.made != null }
        again.on(ShareEvent.MakeTask)
        again.closeAndWait()
        assertEquals(1, tasks(graph).size)
    }
}

/** Turning the phone, through the activity. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareThenActivityTest {
    private fun pump() = shadowOf(Looper.getMainLooper()).let { looper -> var left = 500; while (left-- > 0 && !looper.isIdle) looper.runOneTask() }
    private fun until(done: suspend () -> Boolean) = runBlocking { withTimeout(30_000) { while (!done()) { pump(); delay(10) } } }

    @Test fun turningThePhoneMakesNoSecondTask() {
        val intent = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Call the printer")
        val screen = Robolectric.buildActivity(ShareActivity::class.java, intent).setup()
        until { screen.get().model!!.state.value.loading.not() }
        screen.get().model!!.on(ShareEvent.MakeTask)
        until { tasks(app.graph).size == 1 }
        screen.recreate()
        pump()
        screen.get().model!!.on(ShareEvent.MakeTask)
        screen.pause().stop()
        until { screen.get().isFinishing }
        runBlocking { assertEquals(1, tasks(app.graph).size) }
    }
}

/** Pictures of the second row. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ShareThenSheetTest {
    @get:Rule val compose = createComposeRule()

    @Composable private fun Surface(state: ShareState, on: (ShareEvent) -> Unit = {}) {
        Box(Modifier.fillMaxSize().background(Look.colors.surface).padding(Look.space.side)) { Box(Modifier.padding(top = 24.dp)) { ShareContent(state, on) } }
    }

    private val chips = ShareState(loading = false, about = "Call the printer on Friday")
    private val made = chips.copy(made = MadeTask(dayChips(LocalDate.parse("2027-01-04"), "2027-01-08"), "2027-01-08"), looked = "Looking up: Are clay pots frost safe")

    @Test fun row() { compose.shot("share-then") { Surface(chips) }; compose.checkRules() }
    @Test fun rowLarge() { compose.shot("share-then-200", textSize = 2f) { Surface(chips) }; compose.checkRules() }
    @Test fun task() { compose.shot("share-task") { Surface(made) }; compose.checkRules() }
    @Test fun taskLarge() { compose.shot("share-task-200", textSize = 2f) { Surface(made) }; compose.checkRules() }

    @Test fun sensitiveHasNoLook() {
        val state = mutableStateOf(chips)
        val events = mutableListOf<ShareEvent>()
        compose.shot("share-then-sensitive") { Surface(state.value) { events += it } }
        compose.onNodeWithText("Make it a task").performClick()
        compose.onNodeWithText("Look into it").performClick()
        assertEquals(listOf(ShareEvent.MakeTask, ShareEvent.LookUp), events.filter { it != ShareEvent.Touched })
        state.value = chips.copy(sensitive = true)
        compose.onNodeWithText("Make it a task").assertIsDisplayed()
        compose.onNodeWithText("Look into it").assertDoesNotExist()
        state.value = chips.copy(inSensitive = true)
        compose.onNodeWithText("Look into it").assertDoesNotExist()
    }
}
