package dev.oneapp.data.action

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.FoundDecision
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.decisionFrom
import dev.oneapp.core.notes.kindsOf
import dev.oneapp.core.notes.looksFinished
import dev.oneapp.core.text.Words
import dev.oneapp.data.Store

/** What one note sets off. openProblems and looksFinished are shown on screen only; outcomes are the writes, one log line each. */
data class Effects(val openProblems: List<String>, val looksFinished: List<Task>, val outcomes: List<Outcome>)

/**
 * The effects of a one-line update (P3.1). A decision and a next step are written, as APP, when the note is filed in one project
 * by me or by a sure rule. Open problems and finished tasks are only shown. Running it again adds nothing.
 */
class UpdateEffects(private val store: Store, private val runner: ActionRunner, private val clock: AppClock) {

    suspend fun applyUpdate(noteId: String, ai: FoundDecision? = null): Effects {
        val none = Effects(emptyList(), emptyList(), emptyList())
        val note = store.get(Tables.note, noteId) ?: return none
        // Imports and notes older than two days are never acted on: an old line is not news.
        if (note.origin in IMPORTED || note.createdAt < clock.now() - LIMIT_DAYS * DAY_MS) return none
        val parts = kindsOf(note.text)
        val projectId = singleProject(noteId)
        val writes = mutableListOf<Outcome>()
        if (projectId != null && (note.filing == Filing.SURE || note.filing == Filing.BY_ME)) {
            writes += decisionWrites(note, parts, ai, projectId)
            nextStepWrite(parts, projectId)?.let { writes += it }
        }
        val tasks = read(Tables.task, "SELECT * FROM task WHERE projectId = ? AND deletedAt IS NULL", projectId.orEmpty())
        val about = read(Tables.note, "SELECT * FROM note WHERE aboutId = ? AND deletedAt IS NULL", noteId)
        val problems = parts.filter { it.first == UpdateKind.PROBLEM }.map { it.second }
            .filterNot { problem -> about.any { solves(problem, it.text) } }
        val finished = parts.filter { it.first == UpdateKind.PROGRESS }.mapNotNull { looksFinished(it.second, tasks) }.distinctBy { it.id }
        return Effects(problems, finished, writes)
    }

    /** The decision the AI found replaces the rule's; a decision with the same choice already on this note is not added again. */
    private suspend fun decisionWrites(note: Note, parts: List<Pair<UpdateKind, String>>, ai: FoundDecision?, projectId: String): List<Outcome> {
        val found = ai?.let { listOf(it) } ?: parts.filter { it.first == UpdateKind.DECISION }.mapNotNull { decisionFrom(it.second) }
        val existing = read(Tables.decision, "SELECT * FROM decision WHERE noteId = ? AND deletedAt IS NULL", note.id).map { it.choice }
        return found.filterNot { it.choice in existing }.map { d ->
            runner.run(Action.AddDecision(projectId, d.choice, d.rejected, d.reason, noteId = note.id), By.APP)
        }
    }

    private suspend fun nextStepWrite(parts: List<Pair<UpdateKind, String>>, projectId: String): Outcome? {
        val text = parts.filter { it.first == UpdateKind.NEXT_STEP }.map { stripStep(it.second) }.firstOrNull { it.isNotEmpty() } ?: return null
        return runner.run(Action.SetNextStep(projectId, text), By.APP)
    }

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
        val IMPORTED = setOf(NoteOrigin.KEEP, NoteOrigin.FOCUSANCHOR, NoteOrigin.FILE)
        val STEP_WORDS = Regex("^(?:next step|next time|then i['\u2019]ll|next)(?![\\p{L}\\p{N}])[\\s:,.\\-]*", RegexOption.IGNORE_CASE)

        /** "next time: order more clay" is the step "order more clay". */
        fun stripStep(part: String): String = STEP_WORDS.replace(part, "").trim()

        /** A note about a problem that says it is solved: "Solved: <part>", or "Solved"/"Fixed" alone. */
        fun solves(problem: String, text: String): Boolean {
            val t = text.trim()
            val word = listOf("solved", "fixed").firstOrNull { t.startsWith(it, ignoreCase = true) } ?: return false
            val rest = t.substring(word.length).trim(' ', ':', '.', '-')
            return Words.of(rest).isEmpty() || Words.has(Words.of(rest).toSet(), problem)
        }
    }
}
