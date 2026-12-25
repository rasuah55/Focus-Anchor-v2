package dev.oneapp.app.phone

import android.net.Uri
import android.provider.DocumentsContract
import dev.oneapp.app.AppGraph
import dev.oneapp.core.model.*
import dev.oneapp.core.sync.Book
import dev.oneapp.core.sync.Readable
import dev.oneapp.core.sync.ZipOut
import dev.oneapp.data.work.bookOf
import dev.oneapp.data.work.keptLines
import dev.oneapp.data.work.writeCopy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/** The name Android's save dialog starts with (N3.1); title = the project's, or null for everything. */
fun downloadName(title: String?, day: LocalDate): String =
    "${title?.replace(Regex("[\\\\/:*?\"<>|]"), "") ?: "Everything"} $day.zip"

/** Writes the zip into the file Android's save dialog made: everything, or one project's files. Says how it went; a half file goes. */
suspend fun AppGraph.download(uri: Uri, projectId: String?): String = withContext(Dispatchers.IO) {
    try {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Nowhere to write")
        val photo = { name: String -> File(context.filesDir, "photos/$name").takeIf { it.isFile }?.inputStream() }
        out.use {
            if (projectId == null) {
                val app = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                writeCopy(db, photo, app, clock.now(), clock.zone(), it)
            } else {
                writeProject(bookOf(keptLines(db)), projectId, photo, it)
            }
        }
        "Saved the file."
    } catch (e: Exception) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
        if (e is CancellationException) throw e
        "Couldn't save the file. Nothing on your phone changed."
    }
}

/** A project's zip: its projects/ folder, its notes and their photos. */
private fun AppGraph.writeProject(all: Book, projectId: String, photo: (String) -> InputStream?, out: OutputStream) {
    val project = all.projects.first { it.id == projectId && it.deletedAt == null }
    val ids = all.links.filter {
        it.deletedAt == null && it.state == LinkState.ACTIVE && it.role == LinkRole.IN && it.toKind == Kind.PROJECT && it.toId == projectId
    }.map { it.fromId }.toSet()
    val notes = all.notes.filter { it.id in ids && it.deletedAt == null }
    val photos = all.photos.filter { p -> p.deletedAt == null && notes.any { it.id == p.noteId } }
    val book = Book(notes, photos, all.links, all.projects, all.topics, all.decisions, all.findings, all.findingSources, all.tasks, all.pages, all.sources)
    val paths = Readable.notePaths(book, clock.zone())
    val texts = Readable.projectFiles(project, book, clock.zone(), paths.values.toSet(), paths) +
        notes.associate { paths.getValue(it.id) to Readable.noteFile(it, book, clock.zone()) }
    ZipOut(out).use { zip ->
        texts.forEach { (path, text) -> zip.file(path) { it.write(text.toByteArray()) } }
        photos.map { Readable.photoName(it) }.distinct().forEach { name ->
            photo(name)?.use { input -> zip.file("photos/$name") { input.copyTo(it) } }
        }
    }
}
