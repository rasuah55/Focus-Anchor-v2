package dev.oneapp.app.ui.following

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.box.BoxHome
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.app.ui.topic.Planning
import dev.oneapp.app.ui.topic.TopicEvent
import dev.oneapp.app.ui.topic.TopicModel
import dev.oneapp.app.ui.topic.TopicScreen
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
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

/** Following with everything in it, on a real graph: the order of its blocks, where each tap leads, and what hangs on it from a topic's page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class FollowingFullTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val clock = TestClock("2027-03-12T08:00")
    private val graph = testGraph(clock)
    private val went = mutableListOf<Route>()

    @Before fun open() = mainInPlace()
    @After fun close() {
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        endModels()
        graph.db.close()
    }

    private fun topic(id: String, title: String, state: TopicState = TopicState.ACTIVE, kind: TopicKind = TopicKind.INTEREST, parentId: String? = null,
        must: List<String> = emptyList()) =
        Topic(id = id, kind = kind, title = title, sentence = title, state = state, parentId = parentId, plan = TopicPlan(must = must),
            lastCheckedAt = clock.now() - 90 * 60_000L, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now())

    private fun put(vararg topics: Topic) = runBlocking { graph.store.write(By.ME, Action.CheckNow()) { did = "Put"; topics.forEach { put(Tables.topic, it) } } }

    private fun opportunity(id: String, title: String, state: OppState, deadline: String? = null) = runBlocking {
        graph.store.write(By.ME, Action.CheckNow()) {
            did = "Put"
            put(Tables.finding, Finding(id = id, kind = FindingKind.OPPORTUNITY, title = title, what = title, foundAt = clock.now()))
            put(Tables.opportunity, Opportunity(id = id, oppKind = OppKind.FUNDING, state = state, deadline = deadline))
        }
    }

    private fun everything() {
        put(
            topic("fin", "Finance", kind = TopicKind.AREA), topic("gold", "What moves gold", parentId = "fin"), topic("japan", "Japanese policy", parentId = "fin"),
            topic("ai", "Making AI models efficient"),
            *(1..4).map { topic("q$it", "Answer $it", TopicState.ENDED, TopicKind.QUESTION) }.toTypedArray(),
            *(1..3).map { topic("p$it", "Paused $it", TopicState.PAUSED) }.toTypedArray(),
            *(1..5).map { topic("e$it", "Ended $it", TopicState.ENDED) }.toTypedArray(),
        )
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Put"
                put(Tables.source, Source(id = "s", kind = SourceKind.FEED, title = "Reserve Bank of India", address = "https://rbi.example/feed", picked = true,
                    createdAt = clock.now()))
            }
        }
        opportunity("new", "Not asked for", OppState.NEW)
        opportunity("late", "Open call for papers", OppState.INTERESTED)
        opportunity("soon", "Solar fellowship", OppState.IN_PROGRESS, "2027-06-12")
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = compose.waitUntil(10_000) { shown(text) }
    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    /** The picture is taken once [until] is there: at first only the title is drawn. */
    private fun following(name: String, until: String, dark: Boolean = false, textSize: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, textSize)) { OneTheme(dark) { Following(graph) { went += it } } }
        }
        waitFor(until)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun show() {
        compose.setContent { OneTheme { Following(graph) { went += it } } }
    }

    @Test @Config(qualifiers = "w360dp-h1900dp-xxhdpi")
    fun theBlocksStandInOrder() {
        everything()
        following("following-all", until = "Solar fellowship")
        waitFor("Reserve Bank of India")
        val order = listOf("Follow something new", "What moves gold", "Making AI models efficient", "Sources you picked", "Newsletters", "Opportunities",
            "Solar fellowship", "Open call for papers", "Answers", "Paused", "Ended", "More")
        val tops = order.map { top(it) }
        assertEquals(tops.sorted(), tops, order.zip(tops).toString())
        compose.onNodeWithText("Reserve Bank of India").assertExists()
        compose.onNodeWithText("By 12 June").assertExists()
        compose.onNodeWithText("Not asked for").assertDoesNotExist()
        compose.onNodeWithText("Answer 1").assertDoesNotExist()
        assertTrue(shown("4") && shown("3") && shown("5"), "Answers · 4, Paused · 3, Ended · 5")
        compose.checkRules()
    }

    @Test fun fullLight() { everything(); following("following-screen", until = "What moves gold") }
    @Test fun fullDark() { everything(); following("following-screen-dark", until = "What moves gold", dark = true) }
    @Test fun fullLargeText() { everything(); following("following-screen-200", until = "What moves gold", textSize = 2f) }

    @Test fun emptyHasNoBlocks() {
        following("following-new", until = "Follow all of these")
        for (absent in listOf("Sources you picked", "Newsletters", "Opportunities", "More", "Follow something new")) compose.onNodeWithText(absent).assertDoesNotExist()
    }

    @Test fun aPickedSourceAloneBringsTheBlocks() {
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Put"
                put(Tables.source, Source(id = "s", kind = SourceKind.FEED, title = "Reserve Bank of India", address = "https://rbi.example/feed", picked = true,
                    createdAt = clock.now()))
            }
        }
        show()
        waitFor("Reserve Bank of India")
        scrollTo("Newsletters")
        compose.onNodeWithText("Newsletters").assertExists()
    }

    @Test fun nothingButTheTitleIsDrawnWhileItLoads() {
        compose.setContent { OneTheme { FollowingScreen(FollowingState()) {} } }
        compose.onNodeWithText("Following").assertExists()
        compose.onNodeWithText("Tell me what you want to keep up with.").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w360dp-h1900dp-xxhdpi")
    fun eachTapLeadsWhereItSays() {
        everything()
        show()
        waitFor("Finance")
        waitFor("Reserve Bank of India")
        for (text in listOf("Follow something new", "Finance", "What moves gold", "Reserve Bank of India", "Opportunities", "Solar fellowship")) {
            compose.onNodeWithText(text).performClick()
        }
        assertEquals(listOf(Route.BoxScreen("follow "), Route.TopicOf("fin"), Route.TopicOf("gold"), Route.SourceOf("s"), Route.Opportunities,
            Route.OneThing(Kind.FINDING, "soon")), went)
        compose.onNodeWithText("Add a source").performClick()
        waitFor("A link or a name")
    }

    @Test fun theBoxOpensWithFollowChosenAlsoWhenItWasOpenBefore() {
        var route by mutableStateOf(Route.BoxScreen(""))
        compose.setContent { OneTheme { key(route) { BoxHome(graph, Nav({}, {}), route, null) } } }
        compose.waitForIdle()
        route = Route.BoxScreen("follow ")
        waitFor("Follow")
        compose.onNode(hasSetTextAction()).assertTextContains("follow ")
    }

    @Test fun moreHoldsItsTwoSettings() {
        everything()
        show()
        waitFor("What moves gold")
        scrollTo("More")
        compose.onNodeWithText("More").performClick()
        scrollTo("Highlight less trusted sources")
        compose.onNodeWithText("Highlight less trusted sources").performClick()
        compose.waitUntil(10_000) { !runBlocking { graph.settings.get(Settings.trustHighlight) } }
        scrollTo("Proper digs the app may start by itself in a day")
    }

    @Test fun iComeBackToWhereIWas() {
        everything()
        put(*(10..30).map { topic("t$it", "Topic $it") }.toTypedArray())
        val restoration = StateRestorationTester(compose)
        restoration.setContent { OneTheme { Following(graph) {} } }
        waitFor("What moves gold")
        scrollTo("Ended")
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        restoration.emulateSavedInstanceStateRestore()
        waitFor("Ended")
        compose.onNodeWithText("What moves gold").assertDoesNotExist()
    }

    private fun model(id: String = "gold") = TopicModel(graph, id)
    private fun <T> await(model: TopicModel, pick: (dev.oneapp.app.ui.topic.TopicState) -> T?): T = runBlocking {
        withTimeout(10_000) { model.state.first { !it.loading && pick(it) != null }.let { pick(it)!! } }
    }

    private fun topics() = runBlocking { graph.db.daoOf(Tables.topic).many(androidx.room.RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL ORDER BY title")) }

    @Composable private fun Page(model: TopicModel) {
        val state by model.state.collectAsState()
        OneTheme { TopicScreen(state, model::on) {} }
    }

    @Test fun studyThisStandsUnderMoreAndAddsASubjectForTheTopic() {
        put(topic("gold", "What moves gold"))
        val model = model()
        compose.setContent { Page(model) }
        waitFor("What moves gold")
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Study this").performClick()
        await(model) { s -> s.undo?.line?.takeIf { it == "Added a study subject: What moves gold" } }
    }

    @Test fun opportunitiesAskedByTheTopicsOwnNameLookForItsMainWord() = runBlocking {
        put(topic("gold", "What moves gold", must = listOf("gold")), topic("jp", "Japanese policy"))
        graph.runner.run(Action.PlanTopic("What moves gold", TopicKind.OPPORTUNITY, forKind = Kind.TOPIC, forId = "gold"))
        graph.runner.run(Action.PlanTopic("Japanese policy", TopicKind.OPPORTUNITY, forKind = Kind.TOPIC, forId = "jp"))
        assertEquals(listOf("Gold", "Japanese policy opportunities"), topics().filter { it.kind == TopicKind.OPPORTUNITY }.map { it.title })
    }

    @Test fun aSensitiveTopicAsksInAFieldWhatToLookFor() {
        put(topic("gold", "What moves gold", must = listOf("gold")))
        runBlocking { graph.runner.run(Action.TagSensitive(Kind.TOPIC, "gold", true)) }
        val model = model()
        compose.setContent { Page(model) }
        waitFor("What moves gold")
        model.on(TopicEvent.Opportunities)
        waitFor("In a few words, what should I look for?")
        assertNull(model.state.value.planning)
        compose.onNodeWithText("Look").assertExists()
        model.on(TopicEvent.LookFor(" solar grants "))
        assertEquals(Planning.Opportunities("solar grants", ownWords = true), await(model) { it.planning })
        runBlocking { graph.runner.run(Action.PlanTopic("solar grants", TopicKind.OPPORTUNITY)) }
        assertEquals(listOf("Solar grants"), topics().filter { it.kind == TopicKind.OPPORTUNITY }.map { it.title })
    }

    @Test fun anAreaNamedLikeAReadyPlanFollowsNoSources() = runBlocking {
        val id = graph.runner.run(Action.PlanTopic("what moves gold", TopicKind.AREA)).ids.single()
        graph.runner.run(Action.StartTopic(id))
        val area = topics().single()
        assertEquals("What moves gold", area.title)
        assertNull(area.preset)
        assertNull(area.parentId)
        assertEquals(0, graph.db.daoOf(Tables.source).many(androidx.room.RoomRawQuery("SELECT * FROM source")).size)
    }

    @Test fun withNothingFollowedTheMailboxCanStillBeSetUp() {
        show()
        waitFor("Tell me what you want to keep up with.")
        scrollTo("Set up the mailbox")
        compose.onRoot().captureRoboImage("build/shots/following-empty-mailbox.png")
        compose.onNodeWithText("Set up the mailbox").performClick()
        waitFor("4. Paste them here.")
    }
}
