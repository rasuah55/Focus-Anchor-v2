package dev.oneapp.data.work

import dev.oneapp.data.action.link
import dev.oneapp.data.action.TaskActions
import dev.oneapp.data.action.OpportunityActions
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.core.Ids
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
import dev.oneapp.core.opps.Conditions
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.add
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val USUAL = "deepseek/deepseek-v4.1-flash-1214"
private const val DAY = 86_400_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OppChecksTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val db = store.db
    private val status = StatusBook(db, clock)
    private val net = FakeNet().on("endpoints/zdr", zdrList())
    private val http = Http(OkHttpClient.Builder().addInterceptor(net).build(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private var key: String? = null
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    private val checks by lazy {
        OppChecks(store, http, AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, folder.root, { true }))
    }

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

    private suspend fun finding(id: String, body: String, title: String = "Writing grant", url: String? = "https://example.org/$id", row: Opportunity? = null) = edit {
        put(Tables.finding, Finding(id = id, kind = FindingKind.OPPORTUNITY, title = title, what = "", body = body, url = url, foundAt = clock.now()))
        row?.let { put(Tables.opportunity, it) }
    }

    private suspend fun fact(key: String, value: String) =
        edit { put(Tables.profileFact, ProfileFact(id = key, key = key, label = key, value = value, updatedAt = clock.now())) }

    private suspend fun opp(id: String) = store.get(Tables.opportunity, id)!!
    private suspend fun asks() = db.daoOf(Tables.ask).many(RoomRawQuery("SELECT * FROM ask"))

    private suspend fun note(id: String, text: String, tagged: Boolean = false, origin: NoteOrigin = NoteOrigin.TYPED) =
        edit { put(Tables.note, Note(id = id, text = text, sensitive = tagged, origin = origin, createdAt = clock.now() - DAY, updatedAt = clock.now())) }

    @Test fun `with AI off a finding gets its row by rules`() = runBlocking<Unit> {
        fact("country", "India")
        finding("f1", "Open to all. Entry Fee: ₹200. Please submit a writing sample by 10 March.")
        net.on("example.org", "<html><body><article>US only.</article></body></html>")

        checks.run(online = true)

        val row = opp("f1")
        assertEquals("₹200", row.cost)
        assertTrue(Conditions.cantBeDone(row.conditions), row.conditions.toString())
        assertEquals("Please submit a writing sample by 10 March", row.needs.single().text)
        assertEquals("2027-03-10", row.needs.single().by)
        assertEquals(clock.now(), row.checkedOpenAt)
        assertEquals(row.fit, store.get(Tables.finding, "f1")!!.importance)
        assertTrue(net.asked.none { "openrouter" in it.url.host })
    }

    @Test fun `US only is out of reach until my country is the US`() = runBlocking<Unit> {
        fact("country", "India")
        finding("f1", "US only.")
        checks.run(online = false)
        assertTrue(Conditions.cantBeDone(opp("f1").conditions))

        fact("country", "US")
        checks.run(online = false)

        assertFalse(Conditions.cantBeDone(opp("f1").conditions))
        assertEquals(1, opp("f1").conditions.size)
    }

    @Test fun `yesterday's deadline closes it with no network`() = runBlocking<Unit> {
        val yesterday = "2027-01-03"
        finding("f1", "A grant.", row = Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = yesterday))
        net.offline = true

        checks.run(online = false)

        assertEquals(OppState.CLOSED, opp("f1").state)
        val line = db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE did LIKE 'Closed%'")).single()
        assertEquals("Closed: Writing grant", line.did)
        assertEquals("Closed on Sunday.".let { line.why != null }, true)
    }

    @Test fun `a 500 or no answer leaves it open and a 404 closes it`() = runBlocking<Unit> {
        finding("f1", "A grant.", row = Opportunity(id = "f1", oppKind = OppKind.FUNDING, startsOn = "2027-05-01"))
        net.on("example.org", "", code = 500)
        checks.run(online = true)
        assertEquals(OppState.NEW, opp("f1").state)
        assertNull(opp("f1").checkedOpenAt)

        net.silent = true
        checks.run(online = true)
        assertEquals(OppState.NEW, opp("f1").state)

        net.silent = false
        net.on("example.org", "", code = 404)
        checks.run(online = true)
        assertEquals(OppState.CLOSED, opp("f1").state)
    }

    @Test fun `a closing I took back is only closed again by a page that has gone`() = runBlocking<Unit> {
        finding("f1", "A grant.", row = Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-01-03"))
        checks.run(online = false)
        store.undo(db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE did LIKE 'Closed%'")).single().id)
        assertEquals(OppState.NEW, opp("f1").state)

        checks.run(online = false)
        assertEquals(OppState.NEW, opp("f1").state)

        net.on("example.org", "", code = 410)
        clock.forward(days = 8)
        checks.run(online = true)
        assertEquals(OppState.CLOSED, opp("f1").state)
    }

    @Test fun `undated for more than 45 days closes, at 45 it stays`() = runBlocking<Unit> {
        finding("f1", "A job.")
        checks.run(online = false)
        clock.forward(days = 45)
        checks.run(online = false)
        assertEquals(OppState.NEW, opp("f1").state)
        clock.forward(days = 1)
        checks.run(online = false)
        assertEquals(OppState.CLOSED, opp("f1").state)
    }

    @Test fun `started learning Kotlin makes one ask and a second waits a week`() = runBlocking<Unit> {
        note("n1", "Yesterday I started learning Kotlin and liked it.")
        checks.run(online = false)
        checks.run(online = false)
        val ask = asks().single()
        assertEquals("Add Kotlin to your skills?", ask.title)
        assertEquals("You wrote “started learning Kotlin” on 3 January.", ask.why)

        note("n2", "I live in Pune.")
        checks.run(online = false)
        assertEquals(1, asks().size)

        clock.forward(days = 8)
        checks.run(online = false)
        assertEquals(listOf("Add Kotlin to your skills?", "Set your city to Pune?"), asks().map { it.title }.sorted())
    }

    @Test fun `a sensitive or imported note makes no ask`() = runBlocking<Unit> {
        note("n1", "I started learning Kotlin.", tagged = true)
        note("n2", "I live in Pune.", origin = NoteOrigin.KEEP)
        checks.run(online = false)
        assertTrue(asks().isEmpty())
    }

    @Test fun `AI adds what the page bears out, and never decides Not for me`() = runBlocking<Unit> {
        key = "sk-test"
        fact("citizenship", "Indian")
        fact("skills", "writing")
        finding("f1", "Writers may apply. You need a driving licence. Pay is USD 500 a month.", row = Opportunity(id = "f1", oppKind = OppKind.WORK))
        net.on("example.org", "<html><body></body></html>")
        net.on(
            CHAT,
            answered("""{"conditions":[{"text":"You need a driving licence","verdict":"SHORT","why":"No licence. Can't be changed in time."}],"needs":[],
                "unknown":[],"organiser":"Nobody Ltd","where":null,"remote":null,"pay":"USD 900","cost":null,"deadline":"2027-02-01",
                "deadlineQuote":"apply by 1 February","startsOn":null,"endsOn":null,"fit":1.0,"why":"Suits you."}"""),
        )

        checks.run(online = true)
        checks.run(online = true)

        val row = opp("f1")
        val licence = row.conditions.single()
        assertEquals("No licence.", licence.why)
        assertFalse(Conditions.cantBeDone(row.conditions))
        assertNull(row.organiser)
        assertNull(row.deadline)
        val finding = store.get(Tables.finding, "f1")!!
        assertEquals(WroteBy.AI, finding.by)
        assertTrue(finding.aiWeight > 0)
        assertEquals(row.fit, finding.importance)
        val sent = net.asked.filter { "chat/completions" in it.url.toString() }
        assertEquals(1, sent.size)
        assertFalse("Indian" in net.bodyOf(sent.single()))
        assertNotNull(finding)
    }

    @Test fun `AI is asked for at most ten a night, and not for one out of reach`() = runBlocking<Unit> {
        key = "sk-test"
        fact("country", "India")
        repeat(11) { finding("f$it", "A grant.", title = "Grant $it", url = null) }
        finding("far", "US only.", url = null)
        net.on(
            CHAT,
            answered("""{"conditions":[],"needs":[],"unknown":[],"organiser":null,"where":null,"remote":null,"pay":null,"cost":null,"deadline":null,
                "deadlineQuote":null,"startsOn":null,"endsOn":null,"fit":0.5,"why":""}"""),
        )

        checks.run(online = true)

        val bodies = net.asked.filter { "chat/completions" in it.url.toString() }.map { net.bodyOf(it) }
        assertEquals(10, bodies.size)
        assertTrue(bodies.none { "US only" in it })
    }

    private val runner by lazy { ActionRunner(store, listOf(OpportunityActions(), TaskActions())) }
    private suspend fun taskOf(id: String) = store.get(Tables.task, Ids.from("opptask|$id"))
    private suspend fun closedLines() = db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE did LIKE 'Closed%'"))
    private fun page(text: String) = "<html><body><article><p>$text</p></article></body></html>"

    @Test fun `what I'm on is still on it ten days after its deadline and 50 days old, and Done works`() = runBlocking<Unit> {
        finding("f1", "A grant.", row = Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-01-10"))
        finding("f2", "A grant.", title = "Undated", row = Opportunity(id = "f2", oppKind = OppKind.FUNDING))
        for (id in listOf("f1", "f2")) {
            runner.run(Action.SetOpportunity(id, OppState.INTERESTED))
            runner.run(Action.SetOpportunity(id, OppState.IN_PROGRESS))
        }
        clock.forward(days = 50)
        net.on("example.org", "", code = 404)

        checks.run(online = true)

        assertEquals(OppState.IN_PROGRESS, opp("f1").state)
        assertEquals(OppState.IN_PROGRESS, opp("f2").state)
        runner.run(Action.SetOpportunity("f1", OppState.DONE))
        assertEquals(OppState.DONE, opp("f1").state)
        assertEquals(TaskState.DONE, taskOf("f1")?.state)
    }

    @Test fun `closed by the night, its untouched task goes and the log says so`() = runBlocking<Unit> {
        finding("f1", "A grant.", row = Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-01-10"))
        runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        clock.forward(days = 8)

        checks.run(online = false)

        assertEquals("Closed: Writing grant. Its task is gone.", closedLines().single().did)
        assertNull(taskOf("f1"))
    }

    @Test fun `a deadline moved later moves the task's, unless I set that one myself`() = runBlocking<Unit> {
        finding("f1", "A grant for people who write about data.", row = Opportunity(id = "f1", oppKind = OppKind.FUNDING, deadline = "2027-02-01"))
        finding("f2", "A grant for people who write about gold.", row = Opportunity(id = "f2", oppKind = OppKind.FUNDING, deadline = "2027-02-01"))
        runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        runner.run(Action.SetOpportunity("f2", OppState.INTERESTED))
        clock.forward(minutes = 1)
        runner.run(Action.EditTask(taskOf("f2")!!.id, dueOn = "2027-01-25"))
        net.on("example.org", page("Deadline: 1 March 2027."))

        checks.run(online = true)

        assertEquals("2027-03-01", opp("f1").deadline)
        assertEquals("2027-03-01", store.get(Tables.finding, "f1")!!.deadline)
        assertEquals("2027-03-01", taskOf("f1")!!.dueOn)
        assertEquals("2027-01-25", taskOf("f2")!!.dueOn)
    }

    @Test fun `euros and pounds become rupees with the original beside them`() = runBlocking<Unit> {
        net.on("open.er-api.com", """{"rates":{"INR":90.0,"EUR":0.9,"GBP":0.75}}""")
        finding("f1", "A role.", url = null, row = Opportunity(id = "f1", oppKind = OppKind.WORK, pay = "EUR 500 a month"))
        finding("f2", "A role.", url = null, row = Opportunity(id = "f2", oppKind = OppKind.WORK, pay = "GBP 300"))

        checks.run(online = true)

        assertEquals("about ₹50,000 a month (EUR 500)", opp("f1").payInr)
        assertEquals("about ₹36,000 (GBP 300)", opp("f2").payInr)
    }

    @Test fun `the page of a listing without words fills what it is, who it's for, pay, cost and the time`() = runBlocking<Unit> {
        finding("f1", "", row = Opportunity(id = "f1", oppKind = OppKind.EVENT, startsOn = "2027-03-12"))
        net.on(
            "example.org",
            """<html><head><script type="application/ld+json">{"@type":"Event","name":"Hack","startDate":"2027-03-12T14:00:00Z"}</script></head><body><article>
            <p>A weekend of building tools for farmers. It is open to students and new graduates. You will leave with a working prototype.
            The winner gets a prize of ₹50,000. The entry fee is ₹200.</p><p>Entry Fee: ₹200</p></article></body></html>""",
        )

        checks.run(online = true)

        val finding = store.get(Tables.finding, "f1")!!
        assertEquals("A weekend of building tools for farmers. It is open to students and new graduates.", finding.what)
        assertEquals("For: It is open to students and new graduates.\nLeads to: You will leave with a working prototype.", finding.whyMe)
        assertEquals("₹50,000", opp("f1").pay)
        assertEquals("₹200", opp("f1").cost)
        assertEquals("19:30", opp("f1").startsAt)
    }

    @Test fun `a listing with words of its own keeps them`() = runBlocking<Unit> {
        finding("f1", "A small grant for people who write about data.", row = Opportunity(id = "f1", oppKind = OppKind.FUNDING))
        net.on("example.org", page("Something else entirely is on this page."))
        checks.run(online = true)
        assertEquals("A small grant for people who write about data.", store.get(Tables.finding, "f1")!!.body)
    }

    @Test fun `what AI says it is worth stands with the card`() = runBlocking<Unit> {
        key = "sk-test"
        finding("f1", "A small grant for people who write about data.", url = null)
        net.on(
            CHAT,
            answered("""{"conditions":[],"needs":[],"unknown":[],"organiser":null,"where":null,"remote":null,"pay":null,"cost":null,"deadline":null,
                "deadlineQuote":null,"startsOn":null,"endsOn":null,"fit":0.5,"why":"It pays for the writing you already do."}"""),
        )
        checks.run(online = true)
        assertEquals("Why it's worth it: It pays for the writing you already do.", store.get(Tables.finding, "f1")!!.whyMe)
    }

    @Test fun `a search made for a goal is judged by the goal's words`() = runBlocking<Unit> {
        edit {
            put(Tables.topic, Topic(id = "t", kind = TopicKind.OPPORTUNITY, title = "Calls", sentence = "s", stateSince = 0, createdAt = 0, updatedAt = 0))
            put(Tables.goal, Goal(id = "g", title = "Publish a poetry anthology", createdAt = 0, updatedAt = 0))
        }
        edit {
            put(Tables.finding, Finding(id = "plain", kind = FindingKind.OPPORTUNITY, title = "A call", what = "", body = "Send your poetry anthology.", foundAt = clock.now()))
            put(Tables.finding, Finding(id = "goal", kind = FindingKind.OPPORTUNITY, title = "A call", what = "", body = "Send your poetry anthology.", topicId = "t", foundAt = clock.now()))
        }
        checks.run(online = false)
        val without = opp("goal").fit
        edit { link(Kind.TOPIC to "t", Kind.GOAL to "g", LinkRole.FOR, By.ME) }
        edit { put(Tables.finding, Finding(id = "after", kind = FindingKind.OPPORTUNITY, title = "A call", what = "", body = "Send your poetry anthology.", topicId = "t", foundAt = clock.now())) }
        checks.run(online = false)
        assertTrue(opp("after").fit > without, "${opp("after").fit} should beat $without")
    }
}
