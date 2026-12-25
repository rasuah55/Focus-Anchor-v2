package dev.oneapp.app.ui.digest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Sort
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

/** F1.1's two checks, the sorts, the sections a "See all" leads to, one finding on its own, and the pictures. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class FindingsTest {
    private val clock = TestClock("2027-01-05T08:00")
    private val graph = testGraph(clock)
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun finding(id: String, title: String, topic: String? = "gold", relevance: Double = 0.5, importance: Double = 0.5, hoursAgo: Int = 5, openedAt: Long? = null) =
        Finding(id = id, kind = FindingKind.NEWS, title = title, what = "$title happened.", topicId = topic, url = "https://rbi.org.in/$id",
            foundAt = clock.now() - hoursAgo * 3_600_000L, whyMe = "Fits What moves gold.", relevance = relevance, importance = importance, openedAt = openedAt)

    private fun topic(id: String, title: String, parent: String? = null, kind: TopicKind = TopicKind.INTEREST) = Topic(
        id = id, kind = kind, title = title, sentence = title, parentId = parent, state = TopicState.ACTIVE, stateSince = 0, createdAt = 0, updatedAt = 0,
    )

    private fun put(vararg findings: Finding) = runBlocking { graph.store.quiet { findings.forEach { put(Tables.finding, it) } } }
    private fun topics(vararg t: Topic) = runBlocking { graph.store.write(By.ME, Action.AddNote("x")) { did = "x"; t.forEach { put(Tables.topic, it) } } }

    private fun await(model: FindingsModel, what: (FindingsState) -> Boolean): FindingsState =
        runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    private fun ids(s: FindingsState) = s.cards.map { it.id }

    private fun three() {
        topics(topic("gold", "Gold"), topic("japan", "Japanese policy"))
        put(
            finding("fits", "India’s central bank bought more gold", relevance = 0.9, importance = 0.1, hoursAgo = 72),
            finding("matters", "Bank of Japan raised its rate", topic = "japan", relevance = 0.1, importance = 0.9, hoursAgo = 48, openedAt = 1),
            finding("new", "Gold held near a two-week high", relevance = 0.1, importance = 0.1, hoursAgo = 1),
        )
    }

    @Composable private fun Screen(model: FindingsModel) {
        val state by model.state.collectAsState()
        FindingsScreen(state, model::on) {}
    }

    @Test fun oneTopicAndNotOpenedShowsOnlyItsUnopened() {
        three()
        put(finding("read", "Gold read already", openedAt = 1))
        val model = FindingsModel(graph)
        model.on(FindingsEvent.SetFilter(Filter(topicId = "gold", opened = false)))
        assertEquals(setOf("fits", "new"), ids(await(model) { it.filter.any }).toSet())
    }

    @Test fun aSourceFilterUsedOnFourDaysShowsItsChip() {
        three()
        runBlocking {
            graph.status.ok("filter:source", "2027-01-01,2027-01-02,2027-01-03,2027-01-04")
            graph.status.ok("filter:topic", "2027-01-03,2027-01-04")
            graph.status.ok("filter:date", "2027-01-04")
        }
        val model = FindingsModel(graph)
        await(model) { it.cards.size == 3 }
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { Screen(model) } }
        compose.onNodeWithText("Source").assertExists()
        compose.onNodeWithText("Opened").assertDoesNotExist()
    }

    @Test fun eachSortLeadsWithItsBestAndBestFirstIsTheBlend() {
        three()
        val model = FindingsModel(graph)
        fun leads(sort: Sort): String {
            model.on(FindingsEvent.SetSort(sort))
            return ids(await(model) { it.sort == sort && it.cards.size == 3 }).first()
        }
        assertEquals("fits", leads(Sort.FITS))
        assertEquals("matters", leads(Sort.MATTERS))
        assertEquals("new", leads(Sort.NEWEST))
        assertEquals("matters", leads(Sort.BEST))      // important things come first
    }

    @Test fun anAreaHoldsItsTopicsAndTheRestIsWhatHasNoTopic() {
        topics(topic("money", "Money", kind = TopicKind.AREA), topic("gold", "Gold", parent = "money"), topic("ai", "AI"))
        put(finding("g", "Gold story"), finding("a", "AI story", topic = "ai"), finding("o", "Loose story", topic = null))
        val area = FindingsModel(graph, "money")
        assertEquals(listOf("g"), ids(await(area) { it.cards.isNotEmpty() }))
        assertEquals("Money", area.state.value.title)
        assertEquals(listOf("o"), ids(await(FindingsModel(graph, section = "other")) { it.cards.isNotEmpty() }))
    }

    @Test fun oneOnItsOwnIsOpenAndAGoneOneSaysSo() {
        three()
        await(FindingsModel(graph, one = "new")) { it.cards.singleOrNull()?.open == true }
        val gone = FindingsModel(graph, one = "nothing")
        await(gone) { true }
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { val s by gone.state.collectAsState(); FindingOneScreen(s, gone::on) {} } }
        compose.onNodeWithText("The full version isn't there any more.").assertExists()
    }

    @Test fun linkToAProjectAsksWhichOneAndLinksIt() {
        three()
        runBlocking { graph.store.write(By.ME, Action.AddNote("x")) { did = "x"; put(Tables.project,
            Project(id = "p", title = "Photo book", stateSince = now, lastWorkAt = now, createdAt = now, updatedAt = now)) } }
        val model = FindingsModel(graph, one = "new")
        await(model) { it.cards.singleOrNull()?.open == true }
        compose.setContent { dev.oneapp.app.ui.theme.OneTheme { val s by model.state.collectAsState(); FindingOneScreen(s, model::on) {} } }
        compose.onNodeWithText("More").performScrollTo().performClick()
        compose.onNodeWithText("Link to a project").performScrollTo().performClick()
        compose.onNodeWithText("Photo book").performClick()
        compose.onNodeWithText("Link it").performClick()
        await(model) { it.cards.single().view.projects.isEmpty() }
    }

    @Test fun picturesFull() {
        three()
        val model = FindingsModel(graph)
        await(model) { it.cards.size == 3 }
        compose.shot("findings-full") { Screen(model) }
        compose.checkRules()
        compose.onNodeWithText("Best first").performClick()
        compose.onNodeWithText("Like what I use").assertExists()
    }

    @Test fun picturesDarkAndLarge() {
        three()
        val model = FindingsModel(graph)
        await(model) { it.cards.size == 3 }
        compose.shot("findings-full-200", dark = true, textSize = 2f) { Screen(model) }
        compose.checkRules()
    }

    @Test fun picturesEmpty() {
        val model = FindingsModel(graph)
        model.on(FindingsEvent.SetFilter(Filter(opened = false)))
        await(model) { it.filter.any }
        compose.shot("findings-empty") { Screen(model) }
        compose.checkRules()
        compose.onNodeWithText("Nothing matches these filters.").assertExists()
    }
}
