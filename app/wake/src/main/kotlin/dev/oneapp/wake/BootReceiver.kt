package dev.oneapp.wake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Alarms are lost on restart, update and clock change, so the next one is set again. */
class BootReceiver : BroadcastReceiver() {
    private companion object {
        const val TIME_SET = "android.intent.action.TIME_SET"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, TIME_SET ->
                WakeAlarms.scheduleNext(context)
        }
    }
}
