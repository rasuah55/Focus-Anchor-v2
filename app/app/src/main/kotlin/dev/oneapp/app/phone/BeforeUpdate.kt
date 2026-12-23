package dev.oneapp.app.phone

import android.content.Context
import android.content.SharedPreferences
import dev.oneapp.data.CrashFile
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/*
 * A new version copies the database before it opens it (B3.2). The copy is files/before-update/one-<last good version>.db.
 * From the moment the copy is whole until the new version has opened the database, "trying" is set: the files in place may be half
 * changed. While it is set the copy is put back before anything else, and is never written over.
 */
private const val PREFS = "update"
private const val CODE = "code"
private const val TRYING = "trying"
private const val DATABASE = "one.db"
private const val KEPT = 2

/** The database file and what SQLite keeps beside it. The database itself comes first. */
private val BESIDE = listOf("", "-wal", "-shm", "-journal")
private val COPY = Regex("one-(\\d+)\\.db")

/** The version that last opened the database well; 0 before there was one. */
fun lastGoodVersion(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(CODE, 0)

/**
 * Runs [open], which opens the database, with a copy made first when [versionCode] is new. Call it before anything touches the database.
 * Null means the update didn't work: the files are back as they were, and no work may start. What went wrong is left in the crash file.
 */
fun <T> openSafely(context: Context, versionCode: Int, open: () -> T): T? {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val last = prefs.getInt(CODE, 0)
    val database = context.getDatabasePath(DATABASE)
    val copies = File(context.filesDir, "before-update")
    val crash = CrashFile(File(context.noBackupFilesDir, "crash"))
    val unfinished = prefs.getBoolean(TRYING, false)
    // An earlier try never finished: go back first, whatever version this is.
    if (unfinished && runCatching { restore(database, copies, last) }.onFailure { crash.write(it) }.isFailure) return null
    if (versionCode == last) {
        if (unfinished && !prefs.edit().remove(TRYING).commit()) return null
        return open()
    }
    return try {
        if (!unfinished && database.exists()) {
            copy(database, copies, last)
            save(prefs, last, trying = true)
        }
        val opened = open()
        save(prefs, versionCode, trying = false)
        prune(copies)
        opened
    } catch (e: Throwable) {
        crash.write(e)
        // Without the mark nothing was touched, and an older copy would take away what was added since. If this fails too, the next start does it again.
        if (prefs.getBoolean(TRYING, false)) runCatching { restore(database, copies, last) }
        null
    }
}

/** A start that can't write this down must not go on: the next one would put an old copy over what was added since. */
private fun save(prefs: SharedPreferences, code: Int, trying: Boolean) {
    val before = prefs.getInt(CODE, 0)
    val tried = prefs.getBoolean(TRYING, false)
    if (prefs.edit().putInt(CODE, code).putBoolean(TRYING, trying).commit()) return
    prefs.edit().putInt(CODE, before).putBoolean(TRYING, tried).commit()      // what is in memory follows what is on disk
    error("The update couldn't be noted")
}

/** Every file is copied beside its place first, so a copy that doesn't finish leaves what was there. The database takes its name last. */
private fun copy(database: File, copies: File, code: Int) {
    copies.mkdirs()
    place(BESIDE.map { File(database.path + it) to File(copies, "one-$code.db$it") })
}

/** Puts the copy of [code] back. Without a copy there is nothing to go back to, and the files stay as they are. */
private fun restore(database: File, copies: File, code: Int) {
    if (!File(copies, "one-$code.db").exists()) return
    place(BESIDE.map { File(copies, "one-$code.db$it") to File(database.path + it) })
}

/** Makes each second file a whole copy of the first one, and takes it away where there is no first one. */
private fun place(pairs: List<Pair<File, File>>) {
    val parts = pairs.filter { it.first.exists() }.map { (from, to) ->
        val part = File(to.path + ".part")
        from.inputStream().use { input -> FileOutputStream(part).use { out -> input.copyTo(out); out.fd.sync() } }
        check(part.length() == from.length()) { "A copy was cut short" }
        part to to
    }
    pairs.forEach { (_, to) -> Files.deleteIfExists(to.toPath()) }
    parts.asReversed().forEach { (part, to) -> Files.move(part.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE) }
}

/** The copies of the last two versions stay. */
private fun prune(copies: File) {
    val codes = copies.list().orEmpty().mapNotNull { COPY.matchEntire(it)?.groupValues?.get(1)?.toInt() }.sortedDescending()
    codes.drop(KEPT).forEach { code -> BESIDE.forEach { File(copies, "one-$code.db$it").delete() } }
}
