package dev.oneapp.app.ui.source

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A source's page: R4.2's words, what it brought, and what each button does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class SourceScreenTest {
    private val clock = TestClock("2027-03-12T08:00")
    private val graph = testGraph(clock)
    private val sent = mutableListOf<Action>()
    private val went = mutableListOf<Route>()
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val day = 86_400_000L

    private fun source(
        trust: Int = 3, why: String = "A large newspaper with its own reporters.", kind: SourceKind = SourceKind.FEED,
        rule: SourceRule = SourceRule.NONE, picked: Boolean = false, checked: Long? = null, address: String = "thehindubusinessline.com",
        confirm: String? = null,
    ) = runBlocking {
        graph.store.quiet {
            put(Tables.source, Source(id = "s", kind = kind, title = "The Hindu Business Line", address = address, trust = trust, trustWhy = why,
                myRule = rule, picked = picked, lastCheckedAt = checked, confirmUrl = confirm, createdAt = 0))
        }
    }

    private fun finding(id: String, title: String, daysOld: Int = 1, confirms: Int = 1, state: FindingState = FindingState.NEW, from: String = "s") = runBlocking {
        graph.store.quiet {
            val url = "https://thehindubusinessline.com/$id"
            put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = title, what = "It happened.", url = url,
                confirms = confirms, state = state, foundAt = clock.now() - daysOld * day))
            put(Tables.findingSource, FindingSource(id = "fs-$id", findingId = id, position = 1, sourceId = from, url = url, canonicalUrl = url,
                title = title, site = "thehindubusinessline.com"))
        }
    }

    private fun twelve() {
        val titles = listOf("Gold imports rose in December", "RBI keeps buying gold", "Rupee steadies against the dollar", "Silver follows gold higher")
        repeat(12) { finding("f%02d".format(it), titles.getOrElse(it) { n -> "Older card $n" }, daysOld = 1 + it * 9, confirms = if (it < 9) 2 else 1) }
    }

    private fun model() = SourceModel(graph, "s") { sent += it; graph.runner.run(it) }

    private fun await(model: SourceModel, what: (SourceState) -> Boolean = { true }): SourceState =
        runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    private fun row() = runBlocking { graph.store.get(Tables.source, "s")!! }

    private fun stateOf(id: String) = runBlocking { graph.store.get(Tables.finding, id)!!.state }

    @Composable private fun Screen(model: SourceModel) {
        val state by model.state.collectAsState()
        SourceScreen(state, model::on) { went += it }
    }

    private fun says(vararg texts: String) = texts.forEach { compose.onNodeWithText(it).assertExists() }
    private fun not(vararg texts: String) = texts.forEach { compose.onNodeWithText(it).assertDoesNotExist() }

    private fun picture(name: String, dark: Boolean = false, textSize: Float = 1f) {
        source()
        twelve()
        val model = model()
        await(model)
        compose.shot(name, dark = dark, textSize = textSize) { Screen(model) }
        compose.checkRules()
    }

    @Test fun picturesFull() {
        picture("source-full")
        says("The Hindu Business Line", "Fairly trusted", "A large newspaper with its own reporters.",
            "What it brought: 12 cards, 9 confirmed elsewhere", "Trust it", "Block it", "Latest", "Gold imports rose in December")
        not("Stop", "Stop trusting it", "Unblock it", "Nothing from here yet.")
        compose.onNodeWithText("RBI keeps buying gold").performClick()
        assertEquals(listOf<Route>(Route.OneThing(Kind.FINDING, "f01")), went)
    }

    @Test fun picturesDark() = picture("source-full-dark", dark = true)

    @Test fun picturesLarge() = picture("source-full-200", textSize = 2f)

    @Test fun pictureBlocked() {
        source(rule = SourceRule.BLOCK, picked = true, checked = clock.now() - day / 24)
        finding("a", "Gold imports rose in December")
        val model = model()
        await(model)
        compose.shot("source-blocked") { Screen(model) }
        compose.checkRules()
        says("Blocked", "Unblock it", "Stop")
    }

    @Test fun emptySaysSo() {
        source(trust = 1, why = "Not judged yet")
        val model = model()
        assertNull(await(model).why)
        compose.shot("source-empty") { Screen(model) }
        compose.checkRules()
        says("Nothing from here yet.", "Not judged yet", "Trust it", "Block it")
        not("Latest")
    }

    @Test fun theLatestTwentyNewestFirstAndOnlyItsOwn() {
        source()
        repeat(21) { finding("f%02d".format(it), "Card $it", daysOld = it + 1) }
        finding("other", "Somebody else's", from = "elsewhere")
        val state = await(model())
        assertEquals(21, state.cards)
        assertEquals((0..19).map { "f%02d".format(it) }, state.latest.map { it.id })
        assertEquals("yesterday", state.latest.first().age)
    }

    @Test fun oneCardIsOneCard() {
        source()
        finding("a", "One")
        val model = model()
        await(model)
        compose.shot("source-one") { Screen(model) }
        says("What it brought: 1 card, 0 confirmed elsewhere")
    }

    @Test fun theWordForEachGrade() {
        val words = listOf(5 to "Trusted", 4 to "Trusted", 3 to "Fairly trusted", 2 to "Less trusted", 1 to "Not judged yet")
        words.forEach { (level, word) ->
            source(trust = level)
            assertEquals(word, await(model()).trust, "level $level")
        }
        source(kind = SourceKind.FORUM, why = "Discussion")
        val forum = await(model())
        assertEquals("Discussion", forum.trust)
        assertNull(forum.why)
    }

    @Test fun trustItThenStopTrustingIt() {
        source()
        val model = model()
        await(model)
        compose.shot("source-trust") { Screen(model) }
        compose.onNodeWithText("Trust it").performClick()
        await(model) { it.rule == SourceRule.TRUST && it.undo != null }
        says("Trusted", "You trust it", "Stop trusting it", "Block it", "Trusting The Hindu Business Line")
        not("Trust it", "Unblock it")
        compose.onNodeWithText("Stop trusting it").performClick()
        await(model) { it.rule == SourceRule.NONE && it.undo?.line == "The Hindu Business Line is judged as usual again" }
        says("Fairly trusted", "Trust it")
        assertEquals(listOf<Action>(Action.JudgeSource("s", SourceRule.TRUST), Action.JudgeSource("s", SourceRule.NONE)), sent)
    }

    @Test fun blockItSaysBlockedAndUndoBringsItAllBack() {
        source()
        finding("new", "Unread one")
        finding("read", "Read one", state = FindingState.USED)
        val model = model()
        await(model)
        compose.shot("source-before-block") { Screen(model) }
        compose.onNodeWithText("Block it").performClick()
        await(model) { it.rule == SourceRule.BLOCK && it.undo != null && it.latest.size == 1 }
        says("Blocked", "Unblock it", "Blocked The Hindu Business Line", "Undo", "Read one", "What it brought: 2 cards, 0 confirmed elsewhere")
        not("Block it", "Trust it", "Unread one")
        assertEquals(FindingState.DISMISSED, stateOf("new"))
        compose.onNodeWithText("Undo").performClick()
        await(model) { it.rule == SourceRule.NONE && it.latest.size == 2 }
        assertEquals(SourceRule.NONE, row().myRule)
        assertEquals(FindingState.NEW, stateOf("new"))
    }

    @Test fun stopOnlyForASourceIPicked() {
        source(picked = true, checked = clock.now() - day / 24)
        val model = model()
        await(model)
        compose.shot("source-picked") { Screen(model) }
        compose.checkRules()
        says("Stop", "Checked this morning")
        compose.onNodeWithText("Stop").performClick()
        await(model) { !it.canStop && it.undo != null }
        not("Stop")
        says("Stopped The Hindu Business Line")
        assertEquals(dev.oneapp.core.model.SourceState.STOPPED, row().state)
        assertEquals(listOf<Action>(Action.StopSource("s")), sent)
    }

    @Test fun aNewslettersAddressAndLinkAreNotInTheState() {
        source(kind = SourceKind.NEWSLETTER, address = "mail:list.example.org", confirm = "https://example.org/confirm/abc")
        val state = await(model()).toString()
        assertFalse("list.example.org" in state)
        assertFalse("confirm/abc" in state)
    }

    @Test fun aSourceThatIsGoneIsSaidToBeGone() {
        assertTrue(await(model()).gone)
    }
}
