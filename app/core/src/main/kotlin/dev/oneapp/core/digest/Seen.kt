package dev.oneapp.core.digest

import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingState

/** What I saw and skipped, as opposed to what I had no time for (L1.2). */
object Seen {
    private const val MIN_SECONDS = 20
    private const val MIN_OPENED = 3

    /**
     * The unopened findings that I saw (their card was on screen, or their topic was unfolded) in a digest I looked at for at least 20 seconds,
     * in which at least 3 findings were opened. Those are "not interested"; the rest was "no time".
     */
    fun leftClosed(entries: List<Finding>, seen: Set<String>, unfolded: Set<String>, seconds: Int, builtAt: Long): List<String> {
        if (seconds < MIN_SECONDS) return emptyList()
        if (entries.count { it.openedAt != null && it.openedAt >= builtAt } < MIN_OPENED) return emptyList()
        return entries.filter { f ->
            f.openedAt == null && f.state == FindingState.NEW && (f.id in seen || f.topicId?.let { it in unfolded } == true)
        }.map { it.id }
    }
}
