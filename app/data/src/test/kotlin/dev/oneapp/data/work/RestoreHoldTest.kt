package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What is saved while a copy is being brought back waits, and is done on what is there then (N3.2). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RestoreHoldTest {
    @get:Rule val temp = TemporaryFolder()

    private val clock = TestClock("2027-01-04T08:12")
    private val stores = mutableListOf<Store>()

    private fun phone() = memoryStore(clock).also { stores += it }

    @After fun close() = stores.forEach { it.db.close() }

    private fun runner(store: Store) = ActionRunner(store, listOf(NoteActions()))
    private suspend fun ActionRunner.note(text: String) = run(Action.AddNote(text, origin = NoteOrigin.TYPED))
    private suspend fun texts(store: Store) = store.db.daoOf(Tables.note).many(RoomRawQuery("SELECT * FROM note ORDER BY text")).map { it.text }

    private suspend fun copyOf(store: Store): File = temp.newFile("copy.zip").also { file ->
        file.outputStream().use { writeCopy(store.db, { null }, "0.1.0", clock.now(), clock.zone(), it) }
    }

    /** A restore onto a phone holding "mine", stopped while it keeps a copy of what is here until [go] is done. */
    private fun heldRestore(here: Store, reached: CompletableDeferred<Unit>, go: CompletableDeferred<Unit>) =
        Restore(here.db, here, temp.newFolder(), temp.newFolder(), { reached.complete(Unit); go.await(); null }, "0.1.0")

    private fun midRestore(fails: Boolean, check: suspend (here: Store) -> Unit) = runBlocking {
        val old = phone()
        runner(old).note("from the copy")
        val zip = copyOf(old)
        val here = phone()
        runner(here).note("mine")
        val reached = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        val restore = heldRestore(here, reached, go)
        ZipIn(zip).use { copy ->
            val found = restore.look(copy, null)
            withTimeout(30_000) {
                val applied = async(Dispatchers.Default) { runCatching { restore.apply(found) } }
                reached.await()
                val typed = launch(Dispatchers.Default) { runner(here).note("typed meanwhile") }
                val ticked = launch(Dispatchers.Default) { here.quiet { } ; here.write(By.ME, Action.BackUp) { did = "Wrote"; put(Tables.note, Note(id = "w", text = "written directly", createdAt = 1, updatedAt = 1)) } }
                delay(300)
                assertTrue(here.shut.value)
                assertFalse(typed.isCompleted, "saved before the copy was in")
                assertFalse(ticked.isCompleted, "saved before the copy was in")
                if (fails) go.completeExceptionally(IOException("No room")) else go.complete(Unit)
                val result = applied.await()
                if (fails) assertFailsWith<CantDo> { result.getOrThrow() } else result.getOrThrow()
                typed.join()
                ticked.join()
                assertFalse(here.shut.value)
            }
            check(here)
        }
    }

    @Test fun whatISaveWhileACopyComesInIsSavedIntoTheCopy() = midRestore(fails = false) { here ->
        assertEquals(listOf("from the copy", "typed meanwhile", "written directly"), texts(here))
    }

    @Test fun whenTheCopyFailsItGoesIntoWhatWasThere() = midRestore(fails = true) { here ->
        assertEquals(listOf("mine", "typed meanwhile", "written directly"), texts(here))
    }

    @Test fun aRestoreWaitsForWhatIsBeingSaved() = runBlocking {
        val store = phone()
        val inside = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        var began = false
        withTimeout(30_000) {
            val saving = launch(Dispatchers.Default) { store.saving { inside.complete(Unit); go.await() } }
            inside.await()
            val restoring = launch(Dispatchers.Default) { store.bringingBack { began = true } }
            delay(200)
            assertFalse(began)
            go.complete(Unit)
            restoring.join()
            saving.join()
        }
        assertTrue(began)
    }

    @Test fun runningWorkThatWaitsForAWaitingSaveDoesNotStopTheRestoreForGood() = runBlocking {
        val store = phone()
        store.patienceMs = 100
        val lock = Mutex()
        val running = CompletableDeferred<Unit>()
        val locked = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        withTimeout(30_000) {
            coroutineScope {
                // Inside the gate, then wants a lock whose holder is still to come to the gate.
                launch(Dispatchers.Default) { store.saving { running.complete(Unit); go.await(); lock.withLock { } } }
                running.await()
                val restoring = launch(Dispatchers.Default) { store.bringingBack { } }
                delay(20)
                launch(Dispatchers.Default) { lock.withLock { locked.complete(Unit); store.saving { } } }
                locked.await()
                go.complete(Unit)
                restoring.join()
            }
        }
    }
}
