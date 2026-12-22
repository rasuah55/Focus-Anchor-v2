package dev.oneapp.core.digest

import java.time.LocalDateTime
import java.time.LocalTime

/** Quiet hours: when they end, for a notice that must wait. Hours may cross midnight; equal times mean no quiet hours. */
object Quiet {
    /** The moment quiet hours end if `now` is inside them, else null. */
    fun until(now: LocalDateTime, from: LocalTime, until: LocalTime): LocalDateTime? {
        if (from == until || !inside(now.toLocalTime(), from, until)) return null
        val end = now.toLocalDate().atTime(until)
        return if (end.isAfter(now)) end else end.plusDays(1)
    }

    private fun inside(t: LocalTime, from: LocalTime, until: LocalTime): Boolean =
        if (from < until) t >= from && t < until else t >= from || t < until
}
