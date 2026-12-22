package dev.oneapp.wake

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDateTime
import java.time.ZoneId

/** Sets the one exact alarm. Used by the screen, the alarm itself, and the boot, update and clock receivers. */
object WakeAlarms {
    const val EXTRA_PLANNED = "planned"
    const val EXTRA_TRIAL = "trial"
    private const val REQUEST_NIGHT = 1
    private const val REQUEST_TRIAL = 2

    fun scheduleNext(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        set(context, REQUEST_NIGHT, WakeRules.nextAlarm(now), trial = false)
        WakeStore(context).update { WakeRules.begin(it, now) }
    }

    fun trial(context: Context, now: LocalDateTime = LocalDateTime.now()): LocalDateTime =
        WakeRules.trialAt(now).also { set(context, REQUEST_TRIAL, it, trial = true) }

    fun planned(millis: Long): LocalDateTime = WakeRules.localOf(millis, ZoneId.systemDefault())

    private fun set(context: Context, request: Int, at: LocalDateTime, trial: Boolean) {
        val millis = WakeRules.millisOf(at, ZoneId.systemDefault())
        val intent = Intent(context, NightReceiver::class.java)
            .putExtra(EXTRA_PLANNED, millis)
            .putExtra(EXTRA_TRIAL, trial)
        val pending = PendingIntent.getBroadcast(
            context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    }
}
