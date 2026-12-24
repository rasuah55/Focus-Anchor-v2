package dev.oneapp.app.ui.firststart

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.Step
import dev.oneapp.app.phone.makerIntents
import dev.oneapp.app.phone.nextStep
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** B1.2: one page at a time, skip from the second, answers kept as first:<page>, the maker page by maker, Set it up opens its page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class FirstStartTest {
    @get:Rule val compose = createComposeRule()
    private val graph: AppGraph = testGraph()

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    /** Answers go through the model and the real status book; the test waits until the page has moved. */
    private fun awaitPage(model: FirstStartModel, expected: Step?) = runBlocking {
        withTimeout(10_000) {
            while (model.state.first { !it.loading }.page?.step != expected) delay(20)
        }
    }

    private fun statusOf(page: String) = runBlocking { graph.status.get("first:$page") }

    @Test fun aFreshInstallStartsAtTheFirstPageWithoutSkip() {
        val model = FirstStartModel(graph)
        awaitPage(model, Step.WHAT)
        val page = runBlocking { model.state.first { !it.loading }.page }!!
        assertEquals("One place for your notes, projects and interests.", page.title)
        assertEquals("Start", page.primary)
        assertEquals("I have a copy", page.second)
        assertFalse(page.skippable, "no Skip on the first page")
    }

    @Test fun skipIsThereFromThePageAfterTheFirst() {
        assertFalse(FirstStartModel.page(Step.WHAT).skippable)
        for (step in Step.entries.drop(1)) assertTrue(FirstStartModel.page(step).skippable, "no Skip on ${step.page}")
    }

    @Test fun closedOnTheFolderPageAndReopenedShowsFolder() {
        val first = FirstStartModel(graph, maker = "google")
        first.on(FirstStartEvent.Answer(Step.WHAT, true))
        first.on(FirstStartEvent.Answer(Step.NOTIFY, false))
        first.on(FirstStartEvent.Answer(Step.BATTERY, false))
        awaitPage(first, Step.FOLDER)
        val reopened = FirstStartModel(graph, maker = "google")
        awaitPage(reopened, Step.FOLDER)
    }

    @Test fun makerGoogleFollowsBatteryWithTheFolderPage() {
        assertEquals(Step.FOLDER, nextStep(setOf(Step.WHAT, Step.NOTIFY, Step.BATTERY), "google"))
        assertEquals(Step.MAKER, nextStep(setOf(Step.WHAT, Step.NOTIFY, Step.BATTERY), "samsung"))
        assertEquals(Step.MAKER, nextStep(setOf(Step.WHAT, Step.NOTIFY, Step.BATTERY), "xiaomi"))
    }

    @Test fun aPickedFolderIsTheBackupFolderAndTheNextPageFollows() {
        val model = FirstStartModel(graph, maker = "google")
        model.on(FirstStartEvent.Answer(Step.WHAT, true))
        model.on(FirstStartEvent.Answer(Step.NOTIFY, true))
        model.on(FirstStartEvent.Answer(Step.BATTERY, true))
        awaitPage(model, Step.FOLDER)
        model.on(FirstStartEvent.Folder("content://tree/photos"))
        awaitPage(model, Step.NOTES)
        assertEquals("content://tree/photos", runBlocking { graph.settings.get(Settings.backupFolder) })
        assertEquals("done", statusOf("folder")?.detail)
    }

    @Test fun aRefusedFolderIsSkippedAndChangesNothing() {
        val model = FirstStartModel(graph, maker = "google")
        listOf(Step.WHAT, Step.NOTIFY, Step.BATTERY).forEach { model.on(FirstStartEvent.Answer(it, true)) }
        awaitPage(model, Step.FOLDER)
        model.on(FirstStartEvent.Folder(null))
        awaitPage(model, Step.NOTES)
        assertEquals("skipped", statusOf("folder")?.detail)
        assertEquals("", runBlocking { graph.settings.get(Settings.backupFolder) })
    }

    @Test fun anAnswerIsKeptAsDoneOrSkipped() {
        val model = FirstStartModel(graph, maker = "google")
        model.on(FirstStartEvent.Answer(Step.WHAT, true))
        awaitPage(model, Step.NOTIFY)
        model.on(FirstStartEvent.Answer(Step.NOTIFY, false))
        awaitPage(model, Step.BATTERY)
        assertEquals("skipped", statusOf("notify")?.detail)
        assertEquals("done", statusOf("what")?.detail)
        assertTrue(statusOf("notify")!!.ok, "a skipped page is still answered")
    }

    @Test fun allSevenAnsweredWritesFirstEndAndShowsNothing() {
        val model = FirstStartModel(graph, maker = "google")
        for (step in listOf(Step.WHAT, Step.NOTIFY, Step.BATTERY)) model.on(FirstStartEvent.Answer(step, true))
        awaitPage(model, Step.FOLDER)
        model.on(FirstStartEvent.Folder(null))
        awaitPage(model, Step.NOTES)
        model.on(FirstStartEvent.Answer(Step.NOTES, false))
        awaitPage(model, Step.FOLLOW)
        model.on(FirstStartEvent.Answer(Step.FOLLOW, false))
        awaitPage(model, null)
        assertNotNull(statusOf("end"))
    }

    @Test fun setItUpOpensItsPageAfterTheFirstStartIsDone() {
        val model = FirstStartModel(graph, maker = "google")
        for (step in listOf(Step.WHAT, Step.NOTIFY, Step.BATTERY)) model.on(FirstStartEvent.Answer(step, true))
        awaitPage(model, Step.FOLDER)
        model.on(FirstStartEvent.Folder(null))
        awaitPage(model, Step.NOTES)
        model.on(FirstStartEvent.Answer(Step.NOTES, false))
        awaitPage(model, Step.FOLLOW)
        model.on(FirstStartEvent.Answer(Step.FOLLOW, false))
        awaitPage(model, null)
        val again = FirstStartModel(graph, startAt = "notify", maker = "google")
        awaitPage(again, Step.NOTIFY)
        again.on(FirstStartEvent.Answer(Step.NOTIFY, true))
        awaitPage(again, null)
    }

    @Test fun aPageOpenedElsewhereIsAnsweredWhenTheScreenIsShownAgain() {
        val model = FirstStartModel(graph, maker = "google")
        model.on(FirstStartEvent.Answer(Step.WHAT, true))
        model.on(FirstStartEvent.Answer(Step.NOTIFY, true))
        model.on(FirstStartEvent.Answer(Step.BATTERY, true))
        awaitPage(model, Step.FOLDER)
        model.on(FirstStartEvent.Folder(null))
        awaitPage(model, Step.NOTES)
        model.on(FirstStartEvent.Opened(Step.NOTES))
        model.on(FirstStartEvent.Shown)
        awaitPage(model, Step.FOLLOW)
        assertEquals("done", statusOf("notes")?.detail)
    }

    private fun awaitOver(model: FirstStartModel) = runBlocking { withTimeout(10_000) { model.over.first() } }

    private fun answerAll(model: FirstStartModel) {
        Step.entries.filter { it != Step.MAKER }.forEach { model.on(FirstStartEvent.Answer(it, false)) }
        awaitOver(model)
    }

    @Test fun theLastAnswerSaysItIsOver() {
        answerAll(FirstStartModel(graph, maker = "google"))
        assertNotNull(statusOf("end"))
    }

    @Test fun setItUpWorksASecondTimeForTheSamePage() {
        answerAll(FirstStartModel(graph, maker = "google"))
        val again = FirstStartModel(graph, startAt = "notify", maker = "google")
        repeat(2) {
            again.on(FirstStartEvent.Shown)
            awaitPage(again, Step.NOTIFY)
            again.on(FirstStartEvent.Answer(Step.NOTIFY, false))
            awaitOver(again)
        }
    }

    @Test fun everyPageAnsweredButNotEndedIsEndedWhenShown() {
        runBlocking { Step.entries.forEach { graph.status.ok("first:${it.page}", "done") } }
        val model = FirstStartModel(graph, maker = "google")
        model.on(FirstStartEvent.Shown)
        awaitOver(model)
        assertNotNull(statusOf("end"))
    }

    @Test fun chooseOnTheLastPageAnswersItBeforeLeavingForFollowing() {
        val events = mutableListOf<FirstStartEvent>()
        val routes = mutableListOf<Route>()
        compose.setContent { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.FOLLOW)), { events += it }, { routes += it }) } }
        compose.onNodeWithText("Choose").performClick()
        assertEquals(FirstStartEvent.Answer(Step.FOLLOW, true), events.last())
        assertEquals(listOf<Route>(Route.Following), routes)
    }

    @Test fun thePhoneMakersPageWordsAreExact() {
        assertEquals("Add this app to Never sleeping apps: Device care, Battery, Background usage limits.", FirstStartModel.makerWords("samsung"))
        assertEquals("Turn on Autostart and set battery to No restrictions.", FirstStartModel.makerWords("xiaomi"))
        assertEquals("Allow auto-launch and turn battery optimisation off.", FirstStartModel.makerWords("oneplus"))
        assertEquals("May I work while the phone sleeps, to search overnight?", FirstStartModel.page(Step.BATTERY).title)
        assertEquals("The digest may be late.", FirstStartModel.page(Step.BATTERY).without)
    }

    @Test fun samsungOpensItsNeverSleepingListThenAppDetails() {
        val intents = makerIntents("samsung", "dev.oneapp")
        val first = intents.first()
        assertEquals("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY", first.action)
        assertEquals("com.samsung.android.lool", first.getPackage())
        assertEquals(2, first.getIntExtra("activity_type", -1))
        val last = intents.last()
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, last.action)
        assertEquals("package:dev.oneapp", last.data.toString())
    }

    @Test fun aMakerWithoutAPageHasNoIntents() {
        assertTrue(makerIntents("google", "dev.oneapp").isEmpty())
        val oneplus = makerIntents("oneplus", "dev.oneapp")
        assertEquals(1, oneplus.size)
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, oneplus.single().action)
    }

    @Test fun theFirstPageShowsStartAndHaveACopyButNoSkip() {
        compose.setContent { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.WHAT)), {}, {}) } }
        compose.onNodeWithText("Start").assertIsDisplayed()
        compose.onNodeWithText("I have a copy").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Skip").fetchSemanticsNodes().isEmpty())
    }

    @Test fun theNotificationPageShowsAllowAndSkip() {
        compose.setContent { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.NOTIFY)), {}, {}) } }
        compose.onNodeWithText("Allow").assertIsDisplayed()
        compose.onNodeWithText("Skip").assertIsDisplayed()
        compose.onNodeWithText("Timers can't ring and nothing alerts you.").assertIsDisplayed()
    }

    @Test fun iHaveACopyGoesToRestore() {
        val routes = mutableListOf<Route>()
        compose.setContent { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.WHAT)), {}, { routes += it }) } }
        compose.onNodeWithText("I have a copy").performClick()
        assertEquals(listOf<Route>(Route.Restore), routes)
    }

    @Test fun pictureOfTheMakerPageAtDoubleText() = compose.shot("first-maker-200", textSize = 2f) { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.MAKER, "samsung")), {}, {}) } }
    @Test fun pictureOfTheFirstPage() = compose.shot("first-what") { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.WHAT)), {}, {}) } }
    @Test fun pictureOfTheNotificationPage() = compose.shot("first-notify") { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.NOTIFY)), {}, {}) } }
    @Test fun pictureOfTheNotificationPageAtDoubleText() = compose.shot("first-notify-200", textSize = 2f) { OneTheme { FirstStartScreen(FirstStartState(false, FirstStartModel.page(Step.NOTIFY)), {}, {}) } }
}
