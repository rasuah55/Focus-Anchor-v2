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
import kotlinx.coroutines.launch

/**
 * Takes back what an idea for a post may no longer rest on (A1.2): a source tagged sensitive or deleted after the idea was made.
 * A new idea goes to the bin. A kept one's note is tagged too, and the idea is binned; deleting a source leaves what I kept alone.
 * A project made from an idea is tagged like the note; a task made from one is covered by [dev.oneapp.data.query.Sensitivity].
 */
class PostGuard(private val store: Store) {
    private val db = store.db
    private val material = PostMaterial(db, store.clock)

    /** Checks after every change to something a source can be, or can belong to. Nothing is opened before there is one. */
    fun follow(changed: SharedFlow<Set<String>>, scope: CoroutineScope): Job =
        // Undispatched: it listens from this line on, not from whenever a thread gets to it.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            changed.filter { tables -> tables.any { it in FOLLOWED } }.conflate().collect {
                try {
                    check()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The next change, or the night, tries again; one failure must not end the watching.
                }
            }
        }

    suspend fun check() = store.saving {
        // A used idea stays, so it never comes again; it is looked at only for the note that holds its words.
        val ideas = db.daoOf(Tables.postIdea).many(
            // Also one that only a project rests on by now.
            RoomRawQuery("SELECT * FROM post_idea WHERE (deletedAt IS NULL AND (state IN ('NEW', 'KEPT') OR noteId IS NOT NULL)) " +
                "OR id IN (SELECT toId FROM link WHERE role = 'MADE_FROM' AND fromKind = 'PROJECT' AND toKind = 'POST_IDEA' AND deletedAt IS NULL)"),
        )
        for (idea in ideas) check(idea)
    }

    private suspend fun check(idea: PostIdea) {
        // Binned links too: what matters is the source, not whether the line to it is still there.
        val sources = db.daoOf(Tables.link).many(
            RoomRawQuery("SELECT * FROM link WHERE fromId = ? AND role = 'BASED_ON'") { it.bindText(1, idea.id) },
        )
        val tagged = sources.any { material.isSensitive(it.toKind, it.toId) }
        if (tagged) {
            idea.noteId?.let { tag(Kind.NOTE, it) }
            db.daoOf(Tables.link).many(
                RoomRawQuery("SELECT * FROM link WHERE toId = ? AND role = 'MADE_FROM' AND fromKind = 'PROJECT' AND deletedAt IS NULL") { it.bindText(1, idea.id) },
            ).forEach { tag(Kind.PROJECT, it.fromId) }
        }
        if (idea.deletedAt != null) return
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

    /** Once per note or project: if I take the tag off again, that stands. */
    private suspend fun tag(kind: Kind, id: String) {
        store.write(By.APP, Action.TagSensitive(kind, id, true)) {
            val before = many(Tables.log, "SELECT * FROM log WHERE \"by\" = 'APP' AND aboutId = ? AND action LIKE '%tag_sensitive%'", id)
            if (before.isNotEmpty()) return@write
            if (kind == Kind.NOTE) {
                val note = any(Tables.note, id)?.takeIf { !it.sensitive } ?: return@write
                put(Tables.note, note.copy(sensitive = true))
            } else {
                val project = any(Tables.project, id)?.takeIf { !it.sensitive } ?: return@write
                put(Tables.project, project.copy(sensitive = true))
            }
            did = "Marked as sensitive"
            about = kind to id
        }
    }

    private companion object {
        val FOLLOWED = setOf(Tables.note, Tables.project, Tables.topic, Tables.link, Tables.task, Tables.decision, Tables.milestone).map { it.name }.toSet()
    }
}
