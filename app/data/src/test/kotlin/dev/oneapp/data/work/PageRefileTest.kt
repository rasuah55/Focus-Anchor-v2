package dev.oneapp.data.work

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
import kotlin.test.assertTrue

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val USUAL = "deepseek/deepseek-v4.1-flash-1214"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PageRefileTest {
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
    private val pages = PageJob(store, http, { job.pageArrived(it) }) { true }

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

    private val pots = "<html><head><title>Clay pots that survive frost</title></head><body><article><p>" +
        "Warm air rises through the stack of the kiln, and the lanterns of the workshop are lit each evening while the clay dries slowly on the racks. " +
        "The potters say the cracks come from drying too fast, so they cover the pots with damp cloth overnight and keep the room steady.</p></article></body></html>"
    private val link = "https://example.com/pots"

    // RO-N1, check 5
    @Test fun aNoteFiledNowhereIsFiledOnceThePageIsThere() = runTest {
        net.on("example.com/pots", pots)
        topic("clay", "Clay pots")
        note("n1", link)
        job.run("n1")
        assertEquals(Filing.NOWHERE, noteRow("n1").filing)
        pages.run()
        assertEquals(listOf("clay"), activeLinks("n1").map { it.toId })
        assertEquals("The page mentions Clay pots", noteRow("n1").filingWhy)
        assertEquals(link, noteRow("n1").text)
    }

    @Test fun aPageReadBeforeTheFilingCountsToo() = runTest {
        net.on("example.com/pots", pots)
        topic("clay", "Clay pots")
        note("n1", link)
        pages.run()
        assertEquals(Filing.WAITING, noteRow("n1").filing)
        job.run("n1")
        assertEquals(listOf("clay"), activeLinks("n1").map { it.toId })
    }

    @Test fun oneIFiledMyselfStays() = runTest {
        net.on("example.com/pots", pots)
        topic("clay", "Clay pots")
        note("n1", link)
        job.run("n1")
        runner.run(Action.FileNote("n1"))
        pages.run()
        assertEquals(emptyList(), activeLinks("n1"))
        assertEquals(Filing.BY_ME, noteRow("n1").filing)
    }

    @Test fun oneWhoseFilingIUndidStays() = runTest {
        net.on("example.com/pots", pots)
        topic("clay", "Clay pots")
        note("n1", link)
        job.run("n1")
        val filed = store.db.logEntry().many(androidx.room.RoomRawQuery("SELECT * FROM log WHERE aboutId = 'n1' AND \"by\" = 'APP'")).single()
        runner.run(Action.UndoEntry(filed.id))
        pages.run()
        assertEquals(emptyList(), activeLinks("n1"))
    }

    @Test fun theAiGetsThePagesWordsMarkedAsOutsideAndOnlyItsPlacesAreTaken() = runTest {
        net.on("example.com/pots", pots)
        project("balcony", "Balcony garden")
        note("n1", link)
        job.run("n1")
        net.on(CHAT, reply(answer(places = "[1]", sure = true, tasks = """[{"text":"Buy cloth","doOn":null,"dueOn":null}]""")))
        pages.run()
        val asked = net.asked.last { "chat/completions" in it.url.toString() }
        assertTrue("<outside n=" in net.bodyOf(asked).replace("\\u003c", "<"))
        assertEquals(listOf("balcony"), activeLinks("n1").map { it.toId })
        assertEquals("The page mentions Balcony garden", noteRow("n1").filingWhy)
        assertEquals(emptyList(), read(Tables.task, "SELECT * FROM task"))
        assertEquals(emptyList(), read(Tables.ask, "SELECT * FROM ask"))
    }

    @Test fun aSensitiveNoteSendsNoPageToTheAi() = runTest {
        net.on("example.com/pots", pots)
        project("balcony", "Balcony garden")
        note("n1", link, sensitive = true)
        job.run("n1")
        pages.run()
        assertEquals(0, aiCalls())
    }
}
