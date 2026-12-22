package dev.oneapp.wake

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.time.LocalDateTime

/** Runs for three minutes after the wake-up and writes down each minute, so a cut-off run still leaves a line. */
class NightService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { advance() }
    private var wakeLock: PowerManager.WakeLock? = null
    private var line: NightLine? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val planned = WakeAlarms.planned(intent?.getLongExtra(WakeAlarms.EXTRA_PLANNED, 0L) ?: 0L)
        val trial = intent?.getBooleanExtra(WakeAlarms.EXTRA_TRIAL, false) ?: false
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, TITLE, NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        startForeground(
            NOTIFICATION, Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(TITLE)
                .setOngoing(true)
                .build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        wakeLock?.release()
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wake:night")
            .apply { acquire((WakeRules.RUN_MINUTES + 1) * 60_000L) }

        val woke = LocalDateTime.now()
        val first = NightLine(
            night = planned.toLocalDate(),
            woke = woke.toLocalTime().withSecond(0).withNano(0),
            minutesLate = WakeRules.lateMinutes(planned, woke),
            connected = connected(),
            battery = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),
            ranMinutes = 0,
            ranToEnd = false,
            trial = trial,
        )
        handler.removeCallbacks(tick)
        line = first
        save(first)
        handler.postDelayed(tick, MINUTE_MS)
        return START_NOT_STICKY
    }

    private fun advance() {
        val current = line?.let { it.copy(connected = it.connected || connected()) } ?: return   // the connection may take a moment after waking
        val minute = current.ranMinutes + 1
        if (minute < WakeRules.RUN_MINUTES) {
            line = current.copy(ranMinutes = minute).also { save(it) }
            handler.postDelayed(tick, MINUTE_MS)
        } else {
            line = current.copy(ranMinutes = WakeRules.RUN_MINUTES, ranToEnd = true).also { save(it) }
            stopSelf()
        }
    }

    private fun save(l: NightLine) = WakeStore(this).update { it.put(l) }

    private fun connected(): Boolean {
        val manager = getSystemService(ConnectivityManager::class.java)
        val caps: NetworkCapabilities? = manager.getNetworkCapabilities(manager.activeNetwork)
        return caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        wakeLock?.release()
        wakeLock = null
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "night"
        const val TITLE = "Checking that your phone wakes"
        const val NOTIFICATION = 4950
        const val MINUTE_MS = 60_000L
    }
}
