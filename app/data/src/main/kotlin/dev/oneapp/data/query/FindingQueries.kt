package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.RoomRawQuery
import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingSource
import dev.oneapp.core.model.Link
import kotlinx.coroutines.flow.Flow

/**
 * What the digest screens watch. Every flow follows its tables by itself and leaves out binned rows.
 * Older digests are listed by month; a filtered list is built by findingsQuery and digestsQuery.
 */
@Dao interface FindingQueries {
    /** The newest daily digest, or null when there is none yet. */
    @Query("SELECT * FROM digest WHERE kind = 'DAILY' AND deletedAt IS NULL ORDER BY day DESC LIMIT 1")
    fun latestDigest(): Flow<Digest?>

    /** The newest catch-up digest, or null when there is none. */
    @Query("SELECT * FROM digest WHERE kind = 'CATCH_UP' AND deletedAt IS NULL ORDER BY day DESC LIMIT 1")
    fun latestCatchUp(): Flow<Digest?>

    /** The daily digest of one day ("2027-01-04"), or null. */
    @Query("SELECT * FROM digest WHERE kind = 'DAILY' AND day = :day AND deletedAt IS NULL LIMIT 1")
    fun digestOn(day: String): Flow<Digest?>

    /** The months that have digests, newest first, each with how many digests it holds. */
    @Query("SELECT substr(day, 1, 7) AS month, COUNT(*) AS count FROM digest WHERE deletedAt IS NULL GROUP BY month ORDER BY month DESC")
    fun digestMonths(): Flow<List<DigestMonth>>

    /** The digests of one month ("2027-01"), newest first. */
    @Query("SELECT * FROM digest WHERE deletedAt IS NULL AND substr(day, 1, 7) = :month ORDER BY day DESC, id")
    fun digestsIn(month: String): Flow<List<Digest>>

    /** The whole finding, for its card, or null when it is gone. */
    @Query("SELECT * FROM finding WHERE id = :id AND deletedAt IS NULL")
    fun card(id: String): Flow<Finding?>

    /** The sources of a finding, in their order. */
    @Query("SELECT * FROM finding_source WHERE findingId = :findingId AND deletedAt IS NULL ORDER BY position")
    fun sourcesOf(findingId: String): Flow<List<FindingSource>>

    /** My own lines about a finding, the newest first (N1.7). */
    @Query("SELECT text FROM note WHERE aboutKind = 'FINDING' AND aboutId = :findingId AND deletedAt IS NULL ORDER BY createdAt DESC, id")
    fun linesOn(findingId: String): Flow<List<String>>

    /** The findings a filter matches (see findingsQuery). */
    @RawQuery(observedEntities = [Finding::class, FindingSource::class, Link::class])
    fun filteredFindings(query: RoomRawQuery): Flow<List<FindingRow>>

    /** The digests a filter matches (see digestsQuery). */
    @RawQuery(observedEntities = [Digest::class, Finding::class, FindingSource::class, Link::class])
    fun filteredDigests(query: RoomRawQuery): Flow<List<Digest>>
}
