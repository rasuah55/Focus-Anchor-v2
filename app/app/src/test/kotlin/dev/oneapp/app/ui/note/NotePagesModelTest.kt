package dev.oneapp.app.ui.note

import android.net.Uri
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.box.foundGroups
import dev.oneapp.app.ui.notes.NotesModel
import dev.oneapp.app.ui.notes.NotesState
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.PageState
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotePagesModelTest {
    private val clock = TestClock()
    private val graph = testGraph(clock)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private val link = "https://example.com/pots"

    private fun note(text: String, photos: List<String> = emptyList()): String = runBlocking { graph.runner.run(Action.AddNote(text, photoShas = photos)).ids.single() }
    private fun titlePages(title: String) = runBlocking {
        graph.store.quiet { many(Tables.page, "SELECT * FROM page").forEach { put(Tables.page, it.copy(title = title, state = PageState.OK)) } }
    }
    private fun waitFor(model: NoteModel, what: (NoteState) -> Boolean): NoteState = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

    // RO-N1, check 4
    @Test fun aBareLinkGoesByItsPagesTitleInNotesAndInTheBoxAndTheTextStays() {
        val id = note(link)
        titlePages("Clay pots that survive frost")
        val notes = NotesModel(graph)
        val row = runBlocking { withTimeout(30_000) { notes.state.first { s: NotesState -> !s.loading && s.months.isNotEmpty() } } }.months.single().notes.single()
        assertEquals("Clay pots that survive frost", row.line)
        assertEquals("example.com · Not filed · just now".substringBeforeLast(" · "), row.muted.substringBeforeLast(" · "))
        runBlocking {
            assertEquals(link, graph.store.get(Tables.note, id)!!.text)
            val found = foundGroups(graph, "pots", graph.searchBook.find("pots")).first { it.name == "Notes" }.rows.single()
            assertEquals("Clay pots that survive frost" to "example.com", found.title to found.line)
        }
    }

    @Test fun aNoteWithWordsBeforeItsLinkKeepsItsOwnFirstLine() {
        note("Read this\n$link")
        titlePages("Clay pots")
        val row = runBlocking { withTimeout(30_000) { NotesModel(graph).state.first { !it.loading && it.months.isNotEmpty() } } }.months.single().notes.single()
        assertEquals("Read this", row.line)
    }

    @Test fun tryAgainSetsThePageBackToWaiting() {
        val id = note(link)
        runBlocking { graph.store.quiet { many(Tables.page, "SELECT * FROM page").forEach { put(Tables.page, it.copy(state = PageState.FAILED, fetchedAt = 1, why = "x")) } } }
        val model = NoteModel(graph, id)
        val page = waitFor(model) { it.pages.isNotEmpty() }.pages.single()
        model.on(NoteEvent.RetryPage(page.id))
        waitFor(model) { it.pages.single().state == PageState.WAITING }
        runBlocking { assertNull(graph.store.get(Tables.page, page.id)!!.fetchedAt) }
    }

    @Test fun pickedPhotosAreCopiedInAndOneThatCantBeReadIsSaid() {
        val id = note("trip")
        val model = NoteModel(graph, id) { uri -> ByteArrayInputStream(if (uri.lastPathSegment == "bad") byteArrayOf(1) else jpeg + uri.lastPathSegment!!.toByte()) }
        waitFor(model) { it.text == "trip" }
        model.on(NoteEvent.AddPhotos(listOf("1", "2", "bad").map { Uri.parse("content://pick/$it") }))
        val state = waitFor(model) { it.photos.size == 2 && it.undo != null }
        assertEquals("Couldn't read that photo. The rest is saved.", state.undo!!.line)
        model.on(NoteEvent.Undo)
        waitFor(model) { it.photos.isEmpty() }
    }

    // RO-N2, check 3
    @Test fun removingAllANoteHadShowsItDeletedAndUndoBringsItBack() {
        val id = note("", listOf("aa.jpg"))
        val model = NoteModel(graph, id)
        val photo = waitFor(model) { it.photos.isNotEmpty() }.photos.single()
        model.on(NoteEvent.RemovePhoto(photo.id))
        waitFor(model) { it.gone && it.deleted }
        runBlocking { assertEquals(emptyList(), graph.db.noteQueries().pageTitles().first()) }
        model.on(NoteEvent.Undo)
        waitFor(model) { !it.gone && it.photos.size == 1 }
    }
}
