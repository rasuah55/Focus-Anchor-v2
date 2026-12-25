package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.FolderIn
import dev.oneapp.core.sync.FolderOut
import dev.oneapp.core.sync.Good
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.BackupActions
import dev.oneapp.data.action.CantDo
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
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A folder on disk that can stop working: after [alive] operations every further one fails, as after a kill or a folder that has gone. */
private class DiskFolder(val dir: File) : Folder {
    var alive = Int.MAX_VALUE
    var used = 0
    /** No space: every file is cut off after this many bytes, and then either says so or, worse, says nothing. */
    var room = Int.MAX_VALUE
    var silent = false
    val written = mutableListOf<String>()

    private fun step() {
        if (++used > alive) throw IOException("The folder is gone")
    }

    override fun file(path: String, write: (OutputStream) -> Unit) {
        step()
        written += path
        FolderOut(dir).file(path) { real ->
            var left = room
            val cut = object : OutputStream() {
                override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
                override fun write(b: ByteArray, off: Int, len: Int) {
                    val n = minOf(len, left)
                    real.write(b, off, n)
                    left -= n
                    if (n < len && !silent) throw IOException("No space left")
                }
            }
            write(cut)
        }
        // A kill in the middle of writing leaves the file half written.
        if (used == alive) {
            val file = File(dir, path)
            file.writeBytes(file.readBytes().copyOf((file.length() / 2).toInt()))
            alive = 0
            throw IOException("Killed while writing")
        }
    }

    override fun paths(): List<String> { step(); return FolderIn(dir).paths() }
    override fun open(path: String): InputStream? { step(); return FolderIn(dir).open(path) }
    override fun rename(from: String, to: String) {
        step()
        check(!File(dir, to).exists()) { "rename onto a file that exists" }
        if (!File(dir, from).renameTo(File(dir, to))) throw IOException("No rename")
    }
    override fun delete(path: String) { step(); File(dir, path).delete() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupJobTest {
    @get:Rule val temp = TemporaryFolder()

    private val clock = TestClock("2027-01-04T08:12")
    private val store: Store = memoryStore(clock)
    private val folder by lazy { DiskFolder(temp.newFolder("picked")) }
    private var picked: Folder? = null
    private val phonePhotos = mutableMapOf<String, ByteArray>()
    private val index by lazy { File(temp.root, "backup-index.json") }
    private val job by lazy { BackupJob(store.db, store, { picked ?: folder }, { phonePhotos[it]?.inputStream() }, "0.1.0", index) }

    @After fun close() = store.db.close()

    private suspend fun setup(block: suspend Store.Tx.() -> Unit) = store.write(By.ME, Action.BackUp) { did = "Set up a test"; block() }

    private fun shaOf(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private suspend fun note(id: String, text: String) = setup { put(Tables.note, Note(id = id, text = text, createdAt = clock.now(), updatedAt = clock.now())) }

    private suspend fun photo(id: String, noteId: String, bytes: ByteArray): String {
        val sha = shaOf(bytes)
        phonePhotos["$sha.jpg"] = bytes
        setup { put(Tables.photo, Photo(id = id, noteId = noteId, sha = sha, ext = "jpg", position = 0, createdAt = clock.now())) }
        return "photos/$sha.jpg"
    }

    private fun names() = FolderIn(folder.dir).paths().sorted()
    private fun zips() = names().filter { it.startsWith("backup-") }

    /** The zip is whole, and these are the notes in it. */
    private fun notesIn(zip: String): List<String> = ZipIn(File(folder.dir, zip)).use { copy ->
        val photos = names().filter { it.startsWith("photos/") }.map { it.removePrefix("photos/") }.toSet()
        val result = Export.check(copy, photos, 1)
        assertTrue(result is Good, "$zip: $result")
        assertEquals(emptyList(), result.missingPhotos)
        Export.rows(copy, "note").map { Tables.note.fromJson(kotlinx.serialization.json.Json.parseToJsonElement(it) as kotlinx.serialization.json.JsonObject).text }.sorted().toList()
    }

    @Test fun aBackupHoldsEveryKeptTableThePhotosAndTheReadableFiles() = runTest {
        note("n1", "Paper for the photo book\n\"quoted\" बगीचा")
        val picture = photo("p1", "n1", byteArrayOf(1, 2, 3))
        setup { put(Tables.note, Note(id = "n2", text = "In the bin", createdAt = clock.now(), updatedAt = clock.now(), deletedAt = clock.now())) }

        val made = job.run()

        assertEquals(BackedUp(notes = 1, photos = 1), made)
        assertEquals(listOf("backup-2027-01-04.zip", picture, "readable/notes/2027/2027-01-04 Paper for the photo book.md"), names())
        assertEquals(listOf("In the bin", "Paper for the photo book\n\"quoted\" बगीचा"), notesIn("backup-2027-01-04.zip"))
        ZipIn(File(folder.dir, "backup-2027-01-04.zip")).use { zip ->
            assertEquals((Tables.all.map { "data/${it.name}.jsonl" } + "manifest.json").sorted(), zip.paths().sorted())
        }
        assertTrue("](../../../$picture)" in File(folder.dir, "readable/notes/2027/2027-01-04 Paper for the photo book.md").readText())
        assertEquals(true, StatusBook(store.db, clock).get("backup")?.ok)
    }

    @Test fun backUpNowSaysWhatItSavedAndCannotBeUndone() = runTest {
        note("n1", "One")
        note("n2", "Two")
        photo("p1", "n1", byteArrayOf(7))
        val outcome = ActionRunner(store, listOf(BackupActions { job })).run(Action.BackUp)
        assertEquals("Backed up", outcome.line)
        val line = assertNotNull(store.get(Tables.log, outcome.logId!!))
        assertEquals("Backed up 2 notes and 1 photo", line.did)
        assertEquals(Undo.NEVER, line.undo)
    }

    @Test fun withoutAFolderItSaysSo() = runTest {
        val none = BackupJob(store.db, store, { null }, { null })
        assertEquals("Pick a backup folder first.", assertFailsWith<CantDo> { none.run() }.message)
    }

    @Test fun aHalfWrittenZipLeavesYesterdaysAndTheNextRunRemovesThePart() = runTest {
        note("n1", "Yesterday")
        job.run()
        clock.forward(days = 1)
        note("n2", "Today")
        folder.room = 200
        folder.silent = true          // the folder says nothing: only reading back finds it

        assertFailsWith<IOException> { job.run() }

        assertEquals(listOf("backup-2027-01-04.zip"), zips())
        assertEquals(listOf("Yesterday"), notesIn("backup-2027-01-04.zip"))
        assertEquals(false, StatusBook(store.db, clock).get("backup")?.ok)

        File(folder.dir, "backup-2027-01-05.zip.part").writeText("half")          // as a kill would leave it
        folder.room = Int.MAX_VALUE
        job.run()
        assertEquals(listOf("backup-2027-01-04.zip", "backup-2027-01-05.zip"), zips())
        assertEquals(listOf("Today", "Yesterday"), notesIn("backup-2027-01-05.zip"))
    }

    @Test fun noSpaceLeftKeepsTheOldBackupAndAHalfCopiedPhotoIsNotTaken() = runTest {
        note("n1", "Old")
        job.run()
        clock.forward(days = 1)
        val picture = photo("p1", "n1", ByteArray(5000) { it.toByte() })
        folder.room = 100
        folder.silent = true

        assertFailsWith<IOException> { job.run() }

        assertEquals(listOf("backup-2027-01-04.zip"), zips())
        assertTrue(names().none { it.startsWith("photos/") })
        folder.room = Int.MAX_VALUE
        job.run()
        assertEquals(5000, File(folder.dir, picture).length())
    }

    /** A kill, or the folder going away, at every single step of a run, with a backup from the day before and one from the same day. */
    @Test fun aStopAtAnyStepKeepsAGoodBackupAndTheNextRunPutsItRight() = runTest {
        for (sameDay in listOf(false, true)) {
            var stop = 0
            while (true) {
                stop++
                folder.dir.deleteRecursively()
                folder.dir.mkdirs()
                index.delete()
                clock.set("2027-01-04T08:12")
                folder.alive = Int.MAX_VALUE
                setup { put(Tables.note, Note(id = "n1", text = "Old", createdAt = clock.now(), updatedAt = clock.now())) }
                photo("p1", "n1", byteArrayOf(1, 2, 3))
                job.run()
                val first = "backup-2027-01-04.zip"
                if (!sameDay) clock.forward(days = 1)
                // Something new each time, so every step of a run has work: a photo to copy and a readable file to write.
                val round = if (sameDay) 100 + stop else stop
                photo("q$round", "n1", byteArrayOf(4, round.toByte()))
                note("new$round", "New $round")
                folder.used = 0
                folder.alive = stop
                val failed = runCatching { job.run() }.isFailure

                // Whatever happened, what was backed up before is there and whole, under its own name or moved aside.
                val good = names().filter { it.startsWith("backup-") && (it.endsWith(".zip") || it.endsWith(".zip.old")) }
                assertTrue(good.any { it.startsWith(first) }, "stop $stop, same day $sameDay: ${names()}")
                for (zip in good) assertTrue("Old" in notesIn(zip), "stop $stop: $zip")

                folder.alive = Int.MAX_VALUE
                job.run()
                val today = "backup-${if (sameDay) "2027-01-04" else "2027-01-05"}.zip"
                assertEquals(if (sameDay) listOf(today) else listOf(first, today), zips(), "stop $stop")
                assertTrue("Old" in notesIn(today))
                assertEquals(phonePhotos.size, names().count { it.startsWith("photos/") }, "stop $stop: ${names()}")
                assertTrue("New $round" in notesIn(today), "stop $stop")
                assertTrue(names().any { it.endsWith("New $round.md") }, "stop $stop: ${names()}")
                assertTrue(names().none { it.endsWith(".part") }, "stop $stop: ${names()}")
                if (!failed) break
            }
            assertTrue(stop > 10, "only $stop steps")
        }
    }

    @Test fun onlyChangedReadableFilesAreWrittenAndGoneOnesAreTakenAway() = runTest {
        note("n1", "First")
        note("n2", "Second")
        job.run()
        folder.written.clear()

        setup { put(Tables.note, Note(id = "n2", text = "Second", createdAt = clock.now(), updatedAt = clock.now(), deletedAt = clock.now())) }
        note("n3", "Third")
        job.run()

        assertEquals(listOf("readable/notes/2027/2027-01-04 Third.md"), folder.written.filter { it.startsWith("readable/") })
        assertEquals(listOf("readable/notes/2027/2027-01-04 First.md", "readable/notes/2027/2027-01-04 Third.md"), names().filter { it.startsWith("readable/") })
    }

    @Test fun aNewFolderGetsEverything() = runTest {
        note("n1", "First")
        photo("p1", "n1", byteArrayOf(1))
        setup { put(Tables.setting, SettingRow(Settings.backupFolder.key, Settings.backupFolder.write("content://one"))) }
        job.run()
        val other = DiskFolder(temp.newFolder("other"))
        picked = other
        setup { put(Tables.setting, SettingRow(Settings.backupFolder.key, Settings.backupFolder.write("content://two"))) }
        job.run()
        assertEquals(3, FolderIn(other.dir).paths().size)
    }

    @Test fun aPhotoGoneFromThePhoneDoesNotStopTheBackup() = runTest {
        note("n1", "First")
        photo("p1", "n1", byteArrayOf(1))
        phonePhotos.clear()
        assertEquals(BackedUp(notes = 1, photos = 0), job.run())
        assertEquals(1, zips().size)
    }

    @Test fun sixtyDailyZipsLeaveSevenAndFour() {
        val first = LocalDate.parse("2027-01-01")
        val names = (0L until 60).map { "backup-${first.plusDays(it)}.zip" }
        val gone = toDelete(names + listOf("notes.txt", "backup-mine.zip"), 7, 4)
        val kept = names - gone.toSet()
        assertEquals(11, kept.size)
        assertTrue("notes.txt" !in gone && "backup-mine.zip" !in gone)
        // The last day is 1 March, a Monday: the seven newest, then the last day of each of the four weeks before theirs.
        val days = listOf("2027-03-01", "2027-02-28", "2027-02-27", "2027-02-26", "2027-02-25", "2027-02-24", "2027-02-23",
            "2027-02-21", "2027-02-14", "2027-02-07", "2027-01-31")
        assertEquals(days.map { "backup-$it.zip" }.sorted(), kept.sorted())
    }

    @Test fun theOneJustMadeStaysWhenTheClockIsBehind() = runTest {
        for (day in 1..20) File(folder.dir, "backup-2030-01-%02d.zip".format(day)).writeText("x")
        job.run()
        assertTrue("backup-2027-01-04.zip" in zips())
    }

    @Test fun otherFilesInThePickedFolderStay() = runTest {
        for (name in listOf("film.mp4.part", "notes.old", "letter.txt")) File(folder.dir, name).writeText("mine")
        job.run()
        assertTrue(names().containsAll(listOf("film.mp4.part", "notes.old", "letter.txt")))
    }

    @Test fun nothingButTheKeptTablesPhotosAndReadableFilesGetsIn() = runTest {
        StatusBook(store.db, clock).bad("ai", "sk-or-SECRET")
        job.run()
        for (path in names()) {
            if (!path.endsWith(".zip")) continue
            ZipIn(File(folder.dir, path)).use { zip -> for (entry in zip.paths()) assertTrue("SECRET" !in zip.open(entry)!!.readBytes().decodeToString(), entry) }
        }
        assertNull(names().firstOrNull { "key" in it.lowercase() })
    }

    @Test fun aFreshInstallDoesNotBackUpOverTheEarlierOnesFolder() = runTest {
        repeat(5) { note("n$it", "Note $it") }
        job.run()
        val before = File(folder.dir, "backup-2027-01-04.zip").readBytes()
        val fresh = memoryStore(clock)
        try {
            val again = BackupJob(fresh.db, fresh, { folder }, { null }, "0.1.0", File(temp.root, "fresh-index.json"))
            assertEquals("This folder has a backup with 5 notes, and this phone has 0. Restore it first, or pick another folder.", assertFailsWith<CantDo> { again.run() }.message)
        } finally {
            fresh.db.close()
        }
        assertTrue(before.contentEquals(File(folder.dir, "backup-2027-01-04.zip").readBytes()))
        assertEquals(5, notesIn("backup-2027-01-04.zip").size)
    }

    @Test fun manyNotesDeletedForGoodDoNotStopItsOwnBackup() = runTest {
        repeat(5) { note("n$it", "Note $it") }
        job.run()
        store.db.openHelper.writableDatabase.execSQL("DELETE FROM note WHERE id <> 'n4'")   // as emptying the bin does
        clock.forward(days = 1)
        assertEquals(1, job.run().notes)
    }
}
