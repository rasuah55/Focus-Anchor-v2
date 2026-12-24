package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.log.Diary
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import java.io.File

/**
 * The night's step "tidy" (03-data.md, "Bin and clearing out"), and the example for every other step: a class with one run() that does its part,
 * saves as it goes, and can run twice without harm. The night calls it inside RunBook's step(), which sees to time and faults.
 */
class TidyStep(private val store: Store, private val settings: SettingsBook, private val photos: File? = null) {
    private val db: AppDatabase get() = store.db
    private val now get() = store.clock.now()

    suspend fun run() {
        emptyBin(now - settings.get(Settings.binDays) * DAY_MS)
        dropLoosePhotos(now - 7 * DAY_MS)
        letGoOfOldChanges()
        db.tidyQueries().items(now - 31 * DAY_MS)
        db.tidyQueries().runs(now - 60 * DAY_MS)
        db.tidyQueries().restedPages(now - 90 * DAY_MS).chunked(100).forEach { pages -> store.quiet { pages.forEach { put(Tables.page, it.copy(text = null)) } } }
    }

    /** Photo files that no row points to, binned rows included, once they are a week old. Only names the app gives a photo or its half-made copy. */
    private suspend fun dropLoosePhotos(before: Long) {
        val files = photos?.listFiles().orEmpty().filter { PHOTO.matches(it.name) && it.lastModified() < before }
        if (files.isEmpty()) return
        val used = db.daoOf(Tables.photo).many(RoomRawQuery("SELECT * FROM photo")).map { "${it.sha}.${it.ext}" }.toSet()
        files.filter { it.name !in used }.forEach { it.delete() }
    }

    /** Rows binned before that go for good, together with what only makes sense beside them. */
    private suspend fun emptyBin(before: Long) = Tables.all.forEach { eraseBinned(it, before) }

    private suspend fun <T : KeptRow> eraseBinned(table: Table<T>, before: Long) {
        val rows = db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} WHERE deletedAt < ?") { it.bindLong(1, before) })
        for (row in rows) db.withTransaction { erase(table, row) }
    }

    private suspend fun <T : KeptRow> erase(table: Table<T>, row: T) {
        letGoInLog(table, row)
        db.daoOf(table).erase(row)
        eraseAll(Tables.link, "fromId = ? OR toId = ?", row.id, row.id)
        when (table) {
            Tables.note -> eraseAll(Tables.photo, "noteId = ?", row.id)
            Tables.project -> { eraseAll(Tables.task, "projectId = ?", row.id); eraseAll(Tables.decision, "projectId = ?", row.id); eraseAll(Tables.timeEntry, "projectId = ?", row.id); eraseAll(Tables.projectChange, "projectId = ?", row.id) }
            Tables.goal -> eraseAll(Tables.milestone, "goalId = ?", row.id)
            Tables.habit -> { eraseAll(Tables.habitDay, "habitId = ?", row.id); eraseAll(Tables.habitBreak, "habitId = ?", row.id) }
            Tables.studySubject -> eraseAll(Tables.studyCard, "subjectId = ?", row.id)
        }
    }

    private suspend fun <T : KeptRow> eraseAll(table: Table<T>, where: String, vararg ids: String) {
        val rows = db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} WHERE $where") { s -> ids.forEachIndexed { i, id -> s.bindText(i + 1, id) } })
        rows.forEach { row -> letGoInLog(table, row); db.daoOf(table).erase(row); searchForgets(row) }
    }

    /**
     * What the log holds about a row that goes for good: nothing to undo, and nothing of its contents. The line and its date stay.
     * A link holds no contents, and the lines that made one are about things that may still be there, so those only lose their undo.
     */
    private suspend fun <T : KeptRow> letGoInLog(table: Table<T>, row: T) {
        if (table == Tables.link) db.tidyQueries().touching(row.id).forEach { noUndo(it) }
        else db.tidyQueries().about(row.id, wordsOf(row)).forEach { entry ->
            val undo = if (entry.undo == Undo.CAN) Undo.NEVER else entry.undo
            store.quiet { put(Tables.log, entry.copy(undo = undo, action = buildJsonObject { put("type", Diary.type(entry)) }.toString())) }
        }
        db.tidyQueries().forget(row.id)
    }

    /** A long note's words, as an action would hold them: each part of a split note is in the line that saved the whole. */
    private fun wordsOf(row: KeptRow): String? =
        (row as? Note)?.text?.takeIf { it.length >= LONG_TEXT }?.let { JsonPrimitive(it).toString().removeSurrounding("\"") }

    private suspend fun searchForgets(row: KeptRow) { dev.oneapp.core.search.searchEntryOf(row)?.let { db.search().remove(it.kind, it.refId) } }

    /** A note's earlier wording stays 30 days, everything else 400. The line in the log stays for good; it just can't be undone any more. */
    private suspend fun letGoOfOldChanges() {
        for (entry in db.tidyQueries().old(all = now - 400 * DAY_MS, wording = now - 30 * DAY_MS)) db.withTransaction { noUndo(entry); db.tidyQueries().forgetEntry(entry.id) }
    }

    private suspend fun noUndo(entry: LogEntry) = store.quiet { put(Tables.log, entry.copy(undo = Undo.NEVER)) }
}

private const val LONG_TEXT = 100
private val PHOTO = Regex("""[0-9a-f]{64}\.[a-z]+|keep-.*\.part""")
