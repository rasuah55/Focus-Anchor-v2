package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.log.Diary
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.NOTE_LIMIT
import dev.oneapp.data.action.actionOrNull
import dev.oneapp.data.action.splitForNotes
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
        searchForgets(row)
        if (table == Tables.link || table == Tables.ask) return
        // Questions hold the words of what they are about: answered or open, they go with it.
        eraseAll(Tables.ask, "aboutId = ? OR heldBy = ? OR instr(action, ?) > 0", row.id, row.id, "\"${row.id}\"")
        val pages = if (table != Tables.note) emptyList() else
            db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE fromId = ? AND role = 'HAS_PAGE'") { it.bindText(1, row.id) }).map { it.toId }
        eraseAll(Tables.link, "fromId = ? OR toId = ?", row.id, row.id)
        pages.forEach { eraseAll(Tables.page, "id = ? AND NOT EXISTS (SELECT 1 FROM link WHERE toId = page.id)", it) }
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
        rows.forEach { erase(table, it) }
    }

    /**
     * What the log holds about a row that goes for good: nothing to undo, and nothing of its contents. The line, its date and who stay.
     * A line about something else that only changed the row keeps its words and only loses its undo. A link or a setting holds no
     * contents, and the lines that made one are about things that may still be there, so those only lose their undo too.
     */
    private suspend fun <T : KeptRow> letGoInLog(table: Table<T>, row: T) {
        if (table == Tables.link || table == Tables.setting) db.tidyQueries().touching(row.id).forEach { noUndo(it) }
        else {
            val saved = if (row is Note) savesOf(row) else emptyList()
            val asked = if (row is Ask && row.kind == AskKind.ADD_TASK) db.tidyQueries().asked(row.action) else emptyList()
            val own = (saved + asked).map { it.id }.toSet()
            for (entry in (db.tidyQueries().about(row.id) + saved + asked).distinctBy { it.id }) {
                val mine = entry.id in own || entry.aboutId == row.id || entry.aboutId == null || (row is Note && Diary.type(entry) == "add_note")
                val undo = if (entry.undo == Undo.CAN) Undo.NEVER else entry.undo
                val left = if (!mine) entry.copy(undo = undo) else Diary.type(entry).let { type ->
                    entry.copy(undo = undo, did = withoutWords(entry.did, type), why = null, action = buildJsonObject { put("type", type) }.toString())
                }
                store.quiet { put(Tables.log, left) }
            }
        }
        db.tidyQueries().forget(row.id)
    }

    /**
     * The lines whose action holds this note's text without being about it: a part of a long text was saved by the line about its first part,
     * and a long note's words may have been saved once more.
     */
    private suspend fun savesOf(note: Note): List<LogEntry> {
        val parts = db.tidyQueries().longSaves(NOTE_LIMIT).filter { entry ->
            val text = (entry.actionOrNull() as? Action.AddNote)?.text ?: return@filter false
            (2..splitForNotes(text).size).any { Ids.from("${entry.aboutId}|$it") == note.id }
        }
        val words = note.text.replaceFirst(PART_LINE, "")
        if (words.length < LONG_TEXT) return parts
        return parts + db.tidyQueries().saying(JsonPrimitive(words).toString().removeSurrounding("\""))
    }

    private suspend fun searchForgets(row: KeptRow) { dev.oneapp.core.search.searchEntryOf(row)?.let { db.search().remove(it.kind, it.refId) } }

    /** A note's earlier wording stays 30 days, everything else 400. The line in the log stays for good; it just can't be undone any more. */
    private suspend fun letGoOfOldChanges() {
        for (entry in db.tidyQueries().old(all = now - 400 * DAY_MS, wording = now - 30 * DAY_MS)) db.withTransaction { noUndo(entry); db.tidyQueries().forgetEntry(entry.id) }
    }

    private suspend fun noUndo(entry: LogEntry) = store.quiet { put(Tables.log, entry.copy(undo = Undo.NEVER)) }
}

/** The line without the words of what was erased: the fixed start of it, the whole where it never holds any, or a plain sentence. */
private fun withoutWords(did: String, type: String): String {
    val head = did.substringBefore(": ")
    return when {
        head in HEADS -> head
        type in WORDLESS -> did
        else -> PLAIN[type] ?: "Changed something"
    }
}

/** How a line can start before the colon that the words come after. A name can hold a colon too, so no other start is trusted. */
private val HEADS = setOf("Added a task", "Done", "Moved", "Started", "Let go", "Opened again", "Not done yet", "Added a goal", "Added a habit",
    "Added a study subject", "Decided", "Asked whether to add a task", "Said no")
/** The actions whose line is made of fixed words and numbers only. */
private val WORDLESS = setOf("add_note", "edit_note", "delete", "bring_back", "tag_sensitive", "save_answer", "edit_task", "split_task",
    "edit_decision", "edit_goal", "add_milestone", "answer_card", "set_post_idea", "set_post_place", "set_reminder", "check_back",
    "pause_timer", "resume_timer", "mark_notes", "delete_notes", "edit_time", "more_like_this", "less_like_this", "answer_ask", "bring_in", "back_up", "clear_digests", "build_digest")
private val PLAIN = mapOf(
    "file_note" to "Filed a note", "file_notes" to "Filed notes", "add_project" to "Started a project", "edit_project" to "Changed a project",
    "set_project_state" to "Changed a project's state", "set_next_step" to "Set a next step", "split_project" to "Split a project",
    "link_projects" to "Linked projects", "add_decision" to "Added a decision", "add_task" to "Added a task", "set_task_state" to "Changed a task",
    "start_countdown" to "Started a countdown", "start_work" to "Started timing", "stop_timer" to "Stopped a timer", "add_time" to "Added time",
    "plan_topic" to "Planned a topic", "start_topic" to "Following a topic", "edit_topic" to "Changed a topic", "correct_topic" to "Changed a topic",
    "pause_topic" to "Paused a topic", "resume_topic" to "Following a topic again", "stop_topic" to "Stopped following a topic",
    "follow_source" to "Following a source", "stop_source" to "Stopped a source", "dismiss_finding" to "Dismissed a finding",
    "save_finding" to "Saved a finding as a note", "link_finding" to "Linked a finding", "unlink_finding" to "Unlinked a finding",
    "add_goal" to "Added a goal", "tick_milestone" to "Ticked a milestone", "put_under_goal" to "Changed a goal", "add_habit" to "Added a habit",
    "edit_habit" to "Changed a habit", "tick_habit" to "Ticked a habit", "break_habit" to "Set a break", "add_study" to "Added a study subject",
    "edit_study" to "Changed a study subject", "set_taste" to "Changed what to show",
)
private val PART_LINE = Regex("""^\d+ of \d+\n""")
private const val LONG_TEXT = 100
private val PHOTO = Regex("""[0-9a-f]{64}\.[a-z]+|keep-.*\.part""")
