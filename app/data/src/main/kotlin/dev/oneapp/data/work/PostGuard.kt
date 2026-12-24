package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.Store
import dev.oneapp.data.query.PostMaterial
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch

/**
 * Takes back what an idea for a post may no longer rest on (A1.2): a source tagged sensitive or deleted after the idea was made.
 * A new idea goes to the bin. A kept one's note is tagged too, and the idea is binned; deleting a source leaves what I kept alone.
 */
class PostGuard(private val store: Store) {
    private val db = store.db
    private val material = PostMaterial(db, store.clock)

    /** Checks once now, then after every change to something a source can be, or can belong to. */
    fun follow(changed: SharedFlow<Set<String>>, scope: CoroutineScope): Job =
        // Undispatched: it listens from this line on, not from whenever a thread gets to it.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            changed.onSubscription { emit(FOLLOWED) }.filter { tables -> tables.any { it in FOLLOWED } }.conflate().collect {
                try {
                    check()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The next change, or the night, tries again; one failure must not end the watching.
                }
            }
        }

    suspend fun check() {
        // A used idea stays, so it never comes again; it is looked at only for the note that holds its words.
        val ideas = db.daoOf(Tables.postIdea).many(
            RoomRawQuery("SELECT * FROM post_idea WHERE deletedAt IS NULL AND (state IN ('NEW', 'KEPT') OR noteId IS NOT NULL)"),
        )
        for (idea in ideas) check(idea)
    }

    private suspend fun check(idea: PostIdea) {
        // Binned links too: what matters is the source, not whether the line to it is still there.
        val sources = db.daoOf(Tables.link).many(
            RoomRawQuery("SELECT * FROM link WHERE fromId = ? AND role = 'BASED_ON'") { it.bindText(1, idea.id) },
        )
        val tagged = sources.any { material.isSensitive(it.toKind, it.toId) }
        if (tagged) idea.noteId?.let { tag(it) }
        val binned = when (idea.state) {
            PostIdeaState.NEW -> tagged || sources.any { gone(it.toKind, it.toId) }
            PostIdeaState.KEPT -> tagged
            else -> false
        }
        if (binned) store.quiet { get(Tables.postIdea, idea.id)?.let { bin(Tables.postIdea, it) } }
    }

    private suspend fun gone(kind: Kind, id: String): Boolean {
        val row = store.any(Tables.of(kind), id)
        return row == null || row.deletedAt != null
    }

    /** Once per note: if I take the tag off again, that stands. */
    private suspend fun tag(noteId: String) {
        store.write(By.APP, Action.TagSensitive(Kind.NOTE, noteId, true)) {
            val note = any(Tables.note, noteId) ?: return@write
            val before = many(Tables.log, "SELECT * FROM log WHERE \"by\" = 'APP' AND aboutId = ? AND action LIKE '%tag_sensitive%'", noteId)
            if (note.sensitive || before.isNotEmpty()) return@write
            did = "Marked as sensitive"
            about = Kind.NOTE to noteId
            put(Tables.note, note.copy(sensitive = true))
        }
    }

    private companion object {
        val FOLLOWED = setOf(Tables.note, Tables.project, Tables.topic, Tables.link, Tables.task, Tables.decision).map { it.name }.toSet()
    }
}
