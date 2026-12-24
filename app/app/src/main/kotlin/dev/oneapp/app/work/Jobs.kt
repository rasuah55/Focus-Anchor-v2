package dev.oneapp.app.work

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll

/** The work in the background that saves what it fetched or worked out. A restore stops it first, so no old row lands in the new data. */
class Jobs {
    private val running = HashSet<Job>()
    private var held = false

    /** Runs [block] so a restore can stop it. Null when it was stopped, or not started because a copy is being brought back. */
    suspend fun <T> job(block: suspend () -> T): T? = coroutineScope {
        val mine = async(start = CoroutineStart.LAZY) { block() }
        synchronized(running) { if (held) mine.cancel() else running.add(mine) }
        try {
            mine.await()
        } catch (e: CancellationException) {
            ensureActive()     // the caller itself was cancelled: that goes on up
            null
        } finally {
            synchronized(running) { running.remove(mine) }
        }
    }

    /** Stops every job, waits until each has really ended, and lets none start while [block] runs. */
    suspend fun <T> alone(block: suspend () -> T): T {
        val stopped = synchronized(running) {
            held = true
            running.toList()
        }
        try {
            stopped.forEach { it.cancel() }
            stopped.joinAll()
            return block()
        } finally {
            synchronized(running) { held = false }
        }
    }
}
