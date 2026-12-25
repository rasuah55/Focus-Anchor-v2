package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.sync.OneDecision
import dev.oneapp.core.sync.OneProject
import dev.oneapp.core.sync.OneProjects
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NOTE_LIMIT
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.action.bringIn
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Words that are erased are gone from search; a deleted project comes back whole; a very long field and a big backup lose nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LeftWordsTest {
    @get:Rule val temp = TemporaryFolder()

    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions()))

    @After fun close() = store.db.close()

    private suspend fun <T : KeptRow> all(table: Table<T>): List<T> = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}"))
    private suspend fun found(word: String) = store.db.search().find(word, 10).map { it.refId }

    @Test fun aPageWhoseTextWasPutAwayIsNotFoundByItsWords() = runTest {
        val page = Page(id = "p", url = "https://example.com", canonicalUrl = "https://example.com", title = "Ferries", text = "Sailings to zanzibar", state = PageState.OK)
        store.write(By.ME, Action.BackUp) { did = "Read"; put(Tables.page, page) }
        assertEquals(listOf("p"), found("zanzibar"))

        store.quiet { put(Tables.page, all(Tables.page).single().copy(text = null)) }
        assertEquals(emptyList(), found("zanzibar"))
    }

    @Test fun erasingARestedPageAlsoTakesAnEntryThatWasLeftBehind() = runTest {
        store.write(By.ME, Action.BackUp) {
            did = "Read"
            bin(Tables.page, Page(id = "p", url = "https://example.com", canonicalUrl = "https://example.com", title = "Ferries"))
        }
        // As a phone has it that rested the page before this was put right.
        store.db.search().add(SearchEntry(kind = Kind.PAGE, refId = "p", title = "Ferries", body = "Sailings to zanzibar", at = 0))
        clock.forward(days = 40)

        TidyStep(store, SettingsBook(store)).run()

        assertTrue(all(Tables.page).isEmpty())
        assertEquals(emptyList(), found("zanzibar"))
    }

    @Test fun aProjectBroughtBackBringsTheNotesDeletedWithItAndNoOther() = runTest {
        store.write(By.ME, Action.BackUp) {
            did = "Started"
            put(Tables.project, Project(id = "pr", title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        val (with, before) = listOf("Paper", "Old quote").map { runner.run(Action.AddNote(it)).ids.single() }
        for (id in listOf(with, before)) runner.run(Action.FileNote(id, projectIds = listOf("pr")))
        runner.run(Action.Delete(Kind.NOTE, before))
        clock.forward(minutes = 5)
        runner.run(Action.Delete(Kind.PROJECT, "pr"))
        runner.run(Action.Delete(Kind.NOTE, with))

        runner.run(Action.BringBack(Kind.PROJECT, "pr"))

        assertNull(store.get(Tables.project, "pr")!!.deletedAt)
        assertNotNull(store.get(Tables.note, with))
        assertNull(store.get(Tables.note, before), "deleted earlier, on its own")
    }

    @Test fun veryLongFieldsOfAListFileAreCutAndKeptWholeInNotes() = runTest {
        val long = "word ".repeat(NOTE_LIMIT / 5 + 10)
        val names = listOf("a".repeat(NOTE_LIMIT), "b")
        val decision = OneDecision(choice = "Print", reason = "why $long", leansOn = names)
        val file = OneProjects(listOf(OneProject(key = "k", title = "Book", purpose = long, nextStep = "next $long", decisions = listOf(decision))), emptyList())

        bringIn(store, file)

        val project = all(Tables.project).single()
        assertTrue(project.purpose!!.length <= NOTE_LIMIT && long.startsWith(project.purpose!!))
        assertTrue(project.nextStep!!.length <= NOTE_LIMIT)
        val kept = all(Tables.decision).single()
        assertTrue(kept.reason!!.length <= NOTE_LIMIT)
        assertEquals(listOf(names[0]), kept.leansOn)
        val notes = all(Tables.note)
        assertTrue(notes.all { it.text.length <= NOTE_LIMIT })
        // Each whole text is there again when the parts' "k of n" lines are taken off.
        val whole = notes.map { it.text.substringAfter('\n') }.joinToString("")
        for (text in listOf(long, "next $long", "why $long", names.joinToString("\n"))) assertTrue(text.trim().takeLast(2000) in whole)
        val rows = notes.size
        assertEquals(rows, all(Tables.link).count { it.toId == project.id })
        bringIn(store, file)
        assertEquals(rows, all(Tables.note).size)
    }

    @Test fun aBackupIsReadAsAStreamAlsoWithAByteOrderMark() = runTest {
        val file = temp.newFile("anchor.json").apply { writeText("\uFEFF{\"backup_version\": 2, \"projects\": [{\"id\": \"p1\", \"title\": \"Photo book\"}]}") }
        assertEquals("Photo book", Anchor.read(file, clock.now())!!.rest.apart.projects.single().title)
    }
}
