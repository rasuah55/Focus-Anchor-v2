package dev.oneapp.app.ui.following

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.room.RoomRawQuery
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Depth
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.TopicState
import dev.oneapp.core.model.TopicPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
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
class PlanSheetTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2026-12-22T09:00")
    private val graph = testGraph(clock)
    @After fun close() = graph.db.close()

    private val sentence = "I want to follow what moves gold until March"
    private val full = PlanState(
        title = "What moves gold",
        question = PlanQuestion("Gold prices, or gold mining companies?", listOf("Gold prices", "Mining companies")),
        lookFor = listOf("Central banks buying or selling", "US interest rates", "The dollar"),
        where = "News, papers, discussions",
        howOften = Choice("Every 2 days, and I'll adjust", listOf("Let the app decide", "Daily", "Weekly", "Monthly"), -1),
        howDeep = Choice("Quick looks, digging when something is unclear", listOf("Quick looks, digging when something is unclear", "Quick looks only", "Proper digs"), 0),
        forHowLong = Choice("Until you stop it", listOf("Until you stop it"), 0),
    )

    @Test fun fiveLinesAndTwoButtonsAreDrawn() {
        compose.shot("plan-new-light") { PlanSheet(full) {} }
        // The sheet scrolls: the lower lines and buttons are drawn, possibly below the fold of a 360 × 780 dp window.
        listOf("I'll look for", "Where", "How often", "How deep", "For how long").forEach { compose.onNodeWithText(it).performScrollTo().assertExists() }
        compose.onNodeWithText("Follow this").performScrollTo().assertExists().assertHasClickAction()
        compose.onNodeWithText("Not now").performScrollTo().assertExists().assertHasClickAction()
        compose.onNodeWithText("News, papers, discussions").performScrollTo().assertHasNoClickAction()
        compose.checkRules()
    }

    @Test fun dark() = compose.shot("plan-new-dark", dark = true) { PlanSheet(full) {} }

    @Test fun largeText() = compose.shot("plan-new-200", textSize = 2f) { PlanSheet(full) {} }

    @Test fun theRulesPlanShowsAtOnceWithItsEnd() {
        val model = PlanModel(graph, sentence, start = false)
        assertEquals("What moves gold", model.state.value.title)
        assertEquals("Until 1 March 2027", model.state.value.forHowLong.now)
        assertEquals("Every day, and I'll adjust", model.state.value.howOften.now)
    }

    @Test fun aLateAnswerChangesNothingAfterATouch() {
        val model = PlanModel(graph, sentence, start = false)
        model.on(PlanEvent.Choose(PlanField.HOW_DEEP, 2))
        val touched = model.state.value
        model.answered("What moves gold", TopicPlan(everyDays = 7.0, depth = Depth.QUICK))
        assertEquals(touched, model.state.value)
        assertEquals("Proper digs", touched.howDeep.now)
    }

    @Test fun anAnswerThatComesWhileNothingWasTouchedIsShown() {
        val model = PlanModel(graph, sentence, start = false)
        model.answered("What moves gold", TopicPlan(everyDays = 7.0, depth = Depth.QUICK))
        assertEquals("Weekly", model.state.value.howOften.now)
        assertEquals("Quick looks only", model.state.value.howDeep.now)
    }

    private suspend fun topics() = graph.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL AND kind != 'AREA'"))

    private fun waitFor(model: PlanModel, what: (PlanState) -> Boolean): PlanState = runBlocking { withTimeout(10_000) { model.state.first(what) } }

    @Test fun followStartsTheTopicWithTheSentenceAsIRewroteIt(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val model = PlanModel(graph, sentence)
        model.on(PlanEvent.LookFor(0, "Central banks buying"))
        model.on(PlanEvent.Follow)
        waitFor(model) { it.closed }
        val topic = topics().single()
        assertEquals(TopicState.ACTIVE, topic.state)
        assertEquals("Central banks buying", topic.plan.lookFor.first())
        // The app still decides how often: the ready plan's daily start is kept on the topic, not fixed in the plan.
        assertEquals(null, topic.plan.everyDays)
        assertEquals(1.0, topic.everyDays)
        Dispatchers.resetMain()
    }

    @Test fun answeringTheQuestionLeavesOneTopic(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val model = PlanModel(graph, "java")
        assertEquals(0, topics().size)
        model.on(PlanEvent.Answer(1))
        model.on(PlanEvent.Follow)
        waitFor(model) { it.undo != null }
        assertEquals("Java island", topics().single().title)
        Dispatchers.resetMain()
    }

    @Test fun aTopicIFollowAlreadyIsSaidInTheSheet(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val first = PlanModel(graph, sentence)
        first.on(PlanEvent.Follow)
        waitFor(first) { it.closed }
        val again = PlanModel(graph, sentence)
        assertEquals("You already follow What moves gold", waitFor(again) { it.problem != null }.problem)
        Dispatchers.resetMain()
    }
}
