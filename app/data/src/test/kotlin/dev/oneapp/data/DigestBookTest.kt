package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.FindingActions
import dev.oneapp.data.action.link
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D1.1, D2.1, D5.1 (1, 2), D5.2 and S1.2 through the real store, the real SQL and the real settings. Today is Monday 4 January 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DigestBookTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val book = DigestBook(store)
    private val runner = ActionRunner(store, listOf(FindingActions(book)))

    @After fun close() = store.db.close()

    private fun at(local: String) = LocalDateTime.parse(local).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()

    private suspend fun finding(
        id: String, title: String = "Story $id", what: String = "Something happened in $id.", topic: String? = null, deadline: String? = null,
        form: Form = Form.FULL, foundAt: Long = clock.now(), lastShownAt: Long? = null, confirms: Int = 1, cameBack: Int = 0,
        state: FindingState = FindingState.NEW,
    ) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = title, what = what, topicId = topic, deadline = deadline, form = form,
            foundAt = foundAt, lastShownAt = lastShownAt, confirms = confirms, cameBack = cameBack, state = state, relevance = 0.5))
    }

    private suspend fun get(id: String) = assertNotNull(store.get(Tables.finding, id))
    private suspend fun digest(day: String) = assertNotNull(store.get(Tables.digest, day))
    private suspend fun ids(day: String) = digest(day).parts.flatMap { it.entries }.flatMap { listOf(it.id) + it.groupIds }
    private suspend fun open(id: String) = store.quiet { put(Tables.digest, get(Tables.digest, id)!!.copy(openedAt = now)) }
    private suspend fun log() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log"))
    private suspend fun catchUps() = store.db.digest().many(RoomRawQuery("SELECT * FROM digest WHERE kind = 'CATCH_UP' AND deletedAt IS NULL"))

    // D5.1, passes when 1: built twice, the same parts and nothing shrunk twice.
    @Test fun buildingTwiceGivesTheSamePartsAndShrinksOnce() = runTest {
        finding("a")
        runner.run(Action.BuildDigest("2027-01-04"))
        open("2027-01-04")
        clock.forward(days = 1)
        runner.run(Action.BuildDigest("2027-01-05"))
        val first = digest("2027-01-05").parts
        runner.run(Action.BuildDigest("2027-01-05"))
        assertEquals(first, digest("2027-01-05").parts)
        assertEquals(1, get("a").shown)
        assertEquals(Form.ONE_LINE, get("a").form)      // a faint one (importance under 0.2) goes straight to one line
        assertEquals(clock.now(), get("a").lastShownAt)
    }

    @Test fun anUnopenedDigestShrinksNothing() = runTest {
        finding("a")
        for (day in 4..8) {
            book.build("2027-01-0$day")
            clock.forward(days = 1)
        }
        assertEquals(0, get("a").shown)
        assertEquals(Form.FULL, get("a").form)
        assertEquals(listOf("a"), ids("2027-01-08"))
    }

    // D5.1, passes when 2: once opened, a rebuild with a new finding changes nothing.
    @Test fun anOpenedDigestNeverChanges() = runTest {
        finding("a")
        book.build("2027-01-04")
        open("2027-01-04")
        val before = digest("2027-01-04")
        finding("b")
        book.build("2027-01-04")
        assertEquals(before, digest("2027-01-04"))
    }

    @Test fun anUnopenedDigestTakesWhatArrivedSinceAndALaterDayStopsIt() = runTest {
        finding("a")
        book.build("2027-01-04", notice = "Ready a little later today.")
        finding("b")
        book.build("2027-01-04")
        assertEquals(listOf("a", "b"), ids("2027-01-04").sorted())
        assertEquals("Ready a little later today.", digest("2027-01-04").notice)
        book.build("2027-01-03")
        assertNull(store.get(Tables.digest, "2027-01-03"))
    }

    // D2.1, passes when 1, and undo rests it.
    @Test fun aSkippedFindingComesBackAndUndoRestsIt() = runTest {
        finding("a", title = "Fellowship", deadline = "2027-01-08", form = Form.RESTED, foundAt = at("2026-12-09T09:00"), lastShownAt = at("2026-12-10T08:00"))
        val out = runner.run(Action.BuildDigest("2027-01-04"))
        assertEquals("Brought back 1 thing I'd skipped", out.line)
        val entry = digest("2027-01-04").parts.flatMap { it.entries }.single { it.id == "a" }
        assertEquals("Back because it closes on Friday. You skipped it on 10 December 2026.", entry.why)
        assertEquals(Form.FULL, get("a").form)
        assertEquals(1, get("a").cameBack)
        assertEquals("Fellowship", log().single().why)

        store.undo(assertNotNull(out.logId))
        assertEquals(Form.RESTED, get("a").form)
        assertEquals(1, get("a").cameBack)
        book.build("2027-01-04")
        assertTrue("a" !in ids("2027-01-04"))
    }

    @Test fun whatCameBackStaysOnARebuild() = runTest {
        finding("a", deadline = "2027-01-08", form = Form.ONE_LINE, foundAt = at("2026-12-09T09:00"), lastShownAt = at("2026-12-10T08:00"))
        book.build("2027-01-04")
        val first = digest("2027-01-04").parts
        book.build("2027-01-04")
        assertEquals(first, digest("2027-01-04").parts)
        assertEquals(1, get("a").cameBack)
        assertEquals(1, log().size)
    }

    // A topic's first findings are never held back, also not by a rebuild of the day they were first shown.
    @Test fun aTopicsFirstFindingsStayOnARebuild() = runTest {
        store.write(By.ME, Action.BuildDigest("x")) {
            did = "Started Gold"
            put(Tables.topic, Topic(id = "t", kind = TopicKind.INTEREST, title = "Gold", sentence = "gold", plan = TopicPlan(everyDays = 7.0),
                state = TopicState.ACTIVE, stateSince = 0, createdAt = at("2027-01-02T10:00"), updatedAt = 0))
        }
        finding("a", topic = "t")
        book.build("2027-01-04")
        book.build("2027-01-04")
        assertEquals(listOf("a"), ids("2027-01-04"))
    }

    // D5.2, passes when 1 and 2.
    @Test fun yourDayHoldsWhatIsDueAndTheReminder() = runTest {
        book.build("2027-01-03")
        assertEquals(listOf("end"), digest("2027-01-03").parts.map { it.key })
        store.write(By.ME, Action.BuildDigest("x")) {
            did = "Set the day"
            put(Tables.task, Task(id = "k", text = "Order paper", dueOn = "2027-01-04", createdAt = now, updatedAt = now))
            put(Tables.timer, Timer(id = "r", kind = TimerKind.REMINDER, label = "Call the printer", fireAt = at("2027-01-04T17:00"), createdAt = now))
        }
        book.build("2027-01-04")
        val day = digest("2027-01-04").parts.single { it.key == "today" }
        assertEquals(listOf("Due today: Order paper", "Reminder 17:00: Call the printer"), day.entries.map { it.line })
    }

    // O2.3, passes when 4: a read one due in 5 days moves up; a declined one is left out altogether.
    @Test fun anUrgentOpportunityMovesUpAndADeclinedOneIsLeftOut() = runTest {
        finding("open", deadline = "2027-01-09", state = FindingState.READ)
        finding("no", deadline = "2027-01-09")
        store.quiet {
            put(Tables.opportunity, Opportunity(id = "open", oppKind = OppKind.FUNDING, deadline = "2027-01-09"))
            put(Tables.opportunity, Opportunity(id = "no", oppKind = OppKind.FUNDING, deadline = "2027-01-09", state = OppState.NOT_FOR_ME))
        }
        assertEquals(listOf("open"), store.db.opportunityQueries().urgent("2027-01-04", "2027-01-11").first())
        book.build("2027-01-04")
        assertEquals(listOf("open"), ids("2027-01-04"))
    }

    @Test fun importanceIsWorkedOutAgainWithItsLinks() = runTest {
        finding("a")
        store.write(By.ME, Action.BuildDigest("x")) {
            did = "Linked"
            put(Tables.project, Project(id = "p", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
            link(Kind.FINDING to "a", Kind.PROJECT to "p", LinkRole.HELPS, By.ME)
        }
        book.build("2027-01-04")
        assertEquals(0.25, get("a").importance, 0.001)      // 0.15, 0.20 for the project, -0.10 for a trust of 1
    }

    @Test fun weighingAgainKeepsHowFarAiMovedIt() = runTest {
        finding("up"); finding("down")
        store.quiet { put(Tables.finding, get(Tables.finding, "up")!!.copy(aiWeight = 0.15)); put(Tables.finding, get(Tables.finding, "down")!!.copy(aiWeight = -0.15)) }
        for (day in listOf("2027-01-04", "2027-01-05")) {      // the second night doesn't add it once more
            book.build(day)
            assertEquals(0.20, get("up").importance, 0.001)     // 0.15, -0.10 for a trust of 1, and AI's 0.15
            assertEquals(0.0, get("down").importance, 0.001)    // never below 0
        }
    }

    // S1.2, passes when 1: opened 4 January, three days: no catch-up on the 6th, one on the 7th.
    @Test fun aCatchUpIsBuiltAfterThreeDaysAway() = runTest {
        finding("a")
        book.build("2027-01-04")
        open("2027-01-04")
        for (day in 5..6) {
            clock.forward(days = 1)
            book.build("2027-01-0$day")
        }
        assertEquals(emptyList(), catchUps())
        clock.forward(days = 1)
        book.build("2027-01-07")
        assertEquals(listOf("back-2027-01-07"), catchUps().map { it.id })
        clock.forward(days = 1)
        book.build("2027-01-08")
        assertEquals(listOf("back-2027-01-08"), catchUps().map { it.id })
        assertNotNull(store.get(Tables.digest, "2027-01-08"))
    }

    // D1.1, "Without AI": group_lines only rewords. A line with a number that no headline has is not taken.
    @Test fun aiRewordsAGroupLineButNeverAddsANumber() = runTest {
        var answer = "Two more on gold, mostly about mints"
        fun chat() = buildJsonObject {
            putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", """{"lines":["$answer"]}""") } } }
            putJsonObject("usage") { put("cost", 0.001) }
        }.toString()
        val providers = buildJsonObject {
            putJsonArray("data") {
                addJsonObject {
                    put("model_id", "deepseek/deepseek-v4.1-flash-1214"); put("provider_name", "p1"); put("tag", "p1/fp8"); put("status", 0)
                    put("context_length", 64_000); putJsonArray("supported_parameters") { add("structured_outputs") }
                    putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
                }
            }
        }.toString()
        val net = FakeNet().on("endpoints/zdr", providers).on("openrouter.ai/api/v1/chat/completions", chat())
        val http = Http(OkHttpClient.Builder().addInterceptor(net).build(), Pacer(RestStore(StatusBook(store.db, clock)), clock) {})
        val settings = SettingsBook(store)
        val keys = object : Keys { override fun get(name: KeyName) = "sk-test".takeIf { name == KeyName.OPENROUTER } }
        val desk = AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, folder.root, { true })
        finding("a", title = "Mint sells gold", form = Form.ONE_LINE, topic = "t")
        finding("b", title = "Mint buys gold", form = Form.ONE_LINE, topic = "t")
        DigestBook(store, ai = desk).build("2027-01-04")
        fun Digest.group() = parts.flatMap { it.entries }.single { it.groupIds.isNotEmpty() }.line
        assertEquals("Two more on gold, mostly about mints", digest("2027-01-04").group())

        answer = "Two more on gold, up 40%"
        net.on("openrouter.ai/api/v1/chat/completions", chat())
        clock.forward(days = 1)
        DigestBook(store, ai = desk).build("2027-01-05")
        assertTrue("40%" !in digest("2027-01-05").group())

        answer = "Five more on gold, mostly about mints"      // there are two
        net.on("openrouter.ai/api/v1/chat/completions", chat())
        clock.forward(days = 1)
        DigestBook(store, ai = desk).build("2027-01-06")
        assertTrue("Five" !in digest("2027-01-06").group())
    }

    // The night and a second start at once, then what came later: the group lines are paid for once.
    @Test fun buildingAgainOrTwiceAtOncePaysForTheSameWordsOnce(): Unit = runBlocking {
        val providers = """{"data":[{"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"p1","tag":"p1/fp8","status":0,"context_length":64000,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}"""
        val chat = """{"choices":[{"message":{"content":"{\"lines\":[\"Two more on gold, mostly about mints\"]}"}}],"usage":{"cost":0.001}}"""
        val net = FakeNet().on("endpoints/zdr", providers).on("openrouter.ai/api/v1/chat/completions", chat)
        val http = Http(OkHttpClient.Builder().addInterceptor(net).build(), Pacer(RestStore(StatusBook(store.db, clock)), clock) {})
        val settings = SettingsBook(store)
        val keys = object : Keys { override fun get(name: KeyName) = "sk-test".takeIf { name == KeyName.OPENROUTER } }
        val desk = AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, folder.root, { true })
        finding("a", title = "Mint sells gold", form = Form.ONE_LINE, topic = "t")
        finding("b", title = "Mint buys gold", form = Form.ONE_LINE, topic = "t")
        val both = CompletableDeferred<Unit>()
        val waiting = AtomicInteger()
        // Both builds are under way before either has written the day's row.
        val book = DigestBook(store, { if (waiting.incrementAndGet() == 2) both.complete(Unit); both.await(); null }, desk)
        listOf(async(Dispatchers.Default) { book.build("2027-01-04") }, async(Dispatchers.Default) { book.build("2027-01-04") }).awaitAll()
        DigestBook(store, ai = desk).build("2027-01-04")
        assertEquals(1, net.asked.count { "chat/completions" in it.url.toString() })
    }

    // The digest's standing line counts what Today's does: a task due tomorrow is urgent, a suggested link waits for a yes.
    @Test fun theStandingLineCountsTasksAndSuggestedLinks() = runTest {
        finding("a")
        store.write(By.ME, Action.BuildDigest("x")) {
            did = "Added a task"
            put(Tables.task, Task(id = "t1", text = "Pay the rent", dueOn = "2027-01-05", createdAt = now, updatedAt = now))
            link(Kind.FINDING to "a", Kind.PROJECT to "p", LinkRole.HELPS, By.APP, LinkState.SUGGESTED)
        }
        book.build("2027-01-04")
        assertEquals("One thing is urgent. One thing is worth a look. One link is waiting for a yes.", digest("2027-01-04").standing)
    }

    // An opened catch-up that was since replaced still says when I was last there.
    @Test fun aBinnedCatchUpThatIOpenedStillCounts() = runTest {
        store.quiet {
            put(Tables.digest, Digest(id = "2027-01-01", kind = DigestKind.DAILY, day = "2027-01-01", builtAt = 0, standing = "", openedAt = at("2027-01-01T08:00")))
            put(Tables.digest, Digest(id = "back-2027-01-03", kind = DigestKind.CATCH_UP, day = "2027-01-03", builtAt = 0, standing = "", openedAt = at("2027-01-03T08:00")))
            bin(Tables.digest, get(Tables.digest, "back-2027-01-03")!!)
        }
        book.build("2027-01-04")
        assertEquals(emptyList(), catchUps())
    }

    // "Two more sources report it now": two pages of one site are one source.
    @Test fun twoPagesOfOneSiteAreNotTwoMoreSources() = runTest {
        finding("a", form = Form.RESTED, confirms = 3, foundAt = at("2026-12-28T08:00"), lastShownAt = at("2026-12-29T08:00"))
        store.quiet {
            listOf("one.example", "two.example", "three.example", "three.example").forEachIndexed { i, site ->
                put(Tables.findingSource, FindingSource(id = "s$i", findingId = "a", position = i, url = "https://$site/$i", canonicalUrl = "https://$site/$i",
                    title = "T$i", site = site, publishedAt = at(if (i < 2) "2026-12-28T08:00" else "2026-12-30T08:00")))
            }
        }
        book.build("2027-01-04")
        assertEquals(0, get("a").cameBack)
    }

    @Test fun aDigestINeverOpenedIsNotCalledSkipped() = runTest {
        finding("a", deadline = "2027-01-08", form = Form.RESTED, foundAt = at("2026-12-09T09:00"), lastShownAt = at("2026-12-10T08:00"))
        // Never opened on the day it was shown; one opened yesterday, so I was not away.
        listOf("2026-12-10" to null, "2027-01-03" to at("2027-01-03T09:00")).forEach { (day, opened) ->
            store.quiet { put(Tables.digest, Digest(id = day, kind = DigestKind.DAILY, day = day, builtAt = at("${day}T08:00"), standing = "Nothing urgent.", parts = emptyList(), openedAt = opened)) }
        }
        runner.run(Action.BuildDigest("2027-01-04"))
        assertEquals("Back because it closes on Friday.", digest("2027-01-04").parts.flatMap { it.entries }.single { it.id == "a" }.why)
    }
}

