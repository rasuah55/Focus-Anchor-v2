package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** What the screens of this area watch. NoteQueries is the example. */
@Dao interface OpportunityQueries {
    /** The open ones I might still do whose deadline is near (O2.3): what moves up the digest, read or not. Days are YYYY-MM-DD. */
    @Query("""
        SELECT id FROM opportunity WHERE deletedAt IS NULL AND state IN ('NEW', 'INTERESTED', 'IN_PROGRESS')
            AND deadline >= :today AND deadline <= :until
        ORDER BY deadline, id""")
    fun urgent(today: String, until: String): Flow<List<String>>
}
