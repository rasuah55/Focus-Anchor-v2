package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.Link
import kotlinx.coroutines.flow.Flow

/** What waits for a yes, oldest first: the open questions and the suggested HELPS links. Feed both to Waiting.group(). */
@Dao interface WaitingQueries {
    @Query("SELECT * FROM ask WHERE deletedAt IS NULL AND state = 'WAITING' ORDER BY createdAt, id") fun asks(): Flow<List<Ask>>
    @Query("SELECT * FROM link WHERE deletedAt IS NULL AND role = 'HELPS' AND state = 'SUGGESTED' ORDER BY createdAt, id") fun links(): Flow<List<Link>>
}
