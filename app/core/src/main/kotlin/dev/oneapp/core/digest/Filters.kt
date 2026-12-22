package dev.oneapp.core.digest

import dev.oneapp.core.research.Weigh
import java.time.LocalDate
import java.time.ZoneId

/** The lists a filter can be set on. Each one has its own table, and its own alias in the SQL. */
enum class Listing { FINDINGS, DIGESTS, OPPORTUNITIES, NOTES, PROJECTS }

/** The chips a filter can show. The order here is the order the chips come in when nothing is used yet. */
enum class FilterKey { TOPIC, DATE, OPENED, PROJECT, KIND, SOURCE, DEADLINE }

/** The sorts. BEST is the normal order: the blend. */
enum class Sort { BEST, FITS, MATTERS, LIKED, NEWEST }

/**
 * What I filter on. kinds holds enum names of the list's own kind (FindingKind, OppKind, UpdateKind or ProjectState).
 * deadline: 0 = has one, else within that many days. opened: true = opened, false = not opened, null = either.
 */
data class Filter(
    val topicId: String? = null, val projectId: String? = null, val kinds: Set<String> = emptySet(), val sourceId: String? = null,
    val from: LocalDate? = null, val to: LocalDate? = null, val deadline: Int? = null, val opened: Boolean? = null,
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
        Listing.FINDINGS, Listing.DIGESTS, Listing.OPPORTUNITIES -> FilterKey.entries
        Listing.NOTES -> listOf(FilterKey.TOPIC, FilterKey.PROJECT, FilterKey.KIND, FilterKey.DATE)
        Listing.PROJECTS -> listOf(FilterKey.TOPIC, FilterKey.KIND, FilterKey.DATE, FilterKey.DEADLINE)
    }

    /** The chips in view: the three most used (use = days used in 30 days, from StatusBook "filter:<key>"), ties in the default order. */
    fun inView(use: Map<FilterKey, Int>, listing: Listing): List<FilterKey> =
        offered(listing).sortedWith(compareByDescending<FilterKey> { use[it] ?: 0 }.thenBy { it.ordinal }).take(3)

    /** The condition for one list. Every value is an argument; deletedAt is always checked. */
    fun where(filter: Filter, listing: Listing, today: LocalDate, zone: ZoneId): QueryPart {
        val a = alias(listing)
        val parts = mutableListOf("$a.deletedAt IS NULL")
        val args = mutableListOf<String>()
        fun add(sql: String, vararg values: String) { parts += sql; args += values }

        filter.topicId?.let { t ->
            if (listing == Listing.FINDINGS) add("f.topicId = ?", t)
            else if (listing == Listing.DIGESTS) add("EXISTS (SELECT 1 FROM finding x WHERE x.lastShownAt = d.builtAt AND x.deletedAt IS NULL AND x.topicId = ?)", t)
            else add("EXISTS (SELECT 1 FROM link l WHERE l.deletedAt IS NULL AND ((l.fromId = $a.id AND l.toId = ?) OR (l.toId = $a.id AND l.fromId = ?)))", t, t)
        }
        filter.projectId?.let { p ->
            if (listing == Listing.PROJECTS) add("p.id = ?", p)
            else if (listing == Listing.DIGESTS) add("EXISTS (SELECT 1 FROM link l JOIN finding x ON x.id = l.fromId WHERE x.lastShownAt = d.builtAt AND l.toId = ? AND l.role IN (?, ?) AND l.state = ? AND l.deletedAt IS NULL)", p, HELPS, IN, ACTIVE)
            else add("EXISTS (SELECT 1 FROM link l WHERE l.fromId = $a.id AND l.toId = ? AND l.role IN (?, ?) AND l.state = ? AND l.deletedAt IS NULL)", p, HELPS, IN, ACTIVE)
        }
        if (filter.kinds.isNotEmpty()) {
            val column = when (listing) { Listing.FINDINGS -> "f.kind"; Listing.OPPORTUNITIES -> "o.oppKind"; Listing.NOTES -> "n.updateKind"; Listing.PROJECTS -> "p.state"; Listing.DIGESTS -> "x.kind" }
            val marks = filter.kinds.joinToString(", ") { "?" }
            val kindSql = if (listing == Listing.DIGESTS) "EXISTS (SELECT 1 FROM finding x WHERE x.lastShownAt = d.builtAt AND x.deletedAt IS NULL AND $column IN ($marks))"
                else "$column IN ($marks)"
            add(kindSql, *filter.kinds.sorted().toTypedArray())
        }
        filter.sourceId?.let { s ->
            if (listing == Listing.DIGESTS) add("EXISTS (SELECT 1 FROM finding x JOIN finding_source fs ON fs.findingId = x.id WHERE x.lastShownAt = d.builtAt AND fs.sourceId = ? AND fs.deletedAt IS NULL)", s)
            else if (listing == Listing.FINDINGS || listing == Listing.OPPORTUNITIES)
                add("EXISTS (SELECT 1 FROM finding_source fs WHERE fs.findingId = $a.id AND fs.sourceId = ? AND fs.deletedAt IS NULL)", s)
        }
        if (filter.from != null || filter.to != null) {
            val fromMs = filter.from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
            val toMs = filter.to?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
            when (listing) {
                Listing.DIGESTS -> {
                    filter.from?.let { add("d.day >= ?", it.toString()) }
                    filter.to?.let { add("d.day <= ?", it.toString()) }
                }
                else -> {
                    val column = when (listing) { Listing.FINDINGS -> "f.foundAt"; Listing.NOTES -> "n.createdAt"; Listing.PROJECTS -> "p.lastWorkAt"; else -> "x.foundAt" }
                    val inner = if (listing == Listing.OPPORTUNITIES) "EXISTS (SELECT 1 FROM finding x WHERE x.id = o.id AND x.deletedAt IS NULL AND " else ""
                    val tail = if (listing == Listing.OPPORTUNITIES) ")" else ""
                    fromMs?.let { add("$inner$column >= ?$tail", it.toString()) }
                    toMs?.let { add("$inner$column < ?$tail", it.toString()) }
                }
            }
        }
        filter.deadline?.let { days ->
            val (column, exists) = when (listing) {
                Listing.FINDINGS -> "f.deadline" to null
                Listing.OPPORTUNITIES -> "o.deadline" to null
                Listing.PROJECTS -> "t.dueOn" to "EXISTS (SELECT 1 FROM task t WHERE t.projectId = p.id AND t.state = ? AND t.deletedAt IS NULL AND "
                Listing.DIGESTS -> "x.deadline" to "EXISTS (SELECT 1 FROM finding x WHERE x.lastShownAt = d.builtAt AND x.deletedAt IS NULL AND "
                Listing.NOTES -> return@let
            }
            val wrap = { s: String -> if (exists == null) s else "$exists$s)" }
            val lead = if (exists != null && listing == Listing.PROJECTS) listOf(OPEN) else emptyList()
            if (days == 0) add(wrap("$column IS NOT NULL"), *lead.toTypedArray())
            else add(wrap("$column >= ? AND $column <= ?"), *(lead + today.toString() + today.plusDays(days.toLong()).toString()).toTypedArray())
        }
        filter.opened?.let { opened ->
            val mark = if (opened) "IS NOT NULL" else "IS NULL"
            when (listing) {
                Listing.FINDINGS -> add("f.openedAt $mark")
                Listing.DIGESTS -> add("d.openedAt $mark")
                Listing.OPPORTUNITIES -> add("EXISTS (SELECT 1 FROM finding x WHERE x.id = o.id AND x.openedAt $mark AND x.deletedAt IS NULL)")
                else -> {}
            }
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
}
