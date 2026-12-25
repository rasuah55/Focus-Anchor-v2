package dev.oneapp.app.ui.source

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.following.AddManyModel
import dev.oneapp.app.ui.following.AddManyScreen
import dev.oneapp.app.ui.following.AddSourceEvent
import dev.oneapp.app.ui.following.AddSourceSheet
import dev.oneapp.app.ui.following.AddSourceState
import dev.oneapp.app.ui.following.FollowingScreen
import dev.oneapp.app.ui.following.FollowingState
import dev.oneapp.app.ui.following.FollowingEvent
import dev.oneapp.app.ui.following.ManyEvent
import dev.oneapp.app.ui.following.ManyLine
import dev.oneapp.app.ui.following.ManyState
import dev.oneapp.app.ui.following.ReadyChip
import dev.oneapp.app.ui.following.addSourceState
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.Found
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RO-S1 and RO-S2 on screen: a site from a card, a source under topics, the quiet ones, an issue list, many at once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class SourcesRoundTest {
    private val clock = TestClock("2026-12-22T09:00")
    private val graph = testGraph(clock)
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun put(source: Source) = runBlocking { graph.store.quiet { put(Tables.source, source) } }
    private fun get(id: String) = runBlocking { graph.store.get(Tables.source, id) }

    private fun topic(id: String, title: String) = runBlocking {
        graph.store.write(By.APP, Action.CheckNow()) {
            did = "Made $title"
            put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, state = TopicState.ACTIVE, stateSince = now, createdAt = now, updatedAt = now))
        }
    }

    private fun finding(id: String, site: String, sourceId: String? = null, daysOld: Int = 1, state: FindingState = FindingState.NEW, relevance: Double = 0.0) = runBlocking {
        graph.store.quiet {
            val url = "https://$site/$id"
            put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Card $id", what = "It happened.", url = url, state = state,
                relevance = relevance, foundAt = clock.now() - daysOld * DAY_MS))
            put(Tables.findingSource, FindingSource(id = "fs-$id", findingId = id, position = 0, sourceId = sourceId, url = url, canonicalUrl = url, title = id, site = site))
        }
    }

    private fun await(model: SourceModel, what: (SourceState) -> Boolean = { true }): SourceState =
        runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    @Test fun aSiteFromASearchGetsItsRowAndCanBeBlocked() {
        finding("a", "bad.example")
        val id = Ids.from("site|bad.example")
        val model = SourceModel(graph, id, site = "bad.example")
        assertEquals("bad.example", await(model).title)
        assertEquals(SourceKind.SITE, get(id)!!.kind)
        assertEquals(1, await(model).cards)
        assertNull(await(model).topics)
        model.on(SourceEvent.Judge(SourceRule.BLOCK))
        await(model) { it.rule == SourceRule.BLOCK && it.latest.isEmpty() }
    }

    @Test fun aSiteIAlreadyFollowOpensThatSource() {
        put(Source(id = "blog", kind = SourceKind.FEED, title = "A blog", address = "https://good.example/feed", home = "https://good.example", picked = true, createdAt = 0))
        val model = SourceModel(graph, Ids.from("site|good.example"), site = "good.example")
        assertEquals("A blog", await(model).title)
        assertNull(get(Ids.from("site|good.example")))
    }

    @Test fun topicsNotForThisTopicAndAllFromHere() {
        topic("kotlin", "Kotlin")
        topic("ai", "AI")
        put(Source(id = "s", kind = SourceKind.YOUTUBE, title = "Fireship", address = "https://youtube.com/x", picked = true, createdAt = 0))
        runBlocking { graph.runner.run(Action.SourceInTopic("s", "kotlin", true)) }
        finding("old", "youtube.com", "s", daysOld = 2, state = FindingState.USED)
        repeat(52) { finding("f%02d".format(it), "youtube.com", "s", daysOld = 3 + it) }
        finding("fit", "youtube.com", "s", daysOld = 40, relevance = 0.9)
        val model = SourceModel(graph, "s", topicId = "kotlin")
        val state = await(model)
        assertEquals("fit", state.latest.first().id)
        assertEquals(listOf("Kotlin"), state.topics!!.map { it.title })
        assertEquals(listOf("AI"), state.addable.map { it.title })
        assertTrue(state.notFor)
        compose.shot("source-topics") { val s by model.state.collectAsState(); SourceScreen(s, model::on) {} }
        compose.checkRules()
        compose.onNodeWithText("Not for this topic").performClick()
        await(model) { !it.notFor && it.topics!!.isEmpty() }
        assertTrue(get("s")!!.picked)
        model.on(SourceEvent.AllFromHere)
        val all = await(model) { it.allOpen && it.all.isNotEmpty() }
        assertEquals(50, all.all.size)
        assertTrue(all.more)
        assertEquals("old", all.all.first().id)
        model.on(SourceEvent.More)
        assertEquals(54, await(model) { it.all.size > 50 }.all.size)
    }

    @Test fun aNewslettersIssuesNewestFirstAlsoOneThatBroughtNothing() {
        put(Source(id = "n", kind = SourceKind.NEWSLETTER, title = "Weekly", address = "w@example.com", picked = true, createdAt = 0))
        runBlocking {
            graph.store.quiet {
                for ((n, days) in listOf(1 to 9, 2 to 2)) put(Tables.page, Page(id = "p$n", url = "mail:$n", canonicalUrl = "mail:$n",
                    title = "Issue $n", site = "Weekly", publishedAt = clock.now() - days * DAY_MS))
            }
        }
        val went = mutableListOf<Route>()
        val model = SourceModel(graph, "n")
        val state = await(model)
        assertEquals(listOf("Issue 2", "Issue 1"), state.issues.map { it.title })
        assertTrue(!state.canStop)
        compose.shot("source-issues") { val s by model.state.collectAsState(); SourceScreen(s, model::on) { went += it } }
        compose.checkRules()
        compose.onNodeWithText("Issue 2").performClick()
        assertEquals(listOf<Route>(Route.OneThing(Kind.PAGE, "p2")), went)
    }

    @Test fun theQuietOnesByNameAndAfterStopNoneIsLeft() {
        put(Source(id = "q", kind = SourceKind.FEED, title = "Dead blog", address = "https://dead.example/feed", picked = true, state = dev.oneapp.core.model.SourceState.BROKEN,
            lastOkAt = clock.now() - 8 * DAY_MS, createdAt = 0))
        val model = QuietSourcesModel(graph)
        val state = runBlocking { withTimeout(30_000) { model.state.first { !it.loading } } }
        assertEquals(listOf(QuietLine("q", "Dead blog", "No answer since 14 December.")), state.lines)
        runBlocking { withTimeout(30_000) { while (graph.status.get("sources:left") == null) kotlinx.coroutines.delay(10) } }
        compose.shot("sources-quiet") { val s by model.state.collectAsState(); QuietSourcesScreen(s, model::on) {} }
        compose.checkRules()
        compose.onNodeWithText("Stop").performClick()
        runBlocking { withTimeout(30_000) { model.state.first { it.lines.isEmpty() && it.undo != null } } }
        assertEquals(0, runBlocking { graph.db.appQueries().brokenSources() })
    }

    @Test fun largeQuiet() {
        val state = QuietState(false, listOf(QuietLine("q", "Dead blog", "No answer since 14 December.")))
        compose.shot("sources-quiet-200", textSize = 2f) { QuietSourcesScreen(state, {}) {} }
        compose.checkRules()
    }

    @Test fun largeSource() {
        val state = SourceState(loading = false, title = "Fireship", quiet = "No answer since 14 December.", trust = "Fairly trusted", canStop = true, notFor = true,
            topics = listOf(Named("k", "Kotlin")), addable = listOf(Named("a", "AI")), cards = 1, latest = listOf(BroughtCard("c", "A card", "yesterday")))
        compose.shot("source-topics-200", textSize = 2f) { SourceScreen(state, {}) {} }
        compose.checkRules()
    }

    @Test fun largeFound() {
        val state = ManyState.Found(listOf(ManyLine("Fireship", "https://youtube.com/feeds/videos.xml?channel_id=UC"), ManyLine("A blog", null, chosen = false)),
            listOf("ftp://c.example"), already = 5, badOpen = true)
        compose.shot("many-found-200", textSize = 2f) { AddManyScreen(state, {}) {} }
        compose.checkRules()
    }

    @Test fun addManyBeforeAnythingIsTyped() {
        compose.shot("many-start") { AddManyScreen(ManyState.Start(), {}) {} }
        compose.checkRules()
    }

    @Test fun manyFromAPasteWithOneLetGo() {
        val model = AddManyModel(graph)
        model.on(ManyEvent.Typed("https://a.example/feed\nhttps://b.example/feed\nftp://c.example"))
        model.on(ManyEvent.Look)
        runBlocking { withTimeout(30_000) { model.state.first { it is ManyState.Found } } }
        compose.shot("many-found") { val s by model.state.collectAsState(); AddManyScreen(s, model::on) {} }
        compose.checkRules()
        compose.onNodeWithText("2 found").assertExists()
        compose.onNodeWithText("1 I couldn't read").assertExists()
        compose.onNodeWithText("Follow all 2").assertExists()
        model.on(ManyEvent.Choose(1))
        compose.onNodeWithText("Follow 1").assertExists()
    }

    @Test fun theSheetLooksAndOffersManyAndASpotifyShowAsATopic() {
        val sent = mutableListOf<AddSourceEvent>()
        compose.shot("add-source-looking") { AddSourceSheet(AddSourceState(field = "fireship.io", looking = true)) { sent += it } }
        compose.onNodeWithText("Looking…").assertExists()
        compose.onNodeWithText("Look").performClick()
        compose.onNodeWithText("Add many").performClick()
        assertEquals(listOf(AddSourceEvent.Look, AddSourceEvent.Many), sent)
        val show = addSourceState("https://open.spotify.com/show/abc", Found(emptyList(), "It may be only on Spotify.", "Deep Talks"), clock)
        assertEquals("what people say about the podcast Deep Talks", show.asTopic!!.sentence)
        assertEquals("Follow it as a topic", show.asTopic!!.label)
    }

    @Test fun readyPlansStayFoldedOnceSomethingIsFollowed() {
        val events = mutableListOf<FollowingEvent>()
        val state = FollowingState(loading = false, following = true, readyLeft = listOf(ReadyChip("Gold", "gold"), ReadyChip("Rust", "rust")))
        var shown by mutableStateOf(state)
        compose.shot("following-ready-folded") { FollowingScreen(shown) { events += it } }
        compose.checkRules()
        compose.onNodeWithText("Gold").assertDoesNotExist()
        compose.onNodeWithText("Ready to follow · 2").performClick()
        assertEquals(listOf<FollowingEvent>(FollowingEvent.Fold("Ready to follow")), events)
        shown = state.copy(open = setOf("Ready to follow"))
        compose.onNodeWithText("Gold").assertExists()
    }
}
