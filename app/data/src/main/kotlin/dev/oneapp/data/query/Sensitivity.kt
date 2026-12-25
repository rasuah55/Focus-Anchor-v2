package dev.oneapp.data.query

import androidx.room.RoomRawQuery
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase

/**
 * Whether a thing is sensitive: I tagged it, or the thing it belongs to is tagged. Asked before anything leaves the app.
 * Nothing is guessed: no tagged place around a thing, no sensitivity. A binned project or topic still counts.
 */
class Sensitivity(private val db: AppDatabase) {
    suspend fun of(kind: Kind, id: String): Boolean = check(kind, id, mutableSetOf())

    /** Why a thing counts as sensitive, or null when it doesn't. from = null when I tagged it itself. */
    suspend fun why(kind: Kind, id: String): Why? {
        if (!of(kind, id)) return null
        val places: List<Pair<Kind, String>> = when (kind) {
            Kind.NOTE -> row(Tables.note, id)?.takeIf { !it.sensitive }?.let { note ->
                listOfNotNull(note.aboutKind?.let { k -> note.aboutId?.let { k to it } }) +
                    links("SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND state = 'ACTIVE' AND deletedAt IS NULL", id).map { it.toKind to it.toId }
            }
            Kind.TOPIC -> row(Tables.topic, id)?.takeIf { !it.sensitive }?.parentId?.let { listOf(Kind.TOPIC to it) }
            else -> null
        }.orEmpty()
        return Why(places.firstOrNull { of(it.first, it.second) }?.let { name(it.first, it.second) })
    }

    data class Why(val from: String?)

    private suspend fun name(kind: Kind, id: String): String? = when (kind) {
        Kind.PROJECT -> row(Tables.project, id)?.title
        Kind.TOPIC -> row(Tables.topic, id)?.title
        Kind.FINDING -> row(Tables.finding, id)?.title
        Kind.TASK -> row(Tables.task, id)?.text
        Kind.NOTE -> row(Tables.note, id)?.text?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()
        else -> null
    }

    private suspend fun check(kind: Kind, id: String, seen: MutableSet<Pair<Kind, String>>): Boolean {
        if (!seen.add(kind to id)) return false
        return when (kind) {
            Kind.NOTE -> note(id, seen)
            Kind.PROJECT -> row(Tables.project, id)?.sensitive == true
            Kind.TOPIC -> topic(id, seen)
            Kind.FINDING -> finding(id, seen)
            Kind.PHOTO -> row(Tables.photo, id)?.let { check(Kind.NOTE, it.noteId, seen) } == true
            Kind.PAGE -> links("SELECT * FROM link WHERE toId = ? AND role = 'HAS_PAGE' AND state = 'ACTIVE' AND deletedAt IS NULL", id)
                .any { check(it.fromKind, it.fromId, seen) }
            Kind.TASK -> task(id, seen)
            Kind.DECISION -> row(Tables.decision, id)?.let { check(Kind.PROJECT, it.projectId, seen) } == true
            Kind.TIMER -> row(Tables.timer, id)?.let { timer ->
                timer.projectId?.let { check(Kind.PROJECT, it, seen) } == true || other(timer.targetKind, timer.targetId, seen)
            } == true
            Kind.TIME_ENTRY -> row(Tables.timeEntry, id)?.let { check(Kind.PROJECT, it.projectId, seen) } == true
            Kind.CHAT_TURN -> answer(id, seen)
            Kind.GOAL -> madeFrom(id, seen)
            Kind.MILESTONE -> row(Tables.milestone, id)?.let { check(Kind.GOAL, it.goalId, seen) } == true
            Kind.POST_IDEA -> idea(id, seen)
            Kind.HABIT -> links("SELECT * FROM link WHERE fromId = ? AND role = 'UNDER' AND state = 'ACTIVE' AND deletedAt IS NULL", id)
                .any { check(it.toKind, it.toId, seen) }
            Kind.STUDY_SUBJECT -> row(Tables.studySubject, id)?.let { other(it.forKind, it.forId, seen) } == true
            else -> false
        }
    }

    private suspend fun other(kind: Kind?, id: String?, seen: MutableSet<Pair<Kind, String>>): Boolean = kind != null && id != null && check(kind, id, seen)

    /** A task: of a tagged project, made from a tagged thing (or an idea that rests on one), or a step of such a task. */
    private suspend fun task(id: String, seen: MutableSet<Pair<Kind, String>>): Boolean {
        val task = row(Tables.task, id) ?: return false
        return task.projectId?.let { check(Kind.PROJECT, it, seen) } == true || other(task.fromKind, task.fromId, seen) ||
            task.parentId?.let { check(Kind.TASK, it, seen) } == true
    }

    /** A goal has no tag of its own: it is what it was made from. */
    private suspend fun madeFrom(id: String, seen: MutableSet<Pair<Kind, String>>): Boolean =
        links("SELECT * FROM link WHERE fromId = ? AND role = 'MADE_FROM' AND deletedAt IS NULL", id).any { check(it.toKind, it.toId, seen) }

    /**
     * What was made from an idea for a post says what its sources said, and a source may be tagged afterwards. The idea itself
     * stays untagged. Binned lines count too: what matters is the source.
     */
    private suspend fun idea(id: String, seen: MutableSet<Pair<Kind, String>>): Boolean =
        links("SELECT * FROM link WHERE fromId = ? AND role = 'BASED_ON'", id).any { check(it.toKind, it.toId, seen) }

    /** An answer that was about a sensitive thing, or used one. */
    private suspend fun answer(id: String, seen: MutableSet<Pair<Kind, String>>): Boolean {
        val turn = row(Tables.chatTurn, id) ?: return false
        return other(turn.aboutKind, turn.aboutId, seen) || turn.sources.any { other(it.kind, it.id, seen) }
    }

    /** A note: tagged itself, filed in a tagged project or topic, or my line about a tagged thing. */
    private suspend fun note(id: String, seen: MutableSet<Pair<Kind, String>>): Boolean {
        val note = row(Tables.note, id) ?: return false
        if (note.sensitive) return true
        val about = note.aboutKind?.let { k -> note.aboutId?.let { k to it } }
        if (about != null && check(about.first, about.second, seen)) return true
        return links("SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND state = 'ACTIVE' AND deletedAt IS NULL", id)
            .any { check(it.toKind, it.toId, seen) }
    }

    /** A topic: tagged itself, or under a tagged area. */
    private suspend fun topic(id: String, seen: MutableSet<Pair<Kind, String>>): Boolean {
        val topic = row(Tables.topic, id) ?: return false
        return topic.sensitive || topic.parentId?.let { check(Kind.TOPIC, it, seen) } == true
    }

    /** A finding: from a tagged topic, or one that helps a tagged project. */
    private suspend fun finding(id: String, seen: MutableSet<Pair<Kind, String>>): Boolean {
        val finding = row(Tables.finding, id) ?: return false
        if (finding.topicId?.let { check(Kind.TOPIC, it, seen) } == true) return true
        return links("SELECT * FROM link WHERE fromId = ? AND role = 'HELPS' AND state = 'ACTIVE' AND deletedAt IS NULL", id)
            .any { it.toKind == Kind.PROJECT && check(Kind.PROJECT, it.toId, seen) }
    }

    private suspend fun <T : KeptRow> row(table: Table<T>, id: String): T? =
        db.daoOf(table).one(RoomRawQuery("SELECT * FROM ${table.name} WHERE id = ?") { it.bindText(1, id) })

    private suspend fun links(sql: String, arg: String): List<Link> =
        db.daoOf(Tables.link).many(RoomRawQuery(sql) { it.bindText(1, arg) })
}
