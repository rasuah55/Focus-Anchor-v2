package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.RoomRawQuery
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.digest.QueryPart
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Link
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.PageState
import dev.oneapp.core.model.Photo
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.UpdateKind
import dev.oneapp.core.text.Urls
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

/** One row of the Notes list: only what the list shows. places = "Photo book, What moves gold". */
data class NoteRow(val id: String, val text: String, val title: String?, val filing: Filing, val sensitive: Boolean, val createdAt: Long, val places: String?, val photo: String?, val pinned: Boolean)

/** Rows of one column: Room would take a plain list of strings for one stored list. */
data class IdRow(val id: String)
data class TagRow(val tags: List<String>)

/** One note as its screen shows it. */
data class NoteDetail(val id: String, val text: String, val summary: String?, val filing: Filing, val filingWhy: String?, val updateKind: UpdateKind,
    val sensitive: Boolean, val createdAt: Long, val tags: List<String>)

/** A project or topic a note is filed under. */
data class PlaceLink(val kind: Kind, val id: String, val title: String)

/** Every project and topic a note can be filed under, newest work first. */
data class PlaceChoice(val kind: Kind, val id: String, val title: String, val lastWorkAt: Long)

/** One saved page of a note: its address, its title and text, and how far reading it came. */
data class PageLine(val id: String, val url: String, val title: String?, val text: String?, val state: PageState)

/** The title of a page a note has saved, for the lists. */
data class PageTitle(val noteId: String, val url: String, val title: String)

/** The saved page that names a note whose first line is only its address; null when the line has words of its own or no title is known. */
fun List<PageTitle>.named(text: String): PageTitle? {
    val first = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return null
    val address = Urls.only(first) ?: return null
    val wanted = Urls.canonical(address)
    // A list reads only the start of a text, so a very long address arrives cut off.
    return firstOrNull { Urls.canonical(it.url) == wanted } ?: firstOrNull { text.length >= 300 && text == first && it.url.startsWith(address) }
}

data class PhotoRow(val id: String, val sha: String, val ext: String, val words: String?)

/** A question waiting for a yes, about this note: a task to add. */
data class NoteAsk(val id: String, val title: String, val why: String)

/** A line of my own about this note. */
data class NoteLine(val id: String, val text: String, val createdAt: Long)

/**
 * The example for every other area's queries. Each one returns a Flow, so the screen follows the data by itself; leaves out binned rows;
 * and takes a limit, which the model raises by 50 when I reach the end.
 */
@Dao interface NoteQueries {
    /** Rows of the Notes list: built by [list], so every value is bound. */
    @RawQuery(observedEntities = [Note::class, Link::class, Project::class, Topic::class, Photo::class])
    fun rows(query: RoomRawQuery): Flow<List<NoteRow>>

    /** The ids of every note of a chip and a filter, also those the list hasn't loaded: built by [allIds]. */
    @RawQuery
    suspend fun ids(query: RoomRawQuery): List<IdRow>

    @Query("SELECT EXISTS (SELECT 1 FROM note WHERE deletedAt IS NULL AND instr(tags, '\"keep/archived\"') > 0)")
    fun anyArchived(): Flow<Boolean>

    /** The tags of every note that has some. */
    @Query("SELECT tags FROM note WHERE deletedAt IS NULL AND tags != '[]'")
    fun tagLists(): Flow<List<TagRow>>

    @Query("SELECT id, text, summary, filing, filingWhy, updateKind, sensitive, createdAt, tags FROM note WHERE id = :id AND deletedAt IS NULL")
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
        SELECT p.id, p.url, p.title, p.text, p.state FROM link l JOIN page p ON p.id = l.toId
        WHERE l.fromId = :id AND l.role = 'HAS_PAGE' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND p.deletedAt IS NULL
        ORDER BY p.id""")
    fun pages(id: String): Flow<List<PageLine>>

    @Query("""
        SELECT l.fromId AS noteId, p.url, p.title FROM link l JOIN page p ON p.id = l.toId
        WHERE l.role = 'HAS_PAGE' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND p.deletedAt IS NULL AND TRIM(p.title) != ''""")
    fun pageTitles(): Flow<List<PageTitle>>

    @Query("""
        SELECT l.fromId AS noteId, p.url, p.title FROM link l JOIN page p ON p.id = l.toId
        WHERE l.fromId = :id AND l.role = 'HAS_PAGE' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND p.deletedAt IS NULL AND TRIM(p.title) != ''""")
    suspend fun pageTitlesOf(id: String): List<PageTitle>

    @Query("SELECT id, sha, ext, words FROM photo WHERE noteId = :id AND deletedAt IS NULL ORDER BY position")
    fun photos(id: String): Flow<List<PhotoRow>>

    @Query("SELECT id, title, why FROM ask WHERE aboutKind = 'NOTE' AND aboutId = :id AND kind = 'ADD_TASK' AND state = 'WAITING' AND deletedAt IS NULL ORDER BY createdAt, id")
    fun asks(id: String): Flow<List<NoteAsk>>

    @Query("SELECT id, text, createdAt FROM note WHERE aboutKind = 'NOTE' AND aboutId = :id AND deletedAt IS NULL ORDER BY createdAt DESC, id")
    fun linesAbout(id: String): Flow<List<NoteLine>>

    /** The idea for a post this note was made from, when I kept it. */
    @Query("""SELECT l.toId FROM link l JOIN post_idea i ON i.id = l.toId AND i.deletedAt IS NULL
        WHERE l.fromId = :id AND l.role = 'MADE_FROM' AND l.toKind = 'POST_IDEA' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL ORDER BY l.toId LIMIT 1""")
    fun ideaOf(id: String): Flow<String?>
}

/** Which notes a chip of the list leaves. KEPT = the notes made from ideas for posts I kept. */
enum class NoteShow { ALL, UNSURE, PHOTOS, SENSITIVE, KEPT, ARCHIVED }

private const val ARCHIVED = "instr(n.tags, '\"keep/archived\"') > 0"
private const val PINNED = "instr(n.tags, '\"keep/pinned\"') > 0"

/**
 * The chip's notes that also match the filter. Sensitive = tagged itself, or filed under something tagged. Archived notes are
 * under their own chip only.
 */
private fun matching(show: NoteShow, filter: Filter, today: LocalDate, zone: ZoneId): QueryPart {
    val where = Filters.where(filter, Listing.NOTES, today, zone)
    val only = when (show) {
        NoteShow.ALL -> ""
        NoteShow.UNSURE -> " AND n.filing IN ('UNSURE', 'NOWHERE')"
        NoteShow.PHOTOS -> " AND EXISTS (SELECT 1 FROM photo ph WHERE ph.noteId = n.id AND ph.deletedAt IS NULL)"
        NoteShow.SENSITIVE -> " AND (n.sensitive = 1 OR EXISTS (SELECT 1 FROM link s WHERE s.fromId = n.id AND s.role = 'IN' AND s.state = 'ACTIVE' " +
            "AND s.deletedAt IS NULL AND (s.toId IN (SELECT id FROM project WHERE sensitive = 1 AND deletedAt IS NULL) " +
            "OR s.toId IN (SELECT id FROM topic WHERE sensitive = 1 AND deletedAt IS NULL))))"
        NoteShow.KEPT -> " AND n.origin = 'POST_IDEA'"
        NoteShow.ARCHIVED -> ""
    }
    return QueryPart("${where.sql}$only AND ${if (show == NoteShow.ARCHIVED) ARCHIVED else "NOT $ARCHIVED"}", where.args)
}

/** Every id of the list, however far it is loaded. */
suspend fun NoteQueries.allIds(show: NoteShow, filter: Filter, today: LocalDate, zone: ZoneId): List<String> {
    val where = matching(show, filter, today, zone)
    return ids(RoomRawQuery("SELECT n.id FROM note n WHERE ${where.sql} ORDER BY n.createdAt DESC, n.id") { statement ->
        where.args.forEachIndexed { i, arg -> statement.bindText(i + 1, arg) }
    }).map { it.id }
}

/** The list: the pinned notes first, then newest first. */
fun NoteQueries.list(show: NoteShow, filter: Filter, today: LocalDate, zone: ZoneId, limit: Int): Flow<List<NoteRow>> {
    val where = matching(show, filter, today, zone)
    val sql = """
        SELECT n.id, substr(n.text, 1, 300) AS text, n.title, n.filing, n.sensitive, n.createdAt,
            (SELECT group_concat(COALESCE(p.title, t.title), ', ') FROM link l LEFT JOIN project p ON p.id = l.toId LEFT JOIN topic t ON t.id = l.toId
                WHERE l.fromId = n.id AND l.role = 'IN' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL) AS places,
            (SELECT sha || '.' || ext FROM photo WHERE noteId = n.id AND deletedAt IS NULL ORDER BY position LIMIT 1) AS photo,
            $PINNED AS pinned
        FROM note n WHERE ${where.sql}
        ORDER BY pinned DESC, n.createdAt DESC, n.id LIMIT ?"""
    return rows(RoomRawQuery(sql) { statement ->
        where.args.forEachIndexed { i, arg -> statement.bindText(i + 1, arg) }
        statement.bindLong(where.args.size + 1, limit.toLong())
    })
}
