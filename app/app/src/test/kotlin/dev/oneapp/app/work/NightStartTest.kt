package dev.oneapp.app.work

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NightStartTest {
    private val app: OneApp = ApplicationProvider.getApplicationContext()
    private val clock = TestClock("2027-01-05T07:30")
    private lateinit var graph: AppGraph

    @Before fun open() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        graph = testGraph(clock)
        shadowOf(app.getSystemService(BatteryManager::class.java)).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 80)
        while (shadowOf(app).nextStartedService != null) Unit
    }

    @After fun close() = graph.db.close()

    private fun started(): Intent? = shadowOf(app).nextStartedService

    private suspend fun firstStartDone() = graph.status.ok("first:end")

    @Test fun beforeTheFirstStartIsDoneNothingStarts(): Unit = runBlocking {
        assertFalse(graph.nightStarter.startIfDue())
        assertNull(started())
    }

    @Test fun aDoneDayStartsNothing(): Unit = runBlocking {
        firstStartDone()
        graph.status.ok("night", "2027-01-05")
        assertFalse(graph.nightStarter.startIfDue())
        assertNull(started())
    }

    @Test fun aDueDayStartsTheServiceOnce(): Unit = runBlocking {
        firstStartDone()
        assertTrue(graph.nightStarter.startIfDue())
        assertTrue(graph.nightStarter.startIfDue())
        assertEquals(NightService::class.java.name, assertNotNull(started()).component?.className)
        assertNull(started())
    }

    @Test fun offlineAfterTheShortNightNothingStarts(): Unit = runBlocking {
        firstStartDone()
        graph.status.ok("night:short", "2027-01-05")
        // The test phone has no network unless a test says so.
        assertFalse(graph.connected())
        assertFalse(graph.nightStarter.startIfDue())
        assertNull(started())
    }

    @Test fun theNightsAlarmAndARestartStartIt(): Unit = runBlocking {
        firstStartDone()
        nightAlarms(graph)
        graph.alarmCalls.ring(Moment.NIGHT, emptyList())
        assertNotNull(started())
        graph.nightStarter.busy.set(false)
        graph.alarmCalls.restarted()
        assertNotNull(started())
    }

    @Test fun theFeedsWorkRunsEveryTwoHoursWithANetwork() {
        FeedsWorker.schedule(app)
        FeedsWorker.schedule(app)
        val work = WorkManager.getInstance(app).getWorkInfosForUniqueWork(FeedsWorker.WORK).get().single()
        assertEquals(2 * 60 * 60_000L, work.periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
    }
}
