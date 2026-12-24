package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.*
import kotlinx.coroutines.flow.Flow

/** Settings, health and runs: read by the books in Books.kt and by Log and status. */
@Dao interface AppQueries {
    @Query("SELECT value FROM setting WHERE id = :key AND deletedAt IS NULL") fun setting(key: String): Flow<String?>
    @Query("SELECT * FROM status WHERE id = :id") suspend fun status(id: String): Status?
    @Query("SELECT * FROM status ORDER BY id") fun statuses(): Flow<List<Status>>
    @Query("SELECT * FROM run WHERE kind = :kind AND day = :day ORDER BY startedAt DESC") suspend fun runs(kind: RunKind, day: String): List<Run>
}
