package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.RoomRawQuery
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.model.Condition
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingSource
import dev.oneapp.core.model.Link
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.Need
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import dev.oneapp.core.model.Opportunity
import dev.oneapp.core.model.Taste
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

/**
 * One opportunity as its screens show it: the finding's words, the opportunity's facts. fit = 0 to 1; conditions are judged against my profile.
 * The three taste weights are what "Like what I use" sorts by.
 */
data class OppRow(val id: String, val title: String, val what: String, val whyMe: String?, val url: String?, val oppKind: OppKind, val state: OppState,
    val deadline: String?, val startsOn: String?, val where: String?, val remote: Boolean?, val pay: String?, val cost: String?, val fit: Double,
    val conditions: List<Condition>, val needs: List<Need>, val unknown: List<String>, val importance: Double, val foundAt: Long,
    val topicTaste: Double, val sourceTaste: Double, val kindTaste: Double,
    val payInr: String? = null, val costInr: String? = null, val deadlineWords: String? = null, val startsAt: String? = null,
    /** I once said Interested or that I'm on it (and didn't take that back): a closed one can still be Done. */
    val wasMine: Boolean = false)

/** One line of my profile: key, its label, and the value I gave it. */
data class ProfileLine(val key: String, val label: String, val value: String)

/** A line I added to an opportunity. */
data class OppLine(val findingId: String, val text: String)

/** A topic, project or source some opportunity belongs to: what the filter can pick. type = "TOPIC", "PROJECT" or "SOURCE". */
data class OppPlace(val type: String, val id: String, val name: String)

/** The opportunities that match [filter], best fit first; [id] = only that one. */
fun opportunitiesQuery(filter: Filter, today: LocalDate, zone: ZoneId, id: String? = null): RoomRawQuery {
    val part = Filters.where(filter, Listing.OPPORTUNITIES, today, zone)
    val sql = """
        SELECT o.id, f.title, f.what, f.whyMe, f.url, o.oppKind, o.state, o.deadline, o.startsOn, o."where" AS "where", o.remote, o.pay,
            o.cost, o.payInr, o.costInr, o.deadlineWords, o.startsAt,
            EXISTS(SELECT 1 FROM log l WHERE l.aboutId = o.id AND l.undoneAt IS NULL AND l.deletedAt IS NULL
                AND (l.did LIKE 'Interested in %' OR l.did LIKE 'You''re on %')) AS wasMine, o.fit, o.conditions, o.needs, o.unknown, f.importance, f.foundAt,
            COALESCE((SELECT weight FROM taste WHERE id = 'topic:' || f.topicId AND deletedAt IS NULL), 0) AS topicTaste,
            COALESCE((SELECT t.weight FROM finding_source s JOIN taste t ON t.id = 'source:' || s.sourceId AND t.deletedAt IS NULL
                WHERE s.findingId = o.id AND s.role = 'MAIN' AND s.deletedAt IS NULL LIMIT 1), 0) AS sourceTaste,
            COALESCE((SELECT weight FROM taste WHERE id = 'kind:OPPORTUNITY' AND deletedAt IS NULL), 0) AS kindTaste
        FROM opportunity o JOIN finding f ON f.id = o.id AND f.deletedAt IS NULL
        WHERE (${part.sql}) ${if (id == null) "" else "AND o.id = ?"}
        ORDER BY o.fit DESC, o.id"""
    val args = part.args + listOfNotNull(id)
    return RoomRawQuery(sql) { statement -> args.forEachIndexed { i, arg -> statement.bindText(i + 1, arg) } }
}

/** What the screens of this area watch. NoteQueries is the example. */
/** One quote of a gap and where it was said. */
data class GapQuote(val findingId: String, val words: String, val site: String, val url: String)

@Dao interface OpportunityQueries {
    /** The open ones I might still do whose deadline is near (O2.3): what moves up the digest, read or not. Days are YYYY-MM-DD. */
    @Query("""
        SELECT id FROM opportunity WHERE deletedAt IS NULL AND state IN ('NEW', 'INTERESTED', 'IN_PROGRESS')
            AND deadline >= :today AND deadline <= :until
        ORDER BY deadline, id""")
    fun urgent(today: String, until: String): Flow<List<String>>

    /** See [opportunitiesQuery]. */
    @RawQuery(observedEntities = [Opportunity::class, Finding::class, FindingSource::class, Link::class, Taste::class, LogEntry::class])
    fun matching(query: RoomRawQuery): Flow<List<OppRow>>

    /** What was said, for every gap, in the order of its card. */
    @Query("""
        SELECT s.findingId AS findingId, s.excerpt AS words, s.site AS site, s.url AS url FROM finding_source s
        JOIN opportunity o ON o.id = s.findingId
        WHERE o.oppKind = 'GAP' AND s.deletedAt IS NULL AND s.excerpt != '' ORDER BY s.findingId, s.position
    """)
    fun quotes(): Flow<List<GapQuote>>

    /** My profile lines that have a value, by key. Binned lines are left out. */
    @Query("SELECT key, label, value FROM profile_fact WHERE deletedAt IS NULL AND state = 'ACTIVE' ORDER BY key")
    fun profile(): Flow<List<ProfileLine>>

    /** My lines about opportunities, newest first. */
    @Query("""
        SELECT aboutId AS findingId, text FROM note WHERE aboutKind = 'FINDING' AND deletedAt IS NULL
            AND aboutId IN (SELECT id FROM opportunity WHERE deletedAt IS NULL)
        ORDER BY createdAt DESC, id""")
    fun lines(): Flow<List<OppLine>>

    @Query("""
        SELECT 'TOPIC' AS type, t.id, t.title AS name FROM topic t WHERE t.deletedAt IS NULL
            AND t.id IN (SELECT f.topicId FROM finding f JOIN opportunity o ON o.id = f.id WHERE f.deletedAt IS NULL AND o.deletedAt IS NULL)
        UNION SELECT 'PROJECT', p.id, p.title FROM project p WHERE p.deletedAt IS NULL
            AND p.id IN (SELECT l.toId FROM link l JOIN opportunity o ON o.id = l.fromId
                WHERE l.role IN ('HELPS', 'IN') AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND o.deletedAt IS NULL)
        UNION SELECT 'SOURCE', s.id, s.title FROM source s WHERE s.deletedAt IS NULL
            AND s.id IN (SELECT fs.sourceId FROM finding_source fs JOIN opportunity o ON o.id = fs.findingId
                WHERE fs.deletedAt IS NULL AND o.deletedAt IS NULL)
        ORDER BY type, name""")
    fun places(): Flow<List<OppPlace>>

    /** How many searches for opportunities are running: with one, an empty list only means the first look is still to come. */
    @Query("SELECT COUNT(*) FROM topic WHERE kind = 'OPPORTUNITY' AND state = 'ACTIVE' AND deletedAt IS NULL")
    fun searches(): Flow<Int>
}
