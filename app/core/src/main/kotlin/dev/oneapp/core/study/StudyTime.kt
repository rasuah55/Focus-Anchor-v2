package dev.oneapp.core.study

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** The usual time of study, from the answers of the last 28 days: questions show from then on. */
object StudyTime {
    private const val WINDOW_DAYS = 28
    private const val MIN_ANSWERS = 5

    /** Clock buckets in tie-break order: morning 05 to 11, afternoon 12 to 16, evening 17 to 21, night else. */
    private val BUCKETS = listOf(
        LocalTime.of(8, 0) to 5..11,
        LocalTime.of(14, 0) to 12..16,
        LocalTime.of(18, 0) to 17..21,
        LocalTime.of(21, 0) to IntRange.EMPTY,
    )

    /**
     * mine = this subject's answers, all = every subject's answers. Under 5 of its own, all subjects count;
     * still under 5, the questions show all day (midnight).
     */
    fun from(mine: List<LocalDateTime>, all: List<LocalDateTime>, today: LocalDate): LocalTime {
        val own = recent(mine, today)
        val pool = if (own.size >= MIN_ANSWERS) own else recent(all, today)
        if (pool.size < MIN_ANSWERS) return LocalTime.MIDNIGHT
        val counts = IntArray(BUCKETS.size)
        for (at in pool) counts[bucketOf(at.hour)]++
        var best = 0
        for (i in counts.indices) if (counts[i] > counts[best]) best = i
        return BUCKETS[best].first
    }

    private fun bucketOf(hour: Int): Int = BUCKETS.indexOfFirst { hour in it.second }.let { if (it < 0) BUCKETS.lastIndex else it }

    private fun recent(answers: List<LocalDateTime>, today: LocalDate): List<LocalDateTime> =
        answers.filter { ChronoUnit.DAYS.between(it.toLocalDate(), today) in 0 until WINDOW_DAYS }
}
