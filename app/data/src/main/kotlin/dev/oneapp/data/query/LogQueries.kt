package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.By
import dev.oneapp.core.model.LogEntry
import kotlinx.coroutines.flow.Flow

/** The diary and the bin: what the log holds, newest first. Binned log lines never show. */
@Dao interface LogQueries {
    /** The log, by one of me or the app (by null = all), where what or why has the search words in it; search '' = all. */
    @Query("""
        SELECT * FROM log WHERE deletedAt IS NULL AND (:by IS NULL OR by = :by)
            AND (:search = '' OR did LIKE '%' || :search || '%' OR why LIKE '%' || :search || '%')
        ORDER BY at DESC, rev DESC LIMIT :limit""")
    fun page(search: String, by: By?, limit: Int): Flow<List<LogEntry>>

    /**
     * Deletes since [since] whose thing is still in the bin. One line per thing,
     * the latest delete of it. A thing brought back again is not listed.
     * Notes deleted together share one line of the log: it comes once per note, with that note as what it is about.
     * The columns after UNION ALL are in the order of [LogEntry].
     */
    @Query("""
        SELECT * FROM log l WHERE l.deletedAt IS NULL AND l.at >= :since AND l.action LIKE '{"type":"delete"%' AND l.aboutId IS NOT NULL
            AND EXISTS (SELECT 1 FROM (SELECT id, deletedAt FROM note UNION ALL SELECT id, deletedAt FROM project UNION ALL SELECT id, deletedAt FROM topic
                UNION ALL SELECT id, deletedAt FROM task UNION ALL SELECT id, deletedAt FROM decision UNION ALL SELECT id, deletedAt FROM goal
                UNION ALL SELECT id, deletedAt FROM milestone UNION ALL SELECT id, deletedAt FROM habit UNION ALL SELECT id, deletedAt FROM study_subject
                UNION ALL SELECT id, deletedAt FROM study_card UNION ALL SELECT id, deletedAt FROM timer UNION ALL SELECT id, deletedAt FROM time_entry
                UNION ALL SELECT id, deletedAt FROM post_place UNION ALL SELECT id, deletedAt FROM profile_fact UNION ALL SELECT id, deletedAt FROM chat_turn) r
                WHERE r.id = l.aboutId AND r.deletedAt IS NOT NULL)
            AND NOT EXISTS (SELECT 1 FROM log n WHERE n.aboutId = l.aboutId AND n.action LIKE '{"type":"delete"%'
                AND (n.at > l.at OR (n.at = l.at AND n.rev > l.rev)))
        UNION ALL
        SELECT l.id, l.at, l."by", l.did, l.why, l."action", l.undo, l.undoneAt, 'NOTE', c.rowId, l.rev, l.deletedAt
            FROM log l JOIN log_change c ON c.logId = l.id AND c."table" = 'note' JOIN note g ON g.id = c.rowId AND g.deletedAt IS NOT NULL
            WHERE l.deletedAt IS NULL AND l.at >= :since AND l.action LIKE '{"type":"delete_notes"%'
        ORDER BY at DESC, rev DESC""")
    fun deleted(since: Long): Flow<List<LogEntry>>

    /** How many other places a note is filed under, besides [projectId]: a note with none is only in that project. */
    @Query("SELECT COUNT(*) FROM link o WHERE o.fromId = :noteId AND o.role = 'IN' AND o.state = 'ACTIVE' AND o.deletedAt IS NULL AND o.toId != :projectId")
    suspend fun otherPlaces(noteId: String, projectId: String): Int
}
