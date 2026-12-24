package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Level
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.StatusBook
import dev.oneapp.data.action.link
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val USUAL = "deepseek/deepseek-v4.1-flash-1214"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PostMakerTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val db = store.db
    private val day = 86_400_000L
    private val now = clock.now()

    private val status = StatusBook(db, clock)
    private val net = FakeNet().on("endpoints/zdr", zdrList()).on(CHAT, "none")
    private val http = Http(OkHttpClient.Builder().addInterceptor(net).build(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    /** Null = AI is off, the rules alone. A test that wants AI sets the key. */
    private var key: String? = null
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    // Lazy: the temporary folder is only there once a test runs.
    private val ai by lazy { AiDesk(http, keys, money, settings, store, folder.root, { true }) }
    private val maker by lazy { PostMaker(store, clock, ai, money, settings) }

    @After fun close() = db.close()

    /** The service's answer around what the model wrote. */
    private fun answered(content: String): String = buildJsonObject {
        putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
        putJsonObject("usage") { put("cost", 0.0001) }
    }.toString()

    private fun zdrList(): String = buildJsonObject {
        putJsonArray("data") {
            addJsonObject {
                put("model_id", USUAL); put("provider_name", "p1"); put("tag", "p1/fp8"); put("status", 0); put("context_length", 64_000)
                putJsonArray("supported_parameters") { add("structured_outputs") }
                putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
            }
        }
    }.toString()

    private suspend fun edit(block: suspend Store.Tx.() -> Unit) {
        store.write(By.ME, Action.EditNote("x", "")) { did = "Added a test row"; block() }
    }

    private suspend fun project(id: String, title: String, field: String? = null) = edit {
        put(Tables.project, Project(id = id, title = title, field = field, stateSince = now, lastWorkAt = now, createdAt = now, updatedAt = now))
    }

    private suspend fun note(
        id: String, text: String, kind: UpdateKind = UpdateKind.PROGRESS, project: String? = null, tagged: Boolean = false, at: Long = now - day,
    ) = edit {
        put(Tables.note, Note(id = id, text = text, updateKind = kind, sensitive = tagged, createdAt = at, updatedAt = at))
        if (project != null) link(Kind.NOTE to id, Kind.PROJECT to project, LinkRole.IN, By.ME)
    }

    private suspend fun decision(id: String, projectId: String, choice: String, rejected: List<String> = listOf("Inkhouse", "Mail"), reason: String = "matte paper is cheaper") = edit {
        put(Tables.decision, Decision(id = id, projectId = projectId, choice = choice, rejected = rejected, reason = reason, state = DecisionState.STANDS, decidedAt = now - day))
    }

    private suspend fun task(id: String, projectId: String, text: String) = edit {
        put(Tables.task, Task(id = id, text = text, projectId = projectId, state = TaskState.DONE, doneAt = now - day, createdAt = now - day, updatedAt = now - day))
    }

    private suspend fun finding(id: String, title: String) = edit {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = title, what = "Sales rose 40%.", foundAt = now - 3 * day,
            openedAt = now - day, publishedAt = now - 2 * day, confirms = 2, state = FindingState.READ))
    }

    /** A made-up week: 2 decisions with reasons, 1 solved problem, 2 finished tasks and 1 finding with "40%". */
    private suspend fun madeUpWeek() {
        project("p1", "Photo book", field = "Publishing")
        project("p2", "Garden", field = "Plants")
        decision("d1", "p1", "Printly")
        decision("d2", "p2", "Drip line", rejected = listOf("Hose"), reason = "the pots are too small for hoses")
        note("n1", "Pots drain badly", kind = UpdateKind.PROBLEM, project = "p2", at = now - 3 * day)
        note("n2", "Drilled holes, works now", project = "p2", at = now - day)
        task("k1", "p1", "Order a proof")
        task("k2", "p1", "Print the cover")
        finding("f1", "Sales of prints")
    }

    private suspend fun ideas() = db.postIdea().many(RoomRawQuery("SELECT * FROM post_idea WHERE deletedAt IS NULL ORDER BY id"))
    private suspend fun logs() = db.logEntry().many(RoomRawQuery("SELECT * FROM log"))
    private suspend fun sources() = db.link().many(RoomRawQuery("SELECT * FROM link WHERE role = 'BASED_ON' AND deletedAt IS NULL"))

    @Test fun aMadeUpWeekGivesRuleIdeasEachWithSourcePlaceAndUrgency() = runBlocking<Unit> {
        madeUpWeek()
        val made = maker.make(null, By.ME)
        val live = ideas()
        assertTrue(live.size >= 5, "got ${live.size}")
        assertEquals(live.map { it.id }.sorted(), made.ids.sorted())
        val linked = sources().groupBy { it.fromId }
        for (idea in live) {
            assertTrue(linked[idea.id].orEmpty().isNotEmpty(), "no source for ${idea.id}")
            assertTrue(idea.fits.isNotEmpty(), "no place for ${idea.id}")
            assertEquals(WroteBy.RULES, idea.by)
        }
        // The finding was published 2 days ago, so it is news this week.
        val number = live.single { it.id.startsWith("post:number:") }
        assertEquals(Urgency.NOW, number.urgency)
        assertEquals("Later it needs a new angle: this won't be news.", number.toWait)
        assertNull(number.missing)   // two sources: nothing is missing
    }

    @Test fun thePhotoBookDecisionGivesTheDecisionSentence() = runBlocking<Unit> {
        project("p1", "Photo book")
        decision("d1", "p1", "Printly")
        maker.make(null, By.ME)
        assertEquals(
            "You decided Printly instead of Inkhouse because matte paper is cheaper. Someone choosing between them would like to know.",
            ideas().single().point,
        )
    }

    @Test fun anEmptyWeekGivesNoIdeasAndNoLogLine() = runBlocking<Unit> {
        val made = maker.make(null, By.APP)
        assertEquals(emptyList(), made.ids)
        assertNull(made.logId)
        assertTrue(logs().none { it.did.startsWith("Came up") })
        assertEquals(emptyList(), ideas())
    }

    @Test fun runningTwiceAddsNothing() = runBlocking<Unit> {
        madeUpWeek()
        val first = maker.make(null, By.ME)
        val count = ideas().size
        assertTrue(first.ids.isNotEmpty())
        val second = maker.make(null, By.ME)
        assertEquals(emptyList(), second.ids)
        assertNull(second.logId)
        assertEquals(count, ideas().size)
        assertEquals(1, logs().count { it.did.startsWith("Came up") })
    }

    @Test fun undoingTheRunBinsTheIdeasAndRunningAgainBringsThemBack() = runBlocking<Unit> {
        madeUpWeek()
        val first = maker.make(null, By.ME)
        store.undo(first.logId!!)
        assertEquals(emptyList(), ideas())
        val again = maker.make(null, By.ME)
        assertEquals(first.ids.sorted(), again.ids.sorted())
        assertEquals(first.ids.size, ideas().size)
    }

    @Test fun withAiTheAnswerReplacesTheRuleIdeaItRestsOnAndNothingSensitiveIsSent() = runBlocking<Unit> {
        key = "sk-test"
        project("p1", "Photo book")
        decision("d1", "p1", "Printly")
        note("secret", "SECRET: the diagnosis from the clinic", project = "p1", tagged = true)
        net.on(CHAT, answered("""{"ideas":[{"point":"Printly costs less for matte paper.","whyNow":"You decided this on Friday.","missing":null,
            "basedOn":[1],"fits":[{"place":1,"angle":"The whole argument, starting with why it matters to you.","shape":"essay, 800 to 1,500 words"}],
            "urgency":"ANY_TIME","toWait":null,"subject":"matte paper"}]}"""))

        val made = maker.make(null, By.ME)

        val request = net.asked.single { "chat/completions" in it.url.toString() }
        val sent = net.bodyOf(request)
        assertTrue("Printly" in sent)
        assertFalse("SECRET" in sent)
        assertFalse("diagnosis" in sent)

        val only = ideas().single()
        assertEquals(listOf(only.id), made.ids)
        assertTrue(only.id.startsWith("post:ai:"))
        assertEquals(WroteBy.AI, only.by)
        assertEquals("Printly costs less for matte paper.", only.point)
        assertEquals(listOf(PostFit("place-substack", "The whole argument, starting with why it matters to you.", "essay, 800 to 1,500 words")), only.fits)
    }

    @Test fun whenMoneyIsTightTheNightAsksNoAiButIStillCan() = runBlocking<Unit> {
        key = "sk-test"
        project("p1", "Photo book")
        decision("d1", "p1", "Printly")
        store.quiet { put(Tables.spend, Spend(id = "s", at = now - day, month = "2027-01", service = "exa", job = "search", units = 1, usd = 18.0, inr = 1500.0, refId = "OTHER")) }
        assertEquals(Level.TIGHT, money.now().level)

        maker.make(null, By.APP)

        assertTrue(net.asked.none { "chat/completions" in it.url.toString() })
        assertEquals(WroteBy.RULES, ideas().single().by)

        maker.make("photo book", By.ME)

        assertTrue(net.asked.any { "chat/completions" in it.url.toString() })
    }

    @Test fun askedAgainTheWaitingIdeasAreNamedAsOpen() = runBlocking<Unit> {
        project("p1", "Photo book")
        decision("d1", "p1", "Printly")
        val first = maker.make(null, By.ME)

        val again = maker.make("photo book", By.ME)

        assertEquals(emptyList(), again.ids)
        assertEquals(first.ids, again.open)
    }

    @Test fun withAiFailingTheRulesAnswerStands() = runBlocking<Unit> {
        key = "sk-test"
        project("p1", "Photo book")
        decision("d1", "p1", "Printly")
        net.on(CHAT, "Sorry, I can't.", 500)

        val made = maker.make(null, By.ME)

        val only = ideas().single()
        assertEquals(listOf(only.id), made.ids)
        assertTrue(only.id.startsWith("post:decision:"))
        assertEquals(WroteBy.RULES, only.by)
        assertEquals("You decided Printly instead of Inkhouse because matte paper is cheaper. Someone choosing between them would like to know.", only.point)
    }
}
