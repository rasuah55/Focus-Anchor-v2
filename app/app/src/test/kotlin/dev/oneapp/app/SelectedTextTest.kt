package dev.oneapp.app

import android.app.Activity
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
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.route
import dev.oneapp.app.ui.share.ShareContent
import dev.oneapp.app.ui.share.ShareEvent
import dev.oneapp.app.ui.share.ShareModel
import dev.oneapp.app.ui.share.ShareState
import dev.oneapp.app.ui.share.Shared
import dev.oneapp.app.ui.share.loneLink
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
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
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val app: OneApp get() = ApplicationProvider.getApplicationContext()
private val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(16)

/** The texts of the notes that aren't deleted, oldest first. */
private suspend fun texts(graph: AppGraph): List<String> {
    var found = emptyList<String>()
    graph.store.quiet { found = many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL ORDER BY createdAt, rev").map { it.text } }
    return found
}

/** K1.1 on the sheet's model: the link I have, and Undo. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SelectedTextTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock)
    private val main = TestCoroutineScheduler()
    private val sheets = mutableListOf<ShareModel>()

    @Before fun open() = Dispatchers.setMain(StandardTestDispatcher(main))

    @After fun close() {
        runBlocking { sheets.forEach { it.closeAndWait() } }
        Dispatchers.resetMain()
        graph.db.close()
    }

    private fun sheet(id: String, text: String?, subject: String? = null, photos: List<Uri> = emptyList()) =
        ShareModel(graph, id, Shared(text, subject, photos), { ByteArrayInputStream(PNG) }, { false }).also { sheets += it }

    private suspend fun ShareModel.shows(that: (ShareState) -> Boolean = { !it.loading }): ShareState = withTimeout(30_000) { state.first(that) }
    private suspend fun ShareModel.closeAndWait() { on(ShareEvent.Close); shows { it.closed } }
    private suspend fun saved(id: String, text: String, subject: String? = null) = sheet(id, text, subject).also { it.shows(); it.closeAndWait() }
    private suspend fun log() = graph.db.logQueries().page("", null, 50).first()

    @Test fun aLinkIHaveGivesNoSecondNoteAndMyLineJoinsTheFirst() = runBlocking {
        saved("n1", "https://example.com/a")
        val entries = log().size
        val again = sheet("n2", "https://example.com/a?utm_source=x")
        assertEquals("4 January", again.shows().savedOn)
        assertEquals(listOf("https://example.com/a"), texts(graph))
        assertEquals(entries, log().size, "a link I have logs nothing until I add a line")
        again.on(ShareEvent.Line("read this first"))
        again.closeAndWait()
        assertEquals(listOf("https://example.com/a\nread this first"), texts(graph))
        assertEquals("Edited a note", log().first().did)
        assertTrue(graph.smallJobs.held.isEmpty())
    }

    @Test fun aTitleIsStillTheLinkByItselfButMyWordsAreNot() = runBlocking {
        saved("n1", "https://example.com/a", "Printing guide")
        assertEquals("4 January", sheet("n2", "https://example.com/a").also { it.shows(); it.closeAndWait() }.state.value.savedOn)
        assertEquals("4 January", sheet("n3", "Another title\nhttps://example.com/a", "Another title").also { it.shows(); it.closeAndWait() }.state.value.savedOn)
        assertEquals(1, texts(graph).size)
        assertNull(sheet("n4", "Look: https://example.com/a").also { it.shows(); it.closeAndWait() }.state.value.savedOn)
        assertEquals(2, texts(graph).size)
    }

    @Test fun whatCountsAsALinkByItself() {
        assertEquals("https://example.com/a", loneLink("https://example.com/a", null))
        assertEquals("https://example.com/a", loneLink(" https://example.com/a\n", "Guide"))
        assertEquals("https://example.com/a", loneLink(null, "https://example.com/a"))
        assertEquals("https://example.com/a", loneLink("https://example.com/a", "https://example.com/a"))
        assertNull(loneLink("Read https://example.com/a", "Guide"))
        assertNull(loneLink("https://example.com/a https://example.com/b", null))
        assertNull(loneLink("Order the paper by Friday", null))
    }

    @Test fun aDeletedNoteDoesntCountNorOneTheLinkWasTakenOutOf() = runBlocking {
        saved("n1", "https://example.com/a")
        graph.runner.run(Action.Delete(Kind.NOTE, "n1"))
        assertNull(sheet("n2", "https://example.com/a").also { it.shows(); it.closeAndWait() }.state.value.savedOn)
        graph.runner.run(Action.EditNote("n2", "Just words"))
        assertNull(sheet("n3", "https://example.com/a").also { it.shows(); it.closeAndWait() }.state.value.savedOn)
        assertEquals(listOf("Just words", "https://example.com/a"), texts(graph))
    }

    @Test fun theDateHasItsYearOnlyWhenItIsAnotherOne() = runBlocking {
        saved("n1", "https://example.com/a")
        clock.forward(days = 400)
        assertEquals("4 January 2027", sheet("n2", "https://example.com/a").shows().savedOn)
    }

    @Test fun aPictureWithALinkIsOneNoteWithBothAlsoForALinkIHave() = runBlocking {
        saved("n1", "https://example.com/a")
        sheet("n2", "https://example.com/a", photos = listOf(Uri.parse("content://other.app/photo/1"))).also { it.shows(); it.closeAndWait() }
        assertEquals(listOf("https://example.com/a", "https://example.com/a"), texts(graph))
        var photos = emptyList<String>()
        graph.store.quiet { photos = many(Tables.photo, "SELECT * FROM photo").map { it.noteId } }
        assertEquals(listOf("n2"), photos)
    }

    @Test fun undoLeavesNoNoteAndTheLogBringsItBack() = runBlocking {
        val model = sheet("n1", "Order the paper by Friday")
        model.shows()
        model.on(ShareEvent.Line("matte"))
        model.on(ShareEvent.Undo)
        model.shows { it.undone }
        model.closeAndWait()
        assertEquals(emptyList(), texts(graph))
        val entry = log().first()
        assertEquals("Deleted a note", entry.did)
        graph.runner.run(Action.UndoEntry(entry.id))
        assertEquals(listOf("Order the paper by Friday\nmatte"), texts(graph))
    }

    @Test fun openItSavesMyLineAndSaysWhichNote() = runBlocking {
        saved("n1", "https://example.com/a")
        val model = sheet("n2", "https://example.com/a")
        model.shows()
        model.on(ShareEvent.Line("again"))
        model.on(ShareEvent.OpenIt)
        assertEquals("n1", model.shows { it.closed }.opened)
        assertEquals(listOf("https://example.com/a\nagain"), texts(graph))
    }

    @Test fun aLineForALinkWhoseNoteWentMeanwhileKeepsTheLink() = runBlocking {
        saved("n1", "https://example.com/a")
        val model = sheet("n2", "https://example.com/a")
        model.shows()
        graph.runner.run(Action.Delete(Kind.NOTE, "n1"))
        model.on(ShareEvent.Line("still mine"))
        model.closeAndWait()
        assertEquals(listOf("https://example.com/a\nstill mine"), texts(graph))
    }
}

/** K1.1 through the activity: selected text, and a second share while the sheet is open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SelectedTextActivityTest {
    private val screens = mutableListOf<ActivityController<ShareActivity>>()

    private fun intent(action: String) = Intent(app, ShareActivity::class.java).setAction(action).setType("text/plain")
    private fun send(text: String) = intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text)
    private fun open(intent: Intent) = Robolectric.buildActivity(ShareActivity::class.java, intent).also { screens += it }.setup()

    private fun pump() = shadowOf(Looper.getMainLooper()).let { looper -> var left = 500; while (left-- > 0 && !looper.isIdle) looper.runOneTask() }
    private fun until(done: suspend () -> Boolean) = runBlocking { withTimeout(30_000) { while (!done()) { pump(); delay(10) } } }

    @After fun leave() = screens.filterNot { it.get().isFinishing }.forEach { screen ->
        screen.pause().stop()
        until { screen.get().isFinishing }
    }

    @Test fun selectedTextIsOneNoteWordForWordAndNothingGoesBack() {
        val words = "Order the paper by Friday"
        val screen = open(intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT, words))
        until { texts(app.graph) == listOf(words) }
        assertEquals(Activity.RESULT_CANCELED, shadowOf(screen.get()).resultCode)
        assertNull(shadowOf(screen.get()).resultIntent)
    }

    @Test fun theMenuOverSelectedTextSaysSaveToOne() {
        val asked = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").addCategory(Intent.CATEGORY_DEFAULT).setPackage(app.packageName)
        val found = app.packageManager.queryIntentActivities(asked, 0).single()
        assertEquals(ShareActivity::class.java.name, found.activityInfo.name)
        // The test phone doesn't carry an intent filter's own label over, so it is read where it is written.
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(Regex("""<intent-filter android:label="@string/save_to">\s*<action android:name="android.intent.action.PROCESS_TEXT"""").containsMatchIn(manifest))
        assertEquals("Save to One", app.getString(R.string.save_to))
    }

    @Test fun aSecondShareToTheSameWindowSavesMyLineFirst() {
        val screen = open(send("first"))
        until { texts(app.graph) == listOf("first") }
        screen.get().model!!.on(ShareEvent.Line("typed"))
        screen.newIntent(send("second"))
        until { texts(app.graph) == listOf("first\ntyped", "second") }
        pump()
        assertTrue(!screen.get().isFinishing)
    }

    @Test fun aSecondShareAsANewCopySavesMyLineToo() {
        val first = open(send("first"))
        until { texts(app.graph) == listOf("first") }
        first.get().model!!.on(ShareEvent.Line("typed"))
        val second = open(send("second"))
        until { texts(app.graph) == listOf("first\ntyped", "second") && first.get().isFinishing }
        assertTrue(!second.get().isFinishing)
    }

    @Test fun openItOpensTheNoteIHave() {
        val first = open(send("https://example.com/a"))
        until { texts(app.graph).size == 1 }
        val id = first.get().model!!.noteId
        val second = open(send("https://example.com/a"))
        until { second.get().model!!.state.value.savedOn != null }
        second.get().model!!.on(ShareEvent.OpenIt)
        until { second.get().isFinishing }
        assertEquals(Route.NoteOf(id), shadowOf(app).nextStartedActivity.route())
    }
}

/** Pictures of "Saved" with Undo, and of a link I have. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class SelectedTextSheetTest {
    @get:Rule val compose = createComposeRule()

    @Composable private fun Surface(state: ShareState, on: (ShareEvent) -> Unit = {}) {
        Box(Modifier.fillMaxSize().background(Look.colors.surface).padding(Look.space.side)) { Box(Modifier.padding(top = 24.dp)) { ShareContent(state, on) } }
    }

    private val saved = ShareState(loading = false, about = "Order the paper by Friday")
    private val have = ShareState(loading = false, savedOn = "4 January")

    @Test fun savedLarge() { compose.shot("share-saved-200", textSize = 2f) { Surface(saved) }; compose.checkRules() }
    @Test fun have() { compose.shot("share-have") { Surface(have) }; compose.checkRules() }
    @Test fun haveLarge() { compose.shot("share-have-200", textSize = 2f) { Surface(have) }; compose.checkRules() }

    @Test fun takenBack() {
        compose.shot("share-taken-back") { Surface(saved.copy(undone = true)) }
        compose.onNodeWithText("Taken back.").assertIsDisplayed()
    }

    @Test fun undoAndOpenItAreEvents() {
        val events = mutableListOf<ShareEvent>()
        val state = androidx.compose.runtime.mutableStateOf(saved)
        compose.shot("share-undo") { Surface(state.value) { events += it } }
        compose.onNodeWithText("Undo").performClick()
        state.value = have
        compose.onNodeWithText("You saved this on 4 January.").assertIsDisplayed()
        compose.onNodeWithText("Open it").performClick()
        assertEquals(listOf(ShareEvent.Undo, ShareEvent.OpenIt), events.filter { it != ShareEvent.Touched })
    }
}
