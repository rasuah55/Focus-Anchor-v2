package dev.oneapp.data.action

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotePagesAndPhotosTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(NoteActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun addresses(id: String) = db.noteQueries().pages(id).first().map { it.url }.toSet()
    private suspend fun photos(id: String) = db.noteQueries().photos(id).first().map { it.sha }

    // RO-N1, check 3
    @Test fun anAddressAddedByEditingGetsAPageAndOneTakenOutLosesItsLink() = runTest {
        val id = runner.run(Action.AddNote("https://a.example/one and words")).ids.single()
        val added = runner.run(Action.EditNote(id, "https://a.example/one and https://b.example/two."))
        assertEquals(setOf("https://a.example/one", "https://b.example/two"), addresses(id))
        runner.run(Action.UndoEntry(added.logId!!))
        assertEquals(setOf("https://a.example/one"), addresses(id))
        // Again after the undo: the page comes back with its link.
        val again = runner.run(Action.EditNote(id, "https://a.example/one and https://b.example/two"))
        assertEquals(setOf("https://a.example/one", "https://b.example/two"), addresses(id))
        runner.run(Action.UndoEntry(again.logId!!))

        val gone = runner.run(Action.EditNote(id, "words only"))
        assertEquals(emptySet(), addresses(id))
        runner.run(Action.UndoEntry(gone.logId!!))
        assertEquals(setOf("https://a.example/one"), addresses(id))
    }

    @Test fun anAddressGivenBesideTheTextStaysWhenTheTextChanges() = runTest {
        val id = runner.run(Action.AddNote("words", url = "https://a.example/shared")).ids.single()
        runner.run(Action.EditNote(id, "other words"))
        assertEquals(setOf("https://a.example/shared"), addresses(id))
    }

    @Test fun aNoteHasFivePagesAtMost() = runTest {
        val id = runner.run(Action.AddNote((1..4).joinToString(" ") { "https://a.example/$it" })).ids.single()
        runner.run(Action.EditNote(id, (1..7).joinToString(" ") { "https://a.example/$it" }))
        assertEquals(5, addresses(id).size)
    }

    // RO-N2, check 3
    @Test fun removingTheOnlyPhotoOfANoteWithoutWordsBinsBothAndUndoBringsBothBack() = runTest {
        val id = runner.run(Action.AddNote("", photoShas = listOf("aa.jpg"))).ids.single()
        val photo = db.noteQueries().photos(id).first().single()
        val out = runner.run(Action.Delete(Kind.PHOTO, photo.id))
        assertEquals("Removed a photo", out.line)
        assertNull(store.get(Tables.note, id))
        runner.run(Action.UndoEntry(out.logId!!))
        assertNotNull(store.get(Tables.note, id))
        assertEquals(listOf("aa"), photos(id))
        // From "Recently deleted" too: the note comes back with its photo.
        clock.forward(minutes = 1)
        runner.run(Action.Delete(Kind.PHOTO, photo.id))
        runner.run(Action.BringBack(Kind.NOTE, id))
        assertEquals(listOf("aa"), photos(id))
    }

    @Test fun aNoteWithWordsOrAnotherPhotoStays() = runTest {
        val words = runner.run(Action.AddNote("receipt", photoShas = listOf("aa.jpg"))).ids.single()
        runner.run(Action.Delete(Kind.PHOTO, db.noteQueries().photos(words).first().single().id))
        assertNotNull(store.get(Tables.note, words))
        val two = runner.run(Action.AddNote("", photoShas = listOf("bb.jpg", "cc.jpg"))).ids.single()
        runner.run(Action.Delete(Kind.PHOTO, db.noteQueries().photos(two).first().first().id))
        assertNotNull(store.get(Tables.note, two))
        assertEquals(listOf("cc"), photos(two))
    }

    // RO-N2, check 4
    @Test fun addedPhotosKeepTheirOrderAfterTheOnesThereAndOneUndoTakesThemAway() = runTest {
        val id = runner.run(Action.AddNote("trip", photoShas = listOf("aa.jpg"))).ids.single()
        val out = runner.run(Action.AddPhotos(id, listOf("dd.png", "bb.jpg", "cc.jpg")))
        assertEquals("Added 3 photos", out.line)
        assertEquals(listOf("aa", "dd", "bb", "cc"), photos(id))
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(listOf("aa"), photos(id))
        assertEquals("Added a photo", runner.run(Action.AddPhotos(id, listOf("ee.jpg"))).line)
    }
}
