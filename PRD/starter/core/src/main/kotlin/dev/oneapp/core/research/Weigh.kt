package dev.oneapp.core.research

import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.pow

/** The one judge of what deserves attention. Everything runs from 0 to 1. */
object Weigh {
    /** From here on a finding is important: it goes on top whatever my habits are, and may come back. */
    const val IMPORTANT = 0.6

    /** surge = how many times busier the topic is than normal (1.0 = as usual). */
    fun importance(f: Finding, today: LocalDate, changesDecision: Boolean = false, helpsProject: Boolean = false, surge: Double = 1.0): Double {
        val days = f.deadline?.let { runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(it)) }.getOrNull() }
        val byDeadline = when { days == null || days < 0 -> 0.0; days <= 2 -> 0.55; days <= 7 -> 0.45; days <= 30 -> 0.20; else -> 0.05 }
        return (0.15 + byDeadline + (if (changesDecision) 0.45 else 0.0) + (if (helpsProject) 0.20 else 0.0) + 0.09 * minOf(f.confirms - 1, 4) +
            0.05 * (f.trust - 3) + (if (surge >= 3) 0.20 else if (surge >= 2) 0.10 else 0.0) + (if (f.kind == FindingKind.SHIFT) 0.10 else 0.0)).coerceIn(0.0, 1.0)
    }

    /** likes: the weights (-1 to 1) of its topic, source and kind; missing ones count as 0. Gives 0.5 when nothing is known yet. */
    fun engagement(likes: List<Double>): Double = if (likes.isEmpty()) 0.5 else ((likes.sum() / 3).coerceIn(-1.0, 1.0) + 1) / 2

    fun freshness(at: Long, now: Long): Double = 0.5.pow(maxOf(0L, now - at).toDouble() / (48 * HOUR_MS))

    /** The normal order: a blend, so nobody has to choose. Important things come first whatever I usually read. */
    fun blend(relevance: Double, importance: Double, engagement: Double, freshness: Double): Double =
        0.35 * relevance + 0.35 * importance + 0.20 * engagement + 0.10 * freshness + (if (importance >= IMPORTANT) 1.0 else 0.0)
}
