package dev.oneapp.data

import dev.oneapp.core.FakeNet
import dev.oneapp.core.action.Action
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.Item
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LongReaderTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val net = FakeNet()
    private val rests = RestStore(StatusBook(store.db, clock))
    private val http = Http(net.client(), Pacer(rests, clock) { })
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    /** No AI key: AI is never asked, so the rules' version is what these tests read. */
    private val keys = object : Keys { override fun get(name: KeyName): String? = null }
    private val ai by lazy { AiDesk(http, keys, money, settings, store, folder.root, { true }) }
    private val reader by lazy { LongReader(store, http, ai, money, rests) }

    private val video = "dQw4w9WgXcQ"
    private val talk = "Gold rose sharply on Monday. Banks bought the dip. Analysts expect more gold buying this year."

    @After fun close() = store.db.close()

    private suspend fun finding(
        id: String = "f1", url: String = "https://www.youtube.com/watch?v=$video", relevance: Double, importance: Double,
        seconds: Int? = null, topicId: String? = null,
    ) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.VIDEO, title = "Gold price falls", what = "Gold fell 2% on Monday.", url = url,
            foundAt = clock.now(), relevance = relevance, importance = importance, seconds = seconds, topicId = topicId))
    }

    private suspend fun row(id: String = "f1") = store.get(Tables.finding, id)!!

    /** A watch page with a length of 1080 seconds and a key, and a player answer with one manual English track. */
    private fun laidReady(status: String = "OK") {
        net.on("youtube.com/watch", """<script>var ytInitialPlayerResponse = {"videoDetails":{"lengthSeconds":"1080"},"playabilityStatus":{"status":"OK"}};</script>{"INNERTUBE_API_KEY":"key-1"}""")
        net.on(
            "youtubei/v1/player",
            """{"playabilityStatus":{"status":"$status"},"captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[
            {"baseUrl":"https://www.youtube.com/api/timedtext/manual?v=$video","languageCode":"en"}]}}}""",
        )
        net.on("timedtext/manual", """<transcript><text start="0" dur="3">$talk</text></transcript>""")
    }

    private fun asked(part: String) = net.asked.any { part in it.url.toString() }

    @Test fun leavingTheCardWhileItIsReadForMeKeepsWhatWasPaidFor(): Unit = runBlocking {
        laidReady()
        finding(relevance = 0.5, importance = 0.3)
        net.on("endpoints/zdr", """{"data":[{"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"p","tag":"p/fp8","status":0,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}""")
        val answer = """{"what":"Gold rose.","points":[{"text":"Banks bought.","source":1,"quote":"Banks bought the dip."}],"worthMyTime":""}"""
        net.on("chat/completions", """{"choices":[{"message":{"content":${kotlinx.serialization.json.JsonPrimitive(answer)}}}],"usage":{"cost":0.001}}""")
        val onItsWay = CompletableDeferred<Unit>()
        var sent = 0
        val slow = net.client().newBuilder().addInterceptor { chain ->
            if ("chat/completions" in chain.request().url.toString()) {
                sent++
                onItsWay.complete(Unit)
                repeat(100) { if (!chain.call().isCanceled()) Thread.sleep(10) }
                if (chain.call().isCanceled()) throw IOException("stopped")
            }
            chain.proceed(chain.request())
        }.apply { interceptors().reverse() }.build()
        val own = Http(slow, Pacer(rests, clock) { })
        val key = object : Keys { override fun get(name: KeyName) = "sk-test".takeIf { name == KeyName.OPENROUTER } }
        val reader = LongReader(store, own, AiDesk(own, key, money, settings, store, folder.root, { true }), money, rests)

        val screen = launch(Dispatchers.Default) { reader.read("f1", asked = true) }
        onItsWay.await()
        screen.cancelAndJoin()
        reader.read("f1", asked = true)

        assertEquals(1, sent)
        assertTrue(row().body.contains("Banks bought the dip."), row().body)
    }

    // I7.2, 1: the transcript is read only at 0.9 or more, or when asked

    @Test fun relevanceAndImportanceOfHalfAndAThirdFetchesNoTranscript(): Unit = runBlocking {
        laidReady()
        finding(relevance = 0.5, importance = 0.3)
        reader.read("f1", asked = false)
        assertTrue(asked("youtube.com/watch"))
        assertFalse(asked("youtubei/v1/player"))
        assertFalse(asked("timedtext"))
        assertEquals("", row().body)
    }

    @Test fun relevanceAndImportanceOfSixTenthsAndAFourTenthsFetchesTheTranscript(): Unit = runBlocking {
        laidReady()
        finding(relevance = 0.6, importance = 0.4)
        reader.read("f1", asked = false)
        assertTrue(asked("timedtext/manual"))
        assertTrue(row().body.contains("Gold rose sharply on Monday."))
    }

    @Test fun exactlyNinetyHundredthsFetchesTheTranscriptAndJustBelowDoesNot(): Unit = runBlocking {
        laidReady()
        finding(id = "f1", relevance = 0.5, importance = 0.4)
        reader.read("f1", asked = false)
        assertTrue(asked("timedtext/manual"))
        finding(id = "f2", relevance = 0.5, importance = 0.39)
        reader.read("f2", asked = false)
        assertEquals("", row("f2").body)
        assertEquals(1, net.asked.count { "timedtext/manual" in it.url.toString() })
    }

    // I7.2: the length is kept from the watch page; without a transcript the card keeps its description

    @Test fun theLengthIsKeptFromTheWatchPage(): Unit = runBlocking {
        laidReady()
        finding(relevance = 0.1, importance = 0.1)
        reader.read("f1", asked = false)
        assertEquals(1080, row().seconds)
        assertEquals(null, row().worthTime)
    }

    @Test fun askingReadsItEvenWhenItScoresLow(): Unit = runBlocking {
        laidReady()
        finding(relevance = 0.1, importance = 0.1)
        reader.read("f1", asked = true)
        val read = row()
        assertEquals(listOf("Gold rose sharply on Monday.", "Banks bought the dip.", "Analysts expect more gold buying this year."), read.facts.map { it.quote })
        assertTrue(read.facts.all { it.source == 0 && !it.guess })
        assertEquals("- Gold rose sharply on Monday.\n\n- Banks bought the dip.\n\n- Analysts expect more gold buying this year.", read.body)
    }

    @Test fun aTopicsMustWordInTheTranscriptGivesTheWorthLine(): Unit = runBlocking {
        laidReady()
        store.write(By.ME, Action.AddProject("What moves gold")) {
            did = "Started a topic"
            put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "What moves gold", sentence = "What moves gold",
                plan = TopicPlan(must = listOf("gold price", "gold rose")), stateSince = 0, createdAt = 0, updatedAt = 0))
        }
        finding(relevance = 0.9, importance = 0.0, topicId = "t1")
        reader.read("f1", asked = false)
        assertEquals("Fits What moves gold: gold rose.", row().worthTime)
    }

    // I7.2, 3: a sign-in demand gives the description's version and rests the host

    @Test fun aSignInDemandKeepsTheDescriptionAndRestsTheHost(): Unit = runBlocking {
        laidReady(status = "LOGIN_REQUIRED")
        finding(relevance = 0.9, importance = 0.1)
        reader.read("f1", asked = false)
        val read = row()
        assertEquals("", read.body)
        assertTrue(read.facts.isEmpty())
        assertEquals(1080, read.seconds)
        assertNotNull(rests.until("www.youtube.com"))
    }

    // Shorts are not read, and a finding that is gone is not touched

    @Test fun aShortIsNotRead(): Unit = runBlocking {
        laidReady()
        finding(url = "https://www.youtube.com/shorts/$video", relevance = 0.9, importance = 0.9)
        reader.read("f1", asked = true)
        assertFalse(asked("youtube.com/watch"))
        assertNull(row().seconds)
    }

    @Test fun aFindingThatIsGoneIsLeftAlone(): Unit = runBlocking {
        laidReady()
        finding(relevance = 0.9, importance = 0.9)
        store.quiet { bin(Tables.finding, row()) }
        reader.read("f1", asked = true)
        assertFalse(asked("youtube.com/watch"))
    }

    @Test fun aTranscriptIsFetchedOnceOnly(): Unit = runBlocking {
        laidReady()
        finding(relevance = 0.9, importance = 0.1)
        reader.read("f1", asked = false)
        reader.read("f1", asked = false)
        reader.read("f1", asked = true)
        assertEquals(1, net.asked.count { "timedtext/manual" in it.url.toString() })
    }

    @Test fun withNoCaptionsItIsNotedAndTheTitleStillGivesTheWorthLine(): Unit = runBlocking {
        net.on("youtube.com/watch", """{"INNERTUBE_API_KEY":"key-1"}""")
        net.on("youtubei/v1/player", """{"playabilityStatus":{"status":"OK"}}""")
        store.write(By.ME, Action.AddProject("What moves gold")) {
            did = "Started a topic"
            put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "What moves gold", sentence = "What moves gold",
                plan = TopicPlan(must = listOf("gold price")), stateSince = 0, createdAt = 0, updatedAt = 0))
        }
        finding(relevance = 0.9, importance = 0.1, topicId = "t1")
        reader.read("f1", asked = false)
        assertEquals("Fits What moves gold: gold price.", row().worthTime)
        assertEquals("none", StatusBook(store.db, clock).get("long:f1")?.detail)
    }

    @Test fun anEpisodesOwnTranscriptIsRead(): Unit = runBlocking {
        net.on("pod.example/ep1.srt", "1\n00:00:01,000 --> 00:00:02,000\nGold rose sharply on Monday.\n\n2\n00:00:03,000 --> 00:00:04,000\nBanks bought the dip.\n")
        finding(url = "https://pod.example/ep1", relevance = 0.9, importance = 0.1)
        store.db.item().add(Item(id = "i1", url = "https://pod.example/ep1", canonicalUrl = "pod.example/ep1", title = "Episode 1", seenAt = 0,
            transcriptUrl = "https://pod.example/ep1.srt", findingId = "f1"))
        reader.read("f1", asked = false)
        assertEquals(listOf("Gold rose sharply on Monday.", "Banks bought the dip."), row().facts.map { it.quote })
        assertEquals("read", StatusBook(store.db, clock).get("long:f1")?.detail)
    }

    // RO-R3: every video and episode gets its line, and a try that finds nothing is noted

    @Test fun askedAndBlockedIsNotedAsNoTranscript(): Unit = runBlocking {
        laidReady(status = "LOGIN_REQUIRED")
        finding(relevance = 0.1, importance = 0.1)
        reader.read("f1", asked = true)
        assertEquals("none", StatusBook(store.db, clock).get("long:f1")?.detail)
    }

    @Test fun askedWithoutANetworkNothingIsNoted(): Unit = runBlocking {
        net.offline = true
        finding(relevance = 0.1, importance = 0.1)
        reader.read("f1", asked = true)
        assertNull(StatusBook(store.db, clock).get("long:f1"))
    }

    @Test fun anEpisodeWithoutATranscriptFileStillGetsItsLineAndCannotBeRead(): Unit = runBlocking {
        store.write(By.ME, Action.AddProject("What moves gold")) {
            did = "Started a topic"
            put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "What moves gold", sentence = "What moves gold",
                plan = TopicPlan(must = listOf("silver")), stateSince = 0, createdAt = 0, updatedAt = 0))
        }
        store.quiet {
            put(Tables.finding, Finding(id = "e1", kind = FindingKind.EPISODE, title = "A talk on metals", what = "An hour on metals.",
                url = "https://example.com/e1", topicId = "t1", foundAt = clock.now()))
        }
        assertFalse(reader.canBeHad(row("e1")))
        reader.read("e1", asked = false)
        assertEquals("Found by looking for What moves gold.", row("e1").worthTime)
        assertTrue(net.asked.isEmpty())
    }
}
