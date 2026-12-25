package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.CopyWriter
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.FolderIn
import dev.oneapp.core.sync.FolderOut
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.core.sync.ZipOut
import dev.oneapp.data.Store
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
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
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DAMAGED = "This copy is damaged. Nothing was changed."
private const val NEWER = "This copy was made by a newer version of the app. Update the app first."
private const val NOT_SAVED = "Couldn't save the file. Nothing on your phone changed."

/** A folder on disk; after [alive] operations every further one fails. */
private class DirFolder(val dir: File) : Folder {
    var alive = Int.MAX_VALUE
    private fun step() { if (alive-- <= 0) throw IOException("The folder is gone") }
    override fun file(path: String, write: (OutputStream) -> Unit) { step(); FolderOut(dir).file(path, write) }
    override fun paths(): List<String> { step(); return FolderIn(dir).paths() }
    override fun open(path: String): InputStream? { step(); return FolderIn(dir).open(path) }
    override fun rename(from: String, to: String) { step(); if (!File(dir, from).renameTo(File(dir, to))) throw IOException("No rename") }
    override fun delete(path: String) { step(); File(dir, path).delete() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RestoreTest {
    @get:Rule val temp = TemporaryFolder()

    private val clock = TestClock("2027-01-04T08:12")
    private val phones = mutableListOf<Phone>()

    /** One phone: its database, its files, and the folder it has picked (or none). */
    private inner class Phone(name: String) {
        val store: Store = memoryStore(clock)
        val files: File = temp.newFolder("$name${phones.size}-files")
        val cache: File = temp.newFolder("$name${phones.size}-cache")
        var folder: DirFolder? = null
        val restore = Restore(store.db, store, files, cache, { folder }, "0.1.0")
        val job = BackupJob(store.db, store, { folder }, { File(files, "photos/$it").takeIf { f -> f.isFile }?.inputStream() }, "0.1.0", File(files, "backup-index.json"))
        init { phones += this }

        fun photoNames() = File(files, "photos").list().orEmpty().sorted()
        fun kept() = runBlocking { keptLines(store.db) }
    }

    @After fun close() = phones.forEach { it.store.db.close() }

    private suspend fun Phone.write(block: suspend Store.Tx.() -> Unit) = store.write(By.ME, Action.BackUp) { did = "Set up a test"; block() }

    private suspend fun Phone.note(id: String, text: String, gone: Long? = null) =
        write { put(Tables.note, Note(id = id, text = text, createdAt = clock.now(), updatedAt = clock.now(), deletedAt = gone)) }

    private suspend fun Phone.photo(id: String, noteId: String, bytes: ByteArray): String {
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        File(files, "photos").apply { mkdirs() }.resolve("$sha.jpg").writeBytes(bytes)
        write { put(Tables.photo, Photo(id = id, noteId = noteId, sha = sha, ext = "jpg", createdAt = clock.now())) }
        return "$sha.jpg"
    }

    /** The old phone with something in several tables, backed up by the real backup step. */
    private suspend fun backedUp(): Pair<Phone, File> {
        val old = Phone("old")
        val dir = temp.newFolder("picked")
        old.folder = DirFolder(dir)
        old.note("n1", "Balcony planters\nSecond line \"quoted\" बगीचा")
        old.note("n2", "Thrown away", gone = clock.now())
        old.photo("p1", "n1", byteArrayOf(1, 2, 3))
        old.photo("p2", "n1", byteArrayOf(4, 5, 6, 7))
        old.write {
            put(Tables.project, Project(id = "pr", title = "Photo book", names = listOf("book"), stateSince = clock.now(), lastWorkAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
            put(Tables.link, Link(id = "l1", fromKind = Kind.NOTE, fromId = "n1", toKind = Kind.PROJECT, toId = "pr", role = LinkRole.IN, createdAt = clock.now()))
            put(Tables.task, Task(id = "t1", text = "Order paper", projectId = "pr", createdAt = clock.now(), updatedAt = clock.now()))
            put(Tables.setting, SettingRow(Settings.backupFolder.key, Settings.backupFolder.write("content://old")))
            put(Tables.setting, SettingRow(Settings.monthLimitInr.key, Settings.monthLimitInr.write(500)))
            put(Tables.spend, Spend(id = "s1", at = clock.now(), month = "2027-01", service = "exa", job = "look", units = 1, usd = 0.01, inr = 0.9))
        }
        old.store.db.counter().set("desktop.sent", 7)
        old.job.run()
        return old to dir
    }

    private fun zipOf(dir: File) = dir.listFiles()!!.single { it.name.startsWith("backup-") }

    /** A phone that already has things of its own. */
    private suspend fun used(): Phone {
        val phone = Phone("used")
        phone.note("mine", "Only here")
        phone.photo("m1", "mine", byteArrayOf(9, 9))
        phone.store.db.counter().set("desktop.sent", 3)
        return phone
    }

    private class Before(val rows: Map<Table<out KeptRow>, List<String>>, val photos: List<String>, val rev: Long?, val sent: Long?)

    private suspend fun Phone.before() = Before(kept(), photoNames(), store.db.counter().value("rev"), store.db.counter().value("desktop.sent"))

    private suspend fun Phone.unchanged(before: Before, why: String = "") {
        assertEquals(before.rows, kept(), why)
        assertEquals(before.photos, photoNames(), why)
        assertEquals(before.rev, store.db.counter().value("rev"), why)
        assertEquals(before.sent, store.db.counter().value("desktop.sent"), why)
    }

    /** The zip again with one entry changed; with rehash the manifest is made to fit, so only the change itself is judged. */
    private fun rewrite(zip: File, entry: String, rehash: Boolean, change: (ByteArray) -> ByteArray) {
        val entries = ZipFile(zip).use { z -> z.entries().toList().associateTo(LinkedHashMap()) { it.name to z.getInputStream(it).readBytes() } }
        val old = entries.getValue(entry)
        val new = change(old)
        entries[entry] = new
        if (rehash) {
            fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
            entries["manifest.json"] = entries.getValue("manifest.json").decodeToString().replace(sha(old), sha(new)).toByteArray()
        }
        ZipOutputStream(zip.outputStream()).use { out -> entries.forEach { (name, bytes) -> out.putNextEntry(ZipEntry(name)); out.write(bytes); out.closeEntry() } }
    }

    private suspend fun Phone.bring(copy: CopyIn, photos: CopyIn? = null) = restore.apply(restore.look(copy, photos))

    @Test fun backupEmptyDatabaseRestoreGivesEqualRowsAndEqualPhotos() = runTest {
        val (old, dir) = backedUp()
        val new = Phone("new")

        val found = new.restore.look(FolderIn(dir), null)
        assertEquals(Triple(clock.now(), 1, 2), Triple(found.madeAt, found.notes, found.photos))
        assertEquals(emptyList(), new.restore.apply(found))

        val expected = old.kept().mapValues { (table, lines) ->
            // The backup line is written after the zip, and the folder is picked again on this phone.
            when (table.name) {
                "setting" -> lines.filterNot { Settings.backupFolder.key in it }
                else -> lines
            }
        }
        assertEquals(expected.mapValues { it.value.sorted() }, new.kept().mapValues { it.value.sorted() })
        assertEquals(old.photoNames(), new.photoNames())
        for (name in old.photoNames()) assertTrue(File(old.files, "photos/$name").readBytes().contentEquals(File(new.files, "photos/$name").readBytes()))

        val highest = Tables.all.maxOf { t -> new.store.db.daoOf(t).many(RoomRawQuery("SELECT * FROM ${t.name}")).maxOfOrNull { it.rev } ?: 0 }
        assertEquals(highest, new.store.db.counter().value("rev"))
        assertNull(new.store.db.counter().value("desktop.sent"))
        assertEquals("n1", new.store.db.search().find("balcony*", 10).single().refId)
        assertTrue(new.store.db.search().find("thrown*", 10).isEmpty())
        assertNull(new.store.get(Tables.setting, Settings.backupFolder.key))
        assertTrue(!File(new.files, "before-restore").exists())      // the phone was empty
    }

    @Test fun onAUsedPhoneEverythingIsReplacedAndWhatWasThereIsKeptInTheBackupFolder() = runTest {
        val (old, dir) = backedUp()
        val new = used()
        val mine = temp.newFolder("mine")
        new.folder = DirFolder(mine)
        File(new.files, "outbox").mkdirs()
        File(new.files, "outbox/sent-photos.txt").writeText("x 1\n")
        File(new.files, "backup-index.json").writeText("{}")

        new.bring(FolderIn(dir))

        assertNull(new.store.get(Tables.note, "mine"))
        assertEquals(old.kept().getValue(Tables.note).sorted(), new.kept().getValue(Tables.note).sorted())
        assertTrue(new.store.db.search().find("only*", 10).isEmpty())
        assertTrue(!File(new.files, "outbox/sent-photos.txt").exists() && !File(new.files, "backup-index.json").exists())
        val kept = mine.listFiles()!!.single()
        assertEquals("before-restore-2027-01-04-081200.zip", kept.name)

        // The file made first is a whole copy: it brings back what was there.
        val again = Phone("again")
        ZipIn(kept).use { again.bring(it) }
        assertEquals(listOf("Only here"), again.store.db.note().many(RoomRawQuery("SELECT * FROM note")).map { it.text })
        assertEquals(1, again.photoNames().size)
    }

    @Test fun moneySpentSinceTheCopyStaysSpent() = runTest {
        val (_, dir) = backedUp()
        val new = used()
        new.write { put(Tables.spend, Spend(id = "since", at = clock.now(), month = "2027-01", service = "openrouter:p", job = "back", units = 1, usd = 1.0, inr = 90.0)) }

        new.bring(FolderIn(dir))

        val spent = new.store.db.daoOf(Tables.spend).many(RoomRawQuery("SELECT * FROM spend"))
        assertEquals(listOf("s1", "since"), spent.map { it.id }.sorted())
    }

    @Test fun withoutABackupFolderTheFileMadeFirstStaysInTheAppsFiles() = runTest {
        val (_, dir) = backedUp()
        val new = used()
        new.bring(FolderIn(dir))
        assertEquals(listOf("before-restore-2027-01-04-081200.zip"), File(new.files, "before-restore").list()!!.toList())
    }

    @Test fun aFolderThatStopsWorkingAtAnyStepStillKeepsTheFileMadeFirst() = runTest {
        val (old, dir) = backedUp()
        for (stop in 0..4) {
            val new = used()
            val mine = temp.newFolder("mine$stop")
            new.folder = DirFolder(mine).also { it.alive = stop }
            new.bring(FolderIn(dir))
            val whole = (mine.listFiles().orEmpty().toList() + File(new.files, "before-restore").listFiles().orEmpty()).filter { it.name.endsWith(".zip") }
            assertEquals(1, whole.size, "stop $stop")
            assertEquals(old.kept().getValue(Tables.note).size, new.kept().getValue(Tables.note).size, "stop $stop")
        }
    }

    @Test fun oneChangedByteRefusesTheCopyAndChangesNothing() = runTest {
        val (_, dir) = backedUp()
        rewrite(zipOf(dir), "data/note.jsonl", rehash = false) { it.copyOf().also { b -> b[b.size / 2] = (b[b.size / 2] + 1).toByte() } }
        val new = used()
        val before = new.before()

        assertEquals(DAMAGED, assertFailsWith<CantDo> { new.restore.look(FolderIn(dir), null) }.message)
        ZipIn(zipOf(dir)).use { zip -> assertEquals(DAMAGED, assertFailsWith<CantDo> { new.restore.look(zip, null) }.message) }

        new.unchanged(before)
        assertTrue(new.cache.list()!!.isEmpty())
    }

    @Test fun aCutOffZipIsRefusedAndAnOlderGoodOneIsTakenFromTheFolder() = runTest {
        val (old, dir) = backedUp()
        val first = zipOf(dir)
        clock.forward(days = 1)
        old.note("n3", "Written the next day")
        old.job.run()
        val second = File(dir, "backup-2027-01-05.zip")
        val whole = second.readBytes()
        val new = Phone("new")
        for (part in listOf(0, 1, whole.size / 4, whole.size / 2, whole.size - 30, whole.size - 1)) {
            second.writeBytes(whole.copyOf(part))
            val found = new.restore.look(FolderIn(dir), null)
            assertEquals(1, found.notes, "cut to $part")             // yesterday's, and its date says so
            assertEquals(clock.now() - 86_400_000, found.madeAt)
        }
        first.writeBytes(first.readBytes().copyOf(40))
        assertEquals(DAMAGED, assertFailsWith<CantDo> { new.restore.look(FolderIn(dir), null) }.message)
    }

    @Test fun aZipThatARunWasStoppedWhileMovingAsideIsStillFound() = runTest {
        val (_, dir) = backedUp()
        val zip = zipOf(dir)
        File(dir, "${zip.name}.part").writeBytes(zip.readBytes().copyOf(10))
        assertTrue(zip.renameTo(File(dir, "${zip.name}.old")))
        assertEquals(1, Phone("new").restore.look(FolderIn(dir), null).notes)
    }

    @Test fun aHigherSchemaShowsTheSentenceAndNoOlderCopyIsTakenInItsPlace() = runTest {
        val (old, dir) = backedUp()
        clock.forward(days = 1)
        old.job.run()
        rewrite(File(dir, "backup-2027-01-05.zip"), "manifest.json", rehash = false) { it.decodeToString().replace("\"schema\":1", "\"schema\":2").toByteArray() }
        val new = used()
        val before = new.before()
        assertEquals(NEWER, assertFailsWith<CantDo> { new.restore.look(FolderIn(dir), null) }.message)
        new.unchanged(before)
    }

    /** There is no password in this format. A file that is locked or isn't a copy at all is damaged, not half read. */
    @Test fun aLockedFileOrAFolderWithoutACopyIsRefused() = runTest {
        val dir = temp.newFolder("odd")
        val key = Envelope.deriveKey("pass", ByteArray(16), 1_000)
        File(dir, "backup-2027-01-04.zip").writeBytes(Envelope.seal(key, "not for you".toByteArray()))
        val new = used()
        val before = new.before()
        assertEquals(DAMAGED, assertFailsWith<CantDo> { new.restore.look(FolderIn(dir), null) }.message)
        assertEquals(DAMAGED, assertFailsWith<CantDo> { new.restore.look(FolderIn(temp.newFolder("nothing")), null) }.message)
        new.unchanged(before)
    }

    @Test fun aLineThatIsNoRowOrTwoOfOneRowChangeNothing() = runTest {
        val (_, dir) = backedUp()
        val zip = zipOf(dir)
        val good = zip.readBytes()
        val new = used()
        val before = new.before()

        rewrite(zip, "data/task.jsonl", rehash = true) { "{\"id\":\"t1\"}\n".toByteArray() }
        assertEquals(DAMAGED, assertFailsWith<CantDo> { new.restore.look(FolderIn(dir), null) }.message)

        // Two rows with one id pass the reading and fail only in the middle of writing.
        zip.writeBytes(good)
        rewrite(zip, "data/task.jsonl", rehash = true) { it + it }
        rewrite(zip, "manifest.json", rehash = false) { it.decodeToString().replace("\"task\":1", "\"task\":2").toByteArray() }
        val found = new.restore.look(FolderIn(dir), null)
        assertEquals(DAMAGED, assertFailsWith<CantDo> { new.restore.apply(found) }.message)
        new.unchanged(before)
    }

    @Test fun aFullDiskChangesNothing() = runTest {
        val (old, dir) = backedUp()
        repeat(30) { old.note("big$it", "x".repeat(100_000)) }
        clock.forward(days = 1)
        old.job.run()

        // The file that keeps what is here can't be written.
        val first = used()
        File(first.files, "before-restore").writeText("in the way")
        var before = first.before()
        assertEquals(NOT_SAVED, assertFailsWith<CantDo> { first.bring(FolderIn(dir)) }.message)
        first.unchanged(before)

        // The photos can't be written.
        val second = Phone("second")
        File(second.files, "photos").writeText("in the way")
        second.note("mine", "Only here")
        before = second.before()
        assertEquals(NOT_SAVED, assertFailsWith<CantDo> { second.bring(FolderIn(dir)) }.message)
        second.unchanged(before)

        // The database runs out of room in the middle of the rows.
        val third = used()
        before = third.before()
        val found = third.restore.look(FolderIn(dir), null)
        val sql = third.store.db.openHelper.writableDatabase
        val pages = sql.query("PRAGMA page_count").use { it.moveToFirst(); it.getLong(0) }
        sql.query("PRAGMA max_page_count = ${pages + 20}").use { it.moveToFirst() }
        assertEquals(NOT_SAVED, assertFailsWith<CantDo> { third.restore.apply(found) }.message)
        third.unchanged(before)
    }

    @Test fun aStopAtAnyRowKeepsAllOfTheOld() = runTest {
        val (_, dir) = backedUp()
        val new = used()
        val before = new.before()
        ZipIn(zipOf(dir)).use { zip ->
            val total = Tables.all.sumOf { dev.oneapp.core.sync.Export.rows(zip, it.name).count() }
            for (stop in 0 until total) {
                var given = 0
                assertFailsWith<IllegalStateException> {
                    new.store.replaceAll { table -> dev.oneapp.core.sync.Export.rows(zip, table).onEach { check(given++ < stop) { "killed" } } }
                }
                new.unchanged(before, "stop $stop")
            }
        }
        assertEquals("mine", new.store.db.search().find("only*", 10).single().refId)
    }

    @Test fun aStopWhileThePhotosAreCopiedKeepsAllOfTheOldAndTheNextTryBringsAll() = runTest {
        val (old, dir) = backedUp()
        for (stop in 0..1) {
            val new = used()
            val before = new.before()
            var left = stop
            val source = FolderIn(dir)
            val dying = object : CopyIn {
                override fun paths() = source.paths()
                override fun open(path: String): InputStream? {
                    if (path.startsWith("photos/") && left-- == 0) throw IOException("gone")
                    return source.open(path)
                }
            }
            assertEquals(NOT_SAVED, assertFailsWith<CantDo> { new.bring(dying) }.message)
            new.unchanged(before, "stop $stop")
            // A kill leaves a half photo behind; the next try clears it and brings everything.
            File(new.files, "photos/restore-1.part").writeText("half")
            clock.forward(minutes = 1)
            new.bring(FolderIn(dir))
            assertEquals((old.photoNames() + before.photos).sorted(), new.photoNames())
        }
    }

    @Test fun aPhotoThatIsGoneOrCutOffIsNamedAndNotTakenHalf() = runTest {
        val (old, dir) = backedUp()
        val (gone, cut) = old.photoNames()
        File(dir, "photos/$gone").delete()
        File(dir, "photos/$cut").writeBytes(byteArrayOf(1))
        val new = Phone("new")
        assertEquals(listOf("A photo in “Balcony planters”"), new.bring(FolderIn(dir)))
        assertEquals(emptyList(), new.photoNames())
        assertEquals(2, new.kept().getValue(Tables.note).size)
    }

    /** The desktop's file for a new phone: manifest.json, data/ and photos/ in one zip, and only the tables that have rows. */
    @Test fun theDesktopsFileForANewPhoneIsAFullCopy() = runTest {
        val (old, _) = backedUp()
        val zip = temp.newFile("For a new phone 2027-01-04.zip")
        ZipOut(zip.outputStream()).use { out ->
            val writer = CopyWriter(out, "desktop", 1, clock.now())
            old.kept().filterValues { it.isNotEmpty() }.forEach { (table, lines) -> writer.data(table.name, lines.asSequence()) }
            old.photoNames().forEach { writer.photo(it, File(old.files, "photos/$it").inputStream()) }
            writer.finish()
        }
        val new = Phone("new")
        ZipIn(zip).use { assertEquals(emptyList(), new.bring(it)) }
        assertEquals(old.photoNames(), new.photoNames())
        assertEquals(old.kept().getValue(Tables.note).sorted(), new.kept().getValue(Tables.note).sorted())
    }

    @Test fun aPickedBackupZipAloneNamesThePhotosItDoesNotHold() = runTest {
        val (_, dir) = backedUp()
        val new = Phone("new")
        ZipIn(zipOf(dir)).use { zip -> assertEquals(listOf("A photo in “Balcony planters”"), new.bring(zip)) }
        val other = Phone("other")
        ZipIn(zipOf(dir)).use { zip -> assertEquals(emptyList(), other.bring(zip, FolderIn(dir))) }
    }
}
