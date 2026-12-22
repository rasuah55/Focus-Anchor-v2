package dev.oneapp.wake

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import org.robolectric.RuntimeEnvironment
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BootReceiverTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun bootCompletedSetsTheNextNightAlarm() = assertNightAlarmSet(Intent.ACTION_BOOT_COMPLETED)

    @Test
    fun myPackageReplacedSetsTheNextNightAlarm() = assertNightAlarmSet(Intent.ACTION_MY_PACKAGE_REPLACED)

    @Test
    fun timeSetSetsTheNextNightAlarm() = assertNightAlarmSet("android.intent.action.TIME_SET")

    private fun assertNightAlarmSet(action: String) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val before = System.currentTimeMillis()

        BootReceiver().onReceive(context, Intent(action))

        val alarm = assertNotNull(shadowOf(manager).nextScheduledAlarm, "no alarm after $action")
        assertTrue(alarm.triggerAtTime > before, "the alarm must be in the future")
        val at = Instant.ofEpochMilli(alarm.triggerAtTime).atZone(ZoneId.systemDefault())
        assertEquals(LocalTime.of(4, 50), at.toLocalTime())
        val sent = shadowOf(alarm.operation).savedIntent
        assertEquals(NightReceiver::class.java.name, sent.component?.className)
        assertFalse(sent.getBooleanExtra(WakeAlarms.EXTRA_TRIAL, true))
    }
}
