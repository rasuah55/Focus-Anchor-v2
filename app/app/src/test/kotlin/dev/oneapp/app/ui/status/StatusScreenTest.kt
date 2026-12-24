package dev.oneapp.app.ui.status

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Task
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.status.HealthLine
import dev.oneapp.app.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import dev.oneapp.app.ui.Route
import dev.oneapp.app.phone.Step
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * B3.3 and B3.1 on the screen: all good says "Everything is running.", and a tap on the backup line opens its group.
 * The model test reads the real status rows and settings of a graph with a clock it moves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class StatusScreenTest {
    @get:Rule val compose = createComposeRule()

    private val allGood = StatusState(
        loading = false,
        folded = listOf(
            HealthLine("search:exa", true, "Searched this morning.", "Services and keys"),
            HealthLine("digest", true, "Digest ready this morning.", "Phone"),
            HealthLine("backup", true, "Backed up this morning.", "Backup and desktop"),
        ),
        open = listOf(HealthLine("money", true, "₹148 of ₹2,000 this month.", "AI and money")),
        allRunning = true,
        going = listOf("Opened on 24 of the last 30 days"),
        groups = listOf(SettingGroup("Backup and desktop", listOf(SettingItem(Settings.backupFolder, "")))),
    )

    @Test fun allGoodSaysEverythingIsRunning() {
        compose.setContent { OneTheme { StatusScreen(allGood, {}, {}) } }
        compose.onNodeWithText("Everything is running.").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Backed up this morning.").fetchSemanticsNodes().isEmpty(), "good lines stay folded")
        compose.onNodeWithText("Everything is running.").performClick()
        compose.onNodeWithText("Backed up this morning.").assertIsDisplayed()
    }

    @Test fun aLateLineSaysTheRestIsRunning() {
        val late = allGood.copy(open = listOf(HealthLine("backup", false, "No backup since Monday.", "Backup and desktop")), allRunning = false)
        compose.setContent { OneTheme { StatusScreen(late, {}, {}) } }
        compose.onNodeWithText("The rest is running.").assertIsDisplayed()
        compose.onNodeWithText("No backup since Monday.").assertIsDisplayed()
    }

    @Test fun theBackupLineOpensItsGroup() {
        val late = allGood.copy(open = listOf(HealthLine("backup", false, "No backup since Monday.", "Backup and desktop")), allRunning = false)
        compose.setContent { OneTheme { StatusScreen(late, {}, {}) } }
        assertTrue(compose.onAllNodesWithText("Backup folder").fetchSemanticsNodes().isEmpty(), "the group is closed at first")
        compose.onNodeWithText("No backup since Monday.").performClick()
        compose.onNodeWithText("Backup folder").assertIsDisplayed()
    }

    @Test fun todaysMoneyLineOpensItsGroup() {
        val state = allGood.copy(groups = listOf(SettingGroup("AI and money", listOf(SettingItem(Settings.monthLimitInr, 2000)))))
        compose.setContent { OneTheme { StatusScreen(state, {}, {}, startGroup = "money") } }
        compose.onNodeWithText(Settings.monthLimitInr.label).assertIsDisplayed()
    }

    @Test fun aSkippedStepSaysItsWordsAndSetItUpOpensIt() {
        val routes = mutableListOf<Route>()
        val state = allGood.copy(groups = listOf(SettingGroup("Phone", emptyList())), skipped = listOf(Step.BATTERY))
        compose.setContent { OneTheme { StatusScreen(state, {}, { routes += it }, startGroup = "Phone") } }
        compose.onNodeWithText("May I work while the phone sleeps, to search overnight?").assertIsDisplayed()
        compose.onNodeWithText("Set it up").performClick()
        assertEquals(listOf<Route>(Route.FirstStart("battery")), routes)
    }

    @Test fun pictureLight() = compose.shot("status-light") { OneTheme { StatusScreen(allGood, {}, {}) } }
    @Test fun pictureDark() = compose.shot("status-dark", dark = true) { OneTheme { StatusScreen(allGood, {}, {}) } }
    @Test fun pictureAt200() = compose.shot("status-200", textSize = 2f) { OneTheme { StatusScreen(allGood, {}, {}) } }
}

/** The model reads the real status book and settings of a graph whose clock stands at 09:00. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class StatusModelTest {
    private val clock = TestClock("2027-01-04T09:00")
    private val graph: AppGraph = testGraph(clock)
    private val model by lazy { StatusModel(graph) }

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun settled(): StatusState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading } } }

    @Test fun aBackupMadeThisMorningIsGoodAndFolded() {
        runBlocking {
            graph.runner.run(Action.ChangeSetting(Settings.backupFolder.key, Settings.backupFolder.write("Photos")))
            graph.status.ok("backup")
        }
        val state = settled()
        assertEquals(listOf("Backed up this morning."), state.folded.filter { it.id == "backup" }.map { it.text })
        assertTrue(state.open.none { it.id == "backup" })
    }

    private fun waitFor(what: (StatusState) -> Boolean): StatusState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }

    private fun StatusState.digestAlert() = groups.first { it.name == "Digest and notifications" }.items.first { it.setting == Settings.notifyDigest }.value

    @Test fun aChangedSettingShowsAtOnceAndCanBeTakenBack() {
        val before = settled().digestAlert() as Boolean
        model.on(StatusEvent.Change(Action.ChangeSetting(Settings.notifyDigest.key, Settings.notifyDigest.write(!before))))
        val changed = waitFor { it.digestAlert() == !before && it.undo?.logId != null }
        assertTrue(changed.undo!!.line.startsWith("Changed: "))
        model.on(StatusEvent.Undo)
        waitFor { it.digestAlert() == before }
    }

    @Test fun onlyAQuestionWaitsForMyYesNotADeadline() {
        runBlocking {
            graph.store.write(By.ME, Action.BackUp) {
                did = "Set up"
                put(Tables.task, Task(id = "t1", text = "Send the form", dueOn = "2027-01-04", createdAt = 0, updatedAt = 0))
                put(Tables.ask, Ask(id = "a1", kind = AskKind.LINK, title = "Link", why = "Because", action = "{}", createdAt = 0, fadesAt = Long.MAX_VALUE))
            }
        }
        assertEquals("Waiting for your yes now: 1", settled().going.last())
    }

    @Test fun skippedStepsAreListedAndAPhoneThatMayStopMeOffersTheBatteryStep() {
        runBlocking { graph.status.ok("first:folder", "skipped"); graph.status.ok("first:notes", "done") }
        // Robolectric's phone does not exempt the app from battery saving.
        assertEquals(listOf(Step.BATTERY, Step.FOLDER), waitFor { it.skipped.size == 2 }.skipped)
    }
}

/** Shares show as a percent; the stored value is still the number. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ShareDisplayTest {
    @Test fun aShareOfFortyPercentShowsAsPercent() {
        assertEquals("40%", dev.oneapp.app.ui.parts.shown(Settings.topicShareMax, 0.4))
        assertEquals("10%", dev.oneapp.app.ui.parts.shown(Settings.outsideShare, 0.1))
    }

    @Test fun aNumberThatIsNotAShareStaysAsItIs() {
        assertEquals("8", dev.oneapp.app.ui.parts.shown(Settings.digestTop, 8))
    }
}
