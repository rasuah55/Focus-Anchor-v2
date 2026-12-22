package dev.oneapp.app.phone

import dev.oneapp.app.testGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.JobState
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Photo
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhotoWordsTest {
    private val graph = testGraph()

    @After fun close() = graph.db.close()

    /** Stands in for ML Kit: what each file says in each script; a file it doesn't know can't be read. */
    private class Pretend(private val says: Map<String, Pair<String, String>>) : WordReader {
        override suspend fun read(file: File, script: Script): String {
            val (latin, devanagari) = says[file.name] ?: throw IOException("unreadable")
            return if (script == Script.LATIN) latin else devanagari
        }
    }

    @Test fun theWordsOfWaitingPhotosAreSavedBesideThem() = runTest {
        graph.store.write(By.ME, Action.BackUp) {
            did = "Saved a note"
            put(Tables.note, Note(id = "n", text = "", createdAt = 1, updatedAt = 1))
            listOf("hindi", "english", "blank", "broken").forEach { put(Tables.photo, Photo(id = it, noteId = "n", sha = it, ext = "png", createdAt = 1)) }
        }
        val reader = Pretend(mapOf("hindi.png" to ("garden" to "बगीचा"), "english.png" to ("garden" to "garden"), "blank.png" to ("" to "")))
        PhotoWords(graph.store, File("photos"), reader).readWaiting()

        suspend fun photo(id: String) = graph.store.get(Tables.photo, id)!!
        assertEquals("बगीचा" to JobState.DONE, photo("hindi").words to photo("hindi").wordsState)
        assertEquals("garden" to JobState.DONE, photo("english").words to photo("english").wordsState)
        assertNull(photo("blank").words)
        assertEquals(JobState.NONE, photo("blank").wordsState)
        assertEquals(JobState.FAILED, photo("broken").wordsState)
    }
}
