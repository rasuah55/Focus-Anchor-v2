package dev.oneapp.app.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * What runs when a moment's alarm goes off, and after the phone started again. OneApp registers it at start, so it is there before any
 * receiver is called. Registering again replaces, so starting twice never runs a thing twice.
 */
class AlarmCalls {
    private val moments = ConcurrentHashMap<Moment, suspend (ids: List<String>) -> Unit>()
    private val restarts = ConcurrentHashMap<String, suspend () -> Unit>()

    private val every = ConcurrentHashMap<String, suspend () -> Unit>()

    fun on(moment: Moment, run: suspend (ids: List<String>) -> Unit) {
        moments[moment] = run
    }

    /** Runs with every alarm, whichever moment it is. */
    fun onEvery(name: String, run: suspend () -> Unit) {
        every[name] = run
    }

    fun afterRestart(name: String, run: suspend () -> Unit) {
        restarts[name] = run
    }

    suspend fun ring(moment: Moment, ids: List<String>) {
        every.forEach { (name, run) -> safely(name) { run() } }
        moments[moment]?.let { run -> safely(moment.name) { run(ids) } }
    }

    suspend fun restarted() = restarts.forEach { (name, run) -> safely(name) { run() } }
}

/** An alarm went off. The next one is set first; only for a timer it is set after, or the one that just rang would be planned again. */
suspend fun woken(graph: AppGraph, moment: Moment, ids: List<String>) {
    if (moment != Moment.RING) safely("plan") { graph.alarmPlanner.plan() }
    graph.alarmCalls.ring(moment, ids)
    if (moment == Moment.RING) safely("plan") { graph.alarmPlanner.plan() }
}

/** The phone started, the app was updated, or the time or zone changed: all alarms are set anew. A new start also catches up. */
suspend fun replanned(graph: AppGraph, restarted: Boolean) {
    safely("plan") { graph.alarmPlanner.plan() }
    if (restarted) graph.alarmCalls.restarted()
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val moment = Moment.entries.firstOrNull { AlarmPlanner.ACTION + it.name == intent.action } ?: return
        val app = context.applicationContext as OneApp
        if (app.updateFailed) return
        val ids = intent.getStringArrayExtra(AlarmPlanner.IDS).orEmpty().toList()
        later { woken(app.graph, moment, ids) }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val restarted = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> true
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> false
            else -> return
        }
        val app = context.applicationContext as OneApp
        if (app.updateFailed) return
        later { replanned(app.graph, restarted) }
    }
}

/** The planning of the app's start (AlarmPlanner.planSoon). */
class PlanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as OneApp
        if (!app.updateFailed) safely("plan") { app.graph.alarmPlanner.plan() }
        return Result.success()
    }
}

/** Keeps the process awake until the work is done. */
private fun BroadcastReceiver.later(work: suspend () -> Unit) {
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            work()
        } finally {
            pending?.finish()
        }
    }
}

private suspend fun safely(what: String, work: suspend () -> Unit) {
    try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Alarms", "$what failed: ${e.javaClass.simpleName}")
    }
}
