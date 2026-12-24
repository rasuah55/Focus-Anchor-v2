package dev.oneapp.app

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.phone.noteTile
import dev.oneapp.app.phone.tileTap
import dev.oneapp.app.ui.notes.NotesModel
import dev.oneapp.app.ui.notes.NotesScreen
import dev.oneapp.app.ui.notes.NotesState
import dev.oneapp.app.ui.share.ShareContent
import dev.oneapp.app.ui.share.ShareEvent
import dev.oneapp.app.ui.share.ShareMode
import dev.oneapp.app.ui.share.ShareModel
import dev.oneapp.app.ui.share.ShareState
import dev.oneapp.app.ui.share.Shared
import dev.oneapp.app.ui.status.SettingGroup
import dev.oneapp.app.ui.status.StatusEvent
import dev.oneapp.app.ui.status.StatusModel
import dev.oneapp.app.ui.status.StatusScreen
import dev.oneapp.app.ui.status.StatusState
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xmlpull.v1.XmlPullParser
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val app: OneApp get() = ApplicationProvider.getApplicationContext()

private suspend fun notes(graph: AppGraph): List<Note> {
    var found = emptyList<Note>()
    graph.store.quiet { found = many(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL") }
    return found
}

private suspend fun tasks(graph: AppGraph): List<Task> {
    var found = emptyList<Task>()
    graph.store.quiet { found = many(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL") }
    return found
}

/** K1.3 on the window's model: what is typed into the empty window. Monday, 4 January 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewNoteTest {
    private val graph = testGraph(TestClock("2027-01-04T10:00"))
    private val sheets = mutableListOf<ShareModel>()

    @Before fun open() = mainInPlace()

    @After fun close() {
        runBlocking { sheets.forEach { it.closeAndWait() } }
        endModels()
        graph.db.close()
    }

    private fun window(mode: ShareMode, id: String = "n1", task: String? = null) =
        ShareModel(graph, id, Shared(null, null, emptyList()), { null }, { false }, task, mode).also { sheets += it }

    private suspend fun ShareModel.shows(that: (ShareState) -> Boolean): ShareState = withTimeout(30_000) { state.first(that) }
    private suspend fun ShareModel.closeAndWait() { on(ShareEvent.Close); shows { it.closed } }
    private suspend fun log() = graph.db.logQueries().page("", null, 50).first().map { it.did }

    @Test fun whatITypedIsSavedWhenILeave() = runBlocking {
        val model = window(ShareMode.NEW_NOTE)
        assertTrue(model.state.value.fresh && !model.state.value.loading)
        model.on(ShareEvent.Line("Buy tape"))
        model.closeAndWait()
        assertEquals(listOf("Buy tape" to NoteOrigin.TYPED), notes(graph).map { it.text to it.origin })
        assertEquals(listOf("Saved a note"), log())
        assertTrue(graph.smallJobs.held.isEmpty())
    }

    @Test fun anEmptyWindowLeavesNothing() = runBlocking {
        window(ShareMode.NEW_NOTE).closeAndWait()
        val spaces = window(ShareMode.NEW_TASK, "n2")
        spaces.on(ShareEvent.Line("  \n"))
        spaces.on(ShareEvent.Save)
        spaces.closeAndWait()
        assertEquals(0, notes(graph).size)
        assertEquals(0, tasks(graph).size)
        assertEquals(emptyList(), log())
        assertTrue(graph.smallJobs.held.isEmpty())
    }

    @Test fun afterSaveItLooksAsAfterSharing() = runBlocking {
        val model = window(ShareMode.NEW_NOTE)
        model.on(ShareEvent.Line("Call the printer on Friday"))
        model.on(ShareEvent.Save)
        val after = model.shows { !it.fresh && it.about != null }
        assertEquals("", after.line)
        model.on(ShareEvent.MakeTask)
        assertEquals("2027-01-08", model.shows { it.made != null }.made!!.chosen)
        model.on(ShareEvent.Line("matte"))
        model.closeAndWait()
        assertEquals(listOf("Call the printer on Friday\nmatte"), notes(graph).map { it.text })
    }

    @Test fun aNewTaskIsOneTaskForItsDayAndNoNote() = runBlocking {
        val model = window(ShareMode.NEW_TASK)
        model.on(ShareEvent.Line("Call the printer on Friday"))
        model.on(ShareEvent.Save)
        val after = model.shows { it.made != null && !it.fresh }
        assertEquals("2027-01-08", after.made!!.chosen)
        model.closeAndWait()
        assertEquals(listOf("Call the printer" to "2027-01-08"), tasks(graph).map { it.text to it.doOn })
        assertEquals(0, notes(graph).size)
        assertEquals(listOf("Added a task"), log())
    }

    @Test fun aNewTaskLeftUnsavedIsSavedAllTheSame() = runBlocking {
        val model = window(ShareMode.NEW_TASK)
        model.on(ShareEvent.Line("Call the printer on Friday"))
        model.closeAndWait()
        assertEquals(listOf("2027-01-08"), tasks(graph).map { it.doOn })
    }

    @Test fun aLongLineKeepsAllItsWords() = runBlocking {
        val long = "word ".repeat(150).trim()
        val model = window(ShareMode.NEW_TASK)
        model.on(ShareEvent.Line(long))
        model.closeAndWait()
        assertEquals(long, tasks(graph).single().text)
    }

    @Test fun pasteAddsWhatWasCopied() {
        val note = window(ShareMode.NEW_NOTE)
        note.on(ShareEvent.Line("See"))
        note.on(ShareEvent.Paste("https://example.com/a"))
        assertEquals("See\nhttps://example.com/a", note.state.value.line)
        val task = window(ShareMode.NEW_TASK, "n2")
        task.on(ShareEvent.Line("Order"))
        task.on(ShareEvent.Paste("paper"))
        assertEquals("Order paper", task.state.value.line)
        note.on(ShareEvent.Line(""))
        task.on(ShareEvent.Line(""))
    }

    @Test fun addItShowsUntilTheButtonIsThere() = runBlocking {
        val model = StatusModel(graph)
        suspend fun shows(there: Boolean) = withTimeout(30_000) { model.state.first { !it.loading && it.addTile == there } }
        shows(true)
        noteTile(graph, true)
        shows(false)
        noteTile(graph, false)
        shows(true)
        Unit
    }

    @Test fun findSearchesTheNotes() = runBlocking {
        listOf("n1" to "Buy tape", "n2" to "Paper for the photo book").forEach { (id, text) ->
            window(ShareMode.NEW_NOTE, id).also { it.on(ShareEvent.Line(text)) }.closeAndWait()
        }
        val model = NotesModel(graph, "")
        suspend fun lines() = withTimeout(30_000) { model.state.first { !it.loading } }.months.flatMap { it.notes }.map { it.line }
        assertEquals(2, lines().size)
        model.on(dev.oneapp.app.ui.notes.NotesEvent.Search("PHOTO"))
        withTimeout(30_000) { model.state.first { s -> s.months.flatMap { it.notes }.map { it.line } == listOf("Paper for the photo book") } }
        Unit
    }
}

/** The button in quick settings, the three on the app's icon, and the window they open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewNoteWaysTest {
    private fun pump() = shadowOf(Looper.getMainLooper()).let { looper -> var left = 500; while (left-- > 0 && !looper.isIdle) looper.runOneTask() }
    private fun until(done: suspend () -> Boolean) = runBlocking { withTimeout(30_000) { while (!done()) { pump(); delay(10) } } }

    private fun tap(sdk: Int, locked: Boolean = false): Pair<List<String>, Intent> {
        val done = mutableListOf<String>()
        var opened: Intent? = null
        tileTap(app, sdk, locked, { done += "unlock"; it.run() },
            { pending: PendingIntent -> done += "pending"; opened = shadowOf(pending).savedIntent },
            { intent -> done += "intent"; opened = intent })
        return done to opened!!
    }

    @Test fun theButtonWorksOn13AndOn14AndAsksToUnlockFirst() {
        assertEquals(listOf("intent"), tap(33).first)
        assertEquals(listOf("pending"), tap(34).first)
        assertEquals(listOf("unlock", "pending"), tap(35, locked = true).first)
        val opened = tap(34).second
        assertEquals(ShareActivity.NEW_NOTE, opened.action)
        assertEquals(ShareActivity::class.java.name, opened.component!!.className)
    }

    @Test fun theIconOffersNewNoteNewTaskAndFind() {
        val xml = app.resources.getXml(R.xml.shortcuts)
        val labels = mutableListOf<String>()
        val opens = mutableListOf<Pair<String, String>>()
        val android = "http://schemas.android.com/apk/res/android"
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            if (xml.name == "shortcut") labels += app.getString(xml.getAttributeResourceValue(android, "shortcutShortLabel", 0))
            if (xml.name == "intent") {
                assertEquals(app.packageName, xml.getAttributeValue(android, "targetPackage"))
                opens += xml.getAttributeValue(android, "action") to xml.getAttributeValue(android, "targetClass")
            }
        }
        assertEquals(listOf("New note", "New task", "Find"), labels)
        assertEquals(
            listOf(ShareActivity.NEW_NOTE to ShareActivity::class.java.name, ShareActivity.NEW_TASK to ShareActivity::class.java.name,
                "dev.oneapp.app.FIND" to MainActivity::class.java.name),
            opens,
        )
    }

    @Test fun theWindowOpensEmptyAndBackSavesWhatWasTyped() {
        val screen = Robolectric.buildActivity(ShareActivity::class.java, Intent(app, ShareActivity::class.java).setAction(ShareActivity.NEW_NOTE)).setup()
        pump()
        assertTrue(screen.get().model!!.state.value.fresh)
        screen.get().model!!.on(ShareEvent.Line("Buy tape"))
        screen.get().onBackPressedDispatcher.onBackPressed()
        until { screen.get().isFinishing }
        runBlocking { assertEquals(listOf("Buy tape"), notes(app.graph).map { it.text }) }
    }

    @Test fun nothingOpensAfterAFailedUpdate() {
        OneApp::class.java.getDeclaredField("updateFailed").apply { isAccessible = true }.setBoolean(app, true)
        val screen = Robolectric.buildActivity(ShareActivity::class.java, Intent(app, ShareActivity::class.java).setAction(ShareActivity.NEW_TASK)).create()
        assertTrue(screen.get().isFinishing)
        assertNull(screen.get().model)
    }
}

/** Pictures of the empty window, of New task, of the line in Log and status and of Find. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NewNoteSheetTest {
    @get:Rule val compose = createComposeRule()

    @Composable private fun Surface(state: ShareState, on: (ShareEvent) -> Unit = {}) {
        Box(Modifier.fillMaxSize().background(Look.colors.surface).padding(Look.space.side)) { Box(Modifier.padding(top = 24.dp)) { ShareContent(state, on) } }
    }

    private val note = ShareState(loading = false, mode = ShareMode.NEW_NOTE, fresh = true)
    private val task = note.copy(mode = ShareMode.NEW_TASK)

    @Test fun emptyNote() {
        compose.shot("new-note") { Surface(note) }
        compose.checkRules()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithText("What do you want to keep?").assertIsDisplayed()
        compose.onNodeWithText("Paste").assertDoesNotExist()
    }

    @Test fun emptyNoteLarge() { compose.shot("new-note-200", textSize = 2f) { Surface(note) }; compose.checkRules() }
    @Test fun emptyTask() {
        compose.shot("new-task") { Surface(task) }
        compose.checkRules()
        compose.onNodeWithText("New task").assertIsDisplayed()
        compose.onNodeWithText("What do you want to do?").assertIsDisplayed()
    }
    @Test fun emptyTaskLarge() { compose.shot("new-task-200", textSize = 2f) { Surface(task) }; compose.checkRules() }

    @Test fun pasteWhileSomethingIsCopied() {
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "copied words"))
        val events = mutableListOf<ShareEvent>()
        compose.shot("new-note-paste") { Surface(note) { events += it } }
        compose.onNodeWithText("Paste").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf(ShareEvent.Paste("copied words"), ShareEvent.Save), events.filter { it != ShareEvent.Touched })
    }

    @Test fun addIt() {
        val events = mutableListOf<StatusEvent>()
        val state = StatusState(loading = false, allRunning = true, groups = listOf(SettingGroup("Phone", emptyList())), addTile = true)
        compose.shot("status-tile") { StatusScreen(state, { events += it }, {}, startGroup = "Phone") }
        compose.onNodeWithText("A button for new notes in quick settings").assertIsDisplayed()
        compose.onNodeWithText("Add it").performClick()
        assertEquals(listOf<StatusEvent>(StatusEvent.AddTile), events)
    }

    @Test fun find() {
        compose.shot("notes-find") { NotesScreen(NotesState(loading = false, search = "tape")) {} }
        compose.onNodeWithText("No note matches.").assertIsDisplayed()
    }
}
