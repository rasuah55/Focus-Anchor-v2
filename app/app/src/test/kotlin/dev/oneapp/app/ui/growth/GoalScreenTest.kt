package dev.oneapp.app.ui.growth

import kotlinx.coroutines.withTimeout
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.OppState
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.Opportunity
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.By
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.GoalState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.flow.first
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** H1.1: goals with milestones, and what is under them. Pictures, taps, and the model on a graph in memory. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class GoalScreenTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2026-12-22T09:00")
    private val graph = testGraph(clock)
    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val full = GoalScreenState(
        loading = false, title = "Photo book", why = "Something to hand out at Diwali", targetLine = "By 12 June", progress = "3 of 5 done",
        milestones = listOf(
            MilestoneItem("1", "Choose 12 photos", true), MilestoneItem("2", "Order the paper", true), MilestoneItem("3", "Pick a printer", true),
            MilestoneItem("4", "Print a test page", false), MilestoneItem("5", "Bind it", false),
        ),
        projects = listOf(UnderItem("p1", Kind.PROJECT, "Photo book")),
        habits = listOf(UnderItem("h1", Kind.HABIT, "Work on it 4 days in 7")),
        searches = listOf(UnderItem("t1", Kind.TOPIC, "Photography grants")),
        finds = (1..5).map { UnderItem("f$it", Kind.FINDING, "Print grant $it", "Closes on 3 March") },
    )

    @Test fun light() = compose.shot("goal-light") { GoalScreen(full) {} }.also { compose.checkRules() }
    @Test fun dark() = compose.shot("goal-dark", dark = true) { GoalScreen(full) {} }
    @Test fun largeText() = compose.shot("goal-200", textSize = 2f) { GoalScreen(full) {} }

    @Test fun nothingMadeYetSaysToAddAMilestone() {
        compose.shot("goal-empty") { GoalScreen(GoalScreenState(loading = false, title = "Photo book")) {} }
        compose.onNodeWithText("Add a first milestone.").assertIsDisplayed()
    }

    @Test fun aTickAndThePutAwayQuestionSendTheirEvents() {
        val events = mutableListOf<GoalEvent>()
        compose.shot("goal-tick") { GoalScreen(full.copy(askReached = true)) { events += it } }
        compose.onNodeWithContentDescription("Done: Print a test page").performClick()
        compose.onNodeWithText("Put it away").performClick()
        assertEquals(listOf<GoalEvent>(GoalEvent.Tick("4", true), GoalEvent.MarkReached), events)
    }

    @Test fun theGoalsSectionDrawsNothingUntilThereIsAGoal() {
        compose.setContent { OneTheme { GrowthParts(GoalsState(false), HabitsState(false), SubjectsState(false), {}, {}, {}) } }
        assertEquals(0, compose.onAllNodesWithText("Goals").fetchSemanticsNodes().size)
    }

    @Test fun threeOfFiveMilestonesReadAsThreeOfFiveDone() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book", milestones = listOf("a", "b", "c", "d", "e"))).ids.single()
        graph.db.growthQueries().milestones(id).first().take(3).forEach { graph.runner.run(Action.TickMilestone(it.id, true)) }
        assertEquals("3 of 5 done", GoalModel(graph, id).state.first { !it.loading }.progress)
    }

    @Test fun aSecondGoalTakesAProjectFromTheFirst() = runBlocking {
        val a = graph.runner.run(Action.AddGoal("A")).ids.single()
        val b = graph.runner.run(Action.AddGoal("B")).ids.single()
        val habit = graph.runner.run(Action.AddHabit("Sketch")).ids.single()
        graph.runner.run(Action.PutUnderGoal(a, Kind.HABIT, habit))
        GoalModel(graph, b).on(GoalEvent.PutUnder(Kind.HABIT, habit))
        GoalModel(graph, b).state.first { s -> s.habits.any { it.id == habit } }
        assertEquals(emptyList(), graph.db.growthQueries().under(a).first())
    }

    @Test fun keepItLeavesItActiveAndPutAwayReachesIt() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book", milestones = listOf("Bind it"))).ids.single()
        graph.runner.run(Action.TickMilestone(graph.db.growthQueries().milestones(id).first().single().id, true))
        val model = GoalModel(graph, id)
        assertTrue(model.state.first { !it.loading }.askReached)
        model.on(GoalEvent.KeepIt)
        model.state.first { !it.loading && !it.askReached }
        assertFalse(GoalModel(graph, id).state.first { !it.loading }.askReached)
        assertEquals(GoalState.ACTIVE, graph.store.get(Tables.goal, id)!!.state)
        model.on(GoalEvent.MarkReached)
        model.state.first { it.state == GoalState.REACHED }
        assertEquals(GoalState.REACHED, graph.store.get(Tables.goal, id)!!.state)
    }

    @Test fun aMilestonesWordsOpenChangeAndDelete() {
        val events = mutableListOf<GoalEvent>()
        compose.setContent { OneTheme { GoalScreen(full) { events += it } } }
        compose.onNodeWithText("Bind it").performClick()
        compose.onNodeWithText("Change").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Bind them")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Bind it").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf(GoalEvent.RenameMilestone("5", "Bind them"), GoalEvent.DeleteMilestone("5")), events)
    }

    @Test fun aRowUnderTheGoalIsTakenOutByHoldingItOrUnderMore() {
        val events = mutableListOf<GoalEvent>()
        compose.setContent { OneTheme { GoalScreen(full.copy(milestones = emptyList(), finds = emptyList(), searches = emptyList())) { events += it } } }
        compose.onAllNodesWithText("Take it out").assertCountEquals(0)
        compose.onNodeWithText("Work on it 4 days in 7").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("Take it out").performClick()
        compose.onNodeWithText("More").performScrollTo().performClick()
        compose.onAllNodesWithText("Take it out")[0].performScrollTo().performClick()
        assertEquals(listOf<GoalEvent>(GoalEvent.TakeOut(Kind.HABIT, "h1"), GoalEvent.TakeOut(Kind.PROJECT, "p1")), events)
    }

    @Test fun theSearchStandsWithThreeFindsAndTheRestBehindAButton() {
        compose.shot("goal-search") { GoalScreen(full.copy(milestones = emptyList())) {} }
        compose.onNodeWithText("Looking for it: Photography grants").assertExists()
        compose.onNodeWithText("Print grant 3").assertExists()
        compose.onNodeWithText("Print grant 4").assertDoesNotExist()
        compose.onNodeWithText("2 more").performScrollTo().performClick()
        compose.onNodeWithText("Print grant 5").assertExists()
    }

    private fun choices(n: Int) = (1..n).map { UnderItem("c$it", Kind.PROJECT, "Project $it") }

    @Test fun fourteenChoicesHaveNoField() {
        compose.setContent { OneTheme { GoalScreen(GoalScreenState(loading = false, title = "A", choices = choices(14))) {} } }
        compose.onNodeWithText("Put something under it").performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    @Test fun fifteenChoicesHaveAFieldThatNarrowsThem() {
        compose.setContent { OneTheme { GoalScreen(GoalScreenState(loading = false, title = "A", choices = choices(15))) {} } }
        compose.onNodeWithText("Put something under it").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("ject 15")
        compose.onNodeWithText("Project 15").assertExists()
        compose.onNodeWithText("Project 2").assertDoesNotExist()
    }

    @Test fun noDayEmptiesTheTargetDay() {
        val events = mutableListOf<GoalEvent>()
        compose.setContent { OneTheme { GoalScreen(full.copy(targetOn = "2027-06-12")) { events += it } } }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Change").performClick()
        compose.onNodeWithText("12 June 2027").assertExists()
        compose.onNodeWithText("Target day").performClick()
        compose.onNodeWithText("No day").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf<GoalEvent>(GoalEvent.Change("Photo book", "Something to hand out at Diwali", "")), events)
    }

    private suspend fun opportunity(id: String, title: String, topic: String? = null, fit: Double = 0.5, state: OppState = OppState.NEW) =
        graph.store.write(By.ME, Action.AddGoal("seed")) {
            did = "Added a test find"
            put(Tables.finding, Finding(id = id, kind = FindingKind.OPPORTUNITY, title = title, what = "", topicId = topic, foundAt = clock.now()))
            put(Tables.opportunity, Opportunity(id = id, oppKind = OppKind.FUNDING, deadline = "2027-01-12", fit = fit, state = state))
        }

    private fun GoalModel.wait(what: (GoalScreenState) -> Boolean) = runBlocking { withTimeout(30_000) { state.first { !it.loading && what(it) } } }

    @Test fun anOpportunityPutUnderStandsUnderOpportunitiesAndIsTakenOutWithUndo() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book")).ids.single()
        opportunity("o1", "Print grant")
        opportunity("o2", "Closed grant", state = OppState.CLOSED)
        val model = GoalModel(graph, id)
        assertEquals(listOf("Print grant"), model.wait { it.choices.isNotEmpty() }.choices.map { it.title })
        model.on(GoalEvent.PutUnder(Kind.FINDING, "o1"))
        assertEquals("Closes on 12 January", model.wait { it.opportunities.isNotEmpty() }.opportunities.single().under)
        model.on(GoalEvent.TakeOut(Kind.FINDING, "o1"))
        model.wait { it.opportunities.isEmpty() && it.undo?.line == "Took Print grant out of Photo book" }
        model.on(GoalEvent.Undo)
        model.wait { it.opportunities.size == 1 }
        Unit
    }

    @Test fun aRenamedMilestoneKeepsItsTickAndADeletedOneNoLongerCounts() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book", milestones = listOf("a", "b", "c", "d", "e"))).ids.single()
        val ms = graph.db.growthQueries().milestones(id).first()
        ms.take(3).forEach { graph.runner.run(Action.TickMilestone(it.id, true)) }
        val model = GoalModel(graph, id)
        model.on(GoalEvent.RenameMilestone(ms[0].id, "A"))
        val renamed = model.wait { s -> s.milestones.firstOrNull()?.title == "A" }
        assertTrue(renamed.milestones.first().done)
        model.on(GoalEvent.DeleteMilestone(ms[4].id))
        assertEquals("3 of 4 done", model.wait { it.milestones.size == 4 && it.undo?.line?.startsWith("Deleted") == true }.progress)     // Undo is there only once its line is
        model.on(GoalEvent.Undo)
        model.wait { it.milestones.size == 5 }
        Unit
    }

    @Test fun lookingForOpportunitiesShowsTheSearchAndWhatItFindsBestFirst() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book")).ids.single()
        val topic = graph.runner.run(Action.PlanTopic("Photography grants", TopicKind.OPPORTUNITY, forKind = Kind.GOAL, forId = id)).ids.first()
        opportunity("weak", "A small grant", topic, fit = 0.2)
        opportunity("strong", "B large grant", topic, fit = 0.9)
        opportunity("no", "Not for me grant", topic, state = OppState.NOT_FOR_ME)
        val s = GoalModel(graph, id).wait { it.searches.isNotEmpty() && it.finds.isNotEmpty() }
        assertEquals(topic, s.searches.single().id)
        assertEquals(listOf("strong", "weak"), s.finds.map { it.id })
    }

    @Test fun rowsUnderAGoalSayWhereTheyStand() = runBlocking {
        val id = graph.runner.run(Action.AddGoal("Photo book")).ids.single()
        val project = graph.runner.run(Action.AddProject("Layout")).ids.single()
        graph.runner.run(Action.SetNextStep(project, "Choose a size"))
        graph.runner.run(Action.PutUnderGoal(id, Kind.PROJECT, project))
        assertEquals("Next: Choose a size", GoalModel(graph, id).wait { it.projects.isNotEmpty() }.projects.single().under)
    }
}
