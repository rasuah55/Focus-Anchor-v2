package dev.oneapp.app.work

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.pm.ServiceInfo
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.VibratorManager
import android.content.Intent
import android.os.Looper
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.OneApp
import dev.oneapp.app.notify.Words
import dev.oneapp.app.notify.tapped
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SoundShadow::class, AlarmSoundShadow::class])
class RingingTest {
    private val clock = TestClock("2027-01-04T09:00")
    private val graph = testGraph(clock)
    private val app = ApplicationProvider.getApplicationContext<OneApp>()
    private val manager get() = graph.context.getSystemService(NotificationManager::class.java)

    @Before fun quiet() {
        SoundShadow.playing = 0
    }

    @After fun close() = graph.db.close()

    private val vibrator get() = shadowOf(app.getSystemService(VibratorManager::class.java).defaultVibrator)

    private fun ringingService(intent: Intent) = Robolectric.buildService(RingService::class.java, intent).create().startCommand(0, 1)

    /** A ringing service on the app's own data, which it watches. */
    private suspend fun rings(label: String): Pair<String, Intent> {
        val id = app.graph.runner.run(Action.SetReminder(app.graph.clock.now() + 3_600_000, label)).ids.single()
        app.graph.notifier.ringing(id, label, countdown = false, sensitive = false)
        RingService.start(app, id, shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(RingService.noteId(id)))
        return id to shadowOf(app).nextStartedService
    }

    // Room answers from its own thread; the main looper has to be run for the service to hear it.
    private fun until(done: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        assertTrue(done())
    }

    private fun shown(): List<Notification> = shadowOf(manager).allNotifications
    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun text(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private fun buttons(n: Notification) = n.actions.orEmpty().map { it.title.toString() }
    private fun intent(n: Notification, button: String): Intent = shadowOf(n.actions.single { it.title == button }.actionIntent).savedIntent
    private suspend fun timers() = graph.db.daoOf(Tables.timer).many(RoomRawQuery("SELECT * FROM timer ORDER BY fireAt"))

    private suspend fun reminder(): String {
        val id = graph.runner.run(Action.SetReminder(clock.now() + 60_000, "Call the printer")).ids.single()
        clock.set("2027-01-04T09:01")
        return id
    }

    @Test fun aReminderRingsWithItsLabelAndBothButtons() = runTest {
        val id = reminder()
        graph.dueWork.ring()

        val note = shown().single()
        assertEquals("Call the printer", title(note))
        assertEquals("Reminder", text(note))
        assertEquals(listOf("Stop", "5 more minutes"), buttons(note))
        assertNotNull(note.fullScreenIntent)
        assertEquals(RingService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
        assertEquals(TimerState.RANG, graph.store.get(Tables.timer, id)!!.state)
    }

    @Test fun withTimersSwitchedOffNothingSoundsOrShows() = runTest {
        graph.runner.run(Action.ChangeSetting(Settings.notifyTimers.key, "false"))
        reminder()
        graph.dueWork.ring()

        assertEquals(emptyList(), shown())
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun stopEndsItAndFiveMoreMinutesMovesAReminderOnce() = runTest {
        val id = reminder()
        graph.dueWork.ring()
        val more = intent(shown().single(), "5 more minutes")

        tapped(graph, more)
        tapped(graph, more)

        assertEquals(TimerState.DONE, graph.store.get(Tables.timer, id)!!.state)
        val again = timers().single { it.state == TimerState.WAITING }
        assertEquals(clock.now() + 5 * 60_000, again.fireAt)
        assertEquals("Call the printer", again.label)
        assertEquals(2, timers().size)
        assertEquals(emptyList(), shown())
    }

    @Test fun fiveMoreMinutesOnACountdownStartsANewOne() = runTest {
        graph.runner.run(Action.StartCountdown(1, "Tea"))
        clock.set("2027-01-04T09:01")
        graph.dueWork.ring()
        tapped(graph, intent(shown().single { "5 more minutes" in buttons(it) }, "5 more minutes"))

        val again = timers().single { it.state == TimerState.RUNNING }
        assertEquals(5 * 60_000L, again.lengthMs)
        assertEquals("Tea", again.label)
    }

    @Test fun twoCountdownsCountAndPauseFreezesOne() = runTest {
        val tea = graph.runner.run(Action.StartCountdown(10, "Tea")).ids.single()
        graph.runner.run(Action.StartCountdown(30, "Oven"))
        graph.runningNotes.show()
        assertEquals(2, shown().size)
        val note = shown().single { title(it) == "Tea" }
        assertTrue(note.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(note.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(listOf("Pause", "Stop"), buttons(note))

        clock.set("2027-01-04T09:01")
        tapped(graph, intent(note, "Pause"))

        val paused = shown().single { title(it) == "Tea" }
        assertEquals("Paused · 9 minutes left", text(paused))
        assertFalse(paused.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(listOf("Resume", "Stop"), buttons(paused))

        tapped(graph, intent(paused, "Stop"))
        assertEquals(TimerState.DONE, graph.store.get(Tables.timer, tea)!!.state)
        assertEquals(listOf("Oven"), shown().map { title(it) })
    }

    @Test fun aSensitiveTimerShowsNoWords() = runTest {
        graph.store.write(By.ME, Action.AddProject("Secret plan")) {
            did = "Started Secret plan"
            put(Tables.project, Project(id = "secret", title = "Secret plan", sensitive = true, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        graph.runner.run(Action.SetReminder(clock.now() + 60_000, "Call the lawyer", Kind.PROJECT, "secret"))
        graph.runner.run(Action.StartWork("secret"))
        graph.runningNotes.show()
        assertEquals(listOf(Words.SENSITIVE_TITLE), shown().map { title(it) })

        clock.set("2027-01-04T09:01")
        manager.cancelAll()
        graph.dueWork.ring()
        assertEquals(Words.SENSITIVE_TITLE, title(shown().single()))
        assertNull(text(shown().single()))
    }

    @Test fun leftAloneItGoesQuietAfterFiveMinutesAndTheNotificationStays() = runTest {
        reminder()
        graph.dueWork.ring()
        val start = shadowOf(app).nextStartedService
        val shadow = shadowOf(ringingService(start).get())
        assertNotNull(shadow.lastForegroundNotification)
        assertEquals(1, SoundShadow.playing)
        assertEquals(AudioAttributes.USAGE_ALARM, SoundShadow.usage)
        assertTrue(SoundShadow.looping)
        assertTrue(vibrator.isVibrating)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(299))
        assertFalse(shadow.isStoppedBySelf)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertTrue(shadow.isStoppedBySelf)
        assertEquals(0, SoundShadow.playing)
        assertFalse(vibrator.isVibrating)
        assertFalse(shadow.notificationShouldRemoved)
        assertEquals("Call the printer", title(shown().single()))
    }

    @Test fun stopOnOneOfTwoKeepsTheOtherRingingAndTheLastOneEndsIt() = runTest {
        val (first, start) = rings("Tea")
        val service = ringingService(start)
        val (second, another) = rings("Oven")
        service.get().onStartCommand(another, 0, 2)
        val shadow = shadowOf(service.get())
        shadowOf(Looper.getMainLooper()).idle()
        val notes = shadowOf(app.getSystemService(NotificationManager::class.java))

        app.graph.runner.run(Action.StopTimer(second))
        until { notes.getNotification(RingService.noteId(second)) == null }
        assertFalse(shadow.isStoppedBySelf)
        assertEquals("Tea", title(shadow.lastForegroundNotification))
        assertEquals(1, SoundShadow.playing)

        app.graph.runner.run(Action.StopTimer(first))
        until { shadow.isStoppedBySelf }
        assertEquals(0, SoundShadow.playing)
        assertTrue(shadow.notificationShouldRemoved)
    }

    @Test fun theRingingScreenIsOverTheLockScreenAndClosesWhenStoppedElsewhere() = runTest {
        val (id, _) = rings("Call the printer")
        val note = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(RingService.noteId(id))
        val screen = shadowOf(note.fullScreenIntent).savedIntent
        assertEquals(RingActivity::class.java.name, screen.component!!.className)
        val activity = Robolectric.buildActivity(RingActivity::class.java, screen).setup().get()
        assertFalse(activity.isFinishing)

        app.graph.runner.run(Action.StopTimer(id))
        until { activity.isFinishing }
    }

    @Test fun theServiceIsDeclaredForRingingAndNothingElseReachesIt() {
        val service = app.packageManager.getServiceInfo(ComponentName(app, RingService::class.java), 0)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED, service.foregroundServiceType)
        assertFalse(service.exported)
        assertFalse(app.packageManager.getActivityInfo(ComponentName(app, RingActivity::class.java), 0).exported)
    }

    @Test fun anHourLateNothingRings() = runTest {
        reminder()
        clock.set("2027-01-04T10:01")
        graph.dueWork.ring()

        assertNull(shadowOf(app).nextStartedService)
        assertEquals("This was for 09:01.", text(shown().single()))
    }

    @Test fun aWorkTimerCountsUpPausesAndGoesOn() = runTest {
        graph.store.write(By.ME, Action.AddProject("Balcony garden")) {
            did = "Started Balcony garden"
            put(Tables.project, Project(id = "garden", title = "Balcony garden", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        graph.runner.run(Action.StartWork("garden"))
        graph.runningNotes.show()
        val note = shown().single()
        assertTrue(note.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(note.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))

        clock.set("2027-01-04T09:01")
        tapped(graph, intent(note, "Pause"))
        assertEquals("Paused · 1 minute", text(shown().single()))

        tapped(graph, intent(shown().single(), "Resume"))
        val going = shown().single()
        assertEquals(clock.now() - 60_000, going.`when`)
        assertEquals(listOf("Pause", "Stop"), buttons(going))
    }

    @Test fun afterARestartTheCountingOnesAreBackAndSwitchedOffTheyGo() = runTest {
        graph.runner.run(Action.StartCountdown(10, "Tea"))
        val calls = AlarmCalls()
        graph.dueWork.register(calls)
        calls.restarted()
        assertEquals(listOf("Tea"), shown().map { title(it) })

        graph.runner.run(Action.ChangeSetting(Settings.notifyTimers.key, "false"))
        graph.runningNotes.show()
        assertEquals(emptyList(), shown())
    }
}

/** The phone's alarm sound: how many are playing. */
@Implements(Ringtone::class)
class SoundShadow {
    private var on = false

    @Implementation fun play() {
        if (!on) playing++
        on = true
    }

    @Implementation fun setAudioAttributes(attributes: AudioAttributes) {
        usage = attributes.usage
    }

    @Implementation fun setLooping(value: Boolean) {
        looping = value
    }

    @Implementation fun stop() {
        if (on) playing--
        on = false
    }

    companion object {
        var playing = 0
        var usage = 0
        var looping = false
    }
}

/** Robolectric has no alarm sound to hand out. */
@Implements(RingtoneManager::class)
class AlarmSoundShadow {
    companion object {
        @JvmStatic @Implementation fun getRingtone(context: Context, uri: Uri): Ringtone = Shadow.newInstanceOf(Ringtone::class.java)
    }
}
