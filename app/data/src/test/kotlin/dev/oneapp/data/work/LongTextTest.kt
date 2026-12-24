package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.sync.readOneFile
import dev.oneapp.data.StatusBook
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
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A row beyond about 2 MB can't be read back on Android: a text of 3 MB comes in as several notes, every way in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LongTextTest {
    @get:Rule val temp = TemporaryFolder()
    private val store = memoryStore(TestClock("2027-01-04T07:30"))

    /** Three million characters, in lines, so that every one can be checked. */
    private val long = (1..300_000).joinToString("\n") { "%09d".format(it) }

    @After fun close() = store.db.close()

    private suspend fun notes() = store.db.daoOf(Tables.note).many(RoomRawQuery("SELECT * FROM note WHERE deletedAt IS NULL ORDER BY rowid"))
    private suspend fun logs() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log"))

    private fun assertWhole(notes: List<Note>, text: String) {
        assertTrue(notes.size > 1)
        assertTrue(notes.all { it.text.length <= NOTE_LIMIT })
        val parts = notes.sortedBy { it.text.substringBefore(' ').toInt() }.joinToString("") { it.text.substringAfter('\n') }
        assertEquals(text.length, parts.length)
        assertTrue(text == parts)
    }

    @Test fun typedOrSharedTextIsCutAndTheLogStaysSmall() = runTest {
        ActionRunner(store, listOf(NoteActions(), CommonActions())).run(Action.AddNote(long))
        assertWhole(notes(), long)
        assertTrue(logs().single().action.length < 500_000)
    }

    @Test fun aKeepNoteIsCutComesOnceAndComesBackWhole() = runTest {
        val zip = File(temp.root, "takeout.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("Takeout/Keep/a.json"))
            val json = """{"createdTimestampUsec": 5, "title": "Long", "textContent": "${long.replace("\n", "\\n")}"}"""
            it.write(json.toByteArray())
            it.closeEntry()
        }
        val importer = Importer(store, StatusBook(store.db, store.clock)) { null }
        assertEquals(1, importer.run(null, listOf(zip), false).notes)
        assertWhole(notes(), long)
        val count = notes().size
        val entries = logs().size
        importer.run(null, listOf(zip), false)
        assertEquals(count, notes().size)
        assertEquals(entries, logs().size)
        store.undo(logs().single().id)
        assertEquals(0, notes().size)
        importer.run(null, listOf(zip), false)
        assertWhole(notes(), long)
    }

    @Test fun whereAProjectWasLeftOffIsCutToo() = runTest {
        val file = readOneFile("""{"format": "one-projects", "version": 1, "projects": [{"key": "k", "title": "Book", "leftOff": "${long.replace("\n", "\\n")}"}]}""")
        bringIn(store, file)
        assertWhole(notes(), long)
        val count = notes().size
        bringIn(store, file)
        assertEquals(count, notes().size)
        assertEquals(count, store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link")).size)
    }
}
