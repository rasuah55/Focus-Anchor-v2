package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import kotlinx.coroutines.flow.Flow

/** One topic as Following lists it: only what the list shows. Areas are rows of kind AREA. */
data class TopicRow(val id: String, val kind: TopicKind, val title: String, val state: TopicState, val parentId: String?, val preset: String?,
    val lastCheckedAt: Long?)

/** An opportunity I said I'm interested in, or have started on. deadline = YYYY-MM-DD, or null when none is known. */
data class InterestedRow(val id: String, val title: String, val deadline: String?)

/** What the topics screens watch. NoteQueries is the example. Binned rows are left out. */
@Dao interface TopicQueries {
    @Query("SELECT id, kind, title, state, parentId, preset, lastCheckedAt FROM topic WHERE deletedAt IS NULL ORDER BY title, id")
    fun list(): Flow<List<TopicRow>>

    /** Questions about following a topic or a source that wait for a yes, oldest first. */
    @Query("SELECT * FROM ask WHERE deletedAt IS NULL AND state = 'WAITING' AND kind IN ('START_TOPIC', 'KEEP_TOPIC', 'FOLLOW_SOURCE') ORDER BY createdAt, id")
    fun questions(): Flow<List<Ask>>

    /** The opportunities that go on top of Following's block, the nearest deadline first. */
    @Query("""
        SELECT o.id, f.title, o.deadline FROM opportunity o JOIN finding f ON f.id = o.id AND f.deletedAt IS NULL
        WHERE o.deletedAt IS NULL AND o.state IN ('INTERESTED', 'IN_PROGRESS')
        ORDER BY o.deadline IS NULL, o.deadline, o.id""")
    fun interested(): Flow<List<InterestedRow>>
}
