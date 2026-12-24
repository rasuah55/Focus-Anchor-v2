package dev.oneapp.app.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import dev.oneapp.app.OneApp
import dev.oneapp.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The night's work, with the screen off and the app closed. One at a time; Android starts it again if it is killed. */
class NightService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // First of all: a service started this way has to show itself at once.
        startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        val app = application as OneApp
        if (app.updateFailed) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (work?.isActive == true) return START_STICKY
        val graph = app.graph
        graph.nightStarter.busy.set(true)
        val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "oneapp:night")
        awake.acquire(AWAKE_MS)
        work = scope.launch {
            try {
                graph.searchDesk.newRun()
                graph.jobs.job { graph.night.run(conditions(graph)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Night", "failed: ${e.javaClass.simpleName}")
            } finally {
                if (awake.isHeld) awake.release()
                graph.nightStarter.busy.set(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(TITLE).setOngoing(true).build()
    }

    companion object {
        const val CHANNEL = "background"
        const val CHANNEL_NAME = "Work in the background"
        const val TITLE = "Getting today's digest ready"
        const val AWAKE_MS = 150 * 60_000L
        private const val ID = 7_000
    }
}
