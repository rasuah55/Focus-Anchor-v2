package dev.oneapp.core.digest

import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Form
import dev.oneapp.core.research.Weigh
import dev.oneapp.core.settings.Settings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** A finding that comes back in full, with the line that says why, and the "New:" line when there is a new source. */
data class Return(val id: String, val line: String, val news: String?)

/** Something a finding touches (a decision or a project), with its title and when it happened. */
data class Touch(val title: String, val at: Long)

/** A source that confirms a finding, published at [at], with its title. */
data class Published(val title: String, val at: Long)

/** What the reasons to come back are made of: per finding its decision, its project and its sources; per topic its title and how busy it is (last 24 hours ÷ daily mean of 14 days before). */
data class FindingFacts(
    val decision: Touch? = null, val project: Touch? = null, val sources: List<Published> = emptyList(),
    val skipped: Boolean = true,        // false = the digest it was last in was never opened, so I skipped nothing
)
data class TopicFacts(val title: String, val surge: Double)

/** zone = the phone's zone, for the days. The three numbers default to the settings' own defaults. */
data class ReturnFacts(
    val zone: ZoneId,
    val perFinding: Map<String, FindingFacts> = emptyMap(),
    val perTopic: Map<String, TopicFacts> = emptyMap(),
    val lookbackDays: Int = Settings.skippedLookbackDays.default,
    val deadlineSoonDays: Int = Settings.deadlineSoonDays.default,
    val returnsMax: Int = Settings.returnsMax.default,
)

private const val SHOWN_DAYS = 3L          // 05-rules, 11: last shown 3 days ago or more
private const val DEADLINE_DAYS = 1L       // ... 1 day when the deadline is within 2 days
private const val CLOSE_TO_DEADLINE = 2L
private const val MANY_SOURCES = 3         // confirmed by 3 or more independent sources
private const val NEW_SOURCES = 2          // two of them published since it was last shown
private const val BUSY_SURGE = 3.0         // a topic three times as busy as usual

/** The skipped findings that come back today, most important first (05-rules, 11). Each one gets the first reason that holds. */
fun returns(skipped: List<Finding>, facts: ReturnFacts, today: LocalDate): List<Return> =
    skipped.filter { isDue(it, facts, today) }
        .sortedByDescending { it.importance }
        .mapNotNull { f -> reason(f, facts, today)?.let { Return(f.id, it.first, it.second) } }

/** Not read, not dismissed or reported, found and shown recently enough, and not past its deadline. */
private fun isDue(f: Finding, facts: ReturnFacts, today: LocalDate): Boolean {
    if (f.state != FindingState.NEW || f.reportedAt != null || f.deletedAt != null) return false
    if (f.form != Form.ONE_LINE && f.form != Form.RESTED) return false
    if (f.cameBack >= facts.returnsMax) return false
    val shown = f.lastShownAt?.let { day(it, facts.zone) } ?: return false
    if (day(f.foundAt, facts.zone).isBefore(today.minusDays(facts.lookbackDays.toLong()))) return false
    val toDeadline = deadlineDays(f, today)
    if (toDeadline != null && toDeadline < 0) return false
    val wait = if (toDeadline != null && toDeadline <= CLOSE_TO_DEADLINE) DEADLINE_DAYS else SHOWN_DAYS
    return shown.until(today, ChronoUnit.DAYS) >= wait
}

/** The line on top and the "New:" line, or null when no reason holds. */
private fun reason(f: Finding, facts: ReturnFacts, today: LocalDate): Pair<String, String?>? {
    val shownAt = f.lastShownAt ?: return null
    val shownIso = day(shownAt, facts.zone).toString()
    val mine = facts.perFinding[f.id] ?: FindingFacts()
    val toDeadline = deadlineDays(f, today)
    val deadline = f.deadline
    if (toDeadline != null && toDeadline <= facts.deadlineSoonDays && deadline != null) {
        val skipped = if (mine.skipped) " You skipped it ${Shorten.dayWords(shownIso, today)}." else ""
        return "Back because it closes ${Shorten.dayWords(deadline, today)}.$skipped" to null
    }
    mine.decision?.takeIf { it.at >= shownAt }?.let { return "Back because it touches a decision in ${it.title}." to null }
    mine.project?.takeIf { it.at >= shownAt }?.let { return "Back because it could help ${it.title}." to null }
    val since = mine.sources.filter { it.at >= shownAt }
    if (f.confirms >= MANY_SOURCES && since.size >= NEW_SOURCES) {
        return "Back because ${word(since.size)} more sources report it now." to "New: " + since.maxBy { it.at }.title
    }
    val topic = f.topicId?.let { facts.perTopic[it] }
    if (topic != null && topic.surge >= BUSY_SURGE && f.importance >= Weigh.IMPORTANT) {
        return "Back because a lot is happening on ${topic.title}." to null
    }
    return null
}

/** Days from today to the deadline; null when there is none or it is not a date. */
private fun deadlineDays(f: Finding, today: LocalDate): Long? =
    f.deadline?.let { runCatching { today.until(LocalDate.parse(it), ChronoUnit.DAYS) }.getOrNull() }

private fun day(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

internal val WORDS = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

internal fun word(n: Int): String = WORDS.getOrNull(n) ?: n.toString()
