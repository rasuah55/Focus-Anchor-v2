package dev.oneapp.data.work

import android.database.sqlite.SQLiteConstraintException
import androidx.room.RoomRawQuery
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.Bad
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.CopyPath
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.Good
import dev.oneapp.core.sync.Readable
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeFormatter

private const val BROKEN_COPY = "This copy is damaged. Nothing was changed."
private const val NOT_SAVED = "Couldn't save the file. Nothing on your phone changed."

/** What Export.check says that is shown as it is: the copy isn't damaged, this app is too old for it. */
private val TOO_NEW = setOf("This copy was made by a newer version of the app. Update the app first.", "This copy is in a format this app doesn't know.")

/** A backup zip of the folder, also one that a stopped run left moved aside. */
private val BACKUP = Regex("backup-(\\d{4}-\\d{2}-\\d{2})\\.zip(\\.old)?")

/** Tables whose rows alone don't make the app "not empty": the first start writes them. */
private val NOT_MINE = setOf("setting", "log", "log_change")

/** The status row that lives as long as the old data does: the transaction that brings a copy in empties it. */
private const val RUNNING = "restore"

/** First start's pages about the phone itself: their answers outlive a restore. The folder is picked again. */
private val PHONE_PAGES = listOf("notify", "battery", "maker")

/** First start's pages a copy has answered already. */
private val COPY_PAGES = listOf("what", "notes", "follow")

/** What a restore that was cut off left behind. back = the copy is here; else everything is as it was. */
class CutOff(val back: Boolean, val missing: List<String>)

/**
 * Brings a copy back (N3.2). Nothing of the phone's data changes before the copy was checked, what is here was kept in a file and
 * the photos were copied; then every row is replaced in one transaction. files = the app's files folder.
 */
class Restore(
    private val db: AppDatabase,
    private val store: Store,
    private val files: File,
    private val cache: File,
    private val folder: suspend () -> Folder?,
    private val app: String = "",
) {
    /** A copy that was read and found whole. notes and photos = what it holds outside the bin. */
    class Found internal constructor(
        val madeAt: Long,
        val notes: Int,
        val photos: Int,
        internal val data: CopyIn,
        /** Where photo files are looked for, and those the manifest has already checked. */
        internal val pictures: List<CopyIn>,
        internal val listed: Set<String>,
    )

    private val clock = store.clock
    private val photoDir = File(files, "photos")
    private val status = StatusBook(db, clock)
    /** There from the start of a restore to its end; holds the answers about the phone that are written back. */
    private val marker = File(files, "restoring")

    /** True when a restore began and didn't reach its end. */
    val cutOff: Boolean get() = marker.isFile
    private val schema get() = db.openHelper.readableDatabase.version

    /**
     * Reads and checks a copy: a folder or zip with manifest.json is a full copy, else it is a backup folder and its newest good zip
     * counts. photos = where else a zip's photos may lie. Throws [CantDo] with what to say.
     */
    suspend fun look(copy: CopyIn, photos: CopyIn?): Found = withContext(Dispatchers.IO) {
        try {
            val paths = copy.paths()
            if ("manifest.json" in paths) verify(Held(copy), listOfNotNull(copy, photos)) ?: throw CantDo(BROKEN_COPY)
            else newest(copy, paths, photos)
        } catch (e: CantDo) {
            throw e
        } catch (e: IOException) {
            throw CantDo(NOT_SAVED)
        } catch (e: RuntimeException) {
            throw CantDo(BROKEN_COPY)
        }
    }

    private fun newest(copy: CopyIn, paths: List<String>, photos: CopyIn?): Found {
        // By day, newest first; of one day the zip itself comes before the one moved aside.
        val zips = paths.filter { BACKUP.matches(it) }.sortedWith(compareByDescending<String> { BACKUP.matchEntire(it)!!.groupValues[1] }.thenBy { it })
        for (name in zips) {
            val file = File.createTempFile("restore", ".zip", cache)
            try {
                val input = copy.open(name) ?: continue
                input.use { from -> file.outputStream().use { from.copyTo(it) } }
                val zip = try { ZipIn(file) } catch (e: IOException) { continue }     // cut off
                zip.use { verify(Held(it), listOfNotNull(copy, photos)) }?.let { return it }
            } finally {
                file.delete()
            }
        }
        throw CantDo(BROKEN_COPY)
    }

    /** Null = damaged. Everything of data/ is read here, so it stays readable after a zip is closed. */
    private fun verify(data: CopyIn, pictures: List<CopyIn>): Found? {
        val names = pictures.flatMap { it.paths() }.filter { it.startsWith("photos/") }.map { it.removePrefix("photos/") } + photoDir.list().orEmpty()
        val good = when (val checked = Export.check(data, names.toSet(), schema)) {
            is Bad -> if (checked.why in TOO_NEW) throw CantDo(checked.why) else return null
            is Good -> checked
        }
        var notes = 0
        val photos = HashSet<String>()
        try {
            for (table in Tables.all) {
                var count = 0
                for (row in rows(data, table)) {
                    count++
                    if (row.deletedAt != null) continue
                    if (row is Note) notes++
                    if (row is Photo) photos += Readable.photoName(row)
                }
                if (count != (good.manifest.counts[table.name] ?: 0)) return null
            }
        } catch (e: IllegalArgumentException) {       // a line that isn't a row
            return null
        }
        return Found(good.manifest.madeAt, notes, photos.size, data, pictures, good.manifest.files.keys)
    }

    private fun <T : KeptRow> rows(data: CopyIn, table: Table<T>): Sequence<T> =
        Export.rows(data, table.name).map { table.fromJson(RowJson.parseToJsonElement(it).jsonObject) }

    /** True when there is something of mine that a restore would replace. */
    suspend fun holdsSomething(): Boolean =
        Tables.all.filter { it.name !in NOT_MINE }.any { db.daoOf(it).many(RoomRawQuery("SELECT * FROM ${it.name} LIMIT 1")).isNotEmpty() }

    /** Replaces everything here with the copy. Returns what the copy couldn't give, by name. Throws [CantDo] with nothing changed. */
    suspend fun apply(found: Found): List<String> = withContext(Dispatchers.IO) {
        // From the copy of what is here to the last row, nothing else saves: it would be in neither.
        store.bringingBack { replace(found) }
    }

    private suspend fun replace(found: Found): List<String> {
        val added = mutableListOf<File>()
        val missing = try {
            // Left by a run that was killed.
            photoDir.listFiles { f -> f.name.startsWith("restore-") && f.name.endsWith(".part") }?.forEach { it.delete() }
            mark()
            if (holdsSomething()) keepWhatIsHere()
            val gone = copyPhotos(found, added)
            // Money that was spent stays spent, whatever the copy knows of it: without these rows the month's limit could be passed.
            val spent = all(Tables.spend).associate { it.id to Tables.spend.toJson(it).toString() }
            store.replaceAll { table ->
                val theirs = lines(found.data, table)
                if (table != Tables.spend.name) theirs
                else theirs.filterNot { Tables.spend.fromJson(RowJson.parseToJsonElement(it).jsonObject).id in spent } + spent.values.asSequence()
            }
            gone
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            added.forEach { it.delete() }
            marker.delete()
            throw CantDo(if (e is SQLiteConstraintException) BROKEN_COPY else NOT_SAVED)
        }
        finish()
        return missing
    }

    /** After the phone switched off, or the app was stopped, in the middle: says which it is and ends what was left. Null = nothing was cut off. */
    suspend fun settle(): CutOff? = withContext(Dispatchers.IO) {
        if (!cutOff) return@withContext null
        if (status.get(RUNNING) != null) {
            marker.delete()
            return@withContext CutOff(false, emptyList())
        }
        val gone = missing(all(Tables.note), all(Tables.photo).filterNot { File(photoDir, Readable.photoName(it)).isFile })
        finish()
        CutOff(true, gone)
    }

    private suspend fun <T : KeptRow> all(table: Table<T>): List<T> = db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}"))

    /** The row first and safely on disk, then the file: with the file there, a missing row can only mean the copy is in. */
    private suspend fun mark() {
        val answers = PHONE_PAGES.mapNotNull { page -> status.get("first:$page")?.let { "$page=${it.detail.orEmpty()}" } }
        status.ok(RUNNING)
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        FileOutputStream(marker).use {
            it.write(answers.joinToString("\n").toByteArray())
            it.fd.sync()
        }
    }

    /** What follows the rows. Safe to run twice; the marker goes last. */
    private suspend fun finish() {
        // The desktop gets every photo again, and a folder picked next gets every file for reading.
        File(files, "backup-index.json").delete()
        File(files, "outbox/sent-photos.txt").delete()
        // The first start then asks only what this phone still has to be asked.
        COPY_PAGES.forEach { status.ok("first:$it", "done") }
        marker.readLines().filter { '=' in it }.forEach { status.ok("first:${it.substringBefore('=')}", it.substringAfter('=')) }
        marker.delete()
    }

    /** The backup folder isn't taken over: it is picked again on this phone. */
    private fun lines(data: CopyIn, table: String): Sequence<String> {
        val lines = Export.rows(data, table)
        if (table != Tables.setting.name) return lines
        return lines.filterNot { Tables.setting.fromJson(RowJson.parseToJsonElement(it).jsonObject).id == Settings.backupFolder.key }
    }

    private fun copyPhotos(found: Found, added: MutableList<File>): List<String> {
        val gone = rows(found.data, Tables.photo).toList().groupBy { Readable.photoName(it) }
            .filterNot { (name, _) -> File(photoDir, name).isFile || copyPhoto(found, name, added) }
        return missing(rows(found.data, Tables.note).toList(), gone.values.flatten())
    }

    /** Each photo that couldn't be given, by the note it is in; photos and notes in the bin aren't named. */
    private fun missing(notes: List<Note>, photos: List<Photo>): List<String> {
        val byId = notes.filter { it.deletedAt == null }.associateBy { it.id }
        return photos.filter { it.deletedAt == null }.mapNotNull { byId[it.noteId] }.map { note ->
            val head = note.title?.takeIf { it.isNotBlank() } ?: note.text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
            "A photo in “${head.trim().take(60)}”"
        }.distinct()
    }

    /** Under a .part name until it is whole. One that is neither in the manifest nor the picture its name says is not taken. */
    private fun copyPhoto(found: Found, name: String, added: MutableList<File>): Boolean {
        val path = "photos/$name"
        if (!CopyPath.safe(path) || '/' in name) return false
        for (source in found.pictures) {
            val input = source.open(path) ?: continue
            photoDir.mkdirs()
            val part = File.createTempFile("restore-", ".part", photoDir)
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                input.use { from -> part.outputStream().use { DigestInputStream(from, digest).copyTo(it) } }
                if (path !in found.listed && hex(digest.digest()) != name.substringBefore('.')) continue
                val target = File(photoDir, name)
                Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                added += target
                return true
            } finally {
                part.delete()
            }
        }
        return false
    }

    /** A whole copy of what is here, in the backup folder, or in files/before-restore/ when that can't be. Throws when neither works. */
    private suspend fun keepWhatIsHere() {
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss").format(Instant.ofEpochMilli(clock.now()).atZone(clock.zone()))
        val name = "before-restore-$time.zip"
        val made = File.createTempFile("before", ".zip", cache)
        try {
            val photo = { file: String -> File(photoDir, file).takeIf { it.isFile }?.inputStream() }
            made.outputStream().use { writeCopy(db, photo, app, clock.now(), clock.zone(), it) }
            if (ZipIn(made).use { Export.check(it, schema = schema) } !is Good) throw IOException("The copy of what is here isn't whole")
            val target = folder()
            if (target != null && intoFolder(target, name, made)) return
            val dir = File(files, "before-restore").apply { mkdirs() }
            val part = File(dir, "$name.part")
            made.copyTo(part, overwrite = true)
            Files.move(part.toPath(), File(dir, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            made.delete()
        }
    }

    private fun intoFolder(target: Folder, name: String, made: File): Boolean = try {
        val part = "$name.part"
        target.file(part) { out -> made.inputStream().use { it.copyTo(out) } }
        val back: InputStream = target.open(part) ?: throw IOException("The file that was just written is gone")
        if (back.use(::sha) != made.inputStream().use(::sha)) throw IOException("The file wasn't written whole")
        target.rename(part, name)
        true
    } catch (e: Exception) {
        runCatching { target.delete("$name.part") }
        false
    }

    /** The data files of a copy, read once: what was checked is what gets written. */
    private class Held(private val copy: CopyIn) : CopyIn {
        private val read = HashMap<String, ByteArray?>()

        override fun paths(): List<String> = copy.paths()

        override fun open(path: String): InputStream? {
            if (path != "manifest.json" && !path.startsWith("data/")) return copy.open(path)
            if (path !in read) read[path] = copy.open(path)?.use { it.readBytes() }
            return read[path]?.inputStream()
        }
    }
}
