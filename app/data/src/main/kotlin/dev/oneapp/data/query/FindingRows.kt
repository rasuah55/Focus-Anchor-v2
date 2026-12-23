package dev.oneapp.data.query

import androidx.room.RoomRawQuery
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.FindingState
import java.time.LocalDate
import java.time.ZoneId

/** One row of a findings list: only what the list shows. The card itself is the whole Finding, read by id. */
data class FindingRow(
    val id: String, val title: String, val what: String, val kind: FindingKind, val topicId: String?,
    val foundAt: Long, val openedAt: Long?, val state: FindingState, val deadline: String?, val trust: Int, val confirms: Int,
    val relevance: Double, val importance: Double,          // what the sorts need (Filters.sort)
)

/** One month of older digests, with how many there are. month = "2027-01". */
data class DigestMonth(val month: String, val count: Int)

/** The findings that match a filter, newest first. Every value of the filter is bound, never written into the SQL. */
fun findingsQuery(filter: Filter, today: LocalDate, zone: ZoneId, limit: Int): RoomRawQuery {
    val part = Filters.where(filter, Listing.FINDINGS, today, zone)
    val sql = """SELECT f.id, f.title, f.what, f.kind, f.topicId, f.foundAt, f.openedAt, f.state, f.deadline, f.trust, f.confirms, f.relevance, f.importance
        FROM finding f WHERE ${part.sql} ORDER BY f.foundAt DESC, f.id LIMIT ?"""
    return RoomRawQuery(sql) { s ->
        part.args.forEachIndexed { i, a -> s.bindText(i + 1, a) }
        s.bindLong(part.args.size + 1, limit.toLong())
    }
}

/**
 * The digests that match a filter, newest first. Their rows are read from their saved parts only: the finding's text today is never put in.
 * A digest that matches is one holding a finding that matches all of the filter (Filters.digests).
 */
fun digestsQuery(filter: Filter, today: LocalDate, zone: ZoneId): RoomRawQuery {
    val part = Filters.where(filter, Listing.DIGESTS, today, zone)
    val sql = "SELECT d.* FROM digest d WHERE ${part.sql} ORDER BY d.day DESC, d.id"
    return RoomRawQuery(sql) { s -> part.args.forEachIndexed { i, a -> s.bindText(i + 1, a) } }
}
