package dev.oneapp.core.net

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.dayOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where a host's rest is kept, so that it survives a restart. Kept in `status` as "rest:<host>". */
interface RestBook {
    suspend fun until(host: String): Long?
    suspend fun rest(host: String, until: Long)
}

/**
 * Spaces out requests per lane and keeps blocked hosts resting. A lane is a host, or a part of one that has its own gap (GitHub's search).
 * `sleep` is passed in, so tests can move the clock instead of waiting.
 */
class Pacer(private val rest: RestBook, private val clock: AppClock, private val sleep: suspend (Long) -> Unit) {
    private val lock = Mutex()
    private val lastAt = mutableMapOf<String, Long>()

    /** Waits for the gap of this lane. Throws Blocked while the host is resting. */
    suspend fun wait(host: String, lane: String = host) = lock.withLock {
        rest.until(host)?.let { until ->
            if (clock.now() < until) throw Blocked(host, "resting until ${clock.dayOf(until)}")
        }
        val last = lastAt[lane]
        if (last != null) {
            val left = gapMs(lane) - (clock.now() - last)
            if (left > 0) sleep(left)
        }
        lastAt[lane] = clock.now()
    }

    /** Waits as the server asked. Used for Retry-After up to 60 seconds. */
    suspend fun pause(ms: Long) = sleep(ms)

    /** The host rests for 24 hours, or longer when the server's Retry-After says longer. Always throws. */
    suspend fun rest(host: String, why: String, retryAfterMs: Long?): Nothing {
        val until = clock.now() + maxOf(DAY_MS, retryAfterMs ?: 0L)
        rest.rest(host, until)
        throw Blocked(host, why)
    }

    companion object {
        fun gapMs(lane: String): Long = when {
            lane == "export.arxiv.org" -> 3_000L
            lane == GITHUB_SEARCH -> 7_000L
            else -> 1_000L
        }

        /** The lane of a request: GitHub's search has its own, slower gap. */
        const val GITHUB_SEARCH = "api.github.com/search"
    }
}
