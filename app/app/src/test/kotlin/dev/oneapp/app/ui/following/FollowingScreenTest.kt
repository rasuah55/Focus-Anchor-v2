package dev.oneapp.app.ui.following

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.core.research.First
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
class FollowingScreenTest {
    @get:Rule val compose = createComposeRule()

    private val radarNames = listOf("AI releases", "New phones", "New apps", "Employment", "The world economy", "US household debt", "Japanese policy",
        "Solar pumps", "Rare earths", "Film festivals", "Bus routes", "Quantum chips", "Cloud costs", "Heat waves", "Battery swaps", "Chess openings",
        "Cricket stats", "Tea prices", "Museum shows")
    private val radar = radarNames.mapIndexed { i, name -> TopicItem("r$i", name, "Not checked yet") }

    /** Nothing followed yet: the sentence, the first eight ready plans as chips, then the rest on a tap. */
    private val ready = First.topics.map { ReadyChip(it.title, it.sentence) }
    private val empty = FollowingState(loading = false, following = false, ready = ready, readyShown = ready.take(8), readyMore = ready.size - 8)

    private val full = FollowingState(
        loading = false, following = true,
        question = FollowQuestion("q1", "Follow solar pumps?", "It comes up in 6 things you read or wrote.", "Follow this", "Not now"),
        areas = listOf(TopicGroup("Finance", listOf(
            TopicItem("g", "What moves gold", "Checked this morning"), TopicItem("j", "Japanese policy", "Checked this morning"),
            TopicItem("u", "US household debt", "Checked on Friday")))),
        loose = listOf(TopicItem("m", "Making AI models efficient", "Checked yesterday")),
        radar = radar, radarShown = radar.take(8), radarMore = 11,
        notStarted = listOf(TopicItem("b", "Balcony garden", "Not checked yet")),
        paused = listOf(TopicItem("p1", "Old gold plan", "Checked in March"), TopicItem("p2", "Pump prices", "Checked in April"), TopicItem("p3", "Bike lanes", "Checked in May")),
        ended = listOf(TopicItem("e1", "Ended topic", "Checked in February")),
    )

    @Test fun emptyLight() { compose.shot("following-empty") { FollowingScreen(empty) {} }; compose.onNodeWithText("Tell me what you want to keep up with.").assertIsDisplayed() }
    @Test fun emptyDark() = compose.shot("following-empty-dark", dark = true) { FollowingScreen(empty) {} }
    @Test fun emptyLargeText() = compose.shot("following-empty-200", textSize = 2f) { FollowingScreen(empty) {} }

    @Test fun emptyShowsEightChipsThenTheRestOnATap() {
        val events = mutableListOf<FollowingEvent>()
        compose.shot("following-empty-tap") { FollowingScreen(empty) { events += it } }
        compose.onNodeWithText("What moves gold").performClick()
        compose.onNodeWithText("${ready.size - 8} more").performClick()
        compose.onNodeWithText("Follow all of these").performClick()
        assertEquals(listOf(FollowingEvent.Plan(ready.first { it.title == "What moves gold" }.sentence), FollowingEvent.MoreReady, FollowingEvent.FollowAllReady), events)
    }

    @Test fun fullLight() { compose.shot("following-full") { FollowingScreen(full) {} }; compose.checkRules() }
    @Test fun fullDark() = compose.shot("following-full-dark", dark = true) { FollowingScreen(full) {} }
    @Test fun fullLargeText() = compose.shot("following-full-200", textSize = 2f) { FollowingScreen(full) {} }

    @Test fun theQuestionAndItsTwoButtonsAnswerIt() {
        val events = mutableListOf<FollowingEvent>()
        compose.shot("following-question") { FollowingScreen(full) { events += it } }
        compose.onNodeWithText("Follow solar pumps?").assertIsDisplayed()
        compose.onNodeWithText("It comes up in 6 things you read or wrote.").assertIsDisplayed()
        compose.onNodeWithText("Follow this").performClick()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(listOf<FollowingEvent>(FollowingEvent.Answer("q1", true), FollowingEvent.Answer("q1", false)), events)
    }

    @Test fun aTapOnATopicOpensIt() {
        val events = mutableListOf<FollowingEvent>()
        compose.shot("following-open") { FollowingScreen(full) { events += it } }
        compose.onNodeWithText("What moves gold").performClick()
        compose.onNodeWithText("Making AI models efficient").performClick()
        assertEquals(listOf<FollowingEvent>(FollowingEvent.Open("g"), FollowingEvent.Open("m")), events)
    }

    /** Short enough that the folds are on the screen. */
    private val folds = full.copy(question = null, areas = emptyList(), loose = emptyList(), radar = emptyList(), radarShown = emptyList(), radarMore = 0)

    @Test fun pausedAndEndedAreFoldedAndTheirCountsShow() {
        val events = mutableListOf<FollowingEvent>()
        compose.shot("following-folded") { FollowingScreen(folds) { events += it } }
        compose.onNodeWithText("Paused").assertIsDisplayed()
        compose.onNodeWithText("Ended").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("Old gold plan").fetchSemanticsNodes().size)
        compose.onNodeWithText("Paused").performClick()
        assertEquals(listOf<FollowingEvent>(FollowingEvent.Fold("Paused")), events)
    }

    @Test fun thePausedOpenShowsItsTopicsWhenTheStateSaysSo() {
        compose.shot("following-paused-open") { FollowingScreen(folds.copy(open = setOf("Paused"))) {} }
        compose.onNodeWithText("Old gold plan").assertIsDisplayed()
    }

    @Test fun aProblemLineShowsWhatWasRefused() {
        compose.shot("following-problem") { FollowingScreen(full.copy(undo = UndoState("That topic is gone.", null))) {} }
        compose.onNodeWithText("That topic is gone.").assertIsDisplayed()
    }
}
