package dev.oneapp.app.ui.following

import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.KeyVault
import dev.oneapp.app.phone.SecretBox
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.mail.Mail
import dev.oneapp.core.mail.MailBox
import dev.oneapp.core.model.Page
import dev.oneapp.core.model.Source
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.model.SourceState
import dev.oneapp.core.model.Tables
import dev.oneapp.core.net.KeyName
import dev.oneapp.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import javax.mail.AuthenticationFailedException
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the screens of this area do, over the real handlers and the real database; only the phone and the internet are pretended. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FollowingModelsTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2026-12-22T09:00")
    private val net = FakeNet()
    private var online = true
    private var refuse = false
    private var opened = 0
    private val box = object : MailBox {
        override fun folders() = listOf("INBOX")
        override fun validity(folder: String) = 1L
        override fun newAfter(folder: String, uid: Long, since: LocalDate, maxBytes: Long): List<Mail> = emptyList()
    }
    private val sealing = object : SecretBox {
        override fun seal(plain: ByteArray) = plain.reversedArray()
        override fun open(sealed: ByteArray) = sealed.reversedArray()
    }
    private val graph by lazy {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        object : AppGraph(context, clock, Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build(), net.client()) {
            override val keys by lazy { KeyVault(folder.newFolder("keys"), sealing) }
            override val connected: () -> Boolean = { online }
            override val mailBox: (String, String) -> MailBox = { _, _ ->
                opened++
                if (refuse) throw AuthenticationFailedException("no")
                box
            }
        }
    }
    private val links = mutableListOf<String>()
    private val copied = mutableListOf<String>()

    @Before fun main() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { graph.db.close(); Dispatchers.resetMain() }

    private fun <T> StateFlow<T>.until(what: (T) -> Boolean): T = runBlocking { withTimeout(10_000) { first(what) } }
    private fun newsletters() = NewsletterModel(graph, { links += it }, { copied += it })

    private fun letter(id: String = "n1", home: String? = "https://browser.example/u", etag: String? = null, confirm: String? = null) = runBlocking {
        graph.store.quiet {
            put(Tables.source, Source(id = id, kind = SourceKind.NEWSLETTER, title = "The Browser", address = "mail:$id", picked = true, createdAt = clock.now(),
                home = home, etag = etag, confirmUrl = confirm))
        }
    }

    private fun source(id: String = "n1") = runBlocking { graph.store.get(Tables.source, id)!! }

    // Check it

    @Test fun checkItKeepsThePasswordInTheKeyStoreAndSaysItWorks(): Unit = runBlocking {
        val model = newsletters()
        model.on(NewsletterEvent.Setup)
        model.on(MailSetupEvent.Check("news@gmail.com", "abcd efgh ijkl mnop"))
        val state = model.state.until { it.setup?.result != null && it.block.address != null }
        assertEquals("It works. Use this address when you sign up.", state.setup!!.result)
        assertEquals("news@gmail.com", state.block.address)
        assertEquals("", state.setup!!.password)
        assertEquals("abcdefghijklmnop", graph.keys.get(KeyName.MAIL_PASSWORD))
        assertEquals(true, graph.status.get("mail")?.ok)
        graph.status.all().first().forEach { assertTrue("abcd" !in it.detail.orEmpty(), it.id) }
        model.on(NewsletterEvent.Copy("news@gmail.com"))
        assertEquals(listOf("news@gmail.com"), copied)
    }

    @Test fun aRefusedPasswordIsSaidAndOnlyANewOneIsTried(): Unit = runBlocking {
        refuse = true
        val model = newsletters()
        model.on(NewsletterEvent.Setup)
        model.on(MailSetupEvent.Check("news@gmail.com", "wrong"))
        val refused = "The mailbox didn't let me in. Check the app password."
        val state = model.state.until { it.setup?.result != null && it.block.refused != null }
        assertEquals(refused, state.setup!!.result)
        assertNull(state.block.address)
        clock.forward(minutes = 20)
        readMailIfDue(graph)
        assertEquals(1, opened)
        refuse = false
        Thread.sleep(20) // the key files tell two typings apart by their times
        model.on(MailSetupEvent.Check("news@gmail.com", "right"))
        model.state.until { it.block.refused == null && it.block.address != null }
    }

    @Test fun anAddressTheAppCannotReadAndNoConnectionAreSaid() {
        val model = newsletters()
        model.on(NewsletterEvent.Setup)
        model.on(MailSetupEvent.Check("me@example.org", "x"))
        assertEquals("I can read Gmail, Yahoo and Zoho mailboxes only.", model.state.until { it.setup?.result != null }.setup!!.result)
        online = false
        model.on(MailSetupEvent.Check("news@gmail.com", "x"))
        assertEquals("Needs a connection", model.state.until { it.setup?.result == "Needs a connection" }.setup!!.result)
        assertEquals(0, opened)
    }

    @Test fun openingTheAppReadsTheMailAtMostEveryTenMinutes(): Unit = runBlocking {
        graph.keys.set(KeyName.MAIL_ADDRESS, "news@gmail.com")
        graph.keys.set(KeyName.MAIL_PASSWORD, "abcd")
        readMailIfDue(graph)
        clock.forward(minutes = 10)
        readMailIfDue(graph)
        assertEquals(1, opened)
        clock.forward(minutes = 1)
        readMailIfDue(graph)
        assertEquals(2, opened)
    }

    // Stop

    @Test fun stopPostsTheOneClickUnsubscribe() {
        net.on("browser.example/u", "")
        letter(etag = "one-click")
        val model = newsletters()
        model.on(NewsletterEvent.Stop(Action.StopSource("n1")))
        val done = model.state.until { it.block.done != null }.block
        assertEquals("Stopped The Browser. Unsubscribe request sent.", done.done!!.line)
        assertEquals(SourceState.STOPPED, source().state)
        val post = net.asked.single()
        assertEquals("POST", post.method)
        assertEquals("List-Unsubscribe=One-Click", net.bodyOf(post))
        assertEquals("application/x-www-form-urlencoded", post.body!!.contentType().toString())
        assertTrue(links.isEmpty())
        model.on(NewsletterEvent.Undo)
        model.state.until { it.block.lines.size == 1 }
        assertEquals(SourceState.ACTIVE, source().state)
    }

    @Test fun stopOpensThePageWhenThereIsNoOneClick() {
        letter()
        val model = newsletters()
        model.on(NewsletterEvent.Stop(Action.StopSource("n1")))
        assertEquals("Stopped The Browser. Finish on the page that opened.", model.state.until { it.block.done != null }.block.done!!.line)
        assertEquals(listOf("https://browser.example/u"), links)
        assertTrue(net.asked.isEmpty())
    }

    @Test fun offlineStopStopsAtOnceAndUnsubscribeWaitsForMyTap() {
        net.on("browser.example/u", "")
        letter(etag = "one-click")
        online = false
        val model = newsletters()
        model.on(NewsletterEvent.Stop(Action.StopSource("n1")))
        val state = model.state.until { it.block.done != null }.block
        assertEquals("Stopped. Tap Unsubscribe once you're connected.", state.done!!.line)
        assertTrue(state.unsubscribe)
        assertEquals(SourceState.STOPPED, source().state)
        assertTrue(net.asked.isEmpty())
        online = true
        model.on(NewsletterEvent.Unsubscribe)
        val sent = model.state.until { !it.block.unsubscribe }.block
        assertEquals("Stopped The Browser. Unsubscribe request sent.", sent.done!!.line)
        assertNotNull(sent.done!!.logId)
        assertEquals(1, net.asked.size)
    }

    // The sign-up on Today

    @Test fun openOpensTheConfirmLinkOnMyTapAndClearsIt() {
        letter(confirm = "https://browser.example/c")
        val model = newsletters()
        assertEquals(ConfirmState("n1", "The Browser"), model.state.until { it.signUp != null }.signUp)
        assertTrue(links.isEmpty())
        model.on(ConfirmEvent.Open("n1"))
        model.state.until { it.signUp == null }
        assertEquals(listOf("https://browser.example/c"), links)
        assertNull(source().confirmUrl)
    }

    @Test fun notMineStopsTheSenderAndSendsNothing() {
        letter(confirm = "https://browser.example/c")
        val model = newsletters()
        model.on(ConfirmEvent.NotMine(Action.StopSource("n1")))
        model.state.until { it.signUpDone != null && it.signUp == null }
        assertEquals(SourceState.STOPPED, source().state)
        assertNull(source().confirmUrl)
        assertTrue(links.isEmpty() && net.asked.isEmpty())
    }

    // Adding a source

    @Test fun aChoiceIFollowIsListedAndASecondTimeIsSaid() {
        net.on("feeds/videos.xml", """<?xml version="1.0"?><rss version="2.0"><channel><title>Fireship</title><link>https://example.org/</link>""" +
            """<item><title>A video</title><link>https://example.org/1</link><guid>1</guid></item></channel></rss>""")
        val model = SourcesModel(graph)
        model.on(SourcesEvent.Add)
        model.on(AddSourceEvent.Typed("youtube.com/channel/UCsBjURrPoezykLs9EqgamOA"))
        model.on(AddSourceEvent.Look)
        val choice = model.state.until { it.add?.choices?.isNotEmpty() == true }.add!!.choices.single()
        model.on(AddSourceEvent.Follow(Action.FollowSource(choice.address)))
        val followed = model.state.until { it.block.lines.isNotEmpty() && it.undo != null }
        assertNull(followed.add)
        assertEquals("Following Fireship", followed.undo!!.line)
        model.on(SourcesEvent.Add)
        model.on(AddSourceEvent.Follow(Action.FollowSource(choice.address)))
        assertEquals("You already follow Fireship.", model.state.until { it.undo?.line?.startsWith("You") == true }.undo!!.line)
    }

    @Test fun aRedditNameOpensThePlanSheetForIt() {
        val model = SourcesModel(graph)
        model.on(SourcesEvent.Add)
        model.on(AddSourceEvent.AsTopic(Action.PlanTopic("what people say on r/LocalLLaMA")))
        val state = model.state.until { it.planFor != null }
        assertEquals("what people say on r/LocalLLaMA", state.planFor)
        assertNull(state.add)
    }

    // The issue page

    @Test fun aKeptIssueShowsItsWordsLinksAndPictures() {
        val text = "## Gold rises\n\nBanks bought \\[a lot\\], [says the report](https://example.com/r).\n\n---\n\n" +
            "[![A gold bar](https://example.com/g.png)](https://example.com/g)\n\n- ![](cid:logo) One line"
        val parts = issuePieces(text)
        val said = "Banks bought [a lot], says the report."
        assertEquals(
            listOf(
                IssuePiece.Heading("Gold rises"),
                IssuePiece.Paragraph(said, listOf(InLink(said.indexOf("says"), said.length - 1, "https://example.com/r"))),
                IssuePiece.PictureSlot("A gold bar", "https://example.com/g.png"),
                IssuePiece.LinkLine("A gold bar", "https://example.com/g"),
                IssuePiece.Paragraph("•  One line"),
            ),
            parts,
        )
    }

    @Test fun aPictureIsFetchedOnlyWhenITapIt(): Unit = runBlocking {
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        net.on("example.com/g.png", png)
        graph.store.quiet {
            put(Tables.page, Page(id = "p", url = "mail:1", canonicalUrl = "mail:1", title = "Monday", author = "The Browser", publishedAt = clock.now(),
                text = "![A gold bar](https://example.com/g.png)", fetchedAt = clock.now()))
        }
        val model = IssueModel(graph, "p") { links += it }
        val shown = model.state.until { it.state != null }.state!!
        assertEquals(Triple("Monday", "The Browser", "22 December"), Triple(shown.subject, shown.sender, shown.date))
        assertTrue(net.asked.isEmpty())
        model.on(IssueEvent.ShowPicture(0))
        model.state.until { (it.state!!.parts[0] as IssuePiece.PictureSlot).image != null }
        assertEquals(1, net.asked.size)
    }

    @Test fun aPageThatIsNoIssueIsNotShownAsOne() {
        assertTrue(!IssueModel(graph, "nothing").state.until { !it.issue }.issue)
    }
}
