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

    /** How many cards one source brought, and how many of them another site had too (R4.2). */
    @Query("SELECT COUNT(*) AS cards, COALESCE(SUM(confirms > 1), 0) AS confirmed FROM finding WHERE deletedAt IS NULL " +
        "AND id IN (SELECT findingId FROM finding_source WHERE (sourceId = :sourceId OR site = :site) AND deletedAt IS NULL)")
    fun tallyOf(sourceId: String, site: String?): Flow<SourceTally>

    /** 20 of them that I haven't dismissed: what is new with the best fit first, then the newest. site = a site known only by its name, else null. */
    @Query("SELECT id, title, publishedAt, foundAt FROM finding WHERE deletedAt IS NULL AND state != 'DISMISSED' " +
        "AND id IN (SELECT findingId FROM finding_source WHERE (sourceId = :sourceId OR site = :site) AND deletedAt IS NULL) " +
        "ORDER BY state = 'NEW' DESC, CASE WHEN state = 'NEW' THEN relevance ELSE 0 END DESC, foundAt DESC, id LIMIT 20")
    fun latestFrom(sourceId: String, site: String?): Flow<List<FromSource>>

    /** All of them by date, as many as [limit]. */
    @Query("SELECT id, title, publishedAt, foundAt FROM finding WHERE deletedAt IS NULL AND state != 'DISMISSED' " +
        "AND id IN (SELECT findingId FROM finding_source WHERE (sourceId = :sourceId OR site = :site) AND deletedAt IS NULL) " +
        "ORDER BY COALESCE(publishedAt, foundAt) DESC, id LIMIT :limit")
    fun allFrom(sourceId: String, site: String?, limit: Int): Flow<List<FromSource>>

    /** The topics, projects and sources that have findings, so that a filter offers only what it can find: most first. */
    @Query("""
        SELECT type, id, name FROM (
            SELECT 'TOPIC' AS type, t.id AS id, t.title AS name, COUNT(*) AS n FROM topic t JOIN finding f ON f.topicId = t.id
                WHERE t.deletedAt IS NULL AND f.deletedAt IS NULL AND f.state != 'DISMISSED' GROUP BY t.id
            UNION ALL SELECT 'PROJECT', p.id, p.title, COUNT(DISTINCT f.id) FROM project p JOIN link l ON l.toId = p.id JOIN finding f ON f.id = l.fromId
                WHERE l.role IN ('HELPS', 'IN') AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND p.deletedAt IS NULL
                    AND f.deletedAt IS NULL AND f.state != 'DISMISSED' GROUP BY p.id
            UNION ALL SELECT 'SOURCE', s.id, s.title, COUNT(DISTINCT f.id) FROM source s JOIN finding_source fs ON fs.sourceId = s.id JOIN finding f ON f.id = fs.findingId
                WHERE s.deletedAt IS NULL AND fs.deletedAt IS NULL AND f.deletedAt IS NULL AND f.state != 'DISMISSED' GROUP BY s.id
        ) ORDER BY type, n DESC, name, id""")
    fun places(): Flow<List<FindingPlace>>

    /** The findings a filter matches (see findingsQuery). */
    @RawQuery(observedEntities = [Finding::class, FindingSource::class, Link::class])
    fun filteredFindings(query: RoomRawQuery): Flow<List<FindingRow>>

    /** The digests a filter matches (see digestsQuery). */
    @RawQuery(observedEntities = [Digest::class, Finding::class, FindingSource::class, Link::class])
    fun filteredDigests(query: RoomRawQuery): Flow<List<Digest>>
}

/** type = "TOPIC", "PROJECT" or "SOURCE". */
data class FindingPlace(val type: String, val id: String, val name: String)

data class SourceTally(val cards: Int, val confirmed: Int)

data class FromSource(val id: String, val title: String, val publishedAt: Long?, val foundAt: Long)
