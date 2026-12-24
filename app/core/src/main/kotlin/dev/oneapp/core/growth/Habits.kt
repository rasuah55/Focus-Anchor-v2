package dev.oneapp.core.growth

import java.time.LocalDate
import kotlin.math.floor

/** What a habit shows today. done = ticked days in the window; need = how many the window asks for; strength = 0 to 100. */
data class HabitNow(val done: Int, val need: Int, val dueToday: Boolean, val onBreakUntil: LocalDate?, val strength: Int)

/** Counts days, never streaks: one missed day lowers the count by one and nothing more. */
object Habits {
    fun of(times: Int, windowDays: Int, done: Set<LocalDate>, breaks: List<ClosedRange<LocalDate>>, createdOn: LocalDate, today: LocalDate): HabitNow {
        fun paused(day: LocalDate) = breaks.any { day in it }
        val window = (0 until windowDays).map { today.minusDays(it.toLong()) }
        val ticked = window.count { it in done }
        val active = window.count { !(paused(it) && it !in done) }
        val need = if (active == 0) 0 else maxOf(1, roundHalfUp(times.toDouble() * active / windowDays))
        val tickedBefore = window.count { it != today && it in done }
        val dueToday = !paused(today) && today !in done && need > 0 && tickedBefore < need
        val onBreakUntil = breaks.filter { today in it }.maxOfOrNull { it.endInclusive }
        return HabitNow(ticked, need, dueToday, onBreakUntil, roundHalfUp(strength(times, windowDays, done, ::paused, createdOn, today) * 100))
    }

    /** A weighted average that forgets the past: each day moves it 15% toward ticked or not, over the last 35 days at most. */
    private fun strength(times: Int, windowDays: Int, done: Set<LocalDate>, paused: (LocalDate) -> Boolean, createdOn: LocalDate, today: LocalDate): Double {
        val rate = times.toDouble() / windowDays
        var s = rate * 0.5
        var day = maxOf(today.minusDays(34), createdOn)
        while (!day.isAfter(today)) {
            val isTicked = day in done
            if (isTicked || !paused(day)) s = 0.15 * (if (isTicked) 1.0 else 0.0) + 0.85 * s
            day = day.plusDays(1)
        }
        return minOf(1.0, s / rate)
    }

    private fun roundHalfUp(x: Double): Int = floor(x + 0.5).toInt()
}
