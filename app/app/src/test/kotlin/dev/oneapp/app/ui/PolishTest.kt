package dev.oneapp.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.growth.StudyEvent
import dev.oneapp.app.ui.growth.StudyScreen
import dev.oneapp.app.ui.growth.StudyScreenState
import dev.oneapp.app.ui.log.LogModel
import dev.oneapp.app.ui.log.LogState
import dev.oneapp.app.ui.money.MoneyRow
import dev.oneapp.app.ui.money.MoneyScreen
import dev.oneapp.app.ui.money.MoneyState
import dev.oneapp.app.ui.parts.Tick
import dev.oneapp.app.ui.restore.RestoreScreen
import dev.oneapp.app.ui.restore.RestoreState
import dev.oneapp.app.ui.status.Blocks
import dev.oneapp.app.ui.status.SettingGroup
import dev.oneapp.app.ui.status.StatusScreen
import dev.oneapp.app.ui.status.StatusState
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.status.HealthLine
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

/** The tick box, the rows of the money page, the study settings, the way on after a restore, and the Log with a real day in it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class PolishTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2027-01-04T08:12")
    private val graph = testGraph(clock)
    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    @Test fun theTickBoxStandsAtTheMarginAndTakes48dp() {
        var ticked: Boolean? = null
        compose.shot("tick") { Box(Modifier.background(Look.colors.bg)) { Tick(false) { ticked = it } } }
        compose.onNode(isToggleable()).assertLeftPositionInRootIsEqualTo(0.dp).assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(true, ticked)
    }

    @Test fun moreThanThreeOfAKindFold() {
        val rows = (1..8).map { MoneyRow("Job $it", "₹$it") }
        compose.shot("money-folded") { MoneyScreen(MoneyState(loading = false, headline = "₹36 of ₹2,000 this month", byJob = rows)) {} }
        compose.onNodeWithText("Job 4").assertDoesNotExist()
        compose.onNodeWithText("5 more").performClick()
        compose.onNodeWithText("Job 4").assertIsDisplayed()
    }

    @Test fun questionsADayGoesDownAsWellAsUp() {
        val events = mutableListOf<StudyEvent>()
        compose.shot("study-settings") { StudyScreen(StudyScreenState(loading = false, title = "Gold markets", perDay = 3, noSources = true)) { events += it } }
        compose.onNodeWithContentDescription("Less: Questions a day").performClick()
        compose.onNodeWithContentDescription("More: Questions a day").performClick()
        compose.onNodeWithText("On").performClick()
        assertEquals(listOf(StudyEvent.SetPerDay(2), StudyEvent.SetPerDay(4), StudyEvent.SetOn(!StudyScreenState().on)), events)
    }

    @Test fun theStudySettingsAtLargeText() = compose.shot("study-settings-200", textSize = 2f) { StudyScreen(StudyScreenState(loading = false, title = "Gold markets", perDay = 10, noSources = true)) {} }

    @Test fun afterACopyIsBackAtLargeTextAndDark() = compose.shot("restore-on-200", dark = true, textSize = 2f) {
        RestoreScreen(RestoreState(copy = "Copy from 4 January, 08:12: 812 notes, 240 photos.", done = emptyList()), {})
    }

    @Test fun afterACopyIsBackThereIsAWayOn() {
        var went = 0
        val done = RestoreState(copy = "Copy from 4 January, 08:12: 812 notes, 240 photos.", done = emptyList())
        compose.shot("restore-on") { RestoreScreen(done, {}, onToday = { went++ }) }
        compose.onNodeWithText("Go to Today").performClick()
        assertEquals(1, went)
        compose.checkRules()
    }

    /** A day as it goes: two things of mine, three notes filed by the app, one thing by the in-app AI. */
    private fun day(): LogState = runBlocking {
        val run = graph.runner
        val project = run.run(Action.AddProject("Photo book")).ids.first()
        val notes = listOf("Paper: 170 g, matte", "The printer closes at six", "Twelve photos from the hills").map { run.run(Action.AddNote(it)).ids.first() }
        notes.forEach { run.run(Action.FileNote(it, projectIds = listOf(project)), By.APP) }
        run.run(Action.AddTask("Call the printer"), By.AI, why = "Asked by you")
        run.run(Action.AddTask("Send the form"))
        withTimeout(30_000) { LogModel(graph).state.first { !it.loading && it.days.isNotEmpty() } }
    }

    private val status = StatusState(
        loading = false, open = listOf(HealthLine("money", true, "₹148 of ₹2,000 this month.", "AI and money")), allRunning = true,
        groups = listOf("Digest and notifications", "What it may do alone", "AI and money", "Backup and desktop", "Keys for AI and search", "Phone").map { SettingGroup(it, emptyList()) },
    )

    @Composable private fun LogAndStatus(log: LogState) = Box(Modifier.background(Look.colors.bg)) { StatusScreen(status, {}, {}, blocks = Blocks(log = log)) }

    @Config(qualifiers = "w360dp-h1700dp-xxhdpi")
    @Test fun logPage() { val log = day(); compose.shot("log-page") { LogAndStatus(log) } }
    @Config(qualifiers = "w360dp-h1700dp-xxhdpi")
    @Test fun logPageDark() { val log = day(); compose.shot("log-page-dark", dark = true) { LogAndStatus(log) } }
    @Config(qualifiers = "w360dp-h3000dp-xxhdpi")
    @Test fun logPageLargeText() { val log = day(); compose.shot("log-page-200", textSize = 2f) { LogAndStatus(log) } }
}
