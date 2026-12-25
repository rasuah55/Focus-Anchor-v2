package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PostIdea
import dev.oneapp.core.model.PostPlace
import kotlinx.coroutines.flow.Flow

/** One "Based on" row of an idea: a note's text or a decision's, task's, finding's, project's or milestone's title, and its date. */
data class IdeaSource(val ideaId: String, val kind: Kind, val id: String, val title: String, val at: Long)

/** A project one of an idea's sources is in; for the filter. */
data class IdeaProject(val ideaId: String, val projectId: String, val title: String)

/** What the screens of the ideas watch. */
@Dao interface PostQueries {
    /** Ideas waiting for an answer, newest first. */
    @Query("SELECT * FROM post_idea WHERE deletedAt IS NULL AND state = 'NEW' ORDER BY createdAt DESC, id")
    fun open(): Flow<List<PostIdea>>

    @Query("SELECT * FROM post_idea WHERE deletedAt IS NULL AND state = 'KEPT' ORDER BY decidedAt DESC, id LIMIT :limit")
    fun kept(limit: Int): Flow<List<PostIdea>>

    /** One idea in any state, for its own screen. */
    @Query("SELECT * FROM post_idea WHERE id = :id AND deletedAt IS NULL")
    fun one(id: String): Flow<PostIdea?>

    /** The sources of all open and kept ideas, and of [also] whatever its state. A source in the bin isn't listed. */
    @Query("""
        SELECT l.fromId AS ideaId, l.toKind AS kind, l.toId AS id,
            COALESCE(substr(n.text, 1, 300), d.choice, t.text, f.title, p.title, m.title) AS title,
            COALESCE(n.createdAt, d.decidedAt, t.doneAt, t.updatedAt, f.foundAt,
                CASE WHEN p.state = 'FINISHED' THEN p.stateSince ELSE p.updatedAt END, m.doneAt, 0) AS at
        FROM link l
            JOIN post_idea i ON i.id = l.fromId AND i.deletedAt IS NULL AND (i.state IN ('NEW', 'KEPT') OR i.id = :also)
            LEFT JOIN note n ON l.toKind = 'NOTE' AND n.id = l.toId AND n.deletedAt IS NULL
            LEFT JOIN decision d ON l.toKind = 'DECISION' AND d.id = l.toId AND d.deletedAt IS NULL
            LEFT JOIN task t ON l.toKind = 'TASK' AND t.id = l.toId AND t.deletedAt IS NULL
            LEFT JOIN finding f ON l.toKind = 'FINDING' AND f.id = l.toId AND f.deletedAt IS NULL
            LEFT JOIN project p ON l.toKind = 'PROJECT' AND p.id = l.toId AND p.deletedAt IS NULL
            LEFT JOIN milestone m ON l.toKind = 'MILESTONE' AND m.id = l.toId AND m.deletedAt IS NULL
        WHERE l.role = 'BASED_ON' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL
            AND COALESCE(n.id, d.id, t.id, f.id, p.id, m.id) IS NOT NULL
        ORDER BY l.fromId, at DESC, l.toId""")
    fun sources(also: String): Flow<List<IdeaSource>>

    @Query("""
        SELECT l.fromId AS ideaId, p.id AS projectId, p.title FROM link l
            JOIN (
                SELECT id AS sourceId, id AS projectId FROM project
                UNION SELECT id, projectId FROM decision
                UNION SELECT id, projectId FROM task WHERE projectId IS NOT NULL
                UNION SELECT fromId, toId FROM link WHERE role IN ('IN', 'HELPS') AND state = 'ACTIVE' AND deletedAt IS NULL
            ) x ON x.sourceId = l.toId
            JOIN project p ON p.id = x.projectId AND p.deletedAt IS NULL
        WHERE l.role = 'BASED_ON' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL
        GROUP BY l.fromId, p.id ORDER BY p.title, l.fromId""")
    fun projects(): Flow<List<IdeaProject>>

    @Query("SELECT * FROM post_place WHERE deletedAt IS NULL ORDER BY position, id")
    fun places(): Flow<List<PostPlace>>
}
