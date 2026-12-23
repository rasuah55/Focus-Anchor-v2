package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FindingActionsTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(FindingActions(), NoteActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun finding(id: String, topicId: String? = "t1", url: String? = "https://example.com/gold", state: FindingState = FindingState.NEW) =
        store.quiet {
            put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Gold price falls", what = "Gold fell 2% on Monday.",
                topicId = topicId, url = url, foundAt = clock.now(), state = state))
        }

    private suspend fun project(id: String, state: ProjectState = ProjectState.ACTIVE) = store.write(By.ME, Action.AddProject("Photo book")) {
        did = "Started Photo book"
        put(Tables.project, Project(id = id, title = "Photo book", state = state, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
    }

    private suspend fun helps(findingId: String, projectId: String, state: LinkState) = store.write(By.APP, Action.LinkFinding(findingId, listOf(projectId))) {
        did = "Suggested a project for a finding"
        link(Kind.FINDING to findingId, Kind.PROJECT to projectId, LinkRole.HELPS, By.APP, state)
    }

    private suspend fun signals(kind: SignalKind) = store.db.signal().many(RoomRawQuery("SELECT * FROM signal WHERE deletedAt IS NULL")).filter { it.kind == kind }

    private suspend fun notes() = store.db.note().many(RoomRawQuery("SELECT * FROM note WHERE deletedAt IS NULL"))

    private suspend fun digest(day: String) = store.write(By.APP, Action.BuildDigest(day)) {
        did = "Built the digest for $day"; put(Tables.digest, Digest(id = day, kind = DigestKind.DAILY, day = day, builtAt = clock.now(), standing = "", parts = emptyList()))
    }

    // Opening

    @Test fun openingIsQuietAndCountedOnce() = runTest {
        finding("f1")
        val out = runner.run(Action.OpenFinding("f1"))
        assertNull(out.logId)
        val f = assertNotNull(store.get(Tables.finding, "f1"))
        assertEquals(FindingState.READ, f.state)
        assertEquals(clock.now(), f.openedAt)
        assertEquals(1, signals(SignalKind.OPENED).size)
        runner.run(Action.OpenFinding("f1"))
        assertEquals(1, signals(SignalKind.OPENED).size)
    }

    @Test fun openingDropsLeftClosed() = runTest {
        finding("f1")
        store.quiet { put(Tables.signal, Signal(id = "left", at = clock.now(), kind = SignalKind.LEFT_CLOSED, itemKind = Kind.FINDING, itemId = "f1", topicId = "t1")) }
        runner.run(Action.OpenFinding("f1"))
        assertNull(store.get(Tables.signal, "left"))
    }

    @Test fun openingAGoneFindingSaysSo() = runTest {
        val e = assertFailsWith<CantDo> { runner.run(Action.OpenFinding("nope")) }
        assertEquals("That finding is gone.", e.message)
    }

    // Dismissing

    @Test fun undoOfDismissRemovesItsSignal() = runTest {
        finding("f1")
        val out = runner.run(Action.DismissFinding("f1"))
        assertEquals(FindingState.DISMISSED, store.get(Tables.finding, "f1")!!.state)
        assertEquals(1, signals(SignalKind.DISMISSED).size)
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(FindingState.NEW, store.get(Tables.finding, "f1")!!.state)
        assertEquals(0, signals(SignalKind.DISMISSED).size)
    }

    // Saving

    @Test fun savingTwiceGivesOneNote() = runTest {
        finding("f1")
        val first = runner.run(Action.SaveFinding("f1"))
        val second = runner.run(Action.SaveFinding("f1"))
        assertEquals("Saved", first.line)
        assertEquals("Already saved", second.line)
        assertNull(second.logId)
        assertEquals(listOf(Ids.from("saved|f1")), second.ids)
        assertEquals(1, notes().size)
        assertEquals(1, signals(SignalKind.SAVED).size)
    }

    @Test fun savingAgainAfterAnUndoBringsTheNoteBack() = runTest {
        finding("f1")
        runner.run(Action.UndoEntry(runner.run(Action.SaveFinding("f1")).logId!!))
        assertEquals(0, notes().size)
        assertEquals("Saved", runner.run(Action.SaveFinding("f1")).line)
        assertEquals(1, notes().size)
    }

    @Test fun dismissingTwiceCountsOnce() = runTest {
        finding("f1")
        runner.run(Action.DismissFinding("f1"))
        assertNull(runner.run(Action.DismissFinding("f1")).logId)
        assertEquals(1, signals(SignalKind.DISMISSED).size)
    }

    @Test fun theSavedNoteHoldsTitleWhatAndUrlAndIsFromTheFinding() = runTest {
        finding("f1")
        runner.run(Action.SaveFinding("f1"))
        val note = assertNotNull(store.get(Tables.note, Ids.from("saved|f1")))
        assertEquals("Gold price falls", note.title)
        assertEquals("Gold fell 2% on Monday.\n\nhttps://example.com/gold", note.text)
        assertEquals(NoteOrigin.FINDING, note.origin)
        assertEquals(Filing.WAITING, note.filing)
        assertEquals(1, store.db.page().many(RoomRawQuery("SELECT * FROM page WHERE deletedAt IS NULL")).size)
    }

    @Test fun savingUnderTheProjectsItHelpsFilesItThere() = runTest {
        project("p1"); project("p2")
        finding("f1")
        helps("f1", "p1", LinkState.ACTIVE)
        helps("f1", "p2", LinkState.SUGGESTED)
        clock.forward(days = 1)
        runner.run(Action.SaveFinding("f1"))
        val id = Ids.from("saved|f1")
        assertEquals(Filing.BY_ME, store.get(Tables.note, id)!!.filing)
        assertNotNull(store.get(Tables.link, linkId(id, "p1", LinkRole.IN)))
        assertNull(store.get(Tables.link, linkId(id, "p2", LinkRole.IN)))
        assertEquals(clock.now(), store.get(Tables.project, "p1")!!.lastWorkAt)
    }

    @Test fun savingOfAGoneFindingSaysSo() = runTest {
        val e = assertFailsWith<CantDo> { runner.run(Action.SaveFinding("nope")) }
        assertEquals("That finding is gone.", e.message)
        assertEquals(0, notes().size)
    }

    // Build stays with another package

    @Test fun buildDigestIsNotHandledHere() = runTest {
        assertNull(FindingActions().run(Action.BuildDigest("2027-01-04"), Ctx(store, By.APP, null)))
    }

    // Clearing old digests

    @Test fun clearingBinsOnlyEarlierDigestsAndUndoRestoresThem() = runTest {
        digest("2026-12-30"); digest("2027-01-03"); digest("2027-01-04"); digest("2027-01-05")
        val out = runner.run(Action.ClearDigests("2027-01-04"))
        assertEquals("Cleared 2 old digests", out.line)
        assertNull(store.get(Tables.digest, "2026-12-30"))
        assertNull(store.get(Tables.digest, "2027-01-03"))
        assertNotNull(store.get(Tables.digest, "2027-01-04"))
        assertNotNull(store.get(Tables.digest, "2027-01-05"))
        runner.run(Action.UndoEntry(out.logId!!))
        assertNotNull(store.get(Tables.digest, "2026-12-30"))
        assertNotNull(store.get(Tables.digest, "2027-01-03"))
    }

    @Test fun clearingWithNothingOldChangesNothing() = runTest {
        digest("2027-01-04")
        val out = runner.run(Action.ClearDigests("2027-01-04"))
        assertEquals("Nothing to clear", out.line)
        assertNull(out.logId)
        assertNotNull(store.get(Tables.digest, "2027-01-04"))
    }
}
