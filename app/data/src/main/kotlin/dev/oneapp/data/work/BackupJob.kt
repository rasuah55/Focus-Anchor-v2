package dev.oneapp.data.work

import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.Bad
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.CopyOut
import dev.oneapp.core.sync.CopyWriter
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.Good
import dev.oneapp.core.sync.Manifest
import dev.oneapp.core.sync.Readable
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.core.sync.ZipOut
import dev.oneapp.core.today
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * The folder I picked. Paths are as inside a copy, "/" between folders. file() replaces what is there; rename() keeps to one folder
 * and its target doesn't exist. Whatever can't be done throws.
 */
interface Folder : CopyOut, CopyIn {
    fun rename(from: String, to: String)
    fun delete(path: String)
}

/** What one backup held. */
data class BackedUp(val notes: Int, val photos: Int)

/** Which readable files were written to which folder, so only changed ones are written again. */
@Serializable
private data class ReadableIndex(val folder: String = "", val files: Map<String, String> = emptyMap())

private const val NO_FOLDER = "Pick a backup folder first."
private val ZIP = Regex("backup-(\\d{4}-\\d{2}-\\d{2})\\.zip")

/**
 * Writes the backup (N3.2): new photos, then backup-<day>.zip under a .part name, read back and only then renamed, then readable/.
 * Old zips go only after a new one is whole. Nothing but the kept tables, the photos and the readable files gets in: no key can.
 */
class BackupJob(
    private val db: AppDatabase,
    private val store: Store,
    private val folder: suspend () -> Folder?,
    private val photo: (String) -> InputStream?,
    private val app: String = "",
    private val index: File? = null,
) {
    private val lock = Mutex()
    private val settings = SettingsBook(store)
    private val status = StatusBook(db, store.clock)

    suspend fun run(): BackedUp = lock.withLock {
        withContext(Dispatchers.IO) {
            try {
                val target = folder() ?: throw CantDo(NO_FOLDER)
                back(target).also { status.ok("backup") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.bad("backup", e.javaClass.simpleName)
                throw e
            }
        }
    }

    private suspend fun back(target: Folder): BackedUp {
        val rows = keptLines(db)
        val notes = parse(rows, Tables.note)
        notOver(target, notes.size)
        tidy(target)
        val photos = parse(rows, Tables.photo)
        val there = copyPhotos(target, photos)
        val today = store.clock.today()
        val name = "backup-$today.zip"
        writeZip(target, name, rows, there)
        readable(target, rows)
        clear(target, name)
        val live = photos.filter { it.deletedAt == null }.map { Readable.photoName(it) }.distinct()
        return BackedUp(notes.count { it.deletedAt == null }, live.count { it in there })
    }

    /**
     * The first backup of a fresh install into the folder of the earlier one: it would become the newest there, and could take the
     * place of today's. A phone with less than half its notes is told to restore first. The folder stays as it is.
     */
    private suspend fun notOver(target: Folder, here: Int) {
        if (readIndex()?.folder == settings.get(Settings.backupFolder)) return
        for (name in target.paths().filter { ZIP.matches(it.removeSuffix(".old")) }.sortedDescending()) {
            val there = notesIn(target, name) ?: continue      // damaged: the one before it counts
            if (here * 2 < there) throw CantDo("This folder has a backup with $there notes, and this phone has $here. Restore it first, or pick another folder.")
            return
        }
    }

    private fun notesIn(target: Folder, name: String): Int? {
        val copy = File.createTempFile("backup", ".zip")
        return try {
            (target.open(name) ?: return null).use { input -> copy.outputStream().use { input.copyTo(it) } }
            ZipIn(copy).use { zip -> zip.open("manifest.json")?.use { RowJson.decodeFromString(Manifest.serializer(), it.readBytes().decodeToString()) } }?.counts?.get("note")
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        } finally {
            copy.delete()
        }
    }

    private fun <T : KeptRow> parse(rows: Map<Table<out KeptRow>, List<String>>, table: Table<T>): List<T> =
        rows.getValue(table).map { RowJson.decodeFromString(table.serializer, it) }

    /** What an earlier run left half done: parts go; a zip that was moved aside comes back unless its new one is there. */
    private fun tidy(target: Folder) {
        val paths = target.paths().toSet()
        // Only names this job makes: the folder may hold other things of mine.
        paths.filter { it.startsWith("photos/") && it.endsWith(".part") || it.endsWith(".part") && ZIP.matches(it.removeSuffix(".part")) }.forEach { target.delete(it) }
        paths.filter { it.endsWith(".old") && ZIP.matches(it.removeSuffix(".old")) }.forEach { old ->
            val name = old.removeSuffix(".old")
            if (name in paths) target.delete(old) else target.rename(old, name)
        }
    }

    /** Photos the folder doesn't have yet. Each is read back before it gets its name. Returns every photo name the folder now holds. */
    private fun copyPhotos(target: Folder, photos: List<Photo>): Set<String> {
        val there = target.paths().filter { it.startsWith("photos/") }.map { it.removePrefix("photos/") }.toMutableSet()
        for (name in photos.map { Readable.photoName(it) }.distinct()) {
            if (name in there) continue
            val source = photo(name) ?: continue      // gone from the phone: the rest is still saved
            val digest = MessageDigest.getInstance("SHA-256")
            val part = "photos/$name.part"
            source.use { input -> target.file(part) { out -> DigestInputStream(input, digest).copyTo(out) } }
            val back = target.open(part) ?: throw IOException("A file that was just written is gone")
            if (back.use(::sha) != hex(digest.digest())) {
                target.delete(part)
                throw IOException("A photo wasn't written whole")
            }
            target.rename(part, "photos/$name")
            there += name
        }
        return there
    }

    /** The zip is made under a .part name and takes its own only when it was read back and found whole. */
    private fun writeZip(target: Folder, name: String, rows: Map<Table<out KeptRow>, List<String>>, photos: Set<String>) {
        val part = "$name.part"
        var written: Manifest? = null
        try {
            target.file(part) { out ->
                ZipOut(out).use { zip ->
                    val writer = CopyWriter(zip, app, db.openHelper.readableDatabase.version, store.clock.now())
                    rows.forEach { (table, lines) -> writer.data(table.name, lines.asSequence()) }
                    written = writer.finish()
                }
            }
            check(target, part, written, photos)
        } catch (e: Exception) {
            runCatching { target.delete(part) }
            throw e
        }
        // One made earlier today is moved aside until the new one has the name; tidy() puts it back after a stop in between.
        val again = name in target.paths()
        if (again) target.rename(name, "$name.old")
        target.rename(part, name)
        if (again) target.delete("$name.old")
    }

    private fun check(target: Folder, part: String, written: Manifest?, photos: Set<String>) {
        val copy = File.createTempFile("backup", ".zip")
        try {
            (target.open(part) ?: throw IOException("The backup that was just written is gone")).use { input -> copy.outputStream().use { input.copyTo(it) } }
            val result = ZipIn(copy).use { Export.check(it, photos, db.openHelper.readableDatabase.version) }
            if (result is Bad) throw IOException(result.why)
            if ((result as Good).manifest != written) throw IOException("The backup read back isn't the one written")
        } finally {
            copy.delete()
        }
    }

    /** The files for reading elsewhere. Only changed ones are written; ones whose note or project is gone are taken away. */
    private suspend fun readable(target: Folder, rows: Map<Table<out KeptRow>, List<String>>) {
        val book = bookOf(rows)
        // One folder deeper than in the other copies, where photos/ lies beside notes/: here it lies beside readable/.
        val files = Readable.files(book, store.clock.zone()).mapKeys { "readable/${it.key}" }
            .mapValues { it.value.replace("](../../photos/", "](../../../photos/") }
        val picked = settings.get(Settings.backupFolder)
        val old = readIndex()?.takeIf { it.folder == picked }?.files.orEmpty()
        val there = target.paths().toSet()
        val now = LinkedHashMap<String, String>()
        for ((path, text) in files) {
            val sha = sha(text.toByteArray().inputStream())
            if (old[path] != sha || path !in there) target.file(path) { it.write(text.toByteArray()) }
            now[path] = sha
        }
        (old.keys - now.keys).filter { it in there }.forEach { target.delete(it) }
        // Without the index the next run only writes everything again.
        runCatching { index?.writeText(RowJson.encodeToString(ReadableIndex.serializer(), ReadableIndex(picked, now))) }
    }

    private fun readIndex(): ReadableIndex? =
        index?.takeIf { it.isFile }?.let { runCatching { RowJson.decodeFromString(ReadableIndex.serializer(), it.readText()) }.getOrNull() }

    /** Old zips, after a new one is in place. The new one stays even when the phone's clock makes it look old. */
    private suspend fun clear(target: Folder, made: String) {
        val names = target.paths().filter { ZIP.matches(it) }
        val old = toDelete(names, settings.get(Settings.backupKeepDays), settings.get(Settings.backupKeepWeeks))
        old.filter { it != made }.forEach { target.delete(it) }
    }
}

internal fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

internal fun sha(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        digest.update(buffer, 0, n)
    }
    return hex(digest.digest())
}

/**
 * Which backup zips can go: all but the [days] newest and the newest of each of [weeks] further weeks, weeks starting on Monday.
 * Anything that isn't named like a backup stays.
 */
fun toDelete(names: List<String>, days: Int, weeks: Int): List<String> {
    val dated = names.mapNotNull { name ->
        val day = ZIP.matchEntire(name)?.let { runCatching { LocalDate.parse(it.groupValues[1]) }.getOrNull() }
        day?.let { name to it }
    }.sortedByDescending { it.second }
    fun week(day: LocalDate) = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val daily = dated.take(days)
    val covered = daily.map { week(it.second) }.toSet()
    val weekly = dated.drop(days).filter { week(it.second) !in covered }.distinctBy { week(it.second) }.take(weeks)
    val kept = (daily + weekly).map { it.first }.toSet()
    return dated.map { it.first }.filter { it !in kept }
}
