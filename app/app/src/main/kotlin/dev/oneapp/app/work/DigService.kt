package dev.oneapp.app.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import dev.oneapp.app.OneApp
import dev.oneapp.app.R
import dev.oneapp.core.model.Kind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The digs I asked for, one after the other, also when I leave. A dig Android kills is handed to the service again. */
class DigService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var last: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // First of all: a service started this way has to show itself at once.
        startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        val app = application as OneApp
        val kind = intent?.getStringExtra(KIND)
        val id = intent?.getStringExtra(ID)
        if (app.updateFailed || kind == null || id == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val graph = app.graph
        graph.digging.update { it + id }
        val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "oneapp:dig")
        awake.acquire(AWAKE_MS)
        val before = last
        // In the order they came: stopping by the newest start's number then never cuts off an earlier dig.
        last = scope.launch {
            try {
                before?.join()
                graph.jobs.job { digNow(graph, Kind.valueOf(kind), id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Dig", "failed: ${e.javaClass.simpleName}")
            } finally {
                graph.digging.update { it - id }
                if (awake.isHeld) awake.release()
            }
            stopSelf(startId)
        }
        return START_REDELIVER_INTENT
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(NightService.CHANNEL, NightService.CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, NightService.CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(TITLE).setOngoing(true).build()
    }

    companion object {
        const val TITLE = "Digging"
        private const val KIND = "kind"
        private const val ID = "id"
        /** A dig may wait for the night's work before its own 10 minutes. */
        private const val AWAKE_MS = 60 * 60_000L
        private const val NOTIFICATION = 7_001

        fun intent(context: Context, kind: Kind, id: String): Intent =
            Intent(context, DigService::class.java).putExtra(KIND, kind.name).putExtra(ID, id)
    }
}
