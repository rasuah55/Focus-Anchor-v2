package dev.oneapp.app.ui.projects

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.following.PlanEvent
import dev.oneapp.app.ui.following.PlanModel
import dev.oneapp.app.ui.parts.LinkSheet
import dev.oneapp.app.ui.parts.Waiting
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.action.link
import dev.oneapp.data.action.linkId
import dev.oneapp.data.work.LinkStep
import kotlinx.coroutines.flow.StateFlow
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** X1.1, X2.1 and the offers of P1.1, through their models on a real graph, and as pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class SuggestionsTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2026-12-22T09:00")
    private val graph by lazy { testGraph(clock) }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private suspend fun <T> StateFlow<T>.until(test: (T) -> Boolean): T = withTimeout(10_000) { first(test) }

    /** A project under an id of our choosing, made as AddProject makes it. */
    private suspend fun project(id: String, name: String, purpose: String? = null) {
        graph.store.write(By.ME, Action.AddProject(name, purpose)) {
            did = "Made"
            put(Tables.project, Project(id = id, title = name, purpose = purpose, stateSince = now, lastWorkAt = now, createdAt = now, updatedAt = now))
        }
    }

    private suspend fun finding(id: String, title: String, what: String, facts: List<Fact> = emptyList()) {
        graph.store.write(By.APP, Action.SaveFinding(id)) {
            did = "Found"
            put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = title, what = what, facts = facts, foundAt = now))
        }
    }

    private suspend fun suggest(findingId: String, projectId: String, why: String = "Mentions photo sorting", score: Double = 4.0) {
        graph.store.write(By.APP, Action.LinkFinding(findingId, listOf(projectId))) {
            did = "Suggested"
            link(Kind.FINDING to findingId, Kind.PROJECT to projectId, LinkRole.HELPS, By.APP, LinkState.SUGGESTED, why, score)
        }
    }

    private suspend fun linkOf(findingId: String, projectId: String) = graph.store.get(Tables.link, linkId(findingId, projectId, LinkRole.HELPS))

    @Test fun aNameADecisionLeansOnSaysWhatItTouches() = runBlocking {
        project("p", "Photo book")
        graph.runner.run(Action.AddDecision("p", "Printly for the prints", leansOn = listOf("Printly")))
        finding("f", "Printly has a new paper", "A new paper.", listOf(Fact("Printly now prints on 170 g paper.", 1, "170 g")))
        LinkStep(graph.store, graph.places, graph.runner).run()
        val row = SuggestionsModel(graph, "p").state.until { it.rows.isNotEmpty() }.rows.single()
        assertEquals("Touches your choice of Printly", row.why)
        assertEquals("Printly now prints on 170 g paper.", row.detail)
    }

    @Test fun oneFindingLinksToTwoProjectsAndCountsAsUsed() = runBlocking {
        project("a", "Photo book")
        project("b", "Balcony garden")
        finding("f", "Paper", "A new paper.")
        val model = SuggestionsModel(graph, null)
        assertEquals(setOf("a", "b"), model.state.until { it.projects.size == 2 }.projects.map { it.first }.toSet())
        model.on(SuggestionsEvent.Link("f", listOf("a", "b")))
        val said = model.state.until { it.undo != null }.undo!!
        assertEquals(LinkState.ACTIVE, linkOf("f", "a")?.state)
        assertEquals(LinkState.ACTIVE, linkOf("f", "b")?.state)
        assertEquals(FindingState.USED, graph.store.get(Tables.finding, "f")?.state)
        model.on(SuggestionsEvent.Undo)
        model.state.until { it.undo?.line != said.line }
        assertNull(linkOf("f", "a"))
        assertEquals(FindingState.NEW, graph.store.get(Tables.finding, "f")?.state)
    }

    @Test fun noDeclinesAndItIsNotSuggestedAgain() = runBlocking {
        project("p", "Photo book")
        finding("f", "Photo book paper", "A new paper for a photo book.")
        val step = LinkStep(graph.store, graph.places, graph.runner)
        step.run()
        val model = SuggestionsModel(graph, "p")
        val row = model.state.until { it.rows.isNotEmpty() }.rows.single()
        assertEquals("A new paper for a photo book.", row.detail)
        model.on(SuggestionsEvent.No(row))
        model.state.until { it.rows.isEmpty() }
        assertEquals(LinkState.DECLINED, linkOf("f", "p")?.state)
        step.run()
        assertEquals(LinkState.DECLINED, linkOf("f", "p")?.state)
    }

    @Test fun yesToAllIsTakenBackByOneUndo() = runBlocking {
        project("a", "Photo book")
        project("b", "Balcony garden")
        finding("f", "Paper", "A new paper.")
        finding("g", "Pots", "New pots.")
        suggest("f", "a")
        suggest("f", "b")
        suggest("g", "b")
        val model = SuggestionsModel(graph, null)
        model.state.until { it.rows.size == 3 }
        model.on(SuggestionsEvent.YesToAll)
        model.state.until { it.rows.isEmpty() && it.undo != null }.let { assertEquals("Linked 3 findings", it.undo!!.line) }
        assertEquals(LinkState.ACTIVE, linkOf("g", "b")?.state)
        model.on(SuggestionsEvent.Undo)
        model.state.until { it.rows.size == 3 }
        assertEquals(LinkState.SUGGESTED, linkOf("f", "a")?.state)
        assertEquals(LinkState.SUGGESTED, linkOf("g", "b")?.state)
    }

    @Test fun theCardSaysWhatItMightHelpAndWhy() =
        assertEquals(Waiting("Might help Photo book", "mentions photo sorting."), waitingLine(SuggestionRow("f", "p", "Photo book", "Mentions photo sorting", "")))

    private fun rows(n: Int) = (1..n).map { SuggestionRow("f$it", "p", "Photo book", "Mentions photo sorting", "Fact number $it") }

    @Test fun theBestThreeShowThenTheRest() {
        compose.shot("suggestions", textSize = 1f) { SuggestionsPart(SuggestionsState(rows(7)), {}) {} }
        compose.onNodeWithText("7 things might help").performClick()
        compose.onNodeWithText("Fact number 3").assertExists()
        compose.onNodeWithText("Fact number 4").assertDoesNotExist()
        compose.onNodeWithText("4 more").performClick()
        compose.onNodeWithText("Fact number 7").assertExists()
        compose.checkRules()
    }

    @Test fun oneThingIsSaidInTheSingular() {
        compose.setContent { SuggestionsPart(SuggestionsState(rows(1)), {}) {} }
        compose.onNodeWithText("1 thing might help").assertExists()
    }

    private val grouped = SuggestionsState(rows(2) + SuggestionRow("g", "q", "Balcony garden", "Touches your choice of GreenDrop", "The kit is discontinued."))

    @Test fun theGroupsAreOneCardWithYesToAllLast() {
        val events = mutableListOf<SuggestionsEvent>()
        compose.shot("suggestions-grouped") { SuggestionGroups("Three links are waiting for a yes", grouped, {}) { events += it } }
        compose.onNodeWithText("Balcony garden").assertExists()
        assertEquals(2, compose.onAllNodesWithText("Might help Photo book: mentions photo sorting.").fetchSemanticsNodes().size)
        compose.onNodeWithText("Touches your choice of GreenDrop").assertExists()
        val top = { text: String -> compose.onAllNodesWithText(text).fetchSemanticsNodes().last().positionInRoot.y }
        assertTrue(top("Not this") < top("Yes to all"))
        compose.onNodeWithText("Yes to all").performClick()
        assertEquals(listOf<SuggestionsEvent>(SuggestionsEvent.YesToAll), events)
        compose.checkRules()
    }

    @Test fun theGroupsAtLargeText() = compose.shot("suggestions-grouped-200", textSize = 2f) { SuggestionGroups("Three links are waiting for a yes", grouped, {}) {} }

    @Test fun theSheetLinksWhatIsTicked() {
        var linked = emptyList<String>()
        compose.setContent { LinkSheet(listOf("a" to "Photo book", "b" to "Balcony garden"), {}) { linked = it } }
        compose.onNodeWithText("Link it").assertDoesNotExist()
        compose.onNodeWithText("Photo book").performClick()
        compose.onNodeWithText("Balcony garden").performClick()
        compose.onNodeWithText("Link it").performClick()
        assertEquals(listOf("a", "b"), linked)
    }

    @Test fun aLessonShowsAndLinks() = runBlocking {
        clock.set("2026-04-10T10:00")
        project("old", "Balcony garden", "clay pots for balcony plants")
        graph.runner.run(Action.AddDecision("old", "clay pots", reason = "plastic cracked"))
        clock.set("2026-12-22T09:00")
        project("new", "Balcony herbs", "clay pots for balcony plants")
        val model = OffersModel(graph, "new")
        val taught = model.state.until { it.taught.isNotEmpty() }.taught.single()
        assertEquals(listOf("Balcony garden, last spring: chose clay pots because plastic cracked."), taught.lines)
        model.on(OffersEvent.LearnFrom("old"))
        val after = model.state.until { it.undo != null && it.taught.single().linked }
        assertEquals("Linked Balcony herbs to Balcony garden", after.undo!!.line)
        assertEquals(LinkState.ACTIVE, graph.store.get(Tables.link, linkId("old", "new", LinkRole.TEACHES))?.state)
    }

    @Test fun fiveLessonsGiveThreeAlsoFromADroppedProject() = runBlocking {
        project("old", "Balcony garden", "clay pots for balcony plants")
        (1..5).forEach { graph.runner.run(Action.AddDecision("old", "clay pots $it", reason = "plastic cracked")) }
        graph.runner.run(Action.SetProjectState("old", ProjectState.DROPPED, "No sun"))
        project("new", "Balcony herbs", "clay pots for balcony plants")
        assertEquals(3, OffersModel(graph, "new").state.until { it.taught.isNotEmpty() }.taught.sumOf { it.lines.size })
    }

    private suspend fun searchable(id: String = "p") {
        project(id, "Photo book", "compare paper weights and binding prices for printed albums")
    }

    @Test fun theWatchIsOfferedAndItsPlanFollowsAsItIs() = runBlocking {
        searchable()
        val model = OffersModel(graph, "p")
        model.state.until { it.watch }
        model.on(OffersEvent.OpenWatch)
        val topic = model.state.until { it.plan != null }.plan!!
        assertEquals(TopicState.PLANNED, graph.store.get(Tables.topic, topic.id)?.state)
        // Not taken yet: still offered, and no second topic is made.
        model.on(OffersEvent.PlanClosed(null))
        model.on(OffersEvent.OpenWatch)
        assertEquals(topic.id, model.state.until { it.plans == 2 }.plan?.id)
        val plan = PlanModel(graph, "", planned = topic)
        assertEquals("For Photo book", plan.state.value.title)
        assertEquals(listOf("Things that help Photo book."), plan.state.value.lookFor)
        plan.on(PlanEvent.Follow)
        plan.state.until { it.closed }
        val followed = graph.store.get(Tables.topic, topic.id)!!
        assertEquals(TopicState.ACTIVE, followed.state)
        assertEquals(topic.plan.queries, followed.plan.queries)
        model.state.until { !it.watch }
        Unit
    }

    @Test fun offersAreForFourteenDaysAndNotWhileAsleep() = runBlocking {
        searchable()
        clock.forward(days = 13)
        assertEquals(true, OffersModel(graph, "p").state.until { it.watch }.watch)
        clock.forward(days = 1)
        assertEquals(false, settled(OffersModel(graph, "p")).watch)
        graph.runner.run(Action.SetProjectState("p", ProjectState.ASLEEP))
        assertEquals(false, settled(OffersModel(graph, "p")).watch)
        graph.runner.run(Action.SetProjectState("p", ProjectState.ACTIVE))
        OffersModel(graph, "p").state.until { it.watch }
        Unit
    }

    @Test fun aSensitiveProjectIsOfferedNoWatch() = runBlocking {
        searchable()
        graph.runner.run(Action.TagSensitive(Kind.PROJECT, "p", true))
        assertEquals(false, settled(OffersModel(graph, "p")).watch)
    }

    @Test fun nothingToSearchForIsNoOffer() = runBlocking {
        project("p", "Photo book")
        assertEquals(false, settled(OffersModel(graph, "p")).watch)
    }

    /** The first state the model worked out: a change that arrives after it has started is what tells it from the empty one. */
    private suspend fun settled(model: OffersModel): OffersState {
        var seen: OffersState? = null
        kotlinx.coroutines.withTimeoutOrNull(1_500) { model.state.collect { seen = it } }
        return seen!!
    }

    @Test fun thePageWithItsOffers() {
        val page = ProjectPage(loading = false, id = "p", title = "Photo book", lines = listOf("Last here 2 days ago"))
        val offers = OffersState(watch = true, taught = listOf(Taught("o", "Balcony garden", listOf("Balcony garden, last spring: chose clay pots because plastic cracked."), false)))
        compose.shot("project-offers", textSize = 2f) {
            ProjectScreen(page, offered = { SuggestionsPart(SuggestionsState(rows(2)), {}) {}; OffersPart("Photo book", offers) {} }) {}
        }
        compose.onNodeWithText("What your other projects taught you").performClick()
        compose.onNodeWithText("Link to Balcony garden").assertExists()
        compose.checkRules()
    }
}
