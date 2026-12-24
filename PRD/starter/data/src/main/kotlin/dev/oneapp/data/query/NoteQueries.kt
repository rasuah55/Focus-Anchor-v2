package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Filing
import kotlinx.coroutines.flow.Flow

/** One row of the Notes list: only what the list shows. places = "Photo book, What moves gold". */
data class NoteRow(val id: String, val text: String, val title: String?, val filing: Filing, val sensitive: Boolean, val createdAt: Long, val places: String?, val photo: String?)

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
        ORDER BY n.createdAt DESC, n.id LIMIT :limit""")
    fun list(unsure: Boolean, limit: Int): Flow<List<NoteRow>>
}
