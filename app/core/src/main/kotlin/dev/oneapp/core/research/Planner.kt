package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** When the nights run, which topics are due, which searches a look sends, and when a source is asked again (R1.1 to R1.3). */
object Planner {
    private const val MINUTE_MS = 60_000L
    private val CHECKED = setOf(TopicKind.INTEREST, TopicKind.PROJECT_WATCH)

    /** The day whose night is running or last ran: the latest digest day D whose start (ready time minus lead) has passed. */
    fun night(now: Long, readyAt: LocalTime, lead: Int, zone: ZoneId): LocalDate {
        val local = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        var day = local.toLocalDate().plusDays(1)
        while (day.atTime(readyAt).minusMinutes(lead.toLong()) > local) day = day.minusDays(1)
        return day
    }

    /**
     * Topics whose look is due by [until]. A question, an area and an opportunity are never looked at here, nor a project's watch while that project is idle.
     * The most late first, relative to how often the topic is looked at, and the topics I like come first.
     */
    fun due(topics: List<Topic>, likes: Map<String, Double>, until: Long, idleWatches: Set<String>): List<Topic> =
        topics.filter { t ->
            t.kind in CHECKED && (t.state == TopicState.ACTIVE || t.state == TopicState.PAUSED && t.stateBy == By.APP) &&
                t.nextCheckAt != null && t.nextCheckAt <= until && t.id !in idleWatches
        }.sortedByDescending { t -> lateness(t, until) + (likes[t.id] ?: 0.0) }

    private fun lateness(t: Topic, until: Long): Double = (until - (t.nextCheckAt ?: until)).toDouble() / DAY_MS / t.everyDays

    /** n queries of a plan, from position [from] on, wrapping round to the start. */
    fun turn(queries: List<PlanQuery>, from: Int, n: Int): List<PlanQuery> {
        if (queries.isEmpty()) return emptyList()
        return (0 until minOf(n, queries.size)).map { queries[Math.floorMod(from + it, queries.size)] }
    }

    /**
     * After a fetch: a success resets the source. A failure waits longer each time, up to 7 days.
     * No success for 7 days and 3 failures or more: BROKEN, asked once a week.
     */
    fun sourceAfter(s: Source, ok: Boolean, now: Long): Source {
        if (s.state == SourceState.STOPPED) return s
        if (ok) return s.copy(state = SourceState.ACTIVE, fails = 0, lastError = null, lastCheckedAt = now, lastOkAt = now,
            nextCheckAt = now + s.everyMinutes * MINUTE_MS)
        val fails = s.fails + 1
        val since = s.lastOkAt ?: s.createdAt
        val broken = fails >= 3 && now - since >= 7 * DAY_MS
        val waitMinutes = minOf((s.everyMinutes.toLong() shl minOf(fails, 5)), 7L * 24 * 60)
        return s.copy(state = if (broken) SourceState.BROKEN else SourceState.ACTIVE, fails = fails, lastCheckedAt = now,
            nextCheckAt = now + (if (broken) 7 * DAY_MS else waitMinutes * MINUTE_MS))
    }
}
