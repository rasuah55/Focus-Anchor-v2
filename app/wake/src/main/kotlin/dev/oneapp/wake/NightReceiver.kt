package dev.oneapp.wake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The alarm rang: the next one is set first, then the night's run starts. */
class NightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trial = intent.getBooleanExtra(WakeAlarms.EXTRA_TRIAL, false)
        if (!trial) WakeAlarms.scheduleNext(context)
        context.startForegroundService(Intent(context, NightService::class.java).putExtras(intent))
    }
}
