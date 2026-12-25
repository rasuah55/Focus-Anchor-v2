package dev.oneapp.data.work

import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.DAY_MS as DAY
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.Sensitivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** P2.1: "In short", asked once for what a project is, checked, and never for a sensitive one without my yes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackSummaryTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet().on("endpoints/zdr", providers())
    private val http = Http(net.client(), Pacer(RestStore(status), clock) { })
    private var key: String? = "sk-test"
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    private val settings = SettingsBook(store)
    private val ai = AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store,
        File(ApplicationProvider.getApplicationContext<android.content.Context>().noBackupFilesDir, "ai"), { true })
    private val back = BackSummary(store, ai, status, Sensitivity(store.db))

    @After fun close() = store.db.close()

    private fun providers() = buildJsonObject {
        putJsonArray("data") {
            addJsonObject {
                put("model_id", "deepseek/deepseek-v4.1-flash-1214"); put("provider_name", "p"); put("tag", "p/fp8"); put("status", 0); put("context_length", 64_000)
                putJsonArray("supported_parameters") { add("structured_outputs") }
                putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
            }
        }
    }.toString()

    private fun answer(leftOff: String = "You lined the planters.", next: String? = "Buy soil", purpose: String? = null) {
        val content = buildJsonObject { put("leftOff", leftOff); put("next", next); put("nextIsGuess", true); put("purpose", purpose) }.toString()
        net.on("chat/completions", buildJsonObject {
            putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
            putJsonObject("usage") { put("cost", 0.001) }
        }.toString())
    }

    private fun sent() = net.asked.filter { "chat/completions" in it.url.toString() }.map { net.bodyOf(it) }

    /** A project left alone since [days] ago, with one finished task. */
    private suspend fun project(days: Long = 21, sensitive: Boolean = false) {
        val then = clock.now() - days * DAY
        store.db.daoOf(Tables.project).add(Project(id = "p", title = "Balcony garden", stateSince = then, lastWorkAt = then, sensitive = sensitive,
            createdAt = then, updatedAt = then))
        store.db.daoOf(Tables.task).add(Task(id = "t", text = "Line the planters", projectId = "p", state = TaskState.DONE, doneAt = then,
            createdAt = then, updatedAt = then))
    }

    @Test fun withoutAiThereAreOnlyTheRulesLines() = runBlocking {
        key = null
        project()
        back.ask("p")
        assertEquals(InShort(), back.show("p"))
        assertTrue(sent().isEmpty())
    }

    @Test fun leavingThePageWhileItIsAskedKeepsTheAnswer() = runBlocking {
        val asked = CountDownLatch(1)
        val answered = CountDownLatch(1)
        val slow = net.client().newBuilder().apply {
            interceptors().add(0, Interceptor { chain ->
                if ("chat/completions" in chain.request().url.toString()) {
                    asked.countDown()
                    answered.await(5, TimeUnit.SECONDS)
                }
                chain.proceed(chain.request())
            })
        }.build()
        val http = Http(slow, Pacer(RestStore(status), clock) { })
        val ai = AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, File("build/tmp/ai-left"), { true })
        project()
        answer()
        val page = launch(Dispatchers.Default) { BackSummary(store, ai, status, Sensitivity(store.db)).ask("p") }
        assertTrue(asked.await(5, TimeUnit.SECONDS))
        page.cancel()
        answered.countDown()
        page.join()
        assertEquals("You lined the planters.", back.show("p").block?.leftOff)
    }

    @Test fun anInventedNumberIsDropped() = runBlocking {
        project()
        answer(leftOff = "You lined the planters. You spent 450 rupees.", next = "Order 9 bags", purpose = "Grow herbs.")
        back.ask("p")
        val block = back.show("p").block!!
        assertEquals("You lined the planters.", block.leftOff)
        assertNull(block.next)
        assertEquals("Grow herbs.", block.purpose)
    }

    @Test fun unchangedAsksOnceAlsoAfterAWakeAndAChangeAsksAgain() = runBlocking {
        project()
        answer()
        back.ask("p")
        back.ask("p")
        assertEquals(1, sent().size)
        assertEquals("Buy soil", back.show("p").block?.next)
        assertTrue("Line the planters" in sent().single())
        // Waking and going to sleep change the row, not the project; a day passing doesn't either.
        clock.forward(days = 1)
        val row = store.get(Tables.project, "p")!!
        store.db.daoOf(Tables.project).change(row.copy(state = ProjectState.ASLEEP, stateSince = clock.now(), updatedAt = clock.now()))
        back.ask("p")
        assertEquals(1, sent().size)
        store.db.daoOf(Tables.task).change(store.get(Tables.task, "t")!!.copy(text = "Line the big planters", updatedAt = clock.now()))
        back.ask("p")
        assertEquals(2, sent().size)
    }

    @Test fun aChangeOutsideAsksAgainAndIsNotSent() = runBlocking {
        project(days = 70)
        status.ok("outside:p")
        store.db.daoOf(Tables.decision).add(Decision(id = "d", projectId = "p", choice = "GreenDrop", decidedAt = clock.now() - 80 * DAY))
        answer()
        back.ask("p")
        store.db.daoOf(Tables.finding).add(Finding(id = "f", kind = FindingKind.NEWS, title = "Kit discontinued", what = "It is gone.", foundAt = clock.now()))
        store.db.daoOf(Tables.link).add(Link(id = "c", fromKind = Kind.FINDING, fromId = "f", toKind = Kind.DECISION, toId = "d", role = LinkRole.CHANGES,
            createdAt = clock.now()))
        back.ask("p")
        assertEquals(2, sent().size)
        assertFalse(sent().any { "discontinued" in it || "Nothing you rely on" in it })
    }

    @Test fun anEndedProjectAndABareNameAskNothing() = runBlocking {
        project()
        answer()
        store.db.daoOf(Tables.project).change(store.get(Tables.project, "p")!!.copy(state = ProjectState.FINISHED))
        back.ask("p")
        val then = clock.now() - 21 * DAY
        store.db.daoOf(Tables.project).add(Project(id = "bare", title = "Sell prints", stateSince = then, lastWorkAt = then, sensitive = true,
            createdAt = then, updatedAt = then))
        back.ask("bare", yes = true)
        assertFalse(back.show("bare").offer)
        assertTrue(sent().isEmpty())
    }

    @Test fun aLinkIsRemovedALongTextCutAndAnEmptyBlockHidden() = runBlocking {
        project()
        val long = (1..40).joinToString(" ") { "word" }
        answer(leftOff = "You lined the planters. See https://soil.example/buy now. Then $long.", next = null)
        back.ask("p")
        assertEquals("You lined the planters.", back.show("p").block?.leftOff)
        store.db.daoOf(Tables.task).change(store.get(Tables.task, "t")!!.copy(text = "Paint the rail"))
        answer(leftOff = "You spent 450 rupees.", next = null)
        back.ask("p")
        assertEquals(2, sent().size)
        assertNull(back.show("p").block)
    }

    @Test fun aStepDoneSinceIsNotSentAsTheStep() = runBlocking {
        project()
        val then = clock.now() - 40 * DAY
        store.db.daoOf(Tables.project).change(store.get(Tables.project, "p")!!.copy(nextStep = "Line the planters", nextStepAt = then))
        answer()
        back.ask("p")
        // The prompt names NEXT_STEP too; the input has it as a heading of its own.
        assertFalse("NEXT_STEP\\n" in sent().single())
        store.db.daoOf(Tables.project).change(store.get(Tables.project, "p")!!.copy(nextStep = "Sow the basil", nextStepAt = clock.now()))
        back.ask("p")
        assertTrue("NEXT_STEP\\nSow the basil" in sent().last())
    }

    @Test fun aSensitiveTasksWordsStayAtHomeAsTheStepToo() = runBlocking {
        project()
        val then = clock.now() - 21 * DAY
        store.db.daoOf(Tables.note).add(Note(id = "n", text = "Rest", sensitive = true, createdAt = then, updatedAt = then))
        store.db.daoOf(Tables.task).add(Task(id = "s", text = "call the clinic", projectId = "p", fromKind = Kind.NOTE, fromId = "n", createdAt = then, updatedAt = then))
        store.db.daoOf(Tables.project).change(store.get(Tables.project, "p")!!.copy(nextStep = "call the clinic", nextStepAt = then))
        answer()
        back.ask("p")
        assertFalse("clinic" in sent().single())
    }

    @Test fun aStepFromTheRulesLeavesAisStepOut() = runBlocking {
        project()
        store.db.daoOf(Tables.task).add(Task(id = "o", text = "Order soil", projectId = "p", createdAt = clock.now(), updatedAt = clock.now()))
        answer(next = "Buy pots")
        back.ask("p")
        assertNull(back.show("p").block?.next)
    }

    @Test fun thirteenDaysAreTooFew() = runBlocking {
        project(days = 13)
        answer()
        back.ask("p")
        assertTrue(sent().isEmpty())
        clock.forward(days = 1)
        back.ask("p")
        assertEquals(1, sent().size)
    }

    @Test fun aSensitiveProjectWaitsForMyYes() = runBlocking {
        project(sensitive = true)
        answer()
        back.ask("p")
        assertTrue(sent().isEmpty())
        assertTrue(back.show("p").offer)
        key = null
        assertFalse(back.show("p").offer)
        key = "sk-test"
        back.ask("p", yes = true)
        assertEquals(1, sent().size)
        assertFalse(back.show("p").offer)
    }

    @Test fun whatCameFromASensitiveNoteStaysAtHome() = runBlocking {
        project()
        val then = clock.now() - 21 * DAY
        store.db.daoOf(Tables.note).add(Note(id = "n", text = "Next: call the clinic", sensitive = true, createdAt = then, updatedAt = then))
        store.db.daoOf(Tables.link).add(Link(id = "l", fromKind = Kind.NOTE, fromId = "n", toKind = Kind.PROJECT, toId = "p", role = LinkRole.IN, createdAt = then))
        store.db.daoOf(Tables.decision).add(Decision(id = "d", projectId = "p", choice = "Sunrise clinic", noteId = "n", decidedAt = then))
        store.db.daoOf(Tables.project).change(store.get(Tables.project, "p")!!.copy(nextStep = "call the clinic", nextStepAt = then))
        answer()
        back.ask("p")
        assertFalse("clinic" in sent().single())
    }

    @Test fun aSensitiveNoteStaysAtHome() = runBlocking {
        project()
        val then = clock.now() - 21 * DAY
        store.db.daoOf(Tables.note).add(Note(id = "n", text = "The clinic said to rest", sensitive = true, createdAt = then, updatedAt = then))
        store.db.daoOf(Tables.link).add(Link(id = "l", fromKind = Kind.NOTE, fromId = "n", toKind = Kind.PROJECT, toId = "p", role = LinkRole.IN, createdAt = then))
        answer()
        back.ask("p")
        assertFalse("clinic" in sent().single())
    }
}
