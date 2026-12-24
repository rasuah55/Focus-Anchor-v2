package dev.oneapp.data.action

import androidx.room.withTransaction
import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.FoundDecision
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.decisionFrom
import dev.oneapp.core.notes.kindsOf
import dev.oneapp.core.notes.looksFinished
import dev.oneapp.core.projects.solves
import dev.oneapp.data.Store

/** What one note sets off. openProblems and looksFinished are shown on screen only; outcomes are the writes, one log line each. */
data class Effects(val openProblems: List<String>, val looksFinished: List<Task>, val outcomes: List<Outcome>)

/**
 * The effects of a one-line update (P3.1). A decision and a next step are written, as APP, when the note is filed in one project
 * by me or by a sure rule. Open problems and finished tasks are only shown. Running it again adds nothing.
 */
class UpdateEffects(private val store: Store, private val runner: ActionRunner, private val clock: AppClock) {

    /** A filing and what the note sets off are one: cut off or refused between them, neither is kept. */
    suspend fun <T> together(block: suspend () -> T): T = store.db.withTransaction { block() }

    suspend fun applyUpdate(noteId: String, ai: FoundDecision? = null): Effects {
        val none = Effects(emptyList(), emptyList(), emptyList())
        val note = store.get(Tables.note, noteId) ?: return none
        // Imports, text that isn't mine and notes older than two days are never acted on.
        if (note.origin in NEVER || note.createdAt < clock.now() - LIMIT_DAYS * DAY_MS) return none
        val parts = kindsOf(note.text)
        val projectId = singleProject(noteId)
        val writes = mutableListOf<Outcome>()
        if (projectId != null && (note.filing == Filing.SURE || note.filing == Filing.BY_ME)) {
            writes += decisionWrites(note, parts, ai?.takeIf { it.choice.isNotBlank() }, projectId)
            nextStepWrite(note, parts, projectId)?.let { writes += it }
        }
        val tasks = read(Tables.task, "SELECT * FROM task WHERE projectId = ? AND deletedAt IS NULL", projectId.orEmpty())
        val about = read(Tables.note, "SELECT * FROM note WHERE aboutId = ? AND deletedAt IS NULL", noteId)
        // A "Solved: …" line holds the problem's words; it is not a problem itself.
        val problems = parts.takeIf { note.aboutId == null }.orEmpty().filter { it.first == UpdateKind.PROBLEM }.map { it.second }
            .filterNot { problem -> about.any { solves(problem, it.text) } }
        val finished = parts.filter { it.first == UpdateKind.PROGRESS }.mapNotNull { looksFinished(it.second, tasks) }.distinctBy { it.id }
        return Effects(problems, finished, writes)
    }

    /**
     * A decision is added once for a note, also when I undid it. What the AI found replaces what the rules wrote before it.
     */
    private suspend fun decisionWrites(note: Note, parts: List<Pair<UpdateKind, String>>, ai: FoundDecision?, projectId: String): List<Outcome> {
        val existing = read(Tables.decision, "SELECT * FROM decision WHERE noteId = ?", note.id)
        if (ai != null && existing.isNotEmpty()) {
            val old = existing.singleOrNull { it.deletedAt == null && it.state == DecisionState.STANDS && it.choice != ai.choice }
                ?: return emptyList()
            return listOf(runner.run(Action.EditDecision(old.id, ai.choice, ai.rejected, ai.reason), By.APP))
        }
        val found = ai?.let { listOf(it) } ?: parts.filter { it.first == UpdateKind.DECISION }.mapNotNull { decisionFrom(it.second) }
        return found.filterNot { d -> existing.any { it.choice == d.choice } }.map { d ->
            runner.run(Action.AddDecision(projectId, d.choice, d.rejected, d.reason, noteId = note.id), By.APP)
        }
    }

    /** A step written since this note, or the same one, stays as it is; one I took back stays away. */
    private suspend fun nextStepWrite(note: Note, parts: List<Pair<UpdateKind, String>>, projectId: String): Outcome? {
        val text = parts.filter { it.first == UpdateKind.NEXT_STEP }.map { stripStep(it.second) }.firstOrNull { it.isNotEmpty() } ?: return null
        val project = store.get(Tables.project, projectId) ?: return null
        if (project.nextStep == text || (project.nextStepAt ?: 0L) > note.createdAt || takenBack(projectId, text, note.createdAt)) return null
        return runner.run(Action.SetNextStep(projectId, text), By.APP)
    }

    /** I undid the app's writing of this very step since the note was written. */
    private suspend fun takenBack(projectId: String, step: String, since: Long): Boolean = store.db.logEntry().many(RoomRawQuery(
        "SELECT * FROM log WHERE aboutId = ? AND \"by\" = 'APP' AND undo = 'DONE' AND at >= ? AND action LIKE '{\"type\":\"set_next_step\"%'") {
        it.bindText(1, projectId)
        it.bindLong(2, since)
    }).any { (RowJson.decodeFromString(Action.serializer(), it.action) as? Action.SetNextStep)?.text == step }

    /** The one active project this note is filed in, or null when it is in none or in several. */
    private suspend fun singleProject(noteId: String): String? =
        read(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND deletedAt IS NULL", noteId)
            .filter { it.state == LinkState.ACTIVE && it.toKind == Kind.PROJECT }.map { it.toId }.distinct().singleOrNull()

    /** Reads rows without writing anything, so nothing is logged or undone. */
    private suspend fun <T : KeptRow> read(table: Table<T>, sql: String, vararg args: String): List<T> {
        var rows: List<T> = emptyList()
        store.quiet { rows = many(table, sql, *args) }
        return rows
    }

    private companion object {
        const val LIMIT_DAYS = 2L
        val NEVER = setOf(NoteOrigin.KEEP, NoteOrigin.FOCUSANCHOR, NoteOrigin.FILE,
            NoteOrigin.ANSWER, NoteOrigin.FINDING, NoteOrigin.POST_IDEA)
        val STEP_WORDS = Regex("^(?:next step|next time|then i['\u2019]ll|next)(?![\\p{L}\\p{N}])[\\s:,.\\-]*", RegexOption.IGNORE_CASE)

        /** "next time: order more clay" is the step "order more clay". */
        fun stripStep(part: String): String = STEP_WORDS.replace(part, "").trim()
    }
}
