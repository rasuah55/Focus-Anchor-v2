package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.mail.Mail
import dev.oneapp.core.mail.MailBox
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import javax.mail.AuthenticationFailedException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MailStepTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val net = FakeNet()
    private val status = StatusBook(store.db, clock)
    private val settings = SettingsBook(store)
    private val http = Http(net.client(), Pacer(RestStore(status), clock) {})
    private var aiKey: String? = null
    private var password = "abcdabcdabcdabcd"
    private val keys = object : Keys {
        override fun get(name: KeyName): String? = when (name) {
            KeyName.MAIL_ADDRESS -> "news@gmail.com"
            KeyName.MAIL_PASSWORD -> password
            KeyName.OPENROUTER -> aiKey
            else -> null
        }
    }
    private val ai by lazy { AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, folder.root, { true }) }

    private val inbox = mutableListOf<Mail>()
    private val spam = mutableListOf<Mail>()
    private var validity = 1L
    private var refuse = false
    private var stopped = false
    private var opened = 0
    private var typed = "1"
    private val box = object : MailBox {
        override fun folders() = listOf("INBOX", "Spam")
        override fun validity(folder: String) = validity
        override fun newAfter(folder: String, uid: Long, since: LocalDate, maxBytes: Long): List<Mail> {
            assertEquals(20_000_000L, maxBytes)
            if (stopped) throw CancellationException("stopped")
            return (if (folder == "INBOX") inbox else spam).filter { it.uid > uid }
        }
    }
    private val step by lazy {
        MailStep(store, status, keys, ai, { typed }) { _, _ ->
            opened++
            if (refuse) throw AuthenticationFailedException("no")
            box
        }
    }

    @After fun close() = store.db.close()

    private fun run() = runBlocking { step.run(StepContext("2027-01-04", clock.now() + 3_600_000, true, clock)) }

    private fun mail(uid: Long, from: String, subject: String, html: String, vararg headers: String) = Mail(
        uid,
        (listOf("From: $from", "Subject: $subject", "Message-ID: <$uid.$subject@x>", "Date: Mon, 4 Jan 2027 06:00:00 +0530",
            "Content-Type: text/html; charset=utf-8") + headers).joinToString("\r\n", postfix = "\r\n\r\n$html").toByteArray(),
    )

    private val threeStories = listOf("Gold rises", "Banks buy", "Rupee falls").joinToString("") {
        "<h2>$it</h2><p>This is a short paragraph about what happened on Monday, with enough words in it.</p><p><a href=\"https://example.com/${it.length}$it\">Read</a></p>"
    }

    private fun <T : KeptRow> rows(table: Table<T>): List<T> = runBlocking { store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}")) }
    private fun items(): List<Item> = runBlocking { store.db.item().many(RoomRawQuery("SELECT * FROM item ORDER BY url")) }

    // I8.1, 1

    @Test fun twoMailsWithOneListIdFromDifferentSendersMakeOneSource() {
        inbox += mail(1, "The Browser <a@browser.com>", "Monday", threeStories, "List-Id: The Browser <list.browser.com>")
        inbox += mail(2, "Robert <b@browser.com>", "Tuesday", "<p>A short note.</p>", "List-Id: <list.browser.com>")
        run()
        val source = rows(Tables.source).single()
        assertEquals("mail:list.browser.com", source.address)
        assertEquals("The Browser", source.title)
        assertEquals(SourceKind.NEWSLETTER, source.kind)
        assertTrue(source.picked)
        assertEquals(listOf("New newsletter: The Browser"), rows(Tables.log).map { it.did })
        assertEquals(2, rows(Tables.page).size)
    }

    // I8.2: items and the page

    @Test fun anIssueBecomesItsItemsAndAPage() {
        inbox += mail(1, "The Browser <a@browser.com>", "Monday", threeStories)
        run()
        val page = rows(Tables.page).single()
        assertEquals("Monday", page.title)
        assertEquals(PageState.OK, page.state)
        assertTrue("## Gold rises" in page.text!!, page.text!!)
        val items = items()
        assertEquals(setOf("Gold rises", "Banks buy", "Rupee falls"), items.map { it.title }.toSet())
        assertTrue(items.all { it.url.startsWith("https://example.com/") && it.transcriptUrl == page.url && it.state == ItemState.NEW })
        assertTrue(items.all { "](" !in it.summary!! })
    }

    // I8.1, 2

    @Test fun aSecondRunAndAReReadAddNothing() {
        inbox += mail(1, "The Browser <a@browser.com>", "Monday", threeStories)
        run()
        run()
        validity = 2 // the server numbered its mails anew, so the last week is read again
        run()
        assertEquals(1, rows(Tables.source).size)
        assertEquals(1, rows(Tables.page).size)
        assertEquals(3, items().size)
        assertEquals(1, rows(Tables.log).size)
    }

    @Test fun aRunCutOffAfterTheNewSenderLosesNothing(): Unit = runBlocking {
        inbox += mail(1, "The Browser <a@browser.com>", "Monday", threeStories)
        run()
        // As it is after a cut: the sender is kept, the issue and the place reached are not.
        store.db.daoOf(Tables.page).erase(rows(Tables.page).single())
        items().forEach { store.db.item().erase(it) }
        store.db.counter().set("mail.uid.INBOX", 0)
        run()
        assertEquals(1, rows(Tables.source).size)
        assertEquals(1, rows(Tables.page).size)
        assertEquals(3, items().size)
    }

    // I8.1, 3

    @Test fun anUnknownSendersMailInSpamIsNotTakenButItsConfirmMailIs() {
        spam += mail(1, "Offers <o@spam.com>", "Big sale", threeStories)
        spam += mail(2, "The Browser <a@browser.com>", "Please confirm your subscription", "<a href=\"https://browser.com/c?1\">Confirm</a>")
        run()
        val source = rows(Tables.source).single()
        assertEquals("The Browser", source.title)
        assertEquals("https://browser.com/c?1", source.confirmUrl)
        assertTrue(items().isEmpty())
        assertTrue(rows(Tables.page).isEmpty())
        assertTrue(net.asked.isEmpty(), "no link in a mail is ever opened")
    }

    @Test fun theFirstIssueClearsTheSignUpAndSoDoFourteenDays() {
        val confirm = "<a href=\"https://browser.com/c\">Confirm</a>"
        inbox += mail(1, "A <a@a.com>", "Please confirm your subscription", confirm)
        inbox += mail(2, "B <b@b.com>", "Please confirm your subscription", confirm)
        run()
        inbox += mail(3, "A <a@a.com>", "Monday", threeStories)
        run()
        assertEquals(listOf("B"), rows(Tables.source).filter { it.confirmUrl != null }.map { it.title })
        clock.forward(days = 14)
        run()
        assertTrue(rows(Tables.source).all { it.confirmUrl == null })
    }

    @Test fun aStoppedSenderAndAnUndoneOneAreLeftAlone(): Unit = runBlocking {
        inbox += mail(1, "A <a@a.com>", "Monday", "<p>A short note.</p>")
        inbox += mail(2, "B <b@b.com>", "Monday", "<p>A short note.</p>")
        run()
        val (a, b) = rows(Tables.source).sortedBy { it.title }
        store.quiet { put(Tables.source, a.copy(state = SourceState.STOPPED)) }
        store.undo(rows(Tables.log).single { it.did == "New newsletter: B" }.id)
        inbox += mail(3, "A <a@a.com>", "Tuesday", threeStories)
        inbox += mail(4, "B <b@b.com>", "Tuesday", threeStories)
        run()
        assertEquals(2, rows(Tables.page).size)
        assertNotNull(rows(Tables.source).single { it.id == b.id }.deletedAt)
    }

    @Test fun theWayToUnsubscribeIsKept() {
        inbox += mail(1, "A <a@a.com>", "Monday", "<p>A short note.</p>", "Authentication-Results: mx.google.com; dkim=pass",
            "List-Unsubscribe: <https://a.com/u>", "List-Unsubscribe-Post: List-Unsubscribe=One-Click")
        run()
        val source = rows(Tables.source).single()
        assertEquals("https://a.com/u", source.home)
        assertEquals("one-click", source.etag)
    }

    @Test fun aLetterThatCannotBeReadIsSaidAndTheNextOneIsStillRead() {
        inbox += Mail(1, "nothing like a mail".toByteArray())
        inbox += mail(2, "A <a@a.com>", "Monday", "<p>A short note.</p>")
        run()
        assertEquals("A letter couldn't be read. It is still unread in the mailbox.", runBlocking { status.get("mail:letter") }?.detail)
        assertEquals(1, rows(Tables.page).size)
    }

    @Test fun aRefusedPasswordIsSaidOnceAndNotTriedAgain() {
        refuse = true
        run()
        run()
        assertEquals(1, opened)
        val said = runBlocking { status.get("mail") }!!
        assertEquals("The mailbox didn't let me in. Check the app password.", said.detail)
        assertEquals(1, said.fails)
        assertEquals("1", runBlocking { status.get("mail:refused") }?.detail, "nothing made from the password is kept")
        refuse = false
        password = "wxyzwxyzwxyzwxyz"
        typed = "2"
        run()
        assertEquals(2, opened)
        assertEquals(true, runBlocking { status.get("mail") }?.ok)
    }

    @Test fun checkItSignsInAndReadsNothing(): Unit = runBlocking {
        inbox += mail(1, "A <a@a.com>", "Monday", "<p>A short note.</p>")
        assertTrue(step.signIn())
        assertEquals(true, status.get("mail")?.ok)
        assertTrue(rows(Tables.source).isEmpty())
        refuse = true
        assertEquals(false, step.signIn())
        assertEquals("The mailbox didn't let me in. Check the app password.", status.get("mail")?.detail)
        run()
        assertEquals(2, opened, "what was refused is not tried again")
    }

    @Test fun aNightThatIsStoppedIsNoFaultOfTheMailbox() {
        stopped = true
        assertFailsWith<CancellationException> { run() }
    }

    @Test fun offlineNothingIsOpened(): Unit = runBlocking {
        step.run(StepContext("2027-01-04", clock.now() + 3_600_000, false, clock))
        assertEquals(0, opened)
        assertNull(status.get("mail"))
    }

    @Test fun aLongLetterTheRulesCannotCutGoesToAiWhichMayOnlyUseItsLinks() {
        val long = "<h2>The week</h2><p>" + "Gold and banks were talked about at length. ".repeat(60) + "<a href=\"https://a.com/one\">more</a></p>"
        val content = """{"items":[{"title":"Gold","text":"Gold was talked about.","link":1,"sponsored":false},""" +
            """{"title":"Banks","text":"Banks were talked about.","link":9,"sponsored":false},{"title":"Ad","text":"Buy this.","link":null,"sponsored":true}]}"""
        net.on("endpoints/zdr", buildJsonObject {
            putJsonArray("data") {
                addJsonObject {
                    put("model_id", "deepseek/deepseek-v4.1-flash-1214"); put("provider_name", "p1"); put("tag", "p1/fp8"); put("status", 0)
                    put("context_length", 64_000); putJsonArray("supported_parameters") { add("structured_outputs") }
                    putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
                }
            }
        }.toString())
        net.on("openrouter.ai/api/v1/chat/completions", buildJsonObject {
            putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
            putJsonObject("usage") { put("cost", 0.001) }
        }.toString())
        aiKey = "sk-test"
        inbox += mail(1, "A <a@a.com>", "Monday", long)
        run()
        val items = items().associateBy { it.title }
        assertEquals(setOf("Gold", "Banks"), items.keys)
        assertEquals("https://a.com/one", items.getValue("Gold").url)
        assertTrue(items.getValue("Banks").url.startsWith("mail:"))
    }

    @Test fun myMailboxAddressIsNotSentToAi() {
        val long = "<p>" + "Gold and banks were talked about at length. ".repeat(60) + "Sent to news@gmail.com. <a href=\"https://a.com/u?e=news%40gmail.com\">Leave</a></p>"
        net.on("endpoints/zdr", """{"data":[{"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"p","tag":"p/fp8","status":0,"context_length":64000,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}""")
        aiKey = "sk-test"
        inbox += mail(1, "A <a@a.com>", "Monday", long)
        run()
        val sent = net.bodyOf(net.asked.single { "chat/completions" in it.url.toString() })
        assertTrue("Gold and banks" in sent && "news@gmail" !in sent && "news%40gmail" !in sent, sent)
    }
}
