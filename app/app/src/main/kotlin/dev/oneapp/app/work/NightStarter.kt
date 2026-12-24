package dev.oneapp.app.work

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import dev.oneapp.app.AppGraph
import dev.oneapp.data.work.Conditions
import java.util.concurrent.atomic.AtomicBoolean

/** What the phone says before background work (R1.1). */
fun conditions(graph: AppGraph): Conditions {
    val battery = graph.context.getSystemService(BatteryManager::class.java)
    return Conditions(graph.connected(), battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), battery.isCharging)
}

/**
 * Starts the night's service when tonight's night is due: from its alarm, after the phone started, when the app is opened and from the
 * two-hourly worker, so a night that was missed is made up. Only one start at a time.
 */
class NightStarter(private val graph: AppGraph) {
    /** True while a start is under way or the service works; the service lets it go. */
    val busy = AtomicBoolean()

    /** True when the night is started or at work. */
    suspend fun startIfDue(): Boolean {
        val day = graph.night.due() ?: return false
        val now = conditions(graph)
        // Without searching a night only builds the digest, and only once; after that it waits for the net or the battery.
        if (!now.searches && graph.status.get("night:short")?.detail == day) return false
        if (!busy.compareAndSet(false, true)) return true
        try {
            graph.context.startForegroundService(Intent(graph.context, NightService::class.java))
        } catch (e: IllegalStateException) {
            return refused()
        } catch (e: SecurityException) {
            return refused()
        }
        return true
    }

    private suspend fun refused(): Boolean {
        busy.set(false)
        // The detail of "night" is the last day that was done, so it stays.
        graph.status.bad("night", graph.status.get("night")?.detail.orEmpty())
        return false
    }
}

/** The night's alarm, and a restart of the phone, start it. The next alarm is already set when this is called. */
fun nightAlarms(graph: AppGraph) {
    graph.alarmCalls.on(Moment.NIGHT) { graph.nightStarter.startIfDue() }
    graph.alarmCalls.afterRestart("night") { graph.nightStarter.startIfDue() }
}
