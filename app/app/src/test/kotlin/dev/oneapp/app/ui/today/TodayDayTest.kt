package dev.oneapp.app.ui.today

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** "Your day" on Today, live, and the first line that says what is worth a look. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TodayDayTest {
    private val clock = TestClock("2027-01-05T08:00")
    private val graph = testGraph(clock)
    private val went = mutableListOf<Route>()
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun write(block: suspend dev.oneapp.data.Store.Tx.() -> Unit) = runBlocking { graph.store.write(By.ME, Action.AddNote("x")) { did = "x"; block() } }

    private fun morning() {
        write {
            (1..3).forEach { put(Tables.finding, Finding(id = "f$it", kind = FindingKind.NEWS, title = "Story $it", what = "Story $it happened.", foundAt = clock.now())) }
            put(Tables.digest, Digest(id = "2027-01-05", kind = DigestKind.DAILY, day = "2027-01-05", builtAt = clock.now(), standing = "",
                parts = listOf(DigestPart("top", "Most important", (1..3).map { DigestEntry(Kind.FINDING, "f$it", Form.FULL, "Story $it") }))))
        }
    }

    private fun await(model: TodayModel, what: (TodayState) -> Boolean): TodayState = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    @Test fun theFirstLineSaysWhatIsWorthALook() {
        morning()
        assertEquals("Nothing urgent. Three things are worth a look.", await(TodayModel(graph)) { true }.title)
    }

    @Test fun myDayIsLiveAndUnfolded() {
        morning()
        val model = TodayModel(graph)
        await(model) { it.digest != null }
        write { (1..7).forEach { put(Tables.task, Task(id = "t$it", text = "Task $it", dueOn = "2027-01-05", createdAt = 0, updatedAt = 0)) } }
        val state = await(model) { it.digest?.mine?.size == 7 }
        compose.shot("today-day", textSize = 2f) { TodayScreen(state, {}, { went += it }) }
        compose.checkRules()
        compose.onNodeWithText("2 more").performScrollTo().performClick()
        compose.onNodeWithText("Due today: Task 7").performScrollTo().performClick()
        assertEquals(1, went.size)
        write { put(Tables.task, get(Tables.task, "t1")!!.copy(state = TaskState.DONE)) }
        await(model) { s -> s.digest!!.mine.none { it.id == "t1" } }
    }

    @Test fun myDayPicture() {
        morning()
        write { put(Tables.task, Task(id = "t1", text = "Order paper", dueOn = "2027-01-05", createdAt = 0, updatedAt = 0)) }
        val state = await(TodayModel(graph)) { it.digest?.mine?.isNotEmpty() == true }
        compose.shot("today-day-plain", dark = true) { TodayScreen(state, {}, {}) }
        compose.checkRules()
    }
}
