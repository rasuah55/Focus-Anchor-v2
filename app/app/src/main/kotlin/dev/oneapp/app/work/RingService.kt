package dev.oneapp.app.work

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import dev.oneapp.app.OneApp
import dev.oneapp.core.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A countdown or reminder ringing: alarm sound and vibration until I stop it, 5 minutes at most. Then it goes quiet and the notification
 * stays. It watches the timers, so Stop from the notification, the ringing screen or a screen of the app all end it the same way.
 */
class RingService : Service() {
    private val ringing = LinkedHashMap<String, Notification>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sound: Ringtone? = null
    private var awake: PowerManager.WakeLock? = null
    private var quiet: Job? = null
    private var watching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(ID)
        val note = intent?.getParcelableExtra(NOTE, Notification::class.java)
        if (id == null || note == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        // First of all: a service started for this has only seconds to show its notification.
        foreground(id, note)
        val app = application as OneApp
        if (app.updateFailed) {
            end(STOP_FOREGROUND_REMOVE)
            return START_NOT_STICKY
        }
        ringing[id] = note
        noise()
        quiet?.cancel()
        quiet = scope.launch {
            delay(RING_MS)
            end(STOP_FOREGROUND_DETACH)
        }
        watch(app)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        hushed()
        scope.cancel()
    }

    private fun watch(app: OneApp) {
        if (watching) return
        watching = true
        scope.launch {
            app.graph.store.changed.collect { tables ->
                if (Tables.timer.name !in tables) return@collect
                for (id in ringing.keys.toList()) {
                    val timer = app.graph.store.get(Tables.timer, id)
                    if (timer == null || timer.state == TimerState.DONE) stopped(id)
                }
            }
        }
    }

    private fun stopped(id: String) {
        if (ringing.remove(id) == null) return
        val other = ringing.entries.lastOrNull()
        if (other == null) {
            end(STOP_FOREGROUND_REMOVE)
        } else {
            // The service needs a notification of one that still rings before this one can go.
            foreground(other.key, other.value)
        }
        getSystemService(android.app.NotificationManager::class.java).cancel(noteId(id))
    }

    private fun foreground(id: String, note: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(noteId(id), note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(noteId(id), note)
        }
    }

    private fun noise() {
        // Held anew for each one that starts, or the 5 minutes of a second would run past it.
        val lock = awake ?: getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "one:ring")
            .apply { setReferenceCounted(false) }
        awake = lock
        lock.acquire(RING_MS)
        if (sound != null) return
        val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        sound = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.apply {
            audioAttributes = alarm
            isLooping = true
            play()
        }
        getSystemService(VibratorManager::class.java).defaultVibrator
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
    }

    private fun hushed() {
        sound?.stop()
        sound = null
        getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        awake?.takeIf { it.isHeld }?.release()
        awake = null
    }

    /** [how] = whether the notification stays. */
    private fun end(how: Int) {
        ringing.clear()
        quiet?.cancel()
        hushed()
        stopForeground(how)
        stopSelf()
    }

    companion object {
        private const val ID = "id"
        private const val NOTE = "note"
        private const val RING_MS = 5 * 60_000L

        /** The id of a ringing timer's notification: one each. */
        fun noteId(timerId: String): Int = timerId.hashCode()

        /** The notification is up already, so a phone that won't start the service still says it. */
        fun start(context: Context, timerId: String, note: Notification) {
            try {
                context.startForegroundService(Intent(context, RingService::class.java).putExtra(ID, timerId).putExtra(NOTE, note))
            } catch (e: IllegalStateException) {
                Log.w("Ring", "Could not start: ${e.javaClass.simpleName}")
            }
        }
    }
}
