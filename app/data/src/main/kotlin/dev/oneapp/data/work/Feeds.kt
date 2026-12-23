package dev.oneapp.data.work

import dev.oneapp.core.AppClock
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.RunBook

/**
 * The work done every two hours, under 8 minutes (R1.1). What doesn't fit is where the next time starts. The night that was missed is
 * started by the phone's side, which has the time for it.
 */
class Feeds(private val runs: RunBook, private val clock: AppClock, private val night: Night, private val steps: List<FeedsStep>) {
    suspend fun run(c: Conditions) {
        night.noteNet(c)
        // A night at work reads the same things; waiting for it would use up this worker's time.
        if (!c.searches || !night.lock.tryLock()) return
        try {
            work()
        } finally {
            night.lock.unlock()
        }
    }

    private suspend fun work() {
        val named = steps.groupBy { it.name }
        val present = ORDER.filter { it in named }
        val from = present.indexOf(night.status.get(NEXT)?.detail).coerceAtLeast(0)
        val ends = clock.now() + LIMIT_MS
        val day = clock.today().toString()
        var left = ""
        runs.run(RunKind.FEEDS) {
            for (name in present.drop(from) + present.take(from)) {
                if (clock.now() >= ends) {
                    left = name
                    break
                }
                step(name, minutesTo(ends, clock)) { runAll(named.getValue(name).map { it.run }, StepContext(day, ends, true, clock)) }
            }
        }
        night.status.ok(NEXT, left)
        night.status.ok("feeds")
    }

    private companion object {
        const val NEXT = "feeds:next"
        const val LIMIT_MS = 8 * MINUTE_MS
        val ORDER = listOf("picked", "mail", "due", "bignews", "desktop", "repos")
    }
}
