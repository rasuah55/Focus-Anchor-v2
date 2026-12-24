package dev.oneapp.app.ui.likes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.work.LikesStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.time.LocalDate
import kotlin.test.assertEquals

/** L2.2: what it thinks I like. The model runs real actions on a graph in memory; the screen is drawn and tapped. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class LikesTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val graph = testGraph(clock)
    private val model by lazy { LikesModel(graph) }
    @get:Rule val compose = createComposeRule()

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    /** A topic "Gold" with the id t1, so that its taste row has a label to show. */
    private fun withGold() = runBlocking {
        graph.store.write(By.ME, Action.PlanTopic("Gold")) {
            did = "Planned Gold"
            put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "Gold", sentence = "Gold", plan = TopicPlan(), stateSince = 0,
                everyDays = 2.0, createdAt = 0, updatedAt = 0))
        }
    }

    private fun waitFor(what: (LikesState) -> Boolean): LikesState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }
    private fun taste(id: String) = runBlocking { graph.store.get(Tables.taste, id) }!!

    // L2.2 · Much less stores -0.8 by ME, still so after 30 nights
    @Test fun muchLessStoresMinusEightByMeAndStaysAfterThirtyNights() {
        withGold()
        model.on(LikesEvent.Set("topic:t1", -0.8))
        val row = waitFor { it.groups.isNotEmpty() }.groups.single().rows.single()
        assertEquals("Gold", row.name)
        assertEquals(-0.8, taste("topic:t1").weight, 1e-9)
        assertEquals(By.ME, taste("topic:t1").by)
        runBlocking {
            val start = LocalDate.parse("2027-01-04")
            val likes = LikesStep(graph.store, graph.settings, graph.status)
            for (n in 1L..30L) likes.run(start.plusDays(n).toString())
        }
        assertEquals(-0.8, taste("topic:t1").weight, 1e-9)
        assertEquals(By.ME, taste("topic:t1").by)
    }

    // L2.2 · Let the app decide stores APP and the computed weight
    @Test fun letTheAppDecideStoresAppAndTheComputedWeight() {
        withGold()
        model.on(LikesEvent.Set("topic:t1", -0.8))
        waitFor { it.groups.isNotEmpty() }
        model.on(LikesEvent.Set("topic:t1", null))
        waitFor { it.undo?.line == "Let the app decide for Gold" }
        assertEquals(By.APP, taste("topic:t1").by)
        assertEquals(0.0, taste("topic:t1").weight, 1e-9)
    }

    @Test fun undoPutsBackTheLineOfTheChange() {
        withGold()
        model.on(LikesEvent.Set("topic:t1", 0.4))
        waitFor { it.undo?.line == "Set Gold to More" && it.undo?.logId != null }
        model.on(LikesEvent.Undo)
        waitFor { it.undo?.line == "Undone" }
    }

    // The sheet's "More" on the screen sends SetTaste(id, 0.4)
    @Test fun moreSendsSetTasteWithPointFour() {
        val events = mutableListOf<LikesEvent>()
        compose.shot("likes-open") { LikesScreen(LikesState(loading = false, groups = listOf(LikesGroup("Topics", listOf(LikesRow("topic:t1", "Gold", "Nothing special yet", false)))))) { events += it } }
        compose.onNodeWithText("Gold").performClick()
        compose.onNodeWithText("More").assertIsDisplayed().performClick()
        assertEquals(listOf<LikesEvent>(LikesEvent.Set("topic:t1", 0.4)), events)
    }

    @Test fun aChoiceClosesTheRowAgain() {
        compose.shot("likes-choices") { LikesScreen(full) {} }
        compose.onNodeWithText("Mint").performClick()
        compose.onNodeWithText("Less").performClick()
        compose.onNodeWithText("Much less").assertDoesNotExist()
    }

    @Test fun theMostLikedComesFirstAndAGoneTopicHasNoLine() {
        withGold()
        runBlocking {
            graph.store.quiet {
                put(Tables.taste, Taste(id = "topic:t1", label = "Gold", weight = 0.0, evidence = 1, by = By.APP, updatedAt = 0))
                put(Tables.taste, Taste(id = "topic:gone", label = "Old", weight = 0.8, evidence = 1, by = By.APP, updatedAt = 0))
                put(Tables.taste, Taste(id = "kind:NEWS", label = "News", weight = 0.0, evidence = 1, by = By.APP, updatedAt = 0))
                put(Tables.taste, Taste(id = "kind:PAPER", label = "Papers", weight = 0.4, evidence = 1, by = By.APP, updatedAt = 0))
            }
        }
        val groups = waitFor { it.groups.isNotEmpty() }.groups
        assertEquals(listOf("Topics" to listOf("Gold"), "Kinds" to listOf("Papers", "News")), groups.map { g -> g.title to g.rows.map { it.name } })
    }

    @Test fun emptyScreenSaysWhatItLearnsFrom() {
        compose.shot("likes-empty") { LikesScreen(LikesState(loading = false)) {} }
        compose.onNodeWithText("Nothing to show yet. It learns from what you open.").assertIsDisplayed()
    }

    @Test fun theOpenRowKeepsTheRulesOfEveryScreen() {
        compose.shot("likes-rules", textSize = 2f) { LikesScreen(full) {} }
        compose.onNodeWithText("Mint").performClick()
        compose.checkRules()
    }

    @Test fun fullLight() = compose.shot("likes-light") { LikesScreen(full) {} }
    @Test fun fullDark() = compose.shot("likes-dark", dark = true) { LikesScreen(full) {} }
    @Test fun fullLargeText() = compose.shot("likes-200", textSize = 2f) { LikesScreen(full) {} }

    private val full = LikesState(loading = false, groups = listOf(
        LikesGroup("Topics", listOf(LikesRow("topic:t1", "Gold", "You care a lot about this · set by you", true))),
        LikesGroup("Sources", listOf(LikesRow("source:s1", "Mint", "You usually skip this", false))),
        LikesGroup("Kinds", listOf(LikesRow("kind:NEWS", "News", "Nothing special yet", false))),
    ))

}
