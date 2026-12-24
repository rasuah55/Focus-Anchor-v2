package dev.oneapp.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val action = Action.EditNote("n1", "")

    @After fun close() = db.close()

    private fun note(id: String, text: String) = Note(id = id, text = text, createdAt = clock.now(), updatedAt = clock.now())
    private suspend fun add(note: Note) = store.write(By.ME, action) { did = "Added a note"; put(Tables.note, note) }!!

    @Test fun aWriteIsLoggedWithWhoAndWhy() = runTest {
        val id = store.write(By.APP, action, why = "Mentions Photo book") { did = "Filed under Photo book"; about = Kind.NOTE to "n1"; put(Tables.note, note("n1", "x")) }!!
        val entry = assertNotNull(store.get(Tables.log, id))
        assertEquals(listOf("Filed under Photo book", "Mentions Photo book", By.APP, "n1"), listOf(entry.did, entry.why, entry.by, entry.aboutId))
        assertEquals(1, entry.rev)
    }

    @Test fun undoOfANewRowPutsItInTheBin() = runTest {
        val log = add(note("n1", "Balcony planters"))
        assertTrue(store.undo(log).full)
        assertNull(store.get(Tables.note, "n1"))
        assertNotNull(store.any(Tables.note, "n1"))
        assertEquals(emptyList(), db.search().find("balcony*", 10))
    }

    @Test fun undoGivesTheOldWordsBack() = runTest {
        add(note("n1", "first words"))
        val log = store.write(By.ME, action) { did = "Edited a note"; put(Tables.note, get(Tables.note, "n1")!!.copy(text = "second words")) }!!
        store.undo(log)
        assertEquals("first words", store.get(Tables.note, "n1")!!.text)
        assertEquals(listOf("n1"), db.search().find("first*", 10).map { it.refId })
        assertEquals(Undo.DONE, store.get(Tables.log, log)!!.undo)
        assertEquals(0, store.undo(log).restored, "a second undo does nothing")
    }

    @Test fun undoLeavesWhatChangedSinceThen() = runTest {
        add(note("n1", "a"))
        val filed = store.write(By.APP, action) { did = "Filed"; put(Tables.note, get(Tables.note, "n1")!!.copy(filing = Filing.SURE, filingWhy = "Mentions A")) }!!
        store.write(By.ME, action) { did = "Moved"; put(Tables.note, get(Tables.note, "n1")!!.copy(filing = Filing.BY_ME)) }
        val result = store.undo(filed)
        val now = store.get(Tables.note, "n1")!!
        assertEquals(Filing.BY_ME, now.filing)
        assertNull(now.filingWhy)
        assertEquals(1, result.kept)
    }

    @Test fun theBinCanBeUndone() = runTest {
        add(note("n1", "a"))
        val log = store.write(By.ME, action) { did = "Deleted a note"; bin(Tables.note, get(Tables.note, "n1")!!) }!!
        assertNull(store.get(Tables.note, "n1"))
        assertTrue(store.undo(log).full)
        assertNotNull(store.get(Tables.note, "n1"))
    }

    @Test fun quietMayFillInASummaryButNeverTouchMyWords() = runTest {
        add(note("n1", "a"))
        store.quiet { put(Tables.note, get(Tables.note, "n1")!!.copy(summary = "short")) }
        assertEquals("short", store.get(Tables.note, "n1")!!.summary)
        assertFailsWith<IllegalArgumentException> { store.quiet { put(Tables.note, get(Tables.note, "n1")!!.copy(text = "changed")) } }
        assertEquals("a", store.get(Tables.note, "n1")!!.text)
    }

    @Test fun nothingChangedMeansNoLogLineAndNoNewRev() = runTest {
        add(note("n1", "a"))
        val before = store.get(Tables.note, "n1")!!.rev
        assertNull(store.write(By.ME, action) { did = "Nothing"; put(Tables.note, get(Tables.note, "n1")!!) })
        assertEquals(before, store.get(Tables.note, "n1")!!.rev)
    }

    @Test fun twoRowsWithTheSameOutsideKeyFailLoudly() = runTest {
        add(note("n1", "a").copy(outsideKey = "keep:1"))
        assertFailsWith<Exception> { add(note("n2", "b").copy(outsideKey = "keep:1")) }
        assertNull(store.any(Tables.note, "n2"))
    }
}
