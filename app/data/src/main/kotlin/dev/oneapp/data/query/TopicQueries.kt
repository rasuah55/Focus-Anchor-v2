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

/** What the topics screens watch. NoteQueries is the example. Binned rows are left out. */
@Dao interface TopicQueries {
    @Query("SELECT id, kind, title, state, parentId, preset, lastCheckedAt FROM topic WHERE deletedAt IS NULL ORDER BY title, id")
    fun list(): Flow<List<TopicRow>>

    /** Questions about following a topic or a source that wait for a yes, oldest first. */
    @Query("SELECT * FROM ask WHERE deletedAt IS NULL AND state = 'WAITING' AND kind IN ('START_TOPIC', 'KEEP_TOPIC', 'FOLLOW_SOURCE') ORDER BY createdAt, id")
    fun questions(): Flow<List<Ask>>
}
