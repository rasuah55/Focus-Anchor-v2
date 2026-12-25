package dev.oneapp.app.ui.digest

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.following.FollowingEvent
import dev.oneapp.app.ui.following.FollowingScreen
import dev.oneapp.app.ui.following.FollowingState
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.settings.Settings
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

/** Everything found, in reach, and my day as it is now. Today is Tuesday 5 January 2027, 12:00. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class DigestReachScreenTest {
    private val clock = TestClock("2027-01-05T12:00")
    private val graph = testGraph(clock)
    private val went = mutableListOf<Route>()
    @get:Rule val compose = createComposeRule()

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun finding(id: String, title: String, topic: String? = "gold") = Finding(
        id = id, kind = FindingKind.NEWS, title = title, what = "$title happened.", topicId = topic, url = "https://rbi.org.in/$id", foundAt = clock.now() - 3_600_000,
    )

    private fun put(vararg findings: Finding) = runBlocking { graph.store.quiet { findings.forEach { put(Tables.finding, it) } } }

    private fun write(block: suspend dev.oneapp.data.Store.Tx.() -> Unit) = runBlocking { graph.store.write(By.ME, Action.AddNote("x")) { did = "x"; block() } }

    private fun topic(id: String, title: String) = runBlocking {
        graph.store.write(By.ME, Action.AddNote("x")) {
            did = "Followed $title"
            put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, state = TopicState.ACTIVE, stateSince = 0, createdAt = 0, updatedAt = 0))
        }
    }

    private fun digest(day: String, vararg parts: DigestPart, id: String = day, kind: DigestKind = DigestKind.DAILY) = runBlocking {
        graph.store.quiet { put(Tables.digest, Digest(id = id, kind = kind, day = day, builtAt = clock.now() - 60_000, standing = "Nothing urgent.", parts = parts.toList())) }
    }

    private fun entry(id: String, line: String, group: List<String> = emptyList()) = DigestEntry(Kind.FINDING, id, Form.ONE_LINE, line, groupIds = group)
    private fun end() = DigestPart("end", "That's everything for today.", emptyList(), folded = false)

    /** Gold: one card and "Three more on gold". */
    /** Sections start folded unless I said otherwise. */
    private fun startsOpen(key: String) = runBlocking { graph.runner.run(Action.ChangeSetting(Settings.sectionsOpen.key, """["$key"]""")) }

    private fun gold() {
        startsOpen("gold")
        topic("gold", "gold")
        put(finding("a", "Gold held near a high"), finding("b", "Mints sell more coins"), finding("c", "A refinery opens"), finding("d", "Banks bought bars"))
        digest("2027-01-05", DigestPart("gold", "gold", listOf(entry("a", "Gold held near a high"), entry("b", "Three more on gold", listOf("c", "d"))), folded = false), end())
    }

    private fun await(model: DigestModel, what: (DigestState) -> Boolean): DigestState = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }
    private fun rows(s: DigestState, key: String) = s.sections.firstOrNull { it.key == key }?.rows.orEmpty()
    private fun lines(s: DigestState, key: String) = rows(s, key).filterIsInstance<DigestRow.Plain>().map { it.text }
    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    private fun draw(model: DigestModel, name: String, textSize: Float = 1f, dark: Boolean = false) =
        compose.shot(name, dark = dark, textSize = textSize) {
            val state by model.state.collectAsState()
            DigestScreen(state, model::on) { went += it }
        }

    // D1, passes when 3
    @Test fun threeMoreOnGoldOpensToExactlyThose() {
        gold()
        val model = DigestModel(graph, "2027-01-05")
        await(model) { s -> rows(s, "gold").any { it is DigestRow.Group } }
        model.on(DigestEvent.Unfold("b"))
        val group = rows(await(model) { s -> rows(s, "gold").any { it is DigestRow.Group && it.open } }, "gold").filterIsInstance<DigestRow.Group>().single()
        assertEquals(listOf("Mints sell more coins", "A refinery opens", "Banks bought bars"), group.members.map { it.text })
        assertEquals(3, group.members.count { it.to != null })
        assertEquals("All on gold", group.all?.text)
        assertEquals(Route.Findings("gold"), group.all?.to)
    }

    @Test fun theGroupOpenPictureAndItsTaps() {
        gold()
        val model = DigestModel(graph, "2027-01-05")
        await(model) { it.sections.isNotEmpty() }
        model.on(DigestEvent.Unfold("b"))
        await(model) { s -> rows(s, "gold").any { it is DigestRow.Group && it.open } }
        draw(model, "digest-group")
        compose.checkRules()
        scrollTo("Three more on gold")
        compose.onNodeWithText("All on gold").performClick()
        assertEquals(listOf<Route>(Route.Findings("gold")), went)
    }

    @Test fun theGroupOpenAtTwiceTheSize() {
        gold()
        val model = DigestModel(graph, "2027-01-05")
        await(model) { it.sections.isNotEmpty() }
        model.on(DigestEvent.Unfold("b"))
        await(model) { s -> rows(s, "gold").any { it is DigestRow.Group && it.open } }
        draw(model, "digest-group-200", textSize = 2f)
        compose.checkRules()
    }

    @Test fun moreLeadsToAllFindingsAndToWhatItThinksILike() {
        gold()
        val model = DigestModel(graph, "2027-01-05")
        await(model) { it.sections.isNotEmpty() }
        draw(model, "digest-reach")
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("All findings").performClick()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("What it thinks I like").performClick()
        assertEquals(listOf(Route.Findings(""), Route.Likes), went)
    }

    @Test fun howManyOnTopSaysWhenItCounts() {
        compose.shot("digest-change-top", textSize = 2f) { ChangeSheet(ChangeState(), {}) {} }
        compose.onNodeWithText("From tomorrow's digest.").assertExists()
    }

    @Test fun followingEndsWithAllFindings() {
        val events = mutableListOf<FollowingEvent>()
        compose.shot("following-findings", dark = true) { FollowingScreen(FollowingState(loading = false)) { events += it } }
        compose.checkRules()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("All findings"))
        compose.onNodeWithText("All findings").performClick()
        assertEquals(listOf<FollowingEvent>(FollowingEvent.Findings), events)
    }

    // D1, passes when 1
    @Test fun withNoOpportunityTheTopicFilterListsTheTopicsThatHaveFindings() {
        topic("tea", "Tea")
        topic("gold", "Gold")
        topic("empty", "Empty")
        put(finding("a", "Tea rose", "tea"), finding("b", "Gold rose"), finding("c", "Gold fell"))
        val model = FindingsModel(graph)
        val state = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && it.cards.size == 3 } } }
        assertEquals(listOf("Gold", "Tea"), state.places.topics.map { it.name })
    }

    private fun older() {
        topic("gold", "Gold")
        topic("tea", "Tea")
        put(finding("a", "Gold rose to a record"), finding("b", "Tea got dearer", "tea"))
        digest("2027-01-04", DigestPart("gold", "Gold", listOf(entry("a", "Gold"), entry("b", "Tea"))))
        digest("2027-01-03", DigestPart("topics", "The rest", emptyList()), id = "back-2027-01-03", kind = DigestKind.CATCH_UP)
    }

    @Test fun catchUpsAreInOlderDigestsAndAFilterListsWhatMatches() {
        older()
        val model = DigestsModel(graph)
        fun await(what: (DigestsState) -> Boolean) = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }
        val all = await { it.months.isNotEmpty() }.months.flatMap { it.days }
        assertEquals(listOf("Monday, 4 January · 2 things", "Catch-up · 3 January"), all.map { it.line })
        assertEquals(listOf("2027-01-04", "back-2027-01-03"), all.map { it.id })
        model.on(DigestsEvent.SetFilter(Filter(topicId = "gold")))
        val found = await { it.filter.any && it.months.isNotEmpty() }.months.flatMap { it.days }
        assertEquals(listOf(listOf("Gold rose to a record")), found.map { day -> day.found.map { it.title } })
        compose.shot("digests-filtered") {
            val state by model.state.collectAsState()
            DigestsScreen(state, model::on) { went += it }
        }
        compose.checkRules()
        compose.onNodeWithText("Gold rose to a record").performClick()
        assertEquals(listOf<Route>(Route.OneThing(Kind.FINDING, "a")), went)
    }

    @Test fun anOlderCatchUpHasItsPage() {
        compose.shot("catchup-older", textSize = 2f) {
            CatchUpPage("Catch-up · 3 January", CatchUpState("back-2027-01-03", end = "That's all.", closing = listOf(CatchUpThing(Kind.FINDING, "a", "Gold rose", null))), {}) { went += it }
        }
        compose.checkRules()
        compose.onNodeWithText("Catch-up · 3 January").assertExists()
    }

    private fun reminder(label: String) = write {
        put(Tables.timer, Timer(id = "r1", kind = TimerKind.REMINDER, label = label, state = TimerState.WAITING, fireAt = clock.now() + 5 * 3_600_000L, createdAt = clock.now()))
    }

    private fun task(id: String, text: String) = write {
        put(Tables.task, Task(id = id, text = text, dueOn = "2027-01-05", createdAt = 0, updatedAt = 0))
    }

    // D2, passes when 1: the morning's digest had no "Your day" at all.
    @Test fun aReminderSetAtNoonIsOnTheMorningsDigestAndATickedTaskLeaves() {
        task("t1", "Pay the rent")
        digest("2027-01-05", end())
        val model = DigestModel(graph, "2027-01-05")
        await(model) { "Due today: Pay the rent" in lines(it, "today") }
        reminder("Call the printer")
        await(model) { "Reminder 17:00: Call the printer" in lines(it, "today") }
        model.on(DigestEvent.Done("t1"))
        await(model) { lines(it, "today") == listOf("Reminder 17:00: Call the printer") }
    }

    @Test fun anOlderDayKeepsWhatItShowed() {
        task("t1", "Pay the rent")
        digest("2027-01-04", DigestPart("today", "Your day", listOf(DigestEntry(Kind.TASK, "old", Form.ONE_LINE, "Due today: Old thing")), folded = false), end())
        assertEquals(listOf("Due today: Old thing"), lines(await(DigestModel(graph, "2027-01-04")) { it.sections.isNotEmpty() }, "today"))
    }

    @Test fun myDayShowsFiveLinesAndThenTheRest() {
        (1..8).forEach { task("t$it", "Task $it") }
        digest("2027-01-05", end())
        val model = DigestModel(graph, "2027-01-05")
        val state = await(model) { rows(it, "today").size == 6 }
        assertEquals("3 more", (rows(state, "today").last() as DigestRow.More).text)
        model.on(DigestEvent.Unfold("today-more"))
        await(model) { lines(it, "today").size == 8 }
    }

    private fun ideas() {
        startsOpen("posts")
        write {
            put(Tables.postPlace, PostPlace(id = "x", name = "X", format = "thread", shape = ""))
            (1..7).forEach {
                put(Tables.postIdea, PostIdea(id = "idea$it", point = "Point $it", whyNow = "Now", fits = listOf(PostFit("x", "", "")), urgency = Urgency.SOON,
                    subject = "s", createdAt = clock.now()))
            }
        }
        digest("2027-01-05", DigestPart("posts", "Ideas for posts", (1..7).map { DigestEntry(Kind.POST_IDEA, "idea$it", Form.FULL, "Point $it") }, folded = false), end())
    }

    // D2, passes when 3
    @Test fun sevenIdeasShowThreeAndFourMore() {
        ideas()
        val model = DigestModel(graph, "2027-01-05")
        val state = await(model) { rows(it, "posts").size == 4 }
        assertEquals(listOf("Point 1", "Point 2", "Point 3"), lines(state, "posts"))
        assertEquals("X · thread · Soon", (rows(state, "posts").first() as DigestRow.Plain).under)
        assertEquals("4 more ideas", (rows(state, "posts").last() as DigestRow.More).text)
        draw(model, "digest-ideas")
        compose.checkRules()
        write { put(Tables.postIdea, get(Tables.postIdea, "idea1")!!.copy(state = PostIdeaState.TURNED_DOWN)) }
        val after = await(model) { "Point 1" !in lines(it, "posts") }
        assertEquals("3 more ideas", (rows(after, "posts").last() as DigestRow.More).text)
    }

    @Test fun theIdeasAtTwiceTheSize() {
        ideas()
        val model = DigestModel(graph, "2027-01-05")
        await(model) { rows(it, "posts").size == 4 }
        draw(model, "digest-ideas-200", textSize = 2f)
        compose.checkRules()
    }
}
