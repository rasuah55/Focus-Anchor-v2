package dev.oneapp.data

import dev.oneapp.core.money.Level
import dev.oneapp.core.model.Spend
import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.model.*
import dev.oneapp.core.money.For
import dev.oneapp.core.money.Rates
import dev.oneapp.core.money.inrOf
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.*
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val USUAL = "deepseek/deepseek-v4.1-flash-1214"
private const val SPARE = "z-ai/glm-5.3-flash"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AiDeskTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet().on("endpoints/zdr", list((1..8).map { "p$it" to USUAL } + ("spare1" to SPARE) + ("spare2" to SPARE))).on(CHAT, good())
    /** What the next AI requests get, in this order; after them, what `net` holds. */
    private val next = ConcurrentLinkedQueue<Pair<Int, String>>()
    private var noLineToAi = false
    /** While true, an AI request gets no answer until it is cancelled (or, so the test ends, after 20 seconds). */
    private var hangs = false
    @Volatile private var cancelled = false
    private val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        if ("chat/completions" in chain.request().url.toString()) {
            if (noLineToAi) throw UnknownHostException("No way to the host")
            if (hangs) {
                repeat(2_000) { if (!chain.call().isCanceled()) Thread.sleep(10) }
                cancelled = chain.call().isCanceled()
                throw IOException("No answer")
            }
            next.poll()?.let { net.on(CHAT, it.second, it.first) }
            val after = chain.proceed(chain.request())
            net.on(CHAT, good())
            after
        } else chain.proceed(chain.request())
    }).addInterceptor(net).build()
    private val http = Http(client, Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private var key: String? = "sk-test"
    private var online = true
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    private val desk by lazy { AiDesk(http, keys, money, settings, store, folder.root, { online }) }

    @After fun close() = store.db.close()

    private fun list(providers: List<Pair<String, String>>, inPrice: String = "0.00000005"): String = buildJsonObject {
        putJsonArray("data") {
            providers.forEachIndexed { i, (slug, model) ->
                addJsonObject {
                    put("model_id", model); put("provider_name", slug); put("tag", "$slug/fp8"); put("status", 0); put("context_length", 64_000)
                    putJsonArray("supported_parameters") { add("structured_outputs") }
                    putJsonObject("pricing") { put("prompt", inPrice); put("completion", (0.0000002 + i * 0.00000001).toString()) }
                }
            }
        }
    }.toString()

    private fun good(cost: Double? = 0.001, content: String = """{"leftOff":"At the draft","next":null,"nextIsGuess":false,"purpose":null}"""): String = buildJsonObject {
        putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
        putJsonObject("usage") { if (cost != null) put("cost", cost) }
    }.toString()

    private fun unreadable() = 200 to good(content = "Sorry, I can't.")

    private fun sent() = net.asked.filter { "chat/completions" in it.url.toString() }
    private fun body(i: Int) = Json.parseToJsonElement(net.bodyOf(sent()[i])).jsonObject
    private fun slugs() = sent().indices.map { body(it)["provider"]!!.jsonObject["only"]!!.jsonArray.single().jsonPrimitive.content }
    private fun model(i: Int) = body(i)["model"]!!.jsonPrimitive.content
    private suspend fun spends() = store.db.daoOf(Tables.spend).many(RoomRawQuery("SELECT * FROM spend WHERE deletedAt IS NULL ORDER BY at"))
    private suspend fun log() = store.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log ORDER BY at, rev"))
    private suspend fun ask(input: String = "AWAY 20 days", group: String = "project-1", sensitive: Boolean = false, not: String? = null) =
        desk.ask(Jobs.back, input, group, sensitive, not)

    @Test fun aCallStoppedAfterSendingIsCancelledAndBookedAtTheEstimate(): Unit = runBlocking {
        hangs = true
        assertNull(withTimeoutOrNull(2_000) { ask() })
        assertTrue(cancelled)
        val row = spends().single()
        assertFalse(row.refId!!.startsWith("hold:"))
        assertTrue(row.usd > 0.0)
        assertEquals(1, row.units)
    }

    @Test fun aCallStoppedBeforeSendingLeavesNoHoldBehind(): Unit = runBlocking {
        // The provider list was just asked of the same host, so the request waits its turn there and is stopped while waiting.
        val slow = Http(client, Pacer(RestStore(status), clock) { awaitCancellation() })
        val desk = AiDesk(slow, keys, money, settings, store, folder.root, { online })
        assertNull(withTimeoutOrNull(2_000) { desk.ask(Jobs.back, "AWAY 20 days", "project-1") })
        assertEquals(0, sent().size)
        assertEquals(emptyList(), spends())
    }

    @Test fun everyJobAsksOneNamedProviderThatKeepsNothing(): Unit = runBlocking {
        for (job in Jobs.all) {
            next.add(unreadable())
            desk.ask(job, "LINE a", "g")
            clock.forward(hours = 2)
        }
        assertTrue(sent().size >= Jobs.all.size)
        for (i in sent().indices) {
            val provider = body(i)["provider"]!!.jsonObject
            assertEquals("true", provider["zdr"]!!.jsonPrimitive.content)
            assertEquals("deny", provider["data_collection"]!!.jsonPrimitive.content)
            assertEquals(1, provider["only"]!!.jsonArray.size)
            assertEquals("false", provider["allow_fallbacks"]!!.jsonPrimitive.content)
            assertEquals("openrouter.ai", sent()[i].url.host)
        }
    }

    @Test fun aRequestHoldsItsOwnPromptAndInputAndNothingElse(): Unit = runBlocking {
        ask("FIRST thing", "project-1")
        ask("SECOND thing", "project-2", sensitive = true)
        desk.ask(Jobs.splitTask, "THIRD thing", "project-3")
        for ((i, job, input) in listOf(Triple(0, Jobs.back, "FIRST thing"), Triple(1, Jobs.back, "SECOND thing"), Triple(2, Jobs.splitTask, "THIRD thing"))) {
            val messages = body(i)["messages"]!!.jsonArray.map { it.jsonObject["content"]!!.jsonPrimitive.content }
            assertEquals(listOf(Jobs.ALWAYS + "\n\n" + job.prompt, input), messages)
            val text = net.bodyOf(sent()[i])
            assertEquals(listOf(input), listOf("FIRST thing", "SECOND thing", "THIRD thing").filter { it in text })
            assertFalse("project-" in text)
        }
        assertTrue(log().none { "thing" in it.did || "thing" in it.action })
    }

    @Test fun aFaultIsFollowedByAnotherProviderAndEachRequestIsBooked(): Unit = runBlocking {
        next.add(500 to "broken")
        assertEquals("At the draft", ask()?.leftOff)
        assertEquals(2, sent().size)
        assertNotEquals(slugs()[0], slugs()[1])
        val rows = spends()
        assertEquals(slugs().map { "openrouter:$it" }, rows.map { it.service }.sortedBy { slugs().indexOf(it.removePrefix("openrouter:")) })
        assertTrue(rows.none { it.refId!!.startsWith("hold:") })
        // The failed one costs its estimate, the good one what the answer says.
        assertEquals(listOf(0.001), rows.map { it.usd }.filter { it == 0.001 })
        assertEquals(true, status.get("ai")?.ok)
        assertEquals(clock.now() + 3_600_000, status.get("rest:ai:${slugs()[0]}")?.detail?.toLong())
    }

    @Test fun threeUnreadableAnswersGiveNullAndTheThirdUsesASpareModel(): Unit = runBlocking {
        repeat(3) { next.add(unreadable()) }
        assertNull(ask())
        assertEquals(3, sent().size)
        assertEquals(3, slugs().toSet().size)
        assertEquals(listOf(USUAL, USUAL, SPARE), (0..2).map { model(it) })
        assertEquals(3, spends().size)
        assertEquals(false, status.get("ai")?.ok)
        assertEquals(listOf("Asking another AI model: the usual one didn't answer."), log().map { it.did })
        assertEquals(Undo.NEVER, log().single().undo)
    }

    @Test fun noConnectionReleasesTheHoldAndRestsNobody(): Unit = runBlocking {
        noLineToAi = true
        assertNull(ask())
        assertEquals(emptyList(), spends())
        assertTrue(status.all().first().none { it.id.startsWith("rest:") })
    }

    @Test fun aTimeOutBooksTheEstimateOfEveryRequest(): Unit = runBlocking {
        ask()
        net.silent = true
        assertNull(ask())
        assertEquals(4, spends().size)
        assertTrue(spends().all { it.usd > 0 && !it.refId!!.startsWith("hold:") })
    }

    @Test fun anAnswerWithoutACostIsBookedAtTheEstimate(): Unit = runBlocking {
        next.add(200 to good(cost = null))
        assertNotNull(ask())
        assertTrue(spends().single().usd > 0)
    }

    @Test fun sensitiveRequestsNeverGoToTheSameProviderTwiceInARow(): Unit = runBlocking {
        repeat(25) { assertNotNull(ask(sensitive = true, group = "same")) }
        assertTrue(slugs().zipWithNext().all { (a, b) -> a != b })
        assertEquals(10, slugs().take(10).toSet().size)
        assertEquals(slugs().take(10), slugs().drop(10).take(10))
    }

    @Test fun twoSensitiveRequestsAtOnceUseTwoProviders(): Unit = runBlocking {
        listOf(async(Dispatchers.Default) { ask(sensitive = true) }, async(Dispatchers.Default) { ask(sensitive = true) }).awaitAll()
        assertEquals(2, slugs().toSet().size)
    }

    @Test fun withOneProviderLeftTheNextSensitiveRequestIsNotSent(): Unit = runBlocking {
        net.on("endpoints/zdr", list(listOf("only" to USUAL)))
        assertNotNull(ask(sensitive = true))
        assertNull(ask(sensitive = true))
        assertEquals(1, sent().size)
    }

    @Test fun aSensitiveRequestThatNeverLeftDoesNotCount(): Unit = runBlocking {
        net.on("endpoints/zdr", list(listOf("a" to USUAL, "b" to USUAL)))
        assertNotNull(ask(sensitive = true))
        noLineToAi = true
        assertNull(ask(sensitive = true))
        noLineToAi = false
        assertNotNull(ask(sensitive = true))
        val went = sent().indices.map { slugs()[it] }
        assertNotEquals(went.first(), went.last())
    }

    @Test fun oneGroupKeepsOneProviderForAWeek(): Unit = runBlocking {
        ask(group = "topic-gold")
        clock.forward(days = 3)
        ask(group = "topic-gold")
        assertEquals(slugs()[0], slugs()[1])
        assertEquals(slugs()[0], desk.providerFor("topic-gold", clock.now()))
        assertNull(desk.providerFor("topic-gold", clock.now() + 14 * 86_400_000L))
        assertNull(desk.providerFor("another", clock.now()))
    }

    @Test fun fiftyGroupsUseAtLeastFourOfEightProviders(): Unit = runBlocking {
        repeat(50) { ask(group = "group-$it") }
        assertTrue(slugs().toSet().size >= 4)
        assertTrue(slugs().all { it.startsWith("p") })
    }

    @Test fun theProviderOfAReportedCardIsLeftOut(): Unit = runBlocking {
        ask(group = "topic-gold")
        ask(group = "topic-gold", not = slugs()[0])
        assertNotEquals(slugs()[0], slugs()[1])
    }

    @Test fun after402NothingIsAskedUntilTheFirst(): Unit = runBlocking {
        next.add(402 to """{"error":{"message":"Key limit exceeded"}}""")
        assertNull(ask())
        assertNull(ask())
        clock.set("2027-01-31T23:00")
        assertNull(ask())
        assertEquals(1, sent().size)
        clock.set("2027-02-01T07:00")
        assertNotNull(ask())
        assertEquals(2, sent().size)
    }

    @Test fun after402TheKeyCanSayThatMoneyIsLeftAgain(): Unit = runBlocking {
        next.add(402 to "{}")
        ask()
        net.on("api/v1/key", """{"data":{"limit_remaining":0}}""")
        clock.forward(days = 1)
        assertNull(ask())
        assertNull(ask())
        net.on("api/v1/key", """{"data":{"limit_remaining":3.5}}""")
        clock.forward(days = 1)
        assertNotNull(ask())
        assertEquals(2, net.asked.count { it.url.encodedPath == "/api/v1/key" })
    }

    @Test fun anOldListAndAFailingFetchSendNothing(): Unit = runBlocking {
        assertNotNull(ask())
        clock.forward(days = 2)
        net.on("endpoints/zdr", "down", code = 404)
        assertNotNull(ask())
        clock.forward(days = 6)
        assertNull(ask())
        assertEquals(2, sent().size)
        assertEquals(2, spends().size)
        assertEquals(false, status.get("ai")?.ok)
    }

    @Test fun theListIsFetchedOnceADayWithoutTheKey(): Unit = runBlocking {
        ask()
        ask()
        clock.forward(days = 1)
        ask()
        val fetches = net.asked.filter { "endpoints/zdr" in it.url.toString() }
        assertEquals(2, fetches.size)
        assertTrue(fetches.all { it.header("Authorization") == null })
        assertTrue(sent().all { it.header("Authorization") == "Bearer sk-test" })
    }

    @Test fun switchedOffNoKeyOfflineOrNoMoneySendsNothingAndHoldsNothing(): Unit = runBlocking {
        suspend fun nothing() {
            assertNull(ask())
            assertTrue(net.asked.isEmpty())
            assertEquals(emptyList(), spends())
        }
        suspend fun set(name: String, value: String) = store.write(By.ME, Action.EditNote("n", "")) { did = "Changed a setting"; put(Tables.setting, SettingRow(name, value)) }
        online = false; nothing(); online = true
        key = null; nothing(); key = "sk-test"
        set(Settings.aiOn.key, "false"); nothing(); set(Settings.aiOn.key, "true")
        set(Settings.monthLimitInr.key, "0"); nothing()
    }

    @Test fun twoRequestsAtOnceCannotSpendPastTheLimit(): Unit = runBlocking {
        fun usd(inr: Double) = inr / inrOf(1.0, 95.0, 5.5, 18.0)
        // ₹1.05 is left, and each of these requests is held at more than half of that.
        val spent = assertNotNull(money.hold(usd(1998.95), "exa", "t", For.MINE))
        money.book(spent, usd(1998.95), 1)
        net.on("endpoints/zdr", list(listOf("a" to USUAL, "b" to USUAL), inPrice = "0.00000015"))
        val input = "x".repeat(150_000)
        // The real cost is as high as the estimate: after the first there is no room for the second.
        repeat(2) { next.add(200 to good(cost = usd(0.9), content = """{"lines":["Open it"]}""")) }
        val got = listOf("g1", "g2").map { async(Dispatchers.Default) { desk.ask(Jobs.splitTask, input, it) } }.awaitAll()
        assertEquals(1, sent().size)
        assertEquals(1, got.count { it != null })
        assertTrue(spends().sumOf { it.inr } <= 2000.0)
    }

    @Test fun aBusyProviderIsPassedOver(): Unit = runBlocking {
        next.add(429 to "slow down")
        assertNotNull(ask())
        assertEquals(2, slugs().distinct().size)
        assertEquals(2, spends().size)
    }

    @Test fun aRestingHostIsNotAskedAndNothingIsHeld(): Unit = runBlocking {
        next.add(403 to "Please solve this captcha")
        assertNull(ask())
        val before = spends().size
        assertNull(ask())
        assertEquals(before, spends().size)
        assertEquals(1, sent().size)
    }

    @Test fun theDaysLineCountsRequestsMoneyAndProviders(): Unit = runBlocking {
        desk.dayLine("2027-01-04")
        assertEquals(emptyList(), log())
        next.add(500 to "broken")
        ask()
        desk.dayLine("2027-01-04")
        desk.dayLine("2027-01-04")
        val line = log().single()
        val rupees = String.format(java.util.Locale.ROOT, "%.2f", spends().sumOf { it.inr })
        assertEquals("Asked AI 2 times, ₹$rupees, 2 providers", line.did)
        assertEquals(Undo.NEVER, line.undo)
        assertEquals(By.APP, line.by)
    }

    @Test fun whenMoneyIsTightNoHeadlinesAreSentForGrouping(): Unit = runBlocking {
        // 2,000 a month, 1,500 gone on the 4th: less than 30% of what should be left.
        store.quiet { put(Tables.spend, Spend(id = "s", at = clock.now() - 86_400_000, month = "2027-01", service = "exa", job = "search", units = 1, usd = 18.0, inr = 1500.0, refId = "OTHER")) }
        assertEquals(Level.TIGHT, money.now().level)
        desk.ask(Jobs.groupLines, "Group 1:\n- a", "digest:2027-01-04")
        assertEquals(0, sent().size)
    }
}
