package dev.oneapp.data.work

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import okio.Buffer
import dev.oneapp.data.action.ProjectActions
import kotlin.test.assertFails
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.notes.scores
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.action.TaskActions
import dev.oneapp.data.action.TaskFromNote
import dev.oneapp.data.action.UpdateEffects
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val USUAL = "deepseek/deepseek-v4.1-flash-1214"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileJobTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-04T10:00")
    private val store: Store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet().on("endpoints/zdr", providers()).on(CHAT, reply(answer()))
    private val http = Http(net.client(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private val keys = object : Keys { override fun get(name: KeyName) = "sk-test".takeIf { name == KeyName.OPENROUTER } }
    private val ai by lazy { AiDesk(http, keys, money, settings, store, folder.root, { true }) }
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions(), TaskActions()))
    private val sensitivity = Sensitivity(store.db)
    private val job by lazy { FileJob(store, runner, ai, Places(store, sensitivity), sensitivity, TaskFromNote(runner, store, settings), UpdateEffects(store, runner, clock), settings) }

    @After fun close() = store.db.close()

    private fun providers(): String = """{"data":[{"model_id":"$USUAL","provider_name":"p1","tag":"p1/fp8","status":0,"context_length":64000,
        "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}"""

    /** The model's answer, as JSON text, in the shape of the read_note job. */
    private fun answer(places: String = "[]", sure: Boolean = false, why: String = "No clear place", kind: String = "NONE", tasks: String = "[]"): String =
        """{"places":$places,"sure":$sure,"why":"$why","kind":"$kind","tasks":$tasks,"decision":null,"summary":null}"""

    private fun reply(content: String): String = buildJsonObject {
        putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
        putJsonObject("usage") { put("cost", 0.001) }
    }.toString()

    private fun aiCalls() = net.asked.count { "chat/completions" in it.url.toString() }

    private suspend fun setup(block: suspend Store.Tx.() -> Unit) = store.write(By.ME, Action.BackUp) { did = "Set up a test"; block() }

    private suspend fun project(id: String, title: String) = setup {
        put(Tables.project, Project(id = id, title = title, stateSince = 0, lastWorkAt = 0, createdAt = clock.now(), updatedAt = clock.now()))
    }

    private suspend fun topic(id: String, title: String) = setup {
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = "", stateSince = 0, createdAt = clock.now(), updatedAt = clock.now()))
    }

    private suspend fun <T : KeptRow> read(table: Table<T>, sql: String, vararg args: String): List<T> {
        var out = emptyList<T>()
        store.quiet { out = many(table, sql, *args) }
        return out
    }

    private suspend fun note(id: String, text: String, sensitive: Boolean = false, projectId: String? = null) {
        runner.run(Action.AddNote(text, id = id, sensitive = sensitive, projectId = projectId))
    }

    private suspend fun noteRow(id: String): Note = assertNotNull(store.get(Tables.note, id))

    private suspend fun activeLinks(noteId: String): List<Link> =
        read(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND state = 'ACTIVE' AND deletedAt IS NULL", noteId)

    @Test fun aNoteThatNamesAProjectIsFiledBySureRuleAndSendsNothingToAi() = runTest {
        project("photo", "Photo book")
        note("n1", "Paper for the photo book: 170 g, matte")
        job.run("n1")
        val n = noteRow("n1")
        assertEquals(Filing.SURE, n.filing)
        assertEquals("Mentions Photo book", n.filingWhy)
        assertEquals(listOf("photo"), activeLinks("n1").map { it.toId })
        assertEquals(0, aiCalls())
    }

    @Test fun aSensitiveNoteSendsNothingToTheAi() = runTest {
        note("n1", "Compared two printers, the cheaper one is fine", sensitive = true)
        job.run("n1")
        assertEquals(0, aiCalls())
        assertEquals(Filing.NOWHERE, noteRow("n1").filing)

        // The same words, not sensitive: the AI is asked, so the test above is not empty.
        note("n2", "Compared two printers, the cheaper one is fine")
        job.run("n2")
        assertEquals(1, aiCalls())
    }

    @Test fun anAnswerFromTheAiFilesANoteTheRulesLeftOpen() = runTest {
        project("photo", "Photo book")
        net.on(CHAT, reply(answer(places = "[1]", sure = true, why = "Talks about printers for the book", kind = "PROGRESS")))
        note("n1", "Compared two printers, the cheaper one is fine")
        job.run("n1")
        val n = noteRow("n1")
        assertEquals(Filing.SURE, n.filing)
        assertEquals("Talks about printers for the book", n.filingWhy)
        assertEquals(UpdateKind.PROGRESS, n.updateKind)
        assertEquals(listOf("photo"), activeLinks("n1").map { it.toId })
    }

    @Test fun runningTwiceAddsNoSecondTaskOrAsk() = runTest {
        project("photo", "Photo book")
        note("n1", "Paper for the photo book: 170 g, matte\nTodo: order the paper")
        job.run("n1")
        // As if the job had been killed before it filed the note: nothing is filed yet, so the tasks are done again.
        val link = activeLinks("n1").single()
        store.write(By.ME, Action.BackUp) { did = "Put a note back to waiting"; put(Tables.note, noteRow("n1").copy(filing = Filing.WAITING)); bin(Tables.link, link) }
        job.run("n1")
        assertEquals(1, read(Tables.ask, "SELECT * FROM ask WHERE kind = ?", AskKind.ADD_TASK.name).size)
        assertEquals(0, read(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL").size)
    }

    @Test fun aLineOnAFindingIsFiledUnderItsTopicAndWritesASignal() = runTest {
        topic("kilns", "Kilns")
        setup { put(Tables.finding, Finding(id = "f1", kind = FindingKind.NEWS, title = "Kiln prices rise", what = "Prices rose.", foundAt = clock.now(), topicId = "kilns")) }
        runner.run(Action.AddNote("Asked the maker about the glaze", aboutKind = Kind.FINDING, aboutId = "f1", id = "n1"))
        val signals = read(Tables.signal, "SELECT * FROM signal WHERE kind = ? AND itemId = ?", SignalKind.ADDED_LINE.name, "f1")
        assertEquals(listOf("kilns"), signals.map { it.topicId })
        assertEquals(listOf("kilns"), activeLinks("n1").map { it.toId })
    }

    @Test fun twoPrinterNotesMadeByMeMakeTheProjectTheBestScoreForAThirdOne() = runTest {
        project("photo", "Photo book")
        project("garden", "Garden beds")
        note("n1", "Laser printers print the proof sharp", projectId = "photo")
        note("n2", "Ink for the printers costs more than I thought", projectId = "photo")
        val places = Places(store, sensitivity).all().map { it.place }
        val ranked = scores("Compared two printers, the cheaper one is fine", emptyList(), places, clock.now())
        assertEquals(listOf("photo"), ranked.map { it.id })
    }

    @Test fun withFilingOffNothingIsFiledAndNothingIsSent() = runTest {
        project("photo", "Photo book")
        setup { put(Tables.setting, SettingRow(Settings.aloneFile.key, Settings.aloneFile.write("off"))) }
        note("n1", "Paper for the photo book: 170 g, matte")
        job.run("n1")
        assertEquals(Filing.NOWHERE, noteRow("n1").filing)
        assertEquals(emptyList(), activeLinks("n1"))
        assertEquals(0, aiCalls())
    }

    @Test fun theSameTaskInTheAisSpellingIsNotAskedTwice() = runTest {
        net.on(CHAT, reply(answer(tasks = "[{\"text\":\"Order the paper.\",\"doOn\":null,\"dueOn\":null}]")))
        note("n1", "Todo: order the paper")
        job.run("n1")
        val tasks = read(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL")
        val asks = read(Tables.ask, "SELECT * FROM ask WHERE kind = ?", AskKind.ADD_TASK.name)
        assertEquals(1, tasks.size + asks.size)
    }

    @Test fun lookAgainLeavesANoteTheNewPlaceHasNothingToDoWith() = runTest {
        project("photo", "Photo book")
        note("n1", "Paper for the photo book: 170 g, matte")
        val row = noteRow("n1")
        setup { put(Tables.note, row.copy(filing = Filing.UNSURE)) }
        store.db.run().add(Run(id = "r1", kind = RunKind.NIGHT, day = "2027-01-04", startedAt = clock.now() + 1, finishedAt = clock.now() + 2))
        clock.forward(minutes = 60)
        topic("kilns", "Kilns")
        job.lookAgain()
        assertEquals(Filing.UNSURE, noteRow("n1").filing)
        assertEquals(emptyList(), activeLinks("n1"))
    }

    @Test fun lookAgainMovesAnOpenNoteAndLeavesOneIFiledAlone() = runTest {
        topic("binding", "Bookbinding")
        note("open", "Paper for the photo book: 170 g, matte")
        job.run("open")
        assertEquals(Filing.NOWHERE, noteRow("open").filing)
        note("mine", "Photo book: glue for the spine")
        runner.run(Action.FileNote("mine", topicIds = listOf("binding"), filing = Filing.BY_ME))
        project("photo", "Photo book")

        job.lookAgain()

        val open = noteRow("open")
        assertEquals(Filing.SURE, open.filing)
        assertEquals("Mentions Photo book", open.filingWhy)
        assertEquals(listOf("photo"), activeLinks("open").map { it.toId })
        assertEquals(Filing.BY_ME, noteRow("mine").filing)
        assertEquals(listOf("binding"), activeLinks("mine").map { it.toId })
    }

    @Test fun lookAgainDoesNotMoveANoteAgainAfterITookTheMoveBack() = runTest {
        note("open", "Paper for the photo book: 170 g, matte")
        job.run("open")
        project("photo", "Photo book")
        job.lookAgain()
        var log = ""
        store.quiet { log = many(Tables.log, "SELECT * FROM log WHERE action LIKE '{\"type\":\"file_note\"%' ORDER BY rev DESC").first().id }
        runner.run(Action.UndoEntry(log))
        job.lookAgain()
        assertEquals(emptyList(), activeLinks("open"))
    }

    @Test fun aFilingITookBackIsNotDoneAgain() = runTest {
        project("p1", "Photo book")
        val id = runner.run(Action.AddNote("Photo book: order the paper")).ids.single()
        job.run(id)
        var log = ""
        store.quiet { log = many(Tables.log, "SELECT * FROM log WHERE action LIKE '{\"type\":\"file_note\"%'").single().id }
        runner.run(Action.UndoEntry(log))
        job.run(id)
        var links = 0
        store.quiet { links = many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND deletedAt IS NULL", id).size }
        assertEquals(0, links)
    }

    @Test fun aJobCutOffBetweenFilingAndItsUpdateDoesBothTheNextTime() = runTest {
        project("photo", "Photo book")
        note("n1", "Photo book: going with matte paper instead of gloss")
        // It stops right where the decision is written: this runner has nobody for it.
        assertFails { job.run("n1") }
        assertEquals(Filing.WAITING, noteRow("n1").filing)

        val full = ActionRunner(store, listOf(NoteActions(), ProjectActions(), CommonActions(), TaskActions()))
        FileJob(store, full, ai, Places(store, sensitivity), sensitivity, TaskFromNote(full, store, settings), UpdateEffects(store, full, clock), settings).run("n1")
        assertEquals(Filing.SURE, noteRow("n1").filing)
        assertEquals(listOf("matte paper"), read(Tables.decision, "SELECT * FROM decision WHERE deletedAt IS NULL").map { it.choice })
    }

    @Test fun aProjectMadeFromASensitiveNoteIsNotNamedInTheRequestForAnotherNote() = runTest {
        project("photo", "Photo book")
        note("n1", "Tax papers, the notice about last year", sensitive = true)
        val made = ActionRunner(store, listOf(ProjectActions())).run(Action.AddProject("Tax papers", madeFromKind = Kind.NOTE, madeFromId = "n1"))
        assertEquals("Started Tax papers. Sensitive, like the note.", made.line)
        note("n2", "Compared two printers, the cheaper one is fine")
        job.run("n2")
        val body = Buffer().also { net.asked.single { "chat/completions" in it.url.toString() }.body!!.writeTo(it) }.readUtf8()
        assertTrue("Photo book" in body, body)
        assertFalse("Tax papers" in body, body)
    }
}
