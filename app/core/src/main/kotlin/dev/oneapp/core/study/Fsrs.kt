package dev.oneapp.core.study

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What FSRS keeps of one card: stability S (days) and difficulty D (1 to 10). */
data class Memory(val s: Double, val d: Double)

/**
 * FSRS-6 with its default weights, as the open-spaced-repetition project publishes them.
 * Ratings: 1 forgot, 2 hard, 3 good, 4 easy. days = whole calendar days since the last answer.
 */
object Fsrs {
    private val w = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
        1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
    )
    private val decay = -w[20]
    private val factor = 0.9.pow(1 / decay) - 1

    /** Chance of remembering after `days`, given stability `s`. */
    fun retrievability(days: Int, s: Double): Double = (1 + factor * days / s).pow(decay)

    /** Days to wait until the chance of remembering falls to `r`, from 1 to 36500. */
    fun interval(s: Double, r: Double): Int = (s / factor * (r.pow(1 / decay) - 1)).roundToInt().coerceIn(1, 36500)

    /** The memory of a card after one answer. `prev` = null for a card's first answer. */
    fun next(prev: Memory?, rating: Int, days: Int): Memory {
        require(rating in 1..4) { "rating must be 1 to 4" }
        val t = days.coerceAtLeast(0)   // the phone's day can fall behind the last answer's (clock set back, travel)
        if (prev == null) return Memory(max(w[rating - 1], MIN_S), clampD(initialD(rating)))
        val s = prev.s
        val d = prev.d
        val newS = when {
            t == 0 -> sameDay(s, rating)
            rating >= 2 -> recalled(s, d, retrievability(t, s), rating)
            else -> forgotten(s, d, retrievability(t, s))
        }
        val newD = w[7] * initialD(4) + (1 - w[7]) * (d - w[6] * (rating - 3) * (10 - d) / 9)
        return Memory(max(newS, MIN_S), clampD(newD))
    }

    private const val MIN_S = 0.001

    private fun initialD(rating: Int): Double = w[4] - exp(w[5] * (rating - 1)) + 1

    private fun clampD(d: Double): Double = d.coerceIn(1.0, 10.0)

    /** An answer on the same day as the last one: stability only grows, except after a miss. */
    private fun sameDay(s: Double, rating: Int): Double {
        var m = exp(w[17] * (rating - 3 + w[18])) * s.pow(-w[19])
        if (rating >= 2) m = max(m, 1.0)
        return s * m
    }

    private fun recalled(s: Double, d: Double, r: Double, rating: Int): Double {
        val hard = if (rating == 2) w[15] else 1.0
        val easy = if (rating == 4) w[16] else 1.0
        return s * (1 + exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp(w[10] * (1 - r)) - 1) * hard * easy)
    }

    private fun forgotten(s: Double, d: Double, r: Double): Double =
        min(w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp(w[14] * (1 - r)), s / exp(w[17] * w[18]))
}
