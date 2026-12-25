package dev.oneapp.app.ui.bringin

import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.RoomRawQuery
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val JPEG = byteArrayOf(-1, -40, -1, -32, 0, 4, 0, 0)

private const val PROJECTS = """{"format": "one-projects", "version": 1, "projects": [
 {"key": "notion:p1", "title": "Photo book", "createdOn": "2026-03-01", "lastWorkedOn": "2026-11-02",
  "leftOff": "Chose the layout, photos not sorted", "decisions": [{"choice": "Print with Printly"}]},
 {"key": "notion:p2"}]}"""

private const val INTERESTS = """{"format": "one-interests", "version": 1,
 "topics": [{"key": "t1", "sentence": "What moves the price of gold", "title": "What moves gold", "area": "Finance"}]}"""

/** B3.4 and N4.1 on the screen: a file is picked, told apart, brought in, and what came of it is shown. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class ImportScreenTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temp = TemporaryFolder()
    private val graph = testGraph(TestClock("2027-01-04T08:12"))
    private val model by lazy { ImportModel(graph) }

    @Before fun open() {
        mainInPlace()
        graph.imports.clear()
    }

    @After fun close() { endModels(); graph.db.close() }

    private fun file(name: String, text: String): Uri = Uri.fromFile(File(temp.newFolder(), name).apply { writeText(text) })

    private fun zip(name: String, vararg entries: Pair<String, ByteArray>): Uri {
        val file = File(temp.newFolder(), name)
        ZipOutputStream(file.outputStream()).use { out ->
            for ((path, bytes) in entries) {
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return Uri.fromFile(file)
    }

    private fun keepZip(): Uri {
        val note = """{"createdTimestampUsec": 1000000, "userEditedTimestampUsec": 1000000, "title": "Balcony",
            "textContent": "Planters", "attachments": [{"filePath": "a.jpg"}, {"filePath": "gone.jpg"}]}"""
        return zip("takeout.zip", "Takeout/Keep/a.json" to note.toByteArray(), "Takeout/Keep/a.jpg" to JPEG, "Takeout/Keep/b.json" to "{".toByteArray())
    }

    private fun backup(): Uri = file("focus.json", """{"backup_version": 2, "projects": [{"id": "p1", "title": "Photo book"}],
        "tasks": [{"id": "t1", "title": "Sort", "project_id": "p1"}]}""")

    /** Also waits for the model to be free again, as a person's next tap would find it. */
    private fun waitFor(what: (ImportState) -> Boolean): ImportState = runBlocking {
        withTimeout(30_000) { model.state.first(what).also { model.job?.join() } }
    }

    private inline fun <reified T : ImportState> await(): T = waitFor { it is T } as T

    private fun show(name: String, dark: Boolean = false, textSize: Float = 1f) {
        compose.shot(name, dark, textSize) { val state by model.state.collectAsState(); ImportScreen(state, model::on) }
    }

    private fun draw(name: String, state: ImportState, dark: Boolean = false, textSize: Float = 1f) =
        compose.shot(name, dark, textSize) { ImportScreen(state) {} }

    private fun rows(table: String): Int = runBlocking {
        graph.db.note().many(RoomRawQuery("SELECT * FROM note")).size.takeIf { table == "note" }
            ?: graph.db.daoOf(Tables.project).many(RoomRawQuery("SELECT * FROM project WHERE deletedAt IS NULL")).size
    }

    private fun pickAny(uri: Uri) = model.on(ImportEvent.AnyFile(uri))

    private fun run() = runBlocking { assertTrue(graph.imports.work()) }

    @Test fun aFileThatSaysHelloIsNotKnown() {
        pickAny(file("hello.txt", "hello"))
        val start = waitFor { it is ImportState.Start && it.problem != null } as ImportState.Start
        assertEquals("I don't know this kind of file. Nothing was changed.", start.problem)
        show("import-unknown")
        compose.onNodeWithText("I don't know this kind of file. Nothing was changed.").assertIsDisplayed()
        compose.onNodeWithText("Choose a file").assertIsDisplayed()
        compose.checkRules()
        assertEquals(0, rows("note"))
    }

    @Test fun aFileFromALaterVersionSaysSo() {
        pickAny(file("p.json", """{"format": "one-projects", "version": 2, "projects": []}"""))
        val start = waitFor { it is ImportState.Start && it.problem != null } as ImportState.Start
        assertEquals("This file was made for a newer version of the app.", start.problem)
    }

    @Test fun aProjectsFileComesInAtOnceAgainAddsNothingAndUndoTakesItBack() {
        pickAny(file("p.json", PROJECTS))
        val first = await<ImportState.Listed>()
        assertEquals(listOf("Brought in 1 project.", "Couldn't read 1: project 2 has no title."), first.lines)
        show("import-listed")
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNodeWithText("Undo").assertIsDisplayed()
        model.on(ImportEvent.Done)
        pickAny(file("p.json", PROJECTS))
        val again = await<ImportState.Listed>()
        assertEquals("Already here: 1.", again.lines.first())
        assertNull(again.logId)
        assertEquals(1, rows("project"))
        model.on(ImportEvent.Done)
        runBlocking { graph.runner.run(dev.oneapp.core.action.Action.UndoEntry(first.logId!!)) }
        assertEquals(0, rows("project"))
        pickAny(file("p.json", PROJECTS))
        await<ImportState.Listed>()
        model.on(ImportEvent.Undo)
        waitFor { it is ImportState.Listed && it.lines == listOf("Undone") }
        assertEquals(0, rows("project"))
    }

    @Test fun newTopicsCanAllBeFollowed() {
        pickAny(file("i.json", INTERESTS))
        val listed = await<ImportState.Listed>()
        assertEquals(1, listed.newTopics.size)
        draw("import-topics", listed)
        compose.onNodeWithText("Follow all of these").assertIsDisplayed()
        model.on(ImportEvent.Follow)
        waitFor { it is ImportState.Listed && it.newTopics.isEmpty() }
        assertEquals(TopicState.ACTIVE, runBlocking { graph.store.get(Tables.topic, listed.newTopics.single())!!.state })
    }

    @Test fun aBackupZipGoesToRestore() {
        val uri = zip("one.zip", "manifest.json" to "{}".toByteArray())
        pickAny(uri)
        assertEquals(uri, await<ImportState.Backup>().uri)
        assertNull(graph.imports.anchor())
        assertTrue(graph.imports.zips().isEmpty())
    }

    @Test fun bothFilesRunAskAndReport() {
        show("import-start")
        compose.onNodeWithText("FocusAnchor's file").assertIsDisplayed()
        compose.onNodeWithText("Google Takeout zip").assertIsDisplayed()
        compose.checkRules()
        model.on(ImportEvent.Anchor(backup()))
        waitFor { it is ImportState.Chosen }
        model.on(ImportEvent.Zips(listOf(keepZip())))
        val chosen = waitFor { it is ImportState.Chosen && it.zips.isNotEmpty() } as ImportState.Chosen
        assertEquals("focus.json", chosen.anchor)
        assertEquals(listOf("takeout.zip"), chosen.zips)
        // A screen opened again shows the same at once.
        assertEquals(chosen, ImportModel(graph).state.value)
        model.on(ImportEvent.BringIn)
        assertEquals(ImportState.Running, model.state.value)
        assertEquals(ImportState.Running, ImportModel(graph).state.value)
        run()
        assertEquals(ImportState.Ask(1, 1), await<ImportState.Ask>())
        assertEquals(0, rows("project"))
        assertTrue(graph.imports.zips().isNotEmpty())
        model.on(ImportEvent.BringRest)
        run()
        val report = await<ImportState.Report>()
        assertEquals(1, report.notes)
        assertEquals(1, report.photos)
        assertEquals(listOf("b.json: The file is damaged.", "gone.jpg: Its photo isn't in the zip.").sorted(), report.missed.sorted())
        assertEquals(1, rows("project"))
        assertNull(graph.imports.anchor())
        assertTrue(graph.imports.zips().isEmpty())
        model.on(ImportEvent.Done)
        assertEquals(ImportState.Start(), model.state.value)
        // The same files again add nothing, and there is nothing left to ask.
        model.on(ImportEvent.Anchor(backup()))
        waitFor { it is ImportState.Chosen }
        model.on(ImportEvent.Zips(listOf(keepZip())))
        waitFor { it is ImportState.Chosen && it.zips.isNotEmpty() }
        model.on(ImportEvent.BringIn)
        run()
        assertEquals(1, await<ImportState.Report>().notes)
        assertEquals(1, rows("note"))
        assertEquals(1, rows("project"))
    }

    @Test fun leaveThemKeepsProjectsOutAndDropsTheCopies() {
        pickAny(backup())
        waitFor { it is ImportState.Chosen }
        model.on(ImportEvent.BringIn)
        run()
        await<ImportState.Ask>()
        model.on(ImportEvent.LeaveRest)
        await<ImportState.Report>()
        assertEquals(0, rows("project"))
        assertNull(graph.imports.anchor())
    }

    @Test fun aRestoreStopsTheRunAndItIsRunAgain() = runBlocking {
        pickAny(keepZip())
        waitFor { it is ImportState.Chosen }
        model.on(ImportEvent.BringIn)
        graph.jobs.alone { assertFalse(graph.imports.work()) }
        assertEquals(0, rows("note"))
        assertEquals(ImportState.Running, model.state.value)
        run()
        assertEquals(1, await<ImportState.Report>().notes)
    }

    @Test fun aWrongFileIsNamed() {
        model.on(ImportEvent.Anchor(file("notes.json", """{"backup_version": 1}""")))
        waitFor { it is ImportState.Chosen }
        model.on(ImportEvent.BringIn)
        run()
        val report = await<ImportState.Report>()
        assertEquals(listOf("notes.json"), report.wrong)
        show("import-wrong")
        compose.onNodeWithText("That isn't a FocusAnchor backup or a Keep export.").assertIsDisplayed()
    }

    private val chosen = ImportState.Chosen("focusanchor-backup.json", listOf("takeout-20261220T101500Z-001.zip", "takeout-20261220T101500Z-002.zip"))
    private val report = ImportState.Report(812, 240, listOf("Balcony: Its photo isn't in the zip.", "a1.json: The file is damaged.", "scan: It's empty."), emptyList())

    @Test fun whatKeepHadThrownAwayAndItsRemindersAreSaid() {
        draw("import-thrown", ImportState.Report(3, 0, emptyList(), emptyList(), thrown = 41, keep = true))
        compose.onNodeWithText("41 you had thrown away in Keep are in Deleted.").assertIsDisplayed()
        compose.onNodeWithText("Reminders don't come along from Keep. Set the ones you still need with Remind me on the note.").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun oneThrownAwayIsSaidAsOne() {
        draw("import-thrown-200", ImportState.Report(3, 0, emptyList(), emptyList(), thrown = 1, keep = true), textSize = 2f)
        compose.onNodeWithText("One you had thrown away in Keep is in Deleted.").assertExists()
    }

    @Test fun pictureChosen() {
        draw("import-chosen", chosen)
        compose.checkRules()
    }

    @Test fun pictureChosenBig() = draw("import-chosen-big", chosen, textSize = 2f)

    @Test fun pictureRunning() {
        draw("import-running", ImportState.Running)
        compose.onNodeWithText("Bringing them in. You can leave this screen.").assertIsDisplayed()
    }

    @Test fun pictureQuestion() {
        draw("import-question", ImportState.Ask(4, 12))
        compose.onNodeWithText("There are also 4 projects and 12 tasks in this file. Bring them in?").assertIsDisplayed()
        compose.onNodeWithText("Bring them in").assertIsDisplayed()
        compose.onNodeWithText("Leave them").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun pictureQuestionDark() = draw("import-question-dark", ImportState.Ask(4, 12), dark = true)

    @Test fun pictureQuestionBig() = draw("import-question-big", ImportState.Ask(4, 12), textSize = 2f)

    @Test fun pictureReport() {
        draw("import-report", report)
        compose.onNodeWithText("812 notes and 240 photos came in. 3 didn't:").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun pictureReportDark() = draw("import-report-dark", report, dark = true)

    @Test fun pictureReportBig() = draw("import-report-big", report, textSize = 2f)
}
