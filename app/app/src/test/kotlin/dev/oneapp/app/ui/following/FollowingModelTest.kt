package dev.oneapp.app.ui.following

import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Following's model on a real graph and database in memory: what each list holds, and what each answer does. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FollowingModelTest {
    private val clock = TestClock()
    private val graph = testGraph(clock)
    private val model by lazy { FollowingModel(graph) }

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun waitFor(what: (FollowingState) -> Boolean): FollowingState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }

    private fun topic(id: String, title: String, state: TopicState = TopicState.ACTIVE, kind: TopicKind = TopicKind.INTEREST, parentId: String? = null,
        preset: String? = null, checkedAt: Long? = null, binned: Boolean = false) =
        Topic(id = id, kind = kind, title = title, sentence = title, state = state, parentId = parentId, preset = preset, lastCheckedAt = checkedAt,
            stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now(), deletedAt = if (binned) clock.now() else null)

    private suspend fun put(vararg rows: Topic) = graph.store.quiet { rows.forEach { put(Tables.topic, it) } }

    private suspend fun ask(id: String, kind: AskKind, action: Action, topicId: String) = graph.store.quiet {
        put(Tables.ask, Ask(id = id, kind = kind, title = "Follow solar pumps?", why = "It comes up in 6 things you read or wrote.",
            action = RowJson.encodeToString(Action.serializer(), action), aboutKind = Kind.TOPIC, aboutId = topicId, createdAt = clock.now(),
            fadesAt = clock.now() + 30L * DAY))
    }

    private companion object { const val DAY = 86_400_000L }

    @Test fun listsEachTopicWhereItBelongs() {
        val lastNight = clock.now() - 90 * 60_000L
        runBlocking {
            put(
                topic("fin", "Finance", kind = TopicKind.AREA, state = TopicState.PLANNED),
                topic("gold", "What moves gold", parentId = "fin", checkedAt = lastNight),
                topic("japan", "Japanese policy", parentId = "fin"),
                topic("ai", "Making AI models efficient"),
                topic("oldgold", "Old gold plan", state = TopicState.PAUSED, parentId = "fin"),
                topic("gone", "Gone topic", state = TopicState.ENDED),
                topic("stopped", "Stopped topic", state = TopicState.STOPPED),
                topic("balcony", "Balcony garden", state = TopicState.PLANNED),
                topic("solar", "Solar pumps", state = TopicState.PLANNED, preset = "import:Solar pumps"),
                topic("oldarea", "Old area", kind = TopicKind.AREA, binned = true),
                topic("orphan", "Orphan topic", parentId = "oldarea"),
            )
        }
        val s = waitFor { it.loose.isNotEmpty() || it.areas.isNotEmpty() }
        assertTrue(s.following)
        assertEquals(listOf(TopicGroup("Finance", listOf(TopicItem("japan", "Japanese policy", "Not checked yet"),
            TopicItem("gold", "What moves gold", "Checked this morning")))), s.areas)
        assertEquals(listOf("Making AI models efficient", "Orphan topic"), s.loose.map { it.title })
        assertEquals(listOf("Old gold plan"), s.paused.map { it.title })
        assertEquals(listOf("Gone topic", "Stopped topic"), s.ended.map { it.title })
        assertEquals(listOf("Balcony garden"), s.notStarted.map { it.title })
        assertEquals(listOf("Solar pumps"), s.radar.map { it.title })
        assertEquals(listOf(s.radar.single()), s.radarShown)
        assertEquals(0, s.radarMore)
    }

    @Test fun anEmptyFollowingStillShowsTheSuggestions() {
        runBlocking { put(*(1..3).map { topic("r$it", "Radar $it", state = TopicState.PLANNED, preset = "import:Radar $it") }.toTypedArray()) }
        val s = waitFor { it.radar.isNotEmpty() }
        assertEquals(false, s.following)
        assertEquals(3, s.radarShown.size)
    }

    @Test fun eightSuggestionsAtFirstThenAllOnAMoreTap() {
        runBlocking { put(*(1..19).map { topic("r$it", "Radar $it", state = TopicState.PLANNED, preset = "import:Radar $it") }.toTypedArray()) }
        val first = waitFor { it.radar.size == 19 }
        assertEquals(8, first.radarShown.size)
        assertEquals(11, first.radarMore)
        model.on(FollowingEvent.MoreRadar)
        val all = waitFor { it.radarShown.size == 19 }
        assertEquals(0, all.radarMore)
    }

    @Test fun aStartQuestionShowsItsTwoButtonsAndYesStartsTheTopic() {
        runBlocking {
            put(topic("solar", "Solar pumps", state = TopicState.PLANNED))
            ask("q1", AskKind.START_TOPIC, Action.StartTopic("solar"), "solar")
        }
        val s = waitFor { it.question != null }
        assertEquals(FollowQuestion("q1", "Follow solar pumps?", "It comes up in 6 things you read or wrote.", "Follow this", "Not now"), s.question)
        model.on(FollowingEvent.Answer("q1", true))
        val after = waitFor { it.question == null && it.loose.any { t -> t.id == "solar" } }
        assertEquals(listOf("Solar pumps"), after.loose.map { it.title })
    }

    @Test fun notNowLeavesTheTopicAsItWas() {
        runBlocking {
            put(topic("solar", "Solar pumps", state = TopicState.PLANNED))
            ask("q1", AskKind.START_TOPIC, Action.StartTopic("solar"), "solar")
        }
        waitFor { it.question != null }
        model.on(FollowingEvent.Answer("q1", false))
        val after = waitFor { it.question == null }
        assertEquals(listOf("Solar pumps"), after.notStarted.map { it.title })
        assertEquals(emptyList(), after.loose)
    }

    @Test fun aKeepQuestionToResumeSaysKeepFollowingOrLetItEnd() {
        runBlocking {
            put(topic("gold", "What moves gold", state = TopicState.PAUSED))
            ask("keep", AskKind.KEEP_TOPIC, Action.ResumeTopic("gold"), "gold")
        }
        val q = waitFor { it.question != null }.question!!
        assertEquals("Keep following" to "Let it end", q.yes to q.no)
    }

    @Test fun aKeepQuestionToPauseSaysPauseItOrKeepIt() {
        runBlocking {
            put(topic("gold", "What moves gold"))
            ask("pause", AskKind.KEEP_TOPIC, Action.PauseTopic("gold"), "gold")
        }
        val q = waitFor { it.question != null }.question!!
        assertEquals("Pause it" to "Keep it", q.yes to q.no)
    }

    @Test fun followAllStartsEverySuggestionOnce() {
        runBlocking { put(*(1..3).map { topic("r$it", "Radar $it", state = TopicState.PLANNED, preset = "import:Radar $it") }.toTypedArray()) }
        waitFor { it.radar.size == 3 }
        model.on(FollowingEvent.FollowAll)
        val s = waitFor { it.radar.isEmpty() && it.loose.size == 3 }
        assertEquals(listOf("Radar 1", "Radar 2", "Radar 3"), s.loose.map { it.title })
        assertEquals(null, s.problem)
    }

    @Test fun aHundredTopicsAnswerWithinASecond() {
        runBlocking { graph.store.quiet { (1..100).forEach { put(Tables.topic, topic("t$it", "Topic $it", parentId = null, checkedAt = clock.now() - it * 60_000L)) } } }
        val started = System.nanoTime()
        val s = waitFor { it.loose.size == 100 }
        val seconds = (System.nanoTime() - started) / 1e9
        assertEquals(100, s.loose.size)
        assertTrue(seconds < 1.0, "took $seconds s")
    }
}
