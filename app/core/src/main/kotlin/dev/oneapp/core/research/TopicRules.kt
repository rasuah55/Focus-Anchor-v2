package dev.oneapp.core.research

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.SystemClock
import dev.oneapp.core.at
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What a topic's looks show, with the days I was away already taken out (I6.2). */
data class PauseFacts(val emptyLooks: Int, val quietDays: Int, val idleDays: Int, val digestsOpened: Int, val shown: Int)

/** When a topic is paused, due, ended, and how far I opened what it showed (05-rules.md, 7). */
object TopicRules {
    /** The words of a pause for want of news. Such a topic is still looked at, once a month. */
    const val NO_NEWS = "Paused: nothing new for six weeks"

    private const val YOUNG_DAYS = 60
    private const val NO_NEWS_LOOKS = 6
    private const val NO_NEWS_DAYS = 45
    private const val IDLE_DAYS = 60
    private const val DIGESTS_OPENED = 20
    private const val SHOWN_FOR_IDLE = 10
    private const val ENDED_AFTER_QUIET_DAYS = 21
    private const val LEAST_SHOWN = 5

    /**
     * The words a pause shows, or null when the topic stays on. Only an INTEREST topic 60 days old or more is ever paused.
     * The no-news pause means the caller sets nextCheckAt to now + 30 days; the other waits for me.
     */
    fun pause(t: Topic, f: PauseFacts, now: Long): String? {
        if (t.kind != TopicKind.INTEREST || t.state != TopicState.ACTIVE) return null
        if (now - t.createdAt < YOUNG_DAYS * DAY_MS) return null
        if (f.emptyLooks >= NO_NEWS_LOOKS && f.quietDays >= NO_NEWS_DAYS) return NO_NEWS
        if (f.idleDays >= IDLE_DAYS && f.digestsOpened >= DIGESTS_OPENED && f.shown >= SHOWN_FOR_IDLE) {
            return "Paused: you haven't opened anything on this in two months"
        }
        return null
    }

    /** The evening before a known decision day and the morning after it: the soonest of those still ahead, or next when it is sooner. */
    fun due(next: Long, knownDates: List<String>, now: AppClock): Long {
        val nowAt = now.now()
        val soonest = knownDates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .flatMap { day -> listOf(now.at(day.minusDays(1), LocalTime.of(18, 0)), now.at(day.plusDays(1), LocalTime.of(7, 0))) }
            .filter { it > nowAt }.minOrNull() ?: return next
        return minOf(next, soonest)
    }

    /** "Next decision: 27 January", with the day after when both are known. Null for a topic with no dates. */
    fun nextDecision(knownDates: List<String>, today: LocalDate): String? {
        if (knownDates.isEmpty()) return null
        val ahead = knownDates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.filter { !it.isBefore(today) }.sorted()
        val first = ahead.firstOrNull() ?: return "The next dates aren't known yet."
        val second = ahead.getOrNull(1)?.takeIf { it == first.plusDays(1) }
        val words = when {
            second == null -> dayWords(first, today)
            second.month == first.month -> "${first.dayOfMonth} and ${dayWords(second, today)}"
            else -> "${dayWords(first, today)} and ${dayWords(second, today)}"
        }
        return "Next decision: $words"
    }

    /** "27 January", with the year only when the day alone would be read as another one. */
    fun dayWords(day: LocalDate, today: LocalDate): String =
        "${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}" + if (day.isBefore(today.plusYears(1))) "" else " ${day.year}"

    /**
     * Ended the day after its untilDate; with an untilEvent, when no finding came for 21 days. A topic with neither never ends by itself,
     * and an OPPORTUNITY is never ended by the app.
     */
    fun ends(t: Topic, today: LocalDate, clock: AppClock = SystemClock): Boolean {
        if (t.kind == TopicKind.OPPORTUNITY || (t.state != TopicState.ACTIVE && t.state != TopicState.PAUSED)) return false
        val until = t.plan.untilDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (until != null && today.isAfter(until)) return true
        if (t.plan.untilEvent == null) return false
        val lastFound = clock.dayOf(t.lastFoundAt ?: t.createdAt)
        return ChronoUnit.DAYS.between(lastFound, today) >= ENDED_AFTER_QUIET_DAYS
    }

    /** The share of shown findings I opened. Null with fewer than 5 shown, or while I am away. */
    fun openedShare(shown: Int, opened: Int, away: Boolean): Double? =
        if (away || shown < LEAST_SHOWN) null else opened.toDouble() / shown
}
