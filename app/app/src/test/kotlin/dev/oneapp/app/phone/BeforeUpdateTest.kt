package dev.oneapp.app.phone

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.ui.status.UpdateFailed
import dev.oneapp.app.ui.status.UpdateFailedEvent
import dev.oneapp.app.ui.status.UpdateFailedState
import dev.oneapp.app.ui.status.updateReport
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.data.Store
import dev.oneapp.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** B3.2: an update copies the database first, and one that doesn't work leaves everything as it was. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
class BeforeUpdateTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database get() = context.getDatabasePath("one.db")
    private val copies get() = File(context.filesDir, "before-update")
    private val prefs get() = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val crash get() = File(context.noBackupFilesDir, "crash")

    /** The app under test has started once already; each test begins with nothing. */
    @Before fun clean() {
        listOf("", "-wal", "-shm", "-journal").forEach { File(database.path + it).delete() }
        copies.deleteRecursively()
        crash.delete()
        prefs.edit().clear().commit()
    }

    private fun installed(code: Int, text: String = "old rows", wal: String? = null) {
        database.parentFile!!.mkdirs()
        database.writeText(text)
        wal?.let { File(database.path + "-wal").writeText(it) }
        prefs.edit().putInt("code", code).commit()
    }

    private fun files(): List<String> = copies.list().orEmpty().sorted()

    private fun addNote(text: String) {
        val db = AppGraph.open(context)
        runBlocking { Store(db, TestClock()).write(By.ME, Action.AddNote(text)) { did = "Saved a note"; put(Tables.note, Note(id = text, text = text, createdAt = now, updatedAt = now)) } }
        db.close()
    }

    private fun notes(file: File): List<String> = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        db.rawQuery("SELECT text FROM note ORDER BY text", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
    }

    private fun openRoom() {
        val db = AppGraph.open(context)
        try { db.openHelper.writableDatabase } finally { db.close() }
    }

    @Test fun anUpdateLeavesACopyWithTheOldRows() {
        openSafely(context, 1) { openRoom() }
        addNote("Before the update")

        val opened = openSafely(context, 2) { openRoom(); "opened" }

        assertEquals("opened", opened)
        assertEquals(listOf("Before the update"), notes(File(copies, "one-1.db")))
        assertEquals(2, lastGoodVersion(context))
    }

    @Test fun anOpenerThatThrowsLeavesTheDatabaseByteForByte() {
        installed(1, "old rows", wal = "old log")
        val before = database.readBytes()

        val opened = openSafely(context, 2) {
            database.writeText("half changed")
            File(database.path + "-wal").writeText("new log")
            File(database.path + "-journal").writeText("new journal")
            error("No migration")
        }

        assertNull(opened)
        assertArrayEquals(before, database.readBytes())
        assertEquals("old log", File(database.path + "-wal").readText())
        assertEquals(false, File(database.path + "-journal").exists())
        assertEquals(1, lastGoodVersion(context))
        assertTrue(crash.readText().startsWith("IllegalStateException"))
    }

    @Test fun aRealDatabaseThatCannotBeOpenedStaysAsItWas() {
        openSafely(context, 1) { openRoom() }
        addNote("Mine")
        // Data made by a newer app than this one: Room has no way to open it.
        SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version = 99 }
        val before = database.readBytes()

        assertNull(openSafely(context, 2) { openRoom() })

        assertArrayEquals(before, database.readBytes())
    }

    @Test fun aStartThatWasKilledHalfWayGoesBackFirst() {
        installed(1, "old rows")
        // What a kill in the middle of the change leaves: the copy, the mark, and a changed database.
        openSafely(context, 2) { error("x") }
        database.writeText("half changed")
        File(database.path + "-wal").writeText("new log")

        var seen = ""
        openSafely(context, 2) { seen = database.readText() }

        assertEquals("old rows", seen)
        assertEquals(false, File(database.path + "-wal").exists())
        assertEquals("old rows", File(copies, "one-1.db").readText())
    }

    @Test fun theCopyIsNotWrittenOverWhileATryIsUnfinished() {
        installed(1, "old rows")
        openSafely(context, 2) { error("x") }
        // Putting back didn't work (no space, say): the broken files are still in place when the next version comes.
        database.writeText("broken")

        openSafely(context, 3) { }

        assertEquals("old rows", File(copies, "one-1.db").readText())
    }

    @Test fun afterGoingBackToTheOldVersionTheNextUpdateCopiesWhatIsThereThen() {
        installed(1, "old rows")
        openSafely(context, 2) { error("x") }
        openSafely(context, 1) { }
        database.writeText("old rows and newer ones")

        openSafely(context, 2) { error("x") }

        assertEquals("old rows and newer ones", database.readText())
        assertEquals("old rows and newer ones", File(copies, "one-1.db").readText())
    }

    @Test fun withoutRoomForACopyTheDatabaseIsNotOpened() {
        installed(1, "old rows")
        context.filesDir.mkdirs()
        copies.writeText("a file where the folder should be")
        var called = false

        assertNull(openSafely(context, 2) { called = true })

        assertEquals(false, called)
        assertEquals("old rows", database.readText())
        assertEquals(1, lastGoodVersion(context))
    }

    @Test fun aCopyThatStopsHalfWayKeepsTheOneThatWasThere() {
        installed(1, "old rows", wal = "old log")
        copies.mkdirs()
        File(copies, "one-1.db").writeText("an earlier whole copy")
        File(copies, "one-1.db-wal.part").mkdirs()          // the second file can't be written

        assertNull(openSafely(context, 2) { })

        assertEquals("old rows", database.readText())
        assertEquals("old log", File(database.path + "-wal").readText())
    }

    @Test fun aKillWhilePuttingBackIsMadeGoodByTheNextStart() {
        installed(1, "old rows")
        openSafely(context, 2) { error("x") }
        // Killed after the files were taken away and before the copy had its name: the mark is set and the database is gone.
        prefs.edit().putBoolean("trying", true).commit()
        database.delete()
        File(database.path + ".part").writeText("old")

        var seen = ""
        openSafely(context, 2) { seen = database.readText() }

        assertEquals("old rows", seen)
        assertEquals(false, File(database.path + ".part").exists())
    }

    @Test fun aKillWhileCopyingChangesNothing() {
        installed(1, "old rows")
        copies.mkdirs()
        File(copies, "one-1.db.part").writeText("old")

        openSafely(context, 2) { }

        assertEquals("old rows", database.readText())
        assertEquals(listOf("one-1.db"), files())
        assertEquals("old rows", File(copies, "one-1.db").readText())
    }

    @Test fun theCopiesOfTheLastTwoVersionsStay() {
        installed(1)
        for (code in 2..4) openSafely(context, code) { database.writeText("rows of $code") }

        assertEquals(listOf("one-2.db", "one-3.db"), files())
        assertEquals("rows of 3", File(copies, "one-3.db").readText())
    }

    @Test fun aFirstStartMakesNoCopy() {
        assertEquals("opened", openSafely(context, 1) { openRoom(); "opened" })
        assertEquals(emptyList<String>(), files())
        assertEquals(1, lastGoodVersion(context))
    }

    @Test fun theSameVersionMakesNoCopy() {
        installed(1)
        openSafely(context, 1) { }
        assertEquals(emptyList<String>(), files())
    }

    @Test fun theFailedScreenSaysItAndReportsOnlyWhereItBroke() {
        installed(1, "old rows")
        openSafely(context, 2) { error("sk-test-SECRET Balcony garden") }
        val report = updateReport(context, TestClock("2027-01-04T09:14"))
        assertTrue(report, report.contains("IllegalStateException at BeforeUpdateTest.kt:"))
        assertEquals(false, report.contains("SECRET") || report.contains("Balcony"))

        var asked: UpdateFailedEvent? = null
        compose.shot("update-failed") { UpdateFailed(UpdateFailedState()) { asked = it } }
        compose.onNodeWithText("The update didn't work, so I've gone back. Nothing was lost.").assertIsDisplayed()
        compose.onNodeWithText("Make a report").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(UpdateFailedEvent.TryAgain, asked)
        compose.checkRules()
    }

    @Test fun theFailedScreenWithItsReportAtTwiceTheTextSize() {
        installed(1)
        openSafely(context, 2) { error("x") }
        val state = UpdateFailedState(updateReport(context, TestClock("2027-01-04T09:14")))
        compose.shot("update-failed-200", textSize = 2f) { UpdateFailed(state) {} }
        compose.onNodeWithText("Share").assertIsDisplayed()
    }
}
