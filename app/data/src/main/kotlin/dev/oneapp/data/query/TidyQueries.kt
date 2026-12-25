package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.Page

@Dao interface TidyQueries {
    /** A topic that goes for good: its findings lose it, and those I didn't link to anything stay out of new digests. */
    @Query("""UPDATE finding SET topicId = NULL, reportedAt = CASE WHEN reportedAt IS NULL AND id NOT IN
        (SELECT fromId FROM link WHERE role IN ('HELPS', 'CHANGES') AND state = 'ACTIVE' AND deletedAt IS NULL) THEN :at ELSE reportedAt END
        WHERE topicId = :topicId""")
    suspend fun letGoOfTopic(topicId: String, at: Long)
    @Query("DELETE FROM item WHERE seenAt < :before") suspend fun items(before: Long)
    @Query("DELETE FROM run WHERE startedAt < :before") suspend fun runs(before: Long)
    /** Log entries that can still be undone and touched this row. */
    @Query("SELECT * FROM log WHERE undo = 'CAN' AND id IN (SELECT logId FROM log_change WHERE rowId = :rowId)") suspend fun touching(rowId: String): List<LogEntry>
    /** Every log entry about this row or that changed it. */
    @Query("SELECT * FROM log WHERE aboutId = :rowId OR id IN (SELECT logId FROM log_change WHERE rowId = :rowId)")
    suspend fun about(rowId: String): List<LogEntry>
    /** Lines that saved a note and still hold these words. */
    @Query("SELECT * FROM log WHERE action LIKE '{\"type\":\"add_note\"%' AND instr(action, :words) > 0") suspend fun saying(words: String): List<LogEntry>
    /** Lines that saved a text too long for one note. */
    @Query("SELECT * FROM log WHERE action LIKE '{\"type\":\"add_note\"%' AND length(action) > :length") suspend fun longSaves(length: Int): List<LogEntry>
    /** Lines about nothing that hold exactly this action: a question that was asked, once its changes are let go of. */
    @Query("SELECT * FROM log WHERE aboutId IS NULL AND action = :action") suspend fun asked(action: String): List<LogEntry>
    @Query("DELETE FROM log_change WHERE rowId = :rowId") suspend fun forget(rowId: String)
    /** Old enough to let go: any entry before "all", and changes to a note's wording before "wording". */
    @Query("SELECT * FROM log WHERE undo = 'CAN' AND (at < :all OR (at < :wording AND action LIKE '{\"type\":\"edit_note\"%'))") suspend fun old(all: Long, wording: Long): List<LogEntry>
    @Query("DELETE FROM log_change WHERE logId = :logId") suspend fun forgetEntry(logId: String)
    /** Texts of pages that only hang on findings I never opened, linked or saved, and that rest since long ago. */
    @Query("""SELECT * FROM page p WHERE p.text IS NOT NULL AND p.deletedAt IS NULL AND p.fetchedAt < :before
        AND EXISTS (SELECT 1 FROM link l WHERE l.toId = p.id AND l.role = 'HAS_PAGE')
        AND NOT EXISTS (SELECT 1 FROM link l LEFT JOIN finding f ON f.id = l.fromId WHERE l.toId = p.id AND l.role = 'HAS_PAGE' AND l.deletedAt IS NULL
            AND (l.fromKind != 'FINDING' OR f.form != 'RESTED' OR f.openedAt IS NOT NULL OR f.state = 'USED'))""")
    suspend fun restedPages(before: Long): List<Page>
}
