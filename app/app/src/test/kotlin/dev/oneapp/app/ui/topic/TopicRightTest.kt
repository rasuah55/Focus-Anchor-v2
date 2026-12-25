package dev.oneapp.app.ui.topic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.ui.following.PlanEvent
import dev.oneapp.app.ui.following.PlanField
import dev.oneapp.app.ui.following.PlanModel
import dev.oneapp.app.ui.following.PlanSheet
import dev.oneapp.app.ui.following.WEB_NEEDS_KEY
import dev.oneapp.app.work.checkNow
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.research.First
import dev.oneapp.core.research.LookWords
import dev.oneapp.core.research.TopicRules
import dev.oneapp.core.today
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
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TopicRightTest {
    private val clock = TestClock("2026-12-25T09:00")
    private val net = FakeNet()
    private val graph = object : AppGraph(ApplicationProvider.getApplicationContext(), clock,
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), net.client()) {
        override val connected: () -> Boolean = { true }
    }
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val day = 86_400_000L
    private val gold = First.topics.first { it.key == "gold-drivers" }

    private fun put(checked: Long? = null, plan: TopicPlan = gold.plan) = runBlocking {
        graph.store.write(By.ME, Action.CheckNow()) {
            did = "Put"
            put(Tables.topic, Topic(id = "gold", kind = TopicKind.INTEREST, title = gold.title, sentence = gold.sentence, plan = plan,
                state = dev.oneapp.core.model.TopicState.ACTIVE, stateSince = 0, createdAt = 0, updatedAt = 0, lastCheckedAt = checked, nextCheckAt = clock.now() + 5 * day))
        }
    }

    private fun finding(id: String, kind: FindingKind, title: String, at: Long) = runBlocking {
        graph.store.quiet {
            put(Tables.finding, Finding(id = id, kind = kind, title = title, what = "It happened.", topicId = "gold", url = "https://rbi.org.in/$id", foundAt = at))
        }
    }

    private fun row() = runBlocking { graph.store.get(Tables.topic, "gold")!! }

    private fun await(model: TopicModel, what: (TopicState) -> Boolean): TopicState =
        runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    @Composable private fun Screen(model: TopicModel) {
        val state by model.state.collectAsState()
        TopicScreen(state, model::on) {}
    }

    @Test fun aQuietTopicSaysSoWithItsDecisionAndItsKey() {
        put(checked = clock.now() - 3_600_000)
        finding("old", FindingKind.NEWS, "An older find", LocalDate.parse("2026-12-11").atStartOfDay(clock.zone()).toInstant().toEpochMilli())
        val model = TopicModel(graph, "gold")
        val state = await(model) { it.cards.size == 1 }
        assertEquals("Nothing new since 11 December.", state.news)
        assertEquals("Next decision: 27 January", state.decision)
        assertTrue(state.needsKey)
        compose.shot("topic-right") { Screen(model) }
        compose.checkRules()
        compose.onNodeWithText(WEB_NEEDS_KEY).assertExists()
        compose.onNodeWithText("The first look is tonight", substring = true).assertDoesNotExist()
    }

    @Test fun aTopicLookedAtForTwoWeeksNeverSaysTheFirstLookIsTonight() {
        put(checked = clock.now() - 3_600_000)
        val model = TopicModel(graph, "gold")
        assertEquals("Nothing yet. Checked this morning.", await(model) { true }.news)
        compose.shot("topic-quiet-200", textSize = 2f) { Screen(model) }
        compose.checkRules()
        compose.onNodeWithText("The first look is tonight", substring = true).assertDoesNotExist()
    }

    @Test fun theAccountStaysOnTopAfterThreeMonthsOfCards() {
        put(checked = clock.now())
        finding("account", FindingKind.ACCOUNT, "What moves gold: where things stand", clock.now() - 90 * day)
        repeat(6) { finding("f$it", FindingKind.NEWS, "Card $it", clock.now() - it * day) }
        val model = TopicModel(graph, "gold")
        val state = await(model) { it.account != null }
        assertEquals("account", state.account!!.card.id)
        assertEquals("26 September", state.account!!.day)
        assertTrue(state.cards.none { it.id == "account" })
        compose.shot("topic-account") { Screen(model) }
        compose.checkRules()
    }

    @Test fun lookNowThatCannotLookSaysSoAndTheTopicIsDueTonight() {
        put()
        net.silent = true
        runBlocking { checkNow(graph, "gold") }
        val model = TopicModel(graph, "gold")
        assertEquals("Couldn't look just now. I'll try again tonight.", await(model) { it.look != null }.look)
        assertTrue(row().nextCheckAt!! <= clock.now() + 12 * 3_600_000)
    }

    @Test fun whileItLooksTheButtonGivesWayToTheLine() {
        put()
        val model = TopicModel(graph, "gold")
        await(model) { true }
        model.on(TopicEvent.LookNow)
        await(model) { it.looking }
        compose.shot("topic-looking", dark = true) { Screen(model) }
        compose.onNodeWithText(LookWords.RUNNING).assertExists()
        compose.onNodeWithText("Look now").assertDoesNotExist()
    }

    @Test fun digIntoThisAsksThePriceFirst() {
        put()
        runBlocking { graph.runner.run(Action.ChangeSetting("money.askAboveInr", "0")) }
        val model = TopicModel(graph, "gold")
        await(model) { true }
        model.on(TopicEvent.Dig)
        val asked = await(model) { it.digAsk != null }.digAsk!!
        assertTrue(asked.startsWith("Digging deeper will cost about ₹"), asked)
        compose.shot("topic-dig") { Screen(model) }
        compose.onNodeWithText("Dig").assertExists()
        compose.onNodeWithText("Not now").performClick()
        assertNull(await(model) { it.digAsk == null }.digAsk)
    }

    private fun closed(plan: PlanModel) = runBlocking { withTimeout(30_000) { plan.state.first { it.closed } } }

    @Test fun takingALineOutTakesItsSearchesAlongAndUndoBringsThemBack() {
        put()
        val plan = PlanModel(graph, "", planned = row())
        plan.on(PlanEvent.LookFor(1, ""))
        plan.on(PlanEvent.Follow)
        closed(plan)
        assertTrue(row().plan.queries.none { "central bank" in it.text })
        runBlocking { graph.runner.run(Action.UndoEntry(plan.state.value.undo!!.logId!!)) }
        assertEquals(gold.plan, row().plan)
    }

    @Test fun forAMonthEndsAMonthOnAndThePageSaysSo() {
        put()
        val plan = PlanModel(graph, "", planned = row())
        assertEquals(listOf("Until you stop it", "For a month", "Until a date"), plan.state.value.forHowLong.options)
        plan.on(PlanEvent.Choose(PlanField.FOR_HOW_LONG, 1))
        plan.on(PlanEvent.Follow)
        closed(plan)
        assertEquals("2027-01-25", row().plan.untilDate)
        val model = TopicModel(graph, "gold")
        assertEquals("Until 25 January", await(model) { true }.stateLine)
        assertTrue(!TopicRules.ends(row(), LocalDate.parse("2027-01-25"), clock))
        assertTrue(TopicRules.ends(row(), LocalDate.parse("2027-01-26"), clock))
    }

    @Test fun eachSentenceSaidUnderChangeChangesTheTopicAndShowsItsLine() {
        put()
        val plan = PlanModel(graph, "", planned = row())
        fun say(text: String): String {
            val before = plan.state.value.said
            plan.on(PlanEvent.Say(text))
            return runBlocking { withTimeout(30_000) { plan.state.first { it.said != before }.said!! } }
        }
        assertEquals("I'll look every 7 days.", say("weekly"))
        assertEquals(7.0, row().plan.everyDays)
        assertEquals("I'll only read reuters.com.", say("only from reuters.com"))
        assertEquals("I'll skip “crypto” from now on.", say("no crypto"))
        assertEquals("I'll follow this until 1 March.", say("until March"))
        assertEquals("I'll read Japanese too.", say("in Japanese"))
        assertEquals(listOf("reuters.com"), row().plan.sitesOnly)
        assertTrue("crypto" in row().plan.not)
        assertEquals("2027-03-01", row().plan.untilDate)
        assertTrue("ja" in row().plan.languages)
        compose.shot("plan-say") { PlanSheet(plan.state.value, plan::on) }
        compose.onNodeWithText("Say what to change").performScrollTo().assertExists()
        compose.onNodeWithText("I'll read Japanese too.").performScrollTo().assertExists()
        compose.onNodeWithText(WEB_NEEDS_KEY).performScrollTo().assertExists()
    }
}
