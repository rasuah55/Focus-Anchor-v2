package dev.oneapp.app.ui.restore

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.data.work.writeCopy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** N3.2 on the screen: a real copy is picked and brought back; the question only when something is here. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class RestoreScreenTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temp = TemporaryFolder()
    private val clock = TestClock("2027-01-04T08:12")
    private val graph = testGraph(clock)
    private val model by lazy { RestoreModel(graph) }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun note(id: String, text: String) = runBlocking {
        graph.store.write(By.ME, Action.BackUp) { did = "Set up"; put(Tables.note, Note(id = id, text = text, createdAt = clock.now(), updatedAt = clock.now())) }
    }

    /** A real copy of another phone's two notes. */
    private fun copy(): Uri = runBlocking {
        val old = testGraph(clock)
        old.store.write(By.ME, Action.BackUp) {
            did = "Set up"
            put(Tables.note, Note(id = "a", text = "Balcony planters", createdAt = clock.now(), updatedAt = clock.now()))
            put(Tables.note, Note(id = "b", text = "Paper", createdAt = clock.now(), updatedAt = clock.now()))
            put(Tables.photo, Photo(id = "p", noteId = "a", sha = "ab", ext = "jpg", createdAt = clock.now()))
        }
        val file = temp.newFile("copy.zip")
        file.outputStream().use { writeCopy(old.db, { null }, "0.1.0", clock.now(), clock.zone(), it) }
        old.db.close()
        Uri.fromFile(file)
    }

    private fun waitFor(what: (RestoreState) -> Boolean): RestoreState = runBlocking { withTimeout(30_000) { model.state.first(what) } }

    private fun show(name: String, dark: Boolean = false, textSize: Float = 1f) {
        compose.shot(name, dark, textSize) { val state by model.state.collectAsState(); RestoreScreen(state, model::on) }
    }

    private fun notes() = runBlocking { graph.db.note().many(androidx.room.RoomRawQuery("SELECT * FROM note ORDER BY id")).map { it.id } }

    @Test fun foundThenBroughtBackOnAnEmptyPhoneWithWhatIsMissing() {
        model.on(RestoreEvent.Zip(copy()))
        assertEquals("Copy from 4 January, 08:12: 2 notes, 1 photo.", waitFor { it.copy != null }.copy)
        show("restore-found")
        compose.onNodeWithText("Bring it back").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.checkRules()

        compose.onNodeWithText("Bring it back").performClick()

        assertEquals(listOf("A photo in “Balcony planters”"), waitFor { it.done != null }.done)
        assertEquals(listOf("a", "b"), notes())
        compose.onNodeWithText("Still to do: type the keys, pick the backup folder, allow notifications.").assertIsDisplayed()
        compose.onNodeWithText("A photo in “Balcony planters”").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun picturesOfDone() {
        model.on(RestoreEvent.Zip(copy()))
        waitFor { it.copy != null }
        model.on(RestoreEvent.BringBack)
        waitFor { it.done != null }
        show("restore-done")
    }

    @Test fun withSomethingHereOneQuestionComesFirstAndLeaveItChangesNothing() {
        note("mine", "Only here")
        model.on(RestoreEvent.Zip(copy()))
        waitFor { it.copy != null }
        show("restore-found-large", textSize = 2f)
        compose.onNodeWithText("Bring it back").performClick()
        waitFor { it.asking }
        compose.onNodeWithText("This replaces everything here with the copy.").assertIsDisplayed()
        compose.onNodeWithText("What's here now is kept in a file first.").assertIsDisplayed()
        compose.checkRules()

        compose.onNodeWithText("Leave it").performClick()
        assertEquals(listOf("mine"), notes())

        model.on(RestoreEvent.BringBack)
        waitFor { it.asking }
        model.on(RestoreEvent.Replace)
        waitFor { it.done != null }
        assertEquals(listOf("a", "b"), notes())
        assertEquals(1, File(graph.context.filesDir, "before-restore").list()!!.size)
    }

    private fun first() = runBlocking {
        listOf("what", "notify", "battery", "maker", "folder", "notes", "follow", "end").mapNotNull { page ->
            graph.status.get("first:$page")?.let { "$page=${it.detail.orEmpty()}" }
        }
    }

    private fun bringBack() {
        model.on(RestoreEvent.Zip(copy()))
        waitFor { it.copy != null }
        model.on(RestoreEvent.BringBack)
    }

    @Test fun afterwardsTheFirstStartAsksOnlyWhatThisPhoneStillHasToBeAsked() {
        runBlocking {
            graph.status.ok("first:notify", "done")
            graph.status.ok("first:battery", "skipped")
            graph.status.ok("first:folder", "done")
            graph.status.ok("first:end")
        }
        bringBack()
        waitFor { it.done != null }

        assertEquals(listOf("what=done", "notify=done", "battery=skipped", "notes=done", "follow=done"), first())
        assertFalse(graph.restore.cutOff)
    }

    @Test fun aSmallJobThatRunsMeanwhileIsStoppedAndWritesNothingAndNoneStarts(): Unit = runBlocking {
        val go = CompletableDeferred<Unit>()
        var ended = false
        val small = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            graph.jobs.job {
                try {
                    go.await()
                    note("old", "Written late")
                } finally {
                    ended = true
                }
            }
        }
        bringBack()
        waitFor { it.done != null }
        go.complete(Unit)
        small.join()

        assertEquals(true, ended)
        assertEquals(listOf("a", "b"), notes())
        assertNull(graph.jobs.alone { graph.jobs.job { "ran" } })
        assertEquals("ran", graph.jobs.job { "ran" })
    }

    /** The phone switches off while the photos are copied: an Error isn't caught, as nothing is when the power goes. */
    private fun cutOffBeforeTheRows() {
        val off = object : CopyIn {
            override fun paths() = listOf<String>()
            override fun open(path: String): Nothing = throw AssertionError("off")
        }
        val file = File(copy().path!!)
        runBlocking {
            ZipIn(file).use { zip ->
                val found = graph.restore.look(zip, off)
                assertFailsWith<AssertionError> { graph.restore.apply(found) }
            }
        }
    }

    @Test fun cutOffBeforeTheRowsEverythingIsAsItWasAndItSaysSo() {
        note("mine", "Only here")
        cutOffBeforeTheRows()
        assertEquals(true, graph.restore.cutOff)

        assertEquals("The copy wasn't brought back. Everything here is as it was.", waitFor { it.note != null }.note)
        show("restore-cut-off-before")
        compose.onNodeWithText("Pick a zip").assertIsDisplayed()
        assertEquals(listOf("mine"), notes())
        assertFalse(graph.restore.cutOff)
    }

    @Test fun cutOffAfterTheRowsItSaysTheCopyIsBackAndEndsWhatWasLeft() {
        val zip = File(copy().path!!)
        runBlocking { ZipIn(zip).use { graph.restore.apply(graph.restore.look(it, null)) } }
        // As a stop right after the rows leaves it: the marker is there, the desktop's list of sent photos too.
        File(graph.context.filesDir, "restoring").writeText("notify=done")
        val sent = File(graph.context.filesDir, "outbox/sent-photos.txt").apply { parentFile!!.mkdirs(); writeText("ab.jpg") }

        val state = waitFor { it.note != null }

        assertEquals("The copy is back. Everything here is from it.", state.note)
        assertEquals(listOf("A photo in “Balcony planters”"), state.done)
        assertFalse(sent.exists())
        assertFalse(graph.restore.cutOff)
        assertEquals(listOf("what=done", "notify=done", "notes=done", "follow=done"), first())
    }

    @Test fun aDamagedZipSaysSoAndChangesNothing() {
        note("mine", "Only here")
        val file = temp.newFile("cut.zip").apply { writeText("not a zip") }
        model.on(RestoreEvent.Zip(Uri.fromFile(file)))
        assertEquals("This copy is damaged. Nothing was changed.", waitFor { it.problem != null }.problem)
        assertNull(model.state.value.copy)
        show("restore-damaged", dark = true)
        compose.onNodeWithText("Pick a folder").assertIsDisplayed()
        compose.onNodeWithText("Pick a zip").assertIsDisplayed()
        compose.checkRules()
        assertEquals(listOf("mine"), notes())
    }
}
