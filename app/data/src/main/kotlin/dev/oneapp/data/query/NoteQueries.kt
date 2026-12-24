package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PageState
import dev.oneapp.core.model.UpdateKind
import kotlinx.coroutines.flow.Flow

/** One row of the Notes list: only what the list shows. places = "Photo book, What moves gold". */
data class NoteRow(val id: String, val text: String, val title: String?, val filing: Filing, val sensitive: Boolean, val createdAt: Long, val places: String?, val photo: String?)

/** One note as its screen shows it. */
data class NoteDetail(val id: String, val text: String, val summary: String?, val filing: Filing, val filingWhy: String?, val updateKind: UpdateKind,
    val sensitive: Boolean, val createdAt: Long)

/** A project or topic a note is filed under. */
data class PlaceLink(val kind: Kind, val id: String, val title: String)

/** Every project and topic a note can be filed under, newest work first. */
data class PlaceChoice(val kind: Kind, val id: String, val title: String, val lastWorkAt: Long)

/** The saved page of a note: its title and text, or why it couldn't be read. */
data class PageLine(val title: String?, val text: String?, val state: PageState, val why: String?)

data class PhotoRow(val id: String, val sha: String, val ext: String)

/** A question waiting for a yes, about this note: a task to add. */
data class NoteAsk(val id: String, val title: String, val why: String)

/** A line of my own about this note. */
data class NoteLine(val id: String, val text: String, val createdAt: Long)

/**
 * The example for every other area's queries. Each one returns a Flow, so the screen follows the data by itself; leaves out binned rows;
 * and takes a limit, which the model raises by 50 when I reach the end.
 */
@Dao interface NoteQueries {
    @Query("""
        SELECT n.id, substr(n.text, 1, 300) AS text, n.title, n.filing, n.sensitive, n.createdAt,
            (SELECT group_concat(COALESCE(p.title, t.title), ', ') FROM link l LEFT JOIN project p ON p.id = l.toId LEFT JOIN topic t ON t.id = l.toId
                WHERE l.fromId = n.id AND l.role = 'IN' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL) AS places,
            (SELECT sha || '.' || ext FROM photo WHERE noteId = n.id AND deletedAt IS NULL ORDER BY position LIMIT 1) AS photo
        FROM note n WHERE n.deletedAt IS NULL AND (:unsure = 0 OR n.filing IN ('UNSURE', 'NOWHERE'))
            AND (:search = '' OR instr(lower(COALESCE(n.title, '') || ' ' || n.text), lower(:search)) > 0)
        ORDER BY n.createdAt DESC, n.id LIMIT :limit""")
    fun list(unsure: Boolean, limit: Int, search: String = ""): Flow<List<NoteRow>>

    @Query("SELECT id, text, summary, filing, filingWhy, updateKind, sensitive, createdAt FROM note WHERE id = :id AND deletedAt IS NULL")
    fun detail(id: String): Flow<NoteDetail?>

    @Query("""
        SELECT l.toKind AS kind, l.toId AS id, COALESCE(p.title, t.title) AS title FROM link l
            LEFT JOIN project p ON p.id = l.toId AND l.toKind = 'PROJECT' AND p.deletedAt IS NULL
            LEFT JOIN topic t ON t.id = l.toId AND l.toKind = 'TOPIC' AND t.deletedAt IS NULL
        WHERE l.fromId = :id AND l.role = 'IN' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND (p.id IS NOT NULL OR t.id IS NOT NULL)
        ORDER BY title""")
    fun filedUnder(id: String): Flow<List<PlaceLink>>

    @Query("""
        SELECT 'PROJECT' AS kind, id, title, lastWorkAt FROM project WHERE deletedAt IS NULL AND state != 'DROPPED'
        UNION ALL
        SELECT 'TOPIC' AS kind, id, title, COALESCE(lastDigAt, 0) AS lastWorkAt FROM topic WHERE deletedAt IS NULL AND state != 'STOPPED'
        ORDER BY lastWorkAt DESC, title""")
    fun places(): Flow<List<PlaceChoice>>

    @Query("""
        SELECT p.title, p.text, p.state, p.why FROM link l JOIN page p ON p.id = l.toId
        WHERE l.fromId = :id AND l.role = 'HAS_PAGE' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND p.deletedAt IS NULL
        ORDER BY p.id LIMIT 1""")
    fun page(id: String): Flow<PageLine?>

    @Query("SELECT id, sha, ext FROM photo WHERE noteId = :id AND deletedAt IS NULL ORDER BY position")
    fun photos(id: String): Flow<List<PhotoRow>>

    @Query("SELECT id, title, why FROM ask WHERE aboutKind = 'NOTE' AND aboutId = :id AND kind = 'ADD_TASK' AND state = 'WAITING' AND deletedAt IS NULL ORDER BY createdAt, id")
    fun asks(id: String): Flow<List<NoteAsk>>

    @Query("SELECT id, text, createdAt FROM note WHERE aboutKind = 'NOTE' AND aboutId = :id AND deletedAt IS NULL ORDER BY createdAt DESC, id")
    fun linesAbout(id: String): Flow<List<NoteLine>>
}
