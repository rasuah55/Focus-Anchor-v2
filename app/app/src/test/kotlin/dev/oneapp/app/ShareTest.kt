package dev.oneapp.app

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.PlaceChip
import dev.oneapp.app.ui.share.FollowOffer
import dev.oneapp.app.ui.share.ShareContent
import dev.oneapp.app.ui.share.ShareEvent
import dev.oneapp.app.ui.share.ShareModel
import dev.oneapp.app.ui.share.ShareState
import dev.oneapp.app.ui.share.Shared
import dev.oneapp.app.ui.share.canFollow
import dev.oneapp.app.ui.share.noteText
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.work.fileWaiting
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val app: OneApp get() = ApplicationProvider.getApplicationContext()

/** A small PNG header, different for each [n], so each is a photo of its own. */
private fun png(n: Int): ByteArray = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(16) + byteArrayOf(n.toByte())
private fun uri(n: Int): Uri = Uri.parse("content://other.app/photo/$n")

private suspend fun rows(graph: AppGraph, table: String): Int {
    var n = 0
    graph.store.quiet {
        n = when (table) {
            "note" -> many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL").size
            "page" -> many(Tables.page, "SELECT * FROM page WHERE deletedAt IS NULL").size
            "photo" -> many(Tables.photo, "SELECT * FROM photo WHERE deletedAt IS NULL").size
            "source" -> many(Tables.source, "SELECT * FROM source WHERE deletedAt IS NULL").size
            else -> many(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL").size
        }
    }
    return n
}

/** The share sheet's model on a real graph. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val net = FakeNet()
    private val graph = testGraph(clock, net)
    private val main = TestCoroutineScheduler()

    @Before fun open() = Dispatchers.setMain(StandardTestDispatcher(main))
    private val sheets = mutableListOf<ShareModel>()
    private fun ShareModel.tracked() = also { sheets += it }

    @After fun close() {
        // Each sheet's work finishes first: left running, it fails on the closed database, and a later test gets the blame.
        runBlocking { sheets.forEach { it.closeAndWait() } }
        Dispatchers.resetMain()
        graph.db.close()
    }

    private fun model(text: String? = null, subject: String? = null, photos: List<Uri> = emptyList(), talkBack: Boolean = false,
        input: (Uri) -> InputStream? = { ByteArrayInputStream(png(it.lastPathSegment!!.toInt())) }) =
        ShareModel(graph, "n1", Shared(text, subject, photos), input, { talkBack }).tracked()

    private suspend fun ShareModel.shows(that: (ShareState) -> Boolean = { !it.loading }): ShareState = withTimeout(30_000) { state.first(that) }
    private suspend fun ShareModel.closeAndWait() { on(ShareEvent.Close); shows { it.closed } }
    private suspend fun note(id: String = "n1") = graph.store.get(Tables.note, id)!!

    private suspend fun projects(vararg titles: String) = graph.store.write(By.ME, Action.BackUp) {
        did = "Started"
        titles.forEachIndexed { i, t -> put(Tables.project, Project(id = t, title = t, stateSince = 0, lastWorkAt = (titles.size - i).toLong(), createdAt = 0, updatedAt = 0)) }
    }

    @Test fun aLinkWithASubjectIsSubjectNewLineLinkAndOnePage() = runBlocking {
        val sheet = model("https://example.com/a", "Printing guide").shows()
        assertEquals("Printing guide\nhttps://example.com/a", note().text)
        assertEquals(NoteOrigin.SHARED, note().origin)
        assertEquals(1, rows(graph, "page"))
        assertEquals("Printing guide · example.com/a", sheet.about)
    }

    @Test fun onlyALoneLinkTakesTheSubject() {
        assertEquals("Printing guide\nhttps://example.com/a", noteText("https://example.com/a\n", "Printing guide"))
        assertEquals("Read https://example.com/a", noteText("Read https://example.com/a", "Printing guide"))
        assertEquals("https://example.com/a https://example.com/b", noteText("https://example.com/a https://example.com/b", "Two"))
        assertEquals("https://example.com/a", noteText("https://example.com/a", " "))
        assertEquals("Just a subject", noteText(null, "Just a subject"))
        assertEquals("Words", noteText("Words", "Subject"))
    }

    @Test fun twelvePhotosGiveOneNoteWithTen() = runBlocking {
        val sheet = model(photos = (1..12).map(::uri)).shows()
        assertEquals(1, rows(graph, "note"))
        assertEquals(10, rows(graph, "photo"))
        assertEquals(listOf("I kept the first 10 photos."), sheet.notices)
    }

    @Test fun tenPhotosSayNothing() = runBlocking {
        assertEquals(emptyList(), model(photos = (1..10).map(::uri)).shows().notices)
        assertEquals(10, rows(graph, "photo"))
    }

    @Test fun aPhotoThatCantBeReadLeavesTheRest() = runBlocking {
        val sheet = model("Two prints", photos = listOf(uri(1), uri(2), Uri.parse("file:///data/secret/3"))) {
            if (it == uri(2)) ByteArrayInputStream("not a photo".toByteArray()) else ByteArrayInputStream(png(1))
        }.shows()
        assertEquals(listOf("Couldn't read that photo. The rest is saved."), sheet.notices)
        assertEquals("Two prints", note().text)
        assertEquals(1, rows(graph, "photo"))
    }

    @Test fun nothingToKeepSaysSoAndSavesNothing() = runBlocking {
        val model = model("  ", photos = listOf(uri(1))) { throw SecurityException("no grant") }
        assertEquals("There's nothing here I can keep.", model.shows().trouble)
        assertEquals(0, rows(graph, "note"))
        model.closeAndWait()
        assertTrue("n1" !in graph.smallJobs.held)
    }

    @Test fun aFullPhoneSaysSo() = runBlocking {
        val sheet = model("Words", photos = listOf(uri(1))) { throw IOException("write failed: ENOSPC (No space left on device)") }.shows()
        assertEquals("Not saved. The phone is full.", sheet.trouble)
        assertEquals(0, rows(graph, "note"))
    }

    @Test fun theNoteIsSavedAtOnceWithoutInternetAndHeldUntilTheSheetCloses() = runBlocking {
        net.offline = true
        val model = model("Paper for the photo book")
        model.shows()
        assertEquals(Filing.WAITING, note().filing)
        fileWaiting(graph)
        assertEquals(Filing.WAITING, note().filing)
        model.closeAndWait()
        assertTrue("n1" !in graph.smallJobs.held)
        fileWaiting(graph)
        assertTrue(note().filing != Filing.WAITING)
    }

    @Test fun closingBeforeTheSaveIsDoneStillSavesAll() = runBlocking {
        val model = model(photos = (1..10).map(::uri))
        model.closeAndWait()
        assertEquals(10, rows(graph, "photo"))
    }

    @Test fun aSecondModelForTheSameNoteAddsNothingAndReadsNoPhoto() = runBlocking {
        model(photos = listOf(uri(1))).shows()
        model(photos = listOf(uri(1))) { throw AssertionError("read again") }.shows()
        assertEquals(1, rows(graph, "note"))
        assertEquals(1, rows(graph, "photo"))
    }

    @Test fun aVeryLongTextIsSeveralNotesAllHeldAndAllSensitive() = runBlocking {
        val model = model("word ".repeat(50_000))
        model.shows()
        assertEquals(2, rows(graph, "note"))
        assertEquals(2, graph.smallJobs.held.size)
        model.on(ShareEvent.Sensitive(true))
        model.closeAndWait()
        var sensitive = emptyList<Boolean>()
        graph.store.quiet { sensitive = many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL").map { it.sensitive } }
        assertEquals(listOf(true, true), sensitive)
        assertTrue(graph.smallJobs.held.isEmpty())
    }

    @Test fun theTypedLineJoinsTheNoteOnceAlsoWhenClosedTwice() = runBlocking {
        val model = model("https://example.com/a", "Printing guide")
        model.shows()
        model.on(ShareEvent.Line("For the matte sample"))
        model.closeAndWait()
        model.on(ShareEvent.Close)
        assertEquals("Printing guide\nhttps://example.com/a\nFor the matte sample", note().text)
        assertEquals(1, rows(graph, "note"))
    }

    @Test fun aLineOnAPhotoIsItsText() = runBlocking {
        val model = model(photos = listOf(uri(1)))
        assertNull(model.shows().about)
        model.on(ShareEvent.Line("Sample print"))
        model.closeAndWait()
        assertEquals("Sample print", note().text)
    }

    @Test fun aLineForADeletedNoteIsNotLost() = runBlocking {
        val model = model("Words")
        model.shows()
        graph.runner.run(Action.Delete(Kind.NOTE, "n1"))
        model.on(ShareEvent.Line("Still mine"))
        model.closeAndWait()
        var texts = emptyList<String>()
        graph.store.quiet { texts = many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL").map { it.text } }
        assertEquals(listOf("Still mine"), texts)
    }

    @Test fun sensitiveIsSetAtOnce() = runBlocking {
        val model = model("Words")
        model.shows()
        model.on(ShareEvent.Sensitive(true))
        model.closeAndWait()
        assertTrue(note().sensitive)
        assertTrue(model.state.value.sensitive)
    }

    @Test fun sureRulesSayWhereItGoes() = runBlocking {
        projects("Photo book", "Tax papers", "Sell prints", "Balcony garden")
        val sheet = model("Paper for the photo book: 170 g, matte").shows()
        assertEquals("Filed under Photo book", sheet.filed)
        assertEquals("Photo book", sheet.chips.first().title)
        assertEquals(3, sheet.chips.size)
        assertEquals(setOf(sheet.chips.first()), sheet.chosen)
    }

    @Test fun unsureRulesAndFilingSwitchedOffSayNothing() = runBlocking {
        projects("Photo book")
        val unsure = model("Call the plumber").shows()
        assertNull(unsure.filed)
        assertEquals("Photo book", unsure.chips.single().title)
        assertEquals(emptySet(), unsure.chosen)
        graph.runner.run(Action.ChangeSetting(Settings.aloneFile.key, Settings.aloneFile.write("off")))
        assertNull(model2("Paper for the photo book").shows().filed)
    }

    @Test fun aTappedGuessFilesByMeAndAppliesTheUpdate() = runBlocking {
        projects("Photo book", "Tax papers", "Sell prints")
        val model = model("Decided to use Printly\ntodo: order the sample")
        val tax = model.shows().chips.first { it.title == "Tax papers" }
        model.on(ShareEvent.Place(tax))
        val filed = model.shows { it.filed != null }
        assertEquals("Filed under Tax papers", filed.filed)
        assertEquals(setOf(tax), filed.chosen)
        model.closeAndWait()
        assertEquals(Filing.BY_ME, note().filing)
        var decisions = emptyList<Decision>()
        graph.store.quiet { decisions = many(Tables.decision, "SELECT * FROM decision WHERE noteId = 'n1'") }
        assertEquals(listOf("Tax papers"), decisions.map { it.projectId })
        var asks = emptyList<Ask>()
        graph.store.quiet { asks = many(Tables.ask, "SELECT * FROM ask WHERE aboutId = 'n1'") }
        assertEquals(1, asks.size)
    }

    @Test fun aTapOnItsOwnChipAsksWhereAndSeveralCanBeTicked() = runBlocking {
        projects("Photo book", "Tax papers", "Sell prints")
        val model = model("Paper for the photo book")
        val own = model.shows().chips.first()
        model.on(ShareEvent.Place(own))
        val asked = model.state.value.filing!!
        assertEquals(setOf(own), asked.ticked)
        assertFalse(asked.another)
        val tax = PlaceChip(Kind.PROJECT, "Tax papers", "Tax papers")
        model.on(ShareEvent.Filing(NoteEvent.Another(true)))
        model.on(ShareEvent.Filing(NoteEvent.Search("tax")))
        assertEquals(listOf(tax), model.state.value.filing!!.places)
        model.on(ShareEvent.Filing(NoteEvent.Tick(tax, true)))
        model.on(ShareEvent.Filing(NoteEvent.FileTicked))
        assertNull(model.state.value.filing)
        assertEquals("Filed under Photo book and Tax papers", model.shows { it.filed?.contains("and") == true }.filed)
        model.on(ShareEvent.Somewhere)
        model.on(ShareEvent.Filing(NoteEvent.FileNowhere))
        assertEquals("Not filed anywhere", model.shows { it.filed == "Not filed anywhere" }.filed)
        assertEquals(emptySet(), model.state.value.chosen)
    }

    @Test fun whichLinksCanBeFollowed() {
        listOf("https://www.youtube.com/@printers", "https://youtube.com/channel/UC123/videos", "https://youtube.com/playlist?list=PL1",
            "https://open.spotify.com/show/abc?si=x", "https://podcasts.apple.com/in/podcast/name/id123", "https://paper.substack.com",
            "https://blog.example.com", "https://example.com/blog/", "https://example.com/feed.xml",
            // RO-S2: a video (its channel), a home page, a forum and a repository too.
            "https://youtube.com/watch?v=abcdefghijk", "https://youtu.be/abcdefghijk", "https://www.example.com/", "https://news.ycombinator.com",
            "https://lobste.rs", "https://forum.example.com/latest", "https://github.com/square/okio").forEach { assertTrue(canFollow(it), it) }
        listOf("https://example.com/a", "https://news.ycombinator.com/item?id=1", "https://github.com/square", "https://example.com/blog/one-post",
            "https://paper.substack.com/p/one-post", "https://open.spotify.com/track/abc").forEach { assertFalse(canFollow(it), it) }
    }

    @Test fun followItInsteadFollowsThenBinsTheNote() = runBlocking {
        net.on("blog.example.com", "<?xml version=\"1.0\"?><rss version=\"2.0\"><channel><title>Prints</title><link>https://blog.example.com/</link>" +
            "<item><title>One</title><link>https://blog.example.com/1</link></item></channel></rss>")
        val online = object : AppGraph(graph.context, clock, graph.db, net.client()) { override val connected = { true } }
        val model = ShareModel(online, "n1", Shared("https://blog.example.com", null, emptyList()), { null }, { false }).tracked()
        assertEquals(FollowOffer.READY, model.shows().follow)
        model.on(ShareEvent.Line("Good on paper"))
        model.on(ShareEvent.Follow)
        assertEquals("Following Prints", model.shows { it.followed != null }.followed)
        assertEquals(0, rows(graph, "note"))
        assertEquals(1, rows(graph, "source"))
        var binned = emptyList<String>()
        graph.store.quiet { binned = many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NOT NULL").map { it.text } }
        assertEquals(listOf("https://blog.example.com\nGood on paper"), binned)
    }

    @Test fun aLineTypedWhileTheFeedIsLookedForGoesWithTheNote() = runBlocking {
        net.on("blog.example.com", "<?xml version=\"1.0\"?><rss version=\"2.0\"><channel><title>Prints</title><link>https://blog.example.com/</link>" +
            "<item><title>One</title><link>https://blog.example.com/1</link></item></channel></rss>")
        var model: ShareModel? = null
        val client = OkHttpClient.Builder().addInterceptor { model!!.on(ShareEvent.Line("Typed meanwhile")); it.proceed(it.request()) }.addInterceptor(net).build()
        val online = object : AppGraph(graph.context, clock, graph.db, client) { override val connected = { true } }
        model = ShareModel(online, "n1", Shared("https://blog.example.com", null, emptyList()), { null }, { false }).tracked()
        model.shows()
        model.on(ShareEvent.Follow)
        model.shows { it.followed != null }
        var binned = emptyList<String>()
        graph.store.quiet { binned = many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NOT NULL").map { it.text } }
        assertEquals(listOf("https://blog.example.com\nTyped meanwhile"), binned)
    }

    private fun fillThePhone() = graph.db.openHelper.writableDatabase
        .execSQL("CREATE TRIGGER full BEFORE UPDATE ON note BEGIN SELECT RAISE(ABORT, 'database or disk is full'); END")

    @Test fun aPhoneThatFillsUpLaterSaysSoAndKeepsTheNote() = runBlocking {
        val model = model("Words")
        model.shows()
        fillThePhone()
        model.on(ShareEvent.Sensitive(true))
        assertEquals("Not saved. The phone is full.", model.shows { it.trouble != null }.trouble)
        model.closeAndWait()
        assertEquals("Words", note().text)
        assertTrue("n1" !in graph.smallJobs.held)
    }

    @Test fun aLineThatDoesntFitAtClosingIsSaid() = runBlocking {
        val model = model("Words")
        model.shows()
        fillThePhone()
        model.on(ShareEvent.Line("One more"))
        model.closeAndWait()
        assertEquals("Not saved. The phone is full.", model.state.value.lost)
        assertEquals("Words", note().text)
        assertTrue("n1" !in graph.smallJobs.held)
    }

    @Test fun whenFollowingFailsTheNoteStays() = runBlocking {
        val online = object : AppGraph(graph.context, clock, graph.db, net.client()) { override val connected = { true } }
        val model = ShareModel(online, "n1", Shared("https://blog.example.com", null, emptyList()), { null }, { false }).tracked()
        model.shows()
        model.on(ShareEvent.Follow)
        assertTrue(model.shows { it.followWhy != null }.follow == FollowOffer.READY)
        assertEquals(1, rows(graph, "note"))
    }

    @Test fun offlineTheFollowingWaitsAndAnArticleOffersNone() = runBlocking {
        val offline = object : AppGraph(graph.context, clock, graph.db, net.client()) { override val connected = { false } }
        assertEquals(FollowOffer.OFFLINE, ShareModel(offline, "n1", Shared("https://blog.example.com", null, emptyList()), { null }, { false }).tracked().shows().follow)
        assertNull(model2("https://example.com/a").shows().follow)
    }

    private fun model2(text: String) = ShareModel(graph, "n2", Shared(text, null, emptyList()), { null }, { false }).tracked()

    @Test fun anUntouchedSheetClosesAfterFourSeconds() = runBlocking {
        val model = model("Words")
        model.shows()
        main.runCurrent()
        main.advanceTimeBy(3_999)
        main.runCurrent()
        assertFalse(model.state.value.closed)
        main.advanceTimeBy(2)
        main.runCurrent()
        model.shows { it.closed }
        assertTrue("n1" !in graph.smallJobs.held)
    }

    @Test fun aTouchedSheetStaysAndSoDoesOneUnderTalkBack() = runBlocking {
        val touched = model("Words")
        touched.shows()
        main.runCurrent()
        touched.on(ShareEvent.Touched)
        val spoken = ShareModel(graph, "n2", Shared("Words", null, emptyList()), { null }, { true }).tracked()
        spoken.shows()
        main.advanceTimeBy(60_000)
        main.runCurrent()
        Thread.sleep(200)
        assertFalse(touched.state.value.closed)
        assertFalse(spoken.state.value.closed)
    }
}

/** The activity: what Android hands it, turning, leaving, and the manifest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareActivityTest {
    private fun send(text: String) = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    // A bounded number of tasks, never idle(): a screen that keeps posting would hold idle() for ever, beyond any timeout.
    private fun pump() = shadowOf(Looper.getMainLooper()).let { looper -> var left = 500; while (left-- > 0 && !looper.isIdle) looper.runOneTask() }

    private fun until(done: suspend () -> Boolean) = runBlocking {
        withTimeout(30_000) { while (!done()) { pump(); delay(10) } }
    }

    private val screens = mutableListOf<ActivityController<ShareActivity>>()
    private fun open(intent: Intent) = Robolectric.buildActivity(ShareActivity::class.java, intent).also { screens += it }

    /** Every sheet is left and has closed, so nothing of it is still saving in a later test. */
    @After fun leave() = screens.filterNot { it.get().isFinishing }.forEach { screen ->
        screen.pause().stop()
        until { screen.get().isFinishing }
    }

    @Test fun turningTheSheetLeavesOneNote() {
        val screen = open(send("Turn me")).setup()
        until { rows(app.graph, "note") == 1 }
        screen.recreate()
        screen.recreate()
        pump()
        assertFalse(screen.get().isFinishing)
        runBlocking { assertEquals(1, rows(app.graph, "note")) }
    }

    @Test fun leavingTheAppClosesTheSheet() {
        val screen = open(send("Leave me")).setup()
        until { rows(app.graph, "note") == 1 }
        screen.pause().stop()
        until { screen.get().isFinishing }
        assertTrue(app.graph.smallJobs.held.isEmpty())
    }

    @Test fun sharedPhotosAreRead() {
        val uris = arrayListOf(uri(1), uri(2))
        uris.forEachIndexed { i, u -> shadowOf(app.contentResolver).registerInputStream(u, ByteArrayInputStream(png(i))) }
        val intent = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND_MULTIPLE).setType("image/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        open(intent).setup()
        until { rows(app.graph, "photo") == 2 }
    }

    @Test fun afterAFailedUpdateNothingIsTaken() {
        OneApp::class.java.getDeclaredField("updateFailed").apply { isAccessible = true }.setBoolean(app, true)
        val screen = Robolectric.buildActivity(ShareActivity::class.java, send("Not now")).create()
        assertTrue(screen.get().isFinishing)
        runBlocking { assertEquals(0, rows(app.graph, "note")) }
    }

    @Test fun otherAppsCanShareTextAndPhotosHere() {
        fun takes(action: String, type: String) = app.packageManager.queryIntentActivities(Intent(action).setType(type).addCategory(Intent.CATEGORY_DEFAULT).setPackage(app.packageName), 0)
            .any { it.activityInfo.name == ShareActivity::class.java.name }
        assertTrue(takes(Intent.ACTION_SEND, "text/plain"))
        assertTrue(takes(Intent.ACTION_SEND, "image/jpeg"))
        assertTrue(takes(Intent.ACTION_SEND_MULTIPLE, "image/png"))
        assertFalse(takes(Intent.ACTION_SEND_MULTIPLE, "text/plain"))
    }
}

private val photoBook = PlaceChip(Kind.PROJECT, "photo", "Photo book")
private val full = ShareState(loading = false, filed = "Filed under Photo book", about = "Printing guide · example.com/a",
    chips = listOf(photoBook, PlaceChip(Kind.TOPIC, "tax", "Tax papers"), PlaceChip(Kind.PROJECT, "prints", "Sell prints")), chosen = setOf(photoBook))

/** Pictures of the sheet, to hold beside PRD/drawings/share.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ShareSheetTest {
    @get:Rule val compose = createComposeRule()

    @Composable private fun Surface(state: ShareState, on: (ShareEvent) -> Unit = {}) {
        Box(Modifier.fillMaxSize().background(Look.colors.surface).padding(Look.space.side)) { Box(Modifier.padding(top = 24.dp)) { ShareContent(state, on) } }
    }

    @Test fun light() { compose.shot("share-light") { Surface(full) }; compose.checkRules() }
    @Test fun dark() { compose.shot("share-dark", dark = true) { Surface(full) }; compose.checkRules() }
    @Test fun largeText() { compose.shot("share-200", textSize = 2f) { Surface(full) }; compose.checkRules() }
    @Test fun more() {
        compose.shot("share-more") {
            Surface(full.copy(filed = null, about = "blog.example.com", notices = listOf("I kept the first 10 photos."), follow = FollowOffer.READY, sensitive = true))
        }
        compose.onNodeWithText("Follow it instead").assertIsDisplayed()
    }
    @Test fun nothing() {
        compose.shot("share-nothing") { Surface(ShareState(loading = false, trouble = "There's nothing here I can keep.")) }
        compose.onNodeWithText("There's nothing here I can keep.").assertIsDisplayed()
    }

    @Test fun tapsAreEvents() {
        val events = mutableListOf<ShareEvent>()
        compose.shot("share-tap") { Surface(full) { events += it } }
        compose.onNodeWithText("Somewhere else").performClick()
        compose.onNodeWithText("Sensitive").performClick()
        assertEquals(listOf(ShareEvent.Somewhere, ShareEvent.Sensitive(true)), events.filter { it != ShareEvent.Touched })
        assertTrue(ShareEvent.Touched in events)
    }
}
