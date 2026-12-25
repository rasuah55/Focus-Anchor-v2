package dev.oneapp.core.digest

import dev.oneapp.core.research.Weigh
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.ZoneId

/** The lists a filter can be set on. Each one has its own table, and its own alias in the SQL. */
enum class Listing { FINDINGS, DIGESTS, OPPORTUNITIES, NOTES, PROJECTS }

/** The chips a filter can show. The order here is the order the chips come in when nothing is used yet. */
enum class FilterKey { TOPIC, DATE, OPENED, PROJECT, KIND, SOURCE, DEADLINE, LABEL }

/** The sorts. BEST is the normal order: the blend. */
enum class Sort { BEST, FITS, MATTERS, LIKED, NEWEST }

/**
 * What I filter on. kinds holds enum names of the list's own kind (FindingKind, OppKind, UpdateKind or ProjectState).
 * deadline: 0 = has one, else within that many days. opened: true = opened, false = not opened, null = either.
 */
data class Filter(
    val topicId: String? = null, val projectId: String? = null, val kinds: Set<String> = emptySet(), val sourceId: String? = null,
    val from: LocalDate? = null, val to: LocalDate? = null, val deadline: Int? = null, val opened: Boolean? = null, val label: String? = null,
) {
    /** True when anything is set; Clear is shown only then. */
    val any: Boolean get() = this != Filter()
}

/** A WHERE condition with `?` for every value. args are bound in order, as text. */
data class QueryPart(val sql: String, val args: List<String>)

/** A light row of a list: what sorting needs. at = when it was found or made (millis). */
data class Row(val id: String, val relevance: Double, val importance: Double, val engagement: Double, val at: Long)

/** One filter model for every list: what each list offers, the SQL it becomes, the chips in view, and the sorts. */
object Filters {
    val offered: List<FilterKey> = FilterKey.entries

    fun offered(listing: Listing): List<FilterKey> = when (listing) {
        Listing.FINDINGS, Listing.DIGESTS, Listing.OPPORTUNITIES -> FilterKey.entries - FilterKey.LABEL
        Listing.NOTES -> listOf(FilterKey.TOPIC, FilterKey.PROJECT, FilterKey.KIND, FilterKey.DATE, FilterKey.LABEL)
        Listing.PROJECTS -> listOf(FilterKey.TOPIC, FilterKey.KIND, FilterKey.DATE, FilterKey.DEADLINE)
    }

    /**
     * The chips in view: the three most used (use = days used in 30 days, from StatusBook "filter:<key>"), ties in the default order.
     * [without] are those with nothing to choose from.
     */
    fun inView(use: Map<FilterKey, Int>, listing: Listing, without: Set<FilterKey> = emptySet()): List<FilterKey> =
        (offered(listing) - without).sortedWith(compareByDescending<FilterKey> { use[it] ?: 0 }.thenBy { it.ordinal }).take(3)

    /** The condition for one list. Every value is an argument; deletedAt is always checked. */
    fun where(filter: Filter, listing: Listing, today: LocalDate, zone: ZoneId): QueryPart {
        if (listing == Listing.DIGESTS) return digests(filter, today, zone)
        val a = alias(listing)
        val parts = mutableListOf("$a.deletedAt IS NULL")
        val args = mutableListOf<String>()
        fun add(sql: String, vararg values: String) { parts += sql; args += values }
        // Something true of the finding behind the row: an opportunity has the same id as its finding.
        fun finding(sql: String, vararg values: String) =
            add(if (listing == Listing.FINDINGS) sql else "EXISTS (SELECT 1 FROM finding f WHERE f.id = $a.id AND f.deletedAt IS NULL AND $sql)", *values)
        val found = listing == Listing.FINDINGS || listing == Listing.OPPORTUNITIES

        filter.topicId?.let { t ->
            if (found) finding("f.topicId = ?", t)
            else add("EXISTS (SELECT 1 FROM link l WHERE l.deletedAt IS NULL AND l.state = ? AND ((l.fromId = $a.id AND l.toId = ?) OR (l.toId = $a.id AND l.fromId = ?)))", ACTIVE, t, t)
        }
        filter.projectId?.let { p ->
            if (listing == Listing.PROJECTS) add("p.id = ?", p)
            else add("EXISTS (SELECT 1 FROM link l WHERE l.fromId = $a.id AND l.toId = ? AND l.role IN (?, ?) AND l.state = ? AND l.deletedAt IS NULL)", p, HELPS, IN, ACTIVE)
        }
        if (filter.kinds.isNotEmpty()) {
            val column = when (listing) { Listing.FINDINGS -> "f.kind"; Listing.OPPORTUNITIES -> "o.oppKind"; Listing.NOTES -> "n.updateKind"; else -> "p.state" }
            add("$column IN (${filter.kinds.joinToString(", ") { "?" }})", *filter.kinds.sorted().toTypedArray())
        }
        // Tags are kept as a JSON list, so a label is found whole, between its commas.
        filter.label?.takeIf { listing == Listing.NOTES }?.let {
            add("instr(',' || substr(n.tags, 2, length(n.tags) - 2) || ',', ',' || ? || ',') > 0", JsonPrimitive(it).toString())
        }
        filter.sourceId?.let { s ->
            if (found) add("EXISTS (SELECT 1 FROM finding_source fs WHERE fs.findingId = $a.id AND fs.sourceId = ? AND fs.deletedAt IS NULL)", s)
        }
        val time: (String, String) -> Unit = { sql, value ->
            when (listing) {
                Listing.NOTES -> add("n.createdAt $sql", value)
                Listing.PROJECTS -> add("p.lastWorkAt $sql", value)
                else -> finding("f.foundAt $sql", value)
            }
        }
        filter.from?.let { time(">= ?", it.atStartOfDay(zone).toInstant().toEpochMilli().toString()) }
        filter.to?.let { time("< ?", it.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli().toString()) }
        filter.deadline?.let { days ->
            val column = when (listing) { Listing.FINDINGS -> "f.deadline"; Listing.OPPORTUNITIES -> "o.deadline"; Listing.PROJECTS -> "t.dueOn"; else -> return@let }
            val range = if (days == 0) "$column IS NOT NULL" else "$column >= ? AND $column <= ?"
            val dates = if (days == 0) emptyList() else listOf(today.toString(), today.plusDays(days.toLong()).toString())
            if (listing != Listing.PROJECTS) add(range, *dates.toTypedArray())
            else add("EXISTS (SELECT 1 FROM task t WHERE t.projectId = p.id AND t.state IN (?, ?) AND t.deletedAt IS NULL AND $range)",
                *(listOf(OPEN, STARTED) + dates).toTypedArray())
        }
        filter.opened?.let { opened -> if (found) finding("f.openedAt ${if (opened) "IS NOT NULL" else "IS NULL"}") }
        return QueryPart(parts.joinToString(" AND "), args)
    }

    /**
     * Older digests: those holding a finding that matches all of it. Date and "Opened" are the digest's own.
     * A digest's parts name its findings by id, in quotes, so that is where they are looked for.
     */
    private fun digests(filter: Filter, today: LocalDate, zone: ZoneId): QueryPart {
        val parts = mutableListOf("d.deletedAt IS NULL")
        val args = mutableListOf<String>()
        filter.from?.let { parts += "d.day >= ?"; args += it.toString() }
        filter.to?.let { parts += "d.day <= ?"; args += it.toString() }
        filter.opened?.let { parts += "d.openedAt ${if (it) "IS NOT NULL" else "IS NULL"}" }
        val within = filter.copy(from = null, to = null, opened = null)
        if (within.any) {
            val match = where(within, Listing.FINDINGS, today, zone)
            parts += "EXISTS (SELECT 1 FROM finding f WHERE instr(d.parts, char(34) || f.id || char(34)) > 0 AND ${match.sql})"
            args += match.args
        }
        return QueryPart(parts.joinToString(" AND "), args)
    }

    /** Orders light rows. Ties: newest first, then id. Returns the ids in that order. */
    fun sort(rows: List<Row>, by: Sort, now: Long): List<String> {
        val key: (Row) -> Double = when (by) {
            Sort.BEST -> { r -> Weigh.blend(r.relevance, r.importance, r.engagement, Weigh.freshness(r.at, now)) }
            Sort.FITS -> { r -> r.relevance }
            Sort.MATTERS -> { r -> r.importance }
            Sort.LIKED -> { r -> r.engagement }
            Sort.NEWEST -> { r -> r.at.toDouble() }
        }
        return rows.sortedWith(compareByDescending(key).thenByDescending { it.at }.thenBy { it.id }).map { it.id }
    }

    private fun alias(listing: Listing) = when (listing) {
        Listing.FINDINGS -> "f"; Listing.DIGESTS -> "d"; Listing.OPPORTUNITIES -> "o"; Listing.NOTES -> "n"; Listing.PROJECTS -> "p"
    }

    private const val HELPS = "HELPS"
    private const val IN = "IN"
    private const val ACTIVE = "ACTIVE"
    private const val OPEN = "OPEN"
    private const val STARTED = "STARTED"
}
