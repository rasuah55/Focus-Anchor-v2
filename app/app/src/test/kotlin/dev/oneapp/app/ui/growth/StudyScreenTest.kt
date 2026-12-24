package dev.oneapp.app.ui.growth

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.RoomRawQuery
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.CardState
import dev.oneapp.core.model.StudyCard
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** H3.1: the study screen. Pictures and taps, and the answers the model writes on a graph in memory. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class StudyScreenTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2026-12-22T09:00")
    private val graph = testGraph(clock)
    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val choices = listOf("1,045 tonnes", "980 tonnes", "1,200 tonnes", "76 tonnes")
    private fun question(chosen: Int? = null) = StudyQuestion(
        cardId = "c1", text = "How much did India export?", choices = choices, answer = "1,045 tonnes", explain = "Exports rose in the year to March.",
        from = "From your note of 4 January", fromRoute = null, chosen = chosen, right = chosen?.let { choices[it] == "1,045 tonnes" },
    )

    @Test fun aQuestionWithFourChoices() { compose.shot("study-question") { StudyScreen(StudyScreenState(loading = false, title = "Trade figures", question = question())) {} }; compose.checkRules(); compose.onNodeWithText("From your note of 4 January").assertDoesNotExist() }
    @Test fun dark() = compose.shot("study-dark", dark = true) { StudyScreen(StudyScreenState(loading = false, title = "Trade figures", question = question(chosen = 0))) {} }
    @Test fun largeText() = compose.shot("study-200", textSize = 2f) { StudyScreen(StudyScreenState(loading = false, title = "Trade figures", question = question(chosen = 1))) {} }
    @Test fun rightAnswerOffersHardAndEasy() {
        val events = mutableListOf<StudyEvent>()
        compose.shot("study-right") { StudyScreen(StudyScreenState(loading = false, title = "Trade figures", question = question(chosen = 0))) { events += it } }
        compose.onNodeWithText("Right.").assertExists()
        compose.onNodeWithText("Easy").performClick()
        assertEquals(listOf<StudyEvent>(StudyEvent.Easy), events)
    }
    @Test fun noSourcesAndFinishedSayTheirWords() {
        compose.shot("study-none") { StudyScreen(StudyScreenState(loading = false, title = "Trade figures", noSources = true)) {} }
        compose.onNodeWithText("Questions appear once there's something to ask about.").assertExists()
    }

    private suspend fun seedSubjectWithOneCard(): String {
        val subject = graph.runner.run(Action.AddStudy("Trade figures")).ids.single()
        graph.store.write(By.ME, Action.AddStudy("Seed")) {
            did = "Added a study question"
            put(Tables.studyCard, StudyCard(
                id = "card-1", subjectId = subject, question = "How much did India export?", answer = "1,045 tonnes",
                choices = choices, state = CardState.NEW, dueAt = clock.now(),
            ))
        }
        return subject
    }

    /** Right, then Easy: the first review is taken back and one review rated 4 is left. */
    @Test fun easyAfterARightAnswerLeavesOneReviewRatedFour() = runBlocking {
        val subject = seedSubjectWithOneCard()
        val model = StudyModel(graph, subject)
        model.state.first { it.question != null }
        model.on(StudyEvent.Choose(0))
        model.state.first { it.question?.right != null }
        model.on(StudyEvent.Easy)
        suspend fun ratings() = graph.store.db.daoOf(Tables.studyReview).many(RoomRawQuery("SELECT * FROM study_review")).filter { it.deletedAt == null }.map { it.rating }
        withTimeout(10_000) { while (ratings() != listOf(4)) delay(20) }
        assertTrue(model.state.first { it.question != null }.question!!.right == true)
    }
}
