package dev.oneapp.app.ui.topic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.following.PlanEvent
import dev.oneapp.app.ui.following.PlanModel
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import dev.oneapp.core.model.TopicState as Following

/** A topic's page: what it shows, in what order, and what each button sends. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TopicScreenTest {
    private val clock = TestClock("2027-03-12T08:00")
    private var online = true
    private val graph = object : AppGraph(ApplicationProvider.getApplicationContext(), clock,
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), FakeNet().client()) {
        override val connected: () -> Boolean = { online }
    }
    private val sent = mutableListOf<Action>()
    private val went = mutableListOf<Route>()
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val hour = 3_600_000L

    private fun topic(
        id: String = "gold", title: String = "What moves gold", kind: TopicKind = TopicKind.INTEREST, parent: String? = null,
        state: Following = Following.ACTIVE, checked: Long? = null,
    ) = Topic(
        id = id, kind = kind, title = title, sentence = title, state = state, parentId = parent, stateSince = 0, createdAt = 0, updatedAt = 0,
        lastCheckedAt = checked, plan = TopicPlan(lookFor = listOf("Central bank buying.", "Jewellery demand."), must = listOf("gold")),
    )

    private fun put(vararg topics: Topic) = runBlocking { graph.store.write(By.ME, Action.CheckNow()) { did = "Put"; topics.forEach { put(Tables.topic, it) } } }

    private fun findings(vararg titles: String) = runBlocking {
        graph.store.quiet {
            titles.forEachIndexed { i, title ->
                put(Tables.finding, Finding(id = "f$i", kind = FindingKind.NEWS, title = title, what = "It happened.", topicId = "gold",
                    url = "https://rbi.org.in/$i", foundAt = clock.now() - (i + 1) * hour))
            }
        }
    }

    private fun dropped(id: String, why: DropReason) = runBlocking {
        graph.db.item().add(Item(id = id, topicId = "gold", url = "https://x.example/$id", canonicalUrl = "x.example/$id", title = "Item $id",
            seenAt = 0, state = ItemState.DROPPED, dropWhy = why))
    }

    private fun model(id: String = "gold") = TopicModel(graph, id) { sent += it; graph.runner.run(it) }

    private fun await(model: TopicModel, what: (TopicState) -> Boolean): TopicState =
        runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    private fun row(id: String = "gold") = runBlocking { graph.store.get(Tables.topic, id)!! }

    @Composable private fun Screen(model: TopicModel) {
        val state by model.state.collectAsState()
        TopicScreen(state, model::on) { went += it }
    }

    private fun full() {
        put(topic(checked = clock.now() - hour))
        findings("India's central bank bought more gold", "Gold held near a two-week high", "Jewellery demand fell", "An older one")
        DropReason.entries.reversed().forEach { dropped(it.name, it) }
    }

    @Test fun picturesFull() {
        full()
        val model = model()
        await(model) { it.cards.size == 3 }
        compose.shot("topic-full") { Screen(model) }
        compose.checkRules()
        listOf("What moves gold", "More", "Checked this morning", "Look now", "Change", "Older").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("An older one").assertDoesNotExist()
    }

    @Test fun picturesDarkAndLarge() {
        full()
        val model = model()
        await(model) { it.cards.size == 3 }
        compose.shot("topic-full-200", dark = true, textSize = 2f) { Screen(model) }
        compose.checkRules()
    }

    @Test fun picturesEmpty() {
        put(topic())
        val model = model()
        await(model) { true }
        compose.shot("topic-empty") { Screen(model) }
        compose.checkRules()
        compose.onNodeWithText("Nothing yet. The first look is tonight.").assertExists()
        compose.onNodeWithText("Not checked yet").assertExists()
        compose.onNodeWithText("Older").assertDoesNotExist()
        compose.onNodeWithText("What it looks for").assertExists()
        compose.onNodeWithText("Where it looks").assertExists()
    }

    @Test fun picturesArea() {
        put(topic("finance", "Finance", TopicKind.AREA), topic(parent = "finance"), topic("bonds", "Bonds", parent = "finance", state = Following.PLANNED))
        val model = model("finance")
        val state = await(model) { it.own.isNotEmpty() }
        assertEquals(listOf("What moves gold"), state.own.map { it.title })
        compose.shot("topic-area") { Screen(model) }
        compose.checkRules()
        compose.onNodeWithText("Also in finance: ").assertExists()
        compose.onNodeWithText("Look now").assertDoesNotExist()
        compose.onNodeWithText("What moves gold").performClick()
        assertEquals(listOf<Route>(Route.TopicOf("gold")), went)
        model.on(TopicEvent.Ready(state.also.first().sentence))
        assertEquals(Planning.Ready(state.also.first().sentence), await(model) { it.planning != null }.planning)
    }

    @Test fun stopSendsStopTopic() {
        put(topic())
        val model = model()
        await(model) { true }
        compose.shot("topic-stop") { Screen(model) }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("What it found stays searchable.").assertExists()
        assertTrue(sent.isEmpty())
        compose.onNodeWithText("Stop").performClick()
        await(model) { it.state == Following.STOPPED }
        assertEquals(listOf<Action>(Action.StopTopic("gold")), sent)
        assertEquals("Stopped following What moves gold", await(model) { it.undo != null }.undo?.line)
    }

    @Test fun lookNowRunsCheckNowAndChangeOpensThePlan() {
        put(topic())
        val model = model()
        await(model) { true }
        compose.shot("topic-look") { Screen(model) }
        compose.onNodeWithText("Look now").performClick()
        // The line first arrives as every line does, and loses its Undo at once.
        val said = await(model) { it.undo != null && it.undo?.logId == null }.undo!!
        assertEquals(listOf<Action>(Action.CheckNow("gold")), sent)
        assertEquals("Looking for news about What moves gold", said.line)
        compose.onNodeWithText("Change").performClick()
        assertEquals("gold", (await(model) { it.planning != null }.planning as Planning.Change).topic.id)
    }

    @Test fun changingAFollowedTopicSavesItsPlan() {
        put(topic())
        val plan = PlanModel(graph, "", planned = row())
        assertEquals("Save changes", plan.state.value.follow)
        plan.on(PlanEvent.LookFor(1, "Wedding demand."))
        plan.on(PlanEvent.Follow)
        runBlocking { withTimeout(30_000) { plan.state.first { it.closed } } }
        assertEquals("Changed What moves gold", plan.state.value.undo?.line)
        assertEquals(listOf("Central bank buying.", "Wedding demand."), row().plan.lookFor)
    }

    @Test fun offlineLookNowSaysWhatItNeedsAndSendsNothing() {
        online = false
        put(topic())
        val model = model()
        await(model) { true }
        compose.shot("topic-offline") { Screen(model) }
        compose.onNodeWithText("Look now").assertDoesNotExist()
        compose.onNodeWithText("Needs a connection").performClick()
        model.on(TopicEvent.LookNow)
        assertTrue(sent.isEmpty())
    }

    @Test fun leftOutIsInTheOrderOfTheReasons() {
        full()
        val model = model()
        val state = await(model) { it.left.size == 6 }
        assertEquals(listOf("Not about this", "Too old", "Already had it", "From a source you blocked", "Closed already", "Nothing in it"), state.left.map { it.why })
        compose.shot("topic-left") { Screen(model) }
        compose.onNodeWithText("Older").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Left out · 6"))
        compose.onNodeWithText("Left out · 6").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Not about this"))
        compose.onNodeWithText("Not about this").assertExists()
        assertEquals(listOf<Route>(Route.Findings("gold", "")), went)
    }

    @Test fun moreSendsPauseResumeSensitiveAndMove() {
        put(topic(), topic("finance", "Finance", TopicKind.AREA))
        val model = model()
        await(model) { it.areas.isNotEmpty() }
        model.on(TopicEvent.Pause(null))
        await(model) { it.state == Following.PAUSED }
        model.on(TopicEvent.Resume)
        await(model) { it.state == Following.ACTIVE }
        model.on(TopicEvent.Sensitive(true))
        await(model) { it.sensitive }
        model.on(TopicEvent.Move("finance"))
        await(model) { it.undo?.line == "Moved What moves gold under Finance" }
        assertEquals("finance", row().parentId)
        model.on(TopicEvent.Undo)
        await(model) { it.undo?.line == "Undone" }
        assertNull(row().parentId)
    }

    @Test fun newAreaIsMadeAndTheTopicMovedUnderIt() {
        put(topic())
        val model = model()
        await(model) { true }
        model.on(TopicEvent.NewArea("Money matters"))
        val area = await(model) { it.areas.isNotEmpty() && it.undo?.line?.startsWith("Moved") == true }.areas.single()
        assertEquals("Money matters", area.title)
        assertEquals(area.id, row().parentId)
        assertEquals(Following.ACTIVE, row(area.id).state)
    }

    @Test fun opportunitiesAreNotTakenForTheTopicItself() {
        put(topic())
        val model = model()
        await(model) { true }
        model.on(TopicEvent.Opportunities)
        assertEquals(Planning.Opportunities("gold"), await(model) { it.planning != null }.planning)
    }

    @Test fun quietPauseIsSaidOnceALookFoundNothing() {
        put(topic())
        val model = model()
        await(model) { true }
        model.on(TopicEvent.Pause(null))
        await(model) { it.state == Following.PAUSED }
        clock.forward(days = 53)
        model.on(TopicEvent.Resume)
        assertNull(await(model) { it.state == Following.ACTIVE }.quiet)
        put(row().copy(lastCheckedAt = clock.now() + hour))
        assertEquals("Nothing new happened while it was paused.", await(model) { it.quiet != null }.quiet)
        findings("Gold rose")
        await(model) { it.cards.size == 1 && it.quiet == null }
    }
}
