package dev.oneapp.data

import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.FakeNet
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Job
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.action.TaskActions
import dev.oneapp.data.action.TaskFromNote
import dev.oneapp.data.action.TopicActions
import dev.oneapp.data.action.UpdateEffects
import dev.oneapp.data.action.link
import dev.oneapp.data.query.SearchBook
import dev.oneapp.data.query.Sensitivity
import dev.oneapp.data.work.BackSummary
import dev.oneapp.data.work.CardStep
import dev.oneapp.data.work.Dig
import dev.oneapp.data.work.FileJob
import dev.oneapp.data.work.JudgeStep
import dev.oneapp.data.work.OppChecks
import dev.oneapp.data.work.OppHunt
import dev.oneapp.data.work.OutsideRun
import dev.oneapp.data.work.Places
import dev.oneapp.data.work.PostMaker
import dev.oneapp.data.work.StepContext
import dev.oneapp.data.work.StudyStep
import dev.oneapp.data.work.TopicCare
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.URLDecoder
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MARK = "zzvault"
private const val DAY = 86_400_000L

/**
 * One phone with a sensitive project "Tax papers" and a sensitive area of topics, or, with [tagged] off, the very same things untagged.
 * Everything of theirs holds [MARK]. The real senders run over it, and what they asked of the internet is read back.
 */
private class Phone(val tagged: Boolean) : AutoCloseable {
    val clock = TestClock("2027-01-04T07:30")
    val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    val net = FakeNet().on("endpoints/zdr", providers()).on("openrouter.ai/api/v1/chat/completions", "none")
    val http = Http(net.client(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private val keys = object : Keys { override fun get(name: KeyName) = "not-a-key-1".takeIf { name == KeyName.OPENROUTER } }
    private val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().noBackupFilesDir, "ai-${System.nanoTime()}")
    val ai = AiDesk(http, keys, money, settings, store, dir, { true })
    private val sensitivity = Sensitivity(store.db)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions(), TaskActions(), TopicActions(ai)))
    private val noPaid = object : SearchMeter {
        override suspend fun freeLeftToday(name: String) = 0
        override suspend fun order(): List<String> = emptyList()
        override suspend fun mayPay(usd: Double) = false
        override suspend fun used(name: String, usd: Double) = 0.0
        override suspend fun down(name: String, why: String?) {}
    }
    private val desk = SearchDesk(http, keys, noPaid, SearchMemoryStore(status), clock)
    private val then = clock.now() - 21 * DAY

    fun step() = StepContext("2027-01-04", clock.now() + 3_600_000, true, clock)

    private fun providers(): String = buildJsonObject {
        putJsonArray("data") {
            repeat(12) { i ->
                addJsonObject {
                    put("model_id", "deepseek/deepseek-v4.1-flash-1214"); put("provider_name", "p$i"); put("tag", "p$i/fp8"); put("status", 0)
                    put("context_length", 64_000); putJsonArray("supported_parameters") { add("structured_outputs") }
                    putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
                }
            }
        }
    }.toString()

    suspend fun setUp() {
        store.write(By.ME, Action.BackUp) {
            did = "Set up a test"
            put(Tables.project, Project(id = "p", title = "Tax papers", purpose = "Refund $MARK", sensitive = tagged, stateSince = then, lastWorkAt = then,
                createdAt = then, updatedAt = then))
            put(Tables.task, Task(id = "k", text = "Send the $MARK form", projectId = "p", state = TaskState.DONE, doneAt = then, createdAt = then, updatedAt = then))
            put(Tables.decision, Decision(id = "d", projectId = "p", choice = "File with Cleartax $MARK", reason = "cheaper than the others", leansOn = listOf("Cleartax"),
                decidedAt = then))
            topic("area", "Money matters", null, tagged)
            topic("t", "Kilns $MARK", "area", false)
        }
    }

    private suspend fun Store.Tx.topic(id: String, title: String, parent: String?, sensitive: Boolean) {
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, parentId = parent, sensitive = sensitive,
            plan = TopicPlan(queries = listOf(PlanQuery("kiln prices")), must = listOf("kiln")), state = TopicState.ACTIVE, stateSince = now,
            nextCheckAt = now, createdAt = now, updatedAt = now))
    }

    /** A finding of the topic under the area, with the source its words came from. */
    private suspend fun finding(id: String, title: String, text: String, kind: FindingKind = FindingKind.NEWS) {
        store.quiet {
            put(Tables.finding, Finding(id = id, kind = kind, title = title, what = text, body = text, topicId = "t", url = "https://example.org/$id",
                foundAt = clock.now(), relevance = 0.8, importance = 0.8, form = Form.ONE_LINE))
            put(Tables.findingSource, FindingSource(id = "s-$id", findingId = id, position = 0, url = "https://example.org/$id",
                canonicalUrl = "https://example.org/$id", title = title, site = "example.org", excerpt = "$title. $text", trust = 3))
        }
    }

    // ---- the senders, one for each AI job

    /** A long note that the rules file in "Tax papers". */
    suspend fun readNote() {
        val text = "Tax papers: $MARK. " + "The receipts for the year are all in the blue folder on the shelf. ".repeat(12)
        runner.run(Action.AddNote(text, id = "n"))
        FileJob(store, runner, ai, Places(store, sensitivity), sensitivity, TaskFromNote(runner, store, settings), UpdateEffects(store, runner, clock), settings).run("n")
    }

    suspend fun postIdeas() {
        store.write(By.ME, Action.BackUp) {
            did = "Added a problem to the project"
            put(Tables.note, Note(id = "m", text = "The $MARK scan came out crooked", updateKind = UpdateKind.PROBLEM, createdAt = clock.now(),
                updatedAt = clock.now()))
            link(Kind.NOTE to "m", Kind.PROJECT to "p", LinkRole.IN, By.ME)
        }
        PostMaker(store, clock, ai, money, settings).make(null, By.ME)
    }

    suspend fun groupLines() {
        finding("a", "Mint sells gold $MARK", "Something happened.")
        finding("b", "Mint buys gold $MARK", "Something happened.")
        DigestBook(store, ai = ai).build("2027-01-04")
    }

    /** A line rules can't place, with the sensitive things there to be listed beside it. */
    suspend fun understand() {
        Assistant(store, settings, runner, ai, SearchBook(store.db, clock), sensitivity).submit("could you sort out something about tax papers and kilns", null)
    }

    suspend fun answer(): AnswerState {
        runner.run(Action.AddNote("The $MARK refund form is in the drawer", id = "q", projectId = "p"))
        return Answers(store, SearchBook(store.db, clock), ai, sensitivity).answer("where is the $MARK refund form?", null, null)
    }

    suspend fun back() = BackSummary(store, ai, status, sensitivity).ask("p")

    suspend fun cards() {
        finding("one", "Kiln news $MARK-one", "Gold rose 3.2% on Monday, the Reserve Bank said.")
        finding("two", "Kiln news $MARK-two", "Silver fell 1.1% on Monday, the Reserve Bank said.")
        CardStep(store, ai, money).rewrite(listOf("one", "two"))
    }

    suspend fun readLong() {
        net.on("cdn.example.org", "Kilns $MARK cost more this year. ".repeat(40), headers = mapOf("Content-Type" to "text/plain"))
        finding("long", "An episode about kilns", "An episode.")
        store.db.item().add(Item(id = "i", url = "https://example.org/long", canonicalUrl = "https://example.org/long", title = "Episode", seenAt = clock.now(),
            transcriptUrl = "https://cdn.example.org/long.txt", findingId = "long"))
        LongReader(store, http, ai, money, RestStore(status)).read("long", asked = true)
    }

    suspend fun dig() {
        net.on("news.google.com", """<?xml version="1.0"?><rss version="2.0"><channel><title>News</title>""" +
            listOf("Kiln prices rise 12% in Mumbai" to "said Acme", "Kiln sales slow to 40 units" to "said Priya Rao", "Kiln demand grows" to "in Pune in 2027")
                .mapIndexed { i, (title, by) ->
                    "<item><title>$title</title><link>https://news.example/a$i</link><description>$title, $by.</description>" +
                        "<pubDate>Mon, 04 Jan 2027 00:30:00 GMT</pubDate></item>"
                }.joinToString("") + "</channel></rss>")
        dugBy().run(Kind.TOPIC, "t", mine = true)
    }

    /** "Dig deeper" on the account a dig wrote, which is headed by the topic's own title. */
    suspend fun digTheAccount() {
        dig()
        dugBy().run(Kind.FINDING, Ids.from("dig|t|2027-01-04"), mine = true)
    }

    private fun dugBy() = Dig(store, desk, RunBook(store.db, clock, status), settings, JudgeStep(store), http, ai, { true })

    suspend fun correctPlan() {
        try {
            runner.run(Action.CorrectTopic("t", "it should feel more the way potters talk among themselves"))
        } catch (e: CantDo) {
            // the pretended AI gives no plan; what was asked of it is what counts here
        }
    }

    suspend fun checkFit() {
        net.on("example.org/grant", "<html><body><article><p>A grant for potters. Open to all. Kilns $MARK welcome. Apply by 10 March.</p></article></body></html>")
        finding("grant", "Potters' grant", "Open to all.", FindingKind.OPPORTUNITY)
        OppChecks(store, http, ai).run(online = true)
    }

    /** A subject on the project and one on the topic, so that both a note and a finding are there to be asked about. */
    suspend fun study() {
        runner.run(Action.AddNote("The $MARK refund came to 4,200 rupees after the second form was sent in.", id = "sn", projectId = "p"))
        finding("sf", "Kiln prices $MARK", "Kilns cost 12% more this year than the year before, $MARK says.")
        store.quiet { put(Tables.finding, get(Tables.finding, "sf")!!.copy(openedAt = now)) }
        store.write(By.ME, Action.BackUp) {
            did = "Added two study subjects"
            put(Tables.studySubject, StudySubject(id = "s1", title = "Refunds", forKind = Kind.PROJECT, forId = "p", createdAt = now))
            put(Tables.studySubject, StudySubject(id = "s2", title = "Kilns", forKind = Kind.TOPIC, forId = "t", createdAt = now))
        }
        StudyStep(store, ai, money, sensitivity).run(step())
    }

    // ---- the searches

    suspend fun searches(): String? {
        // Only a sleeping project has what it leans on checked.
        store.write(By.ME, Action.BackUp) {
            did = "Let the project sleep"
            put(Tables.project, get(Tables.project, "p")!!.copy(state = ProjectState.ASLEEP))
        }
        OutsideRun(store, desk, JudgeStep(store), settings, status, sensitivity, { true }).run(step())
        val watch = TopicCare(store, settings, sensitivity) { action, by, why -> runner.run(action, by, why) }.offerWatch("p")
        OppHunt(store, http, desk, status).look()
        return watch
    }

    // ---- what left

    /** The bodies of the requests to AI, with the job each was for. */
    fun asked(): List<Pair<String, String>> = net.asked.filter { "chat/completions" in it.url.toString() }.map { request ->
        val body = net.bodyOf(request)
        Jobs.all.single { "\"name\":\"${it.id}\"" in body }.id to body
    }

    /** Everything that went anywhere but to AI: address and body, readable. */
    fun searched(): List<String> = net.asked.filter { "openrouter.ai" !in it.url.host }
        .map { URLDecoder.decode(it.url.toString(), "UTF-8") + " " + net.bodyOf(it) }

    /** How many providers are marked as having been given something sensitive. */
    suspend fun sensitiveMarks(): Int = status.all().first().count { it.id.startsWith("ai:sensitive:") }

    override fun close() = store.db.close()
}

private fun <T> phone(tagged: Boolean, block: suspend Phone.() -> T): T = Phone(tagged).use { phone ->
    runBlocking {
        phone.setUp()
        phone.block()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SensitiveStaysTest {
    /** Jobs that are never given a sensitive thing without a yes: with the tag on, nothing of it leaves at all. */
    private val never: Map<String, suspend Phone.() -> Unit> = mapOf(
        "read_note" to { readNote() },
        "post_ideas" to { postIdeas() },
        "group_lines" to { groupLines() },
        "understand" to { understand() },
        "answer" to { answer(); Unit },
        "back" to { back() },
        "study_cards" to { study() },
    )

    /** Jobs that may have it, one thing at a time and marked, so that no provider gets two in a row. */
    private val alone: Map<String, suspend Phone.() -> Unit> = mapOf(
        "write_card" to { cards() },
        "read_long" to { readLong() },
        "write_account" to { dig() },
        "plan_topic" to { correctPlan() },
        "check_fit" to { checkFit() },
    )

    /** Jobs this test doesn't run, and why. */
    private val elsewhere = mapOf(
        "next_queries" to "below: never for a sensitive topic",
        "split_issue" to "its input is a newsletter, nothing I tagged",
        "split_task" to "in :app, TasksScreenTest.aSensitiveTaskGivesTheThreeStepsAndUseAiGivesTheAiSteps",
    )

    @Test fun everyJobHasItsLineHere() {
        assertEquals(Jobs.all.map { it.id }.sorted(), (never.keys + alone.keys + elsewhere.keys).sorted(),
            "a new job: say what it does with something sensitive")
    }

    /** Read from the code, so a job that gets a sender, or a second one, is noticed. */
    @Test fun everyPlaceThatAsksAiIsKnown() {
        val jobs = Jobs::class.java.declaredFields.filter { it.type == Job::class.java }
            .associate { it.name to (it.apply { isAccessible = true }.get(Jobs) as Job<*>).id }
        val asks = listOf("../app/src/main", "src/main").flatMap { File(it).walk().filter { f -> f.extension == "kt" }.toList() }.flatMap { file ->
            val text = file.readText()
            jobs.filterKeys { Regex("""\bJobs\.$it\b""").containsMatchIn(text) }.values.map { "${file.name} $it" }
        }
        assertEquals(KNOWN_SENDERS.sorted(), asks.sorted(), "a new sender: run it in this test over sensitive things, then list it")
    }

    @Test fun whatIsNeverShownToAiDoesNotLeave() {
        for ((job, send) in never) {
            phone(tagged = true) {
                send()
                val gone = (asked().map { it.second } + searched()).filter { MARK in it }
                assertTrue(gone.isEmpty(), "$job sent something sensitive: $gone")
            }
            // Untagged the same things do go, so the silence above is the tag's doing.
            phone(tagged = false) {
                send()
                assertTrue(asked().any { it.first == job && (MARK in it.second || job == "understand" && "Tax papers" in it.second) },
                    "$job was not asked with the same things untagged: ${asked().map { it.first }}")
            }
        }
    }

    @Test fun whatMayGoGoesAloneAndMarked() {
        for ((job, send) in alone) {
            phone(tagged = true) {
                send()
                val mine = asked().filter { it.first == job }
                assertTrue(mine.isNotEmpty(), "$job was not asked: ${asked().map { it.first }}")
                assertTrue(sensitiveMarks() > 0, "$job went without sensitive = true")
                assertTrue(mine.none { "$MARK-one" in it.second && "$MARK-two" in it.second }, "$job took two sensitive things in one request")
                assertTrue(mine.none { "PROJECTS\\n" in it.second }, "$job named projects beside it")
            }
            phone(tagged = false) {
                send()
                if (job == "write_card") assertTrue(asked().any { "$MARK-one" in it.second && "$MARK-two" in it.second }, "untagged they go together")
                assertEquals(0, sensitiveMarks(), "$job is marked without any tag")
            }
        }
    }

    @Test fun aSensitiveTopicIsDugByItsPlanWordsOnly() {
        phone(tagged = true) {
            dig()
            assertTrue(searched().any { "kiln prices" in it }, searched().toString())
            assertTrue(searched().none { MARK in it }, "the title was searched for: ${searched()}")
            assertTrue(asked().none { it.first == "next_queries" }, "AI is not asked what to search for")
        }
        phone(tagged = true) {
            digTheAccount()
            assertEquals(2, store.db.appQueries().runs(RunKind.DIG, "2027-01-04").size, "the account was there to be dug")
            assertTrue(searched().none { MARK in it }, "the account's title was searched for: ${searched()}")
        }
        phone(tagged = false) {
            dig()
            assertTrue(searched().any { MARK in it }, searched().toString())
            assertTrue(asked().any { it.first == "next_queries" })
        }
    }

    /** C3.2, 2. */
    @Test fun aLongNoteThatRulesFileInTaxPapersMakesNoRequest() {
        phone(tagged = true) {
            readNote()
            assertTrue(net.asked.isEmpty(), net.asked.map { it.url }.toString())
            assertTrue(Sensitivity(store.db).of(Kind.NOTE, "n"), "the rules filed it in Tax papers")
        }
    }

    /** C3.2, 3. */
    @Test fun noSearchForATaggedProjectHoldsItsName() {
        phone(tagged = true) {
            assertNull(searches(), "a sensitive project is offered no watch")
            assertTrue(searched().none { "tax papers" in it.lowercase() || MARK in it || "Cleartax" in it }, searched().toString())
        }
        // Untagged, its decision is checked outside: the searches above did run.
        phone(tagged = false) {
            searches()
            assertTrue(searched().any { "Cleartax" in it }, searched().toString())
        }
    }

    private companion object {
        /** "File.kt job_id" of every mention of a job in :app and :data. */
        val KNOWN_SENDERS = listOf(
            "AfterLook.kt write_account", "AiDesk.kt group_lines", "Answers.kt answer", "Assistant.kt understand",
            // Named there for the price of a dig only.
            "Assistant.kt next_queries", "Assistant.kt write_account",
            "BackSummary.kt back", "CardStep.kt write_card", "Dig.kt next_queries", "Dig.kt write_account", "DigestBook.kt group_lines",
            "FileJob.kt read_note", "LongReader.kt read_long", "MailStep.kt split_issue", "OppChecks.kt check_fit", "PostMaker.kt post_ideas",
            "Redo.kt write_card", "StudyStep.kt study_cards", "TasksModel.kt split_task", "TopicActions.kt plan_topic",
        )
    }
}
