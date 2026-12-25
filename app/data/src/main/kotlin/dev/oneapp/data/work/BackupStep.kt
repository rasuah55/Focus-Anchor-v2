package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.Book
import dev.oneapp.core.sync.CopyWriter
import dev.oneapp.core.sync.Readable
import dev.oneapp.core.sync.ZipOut
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.action.ActionRunner
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId

/** The night step `backup` (N3.2): the same Back up as the button, and nothing while there is no folder. */
class BackupStep(private val settings: SettingsBook, private val runner: ActionRunner) {
    suspend fun run() {
        if (settings.get(Settings.backupFolder).isNotBlank()) runner.run(Action.BackUp, By.APP)
    }
}

/** Every row of every kept table as its line, binned ones too, as one look at the database. */
suspend fun keptLines(db: AppDatabase): Map<Table<out KeptRow>, List<String>> = db.withTransaction { Tables.all.associateWith { lines(db, it) } }

private suspend fun <T : KeptRow> lines(db: AppDatabase, table: Table<T>): List<String> =
    db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}")).map { RowJson.encodeToString(table.serializer, it) }

/** The rows the readable files are made from. */
fun bookOf(lines: Map<Table<out KeptRow>, List<String>>): Book {
    fun <T : KeptRow> rows(table: Table<T>): List<T> = lines.getValue(table).map { RowJson.decodeFromString(table.serializer, it) }
    return Book(rows(Tables.note), rows(Tables.photo), rows(Tables.link), rows(Tables.project), rows(Tables.topic), rows(Tables.decision),
        rows(Tables.finding), rows(Tables.findingSource), rows(Tables.task), pages = rows(Tables.page), sources = rows(Tables.source))
}

/** A whole copy in one zip: every row, every photo that is on the phone, and the files for reading. */
suspend fun writeCopy(db: AppDatabase, photo: (String) -> InputStream?, app: String, now: Long, zone: ZoneId, out: OutputStream) {
    val lines = keptLines(db)
    val book = bookOf(lines)
    ZipOut(out).use { zip ->
        val writer = CopyWriter(zip, app, db.openHelper.readableDatabase.version, now)
        lines.forEach { (table, rows) -> writer.data(table.name, rows.asSequence()) }
        book.photos.map { Readable.photoName(it) }.distinct().forEach { name -> photo(name)?.let { writer.photo(name, it) } }
        Readable.files(book, zone).forEach { (path, text) -> writer.text(path, text) }
        writer.finish()
    }
}
