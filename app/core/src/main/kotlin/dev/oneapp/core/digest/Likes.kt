package dev.oneapp.core.digest

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Signal
import dev.oneapp.core.model.SignalKind
import kotlin.math.abs
import kotlin.math.pow

/** What I like, from my taps: a weight from -1 to 1 per topic, source or kind (05-rules, 9; L1.1, L2.1). */
object Likes {
    private const val FADE_DAYS = 45.0
    private const val SOFTENING = 8.0
    private const val MOVE_LIMIT = 0.1

    /** Points a tap is worth. REPORTED counts for nothing. */
    private fun points(kind: SignalKind): Double = when (kind) {
        SignalKind.MORE -> 6.0
        SignalKind.LESS -> -6.0
        SignalKind.LINKED, SignalKind.SAVED, SignalKind.MADE_TASK, SignalKind.ADDED_LINE -> 3.0
        SignalKind.OPENED -> 1.0
        SignalKind.DISMISSED -> -2.0
        SignalKind.LEFT_CLOSED -> -0.4
        SignalKind.REPORTED -> 0.0
    }

    /** The weight of one topic's, source's or kind's taps, with each point fading by half every 45 days. */
    fun of(signals: List<Signal>, now: Long): Double {
        val sum = signals.sumOf { s ->
            val ageDays = maxOf(0L, now - s.at).toDouble() / DAY_MS
            points(s.kind) * 0.5.pow(ageDays / FADE_DAYS)
        }
        return sum / (abs(sum) + SOFTENING)
    }

    /** Moves an old weight toward the target by at most 0.1 a night. A change I asked for (MORE or LESS) goes at once. */
    fun nightly(old: Double, target: Double, asked: Boolean): Double {
        if (asked) return target
        return old + (target - old).coerceIn(-MOVE_LIMIT, MOVE_LIMIT)
    }

    /** The words for a weight, as shown to me. */
    fun words(weight: Double): String = when {
        weight >= 0.5 -> "You care a lot about this"
        weight >= 0.15 -> "You like this"
        weight >= -0.15 -> "Nothing special yet"
        else -> "You usually skip this"
    }
}
