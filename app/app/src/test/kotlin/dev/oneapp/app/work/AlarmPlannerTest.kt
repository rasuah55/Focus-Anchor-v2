package dev.oneapp.app.work

import dev.oneapp.core.settings.Settings
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import dev.oneapp.app.OneApp
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A plain Application: the app's own start would plan alarms from its own, empty database over the ones tested here.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AlarmPlannerTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val graph = testGraph(clock).also { it.dueWork.register(it.alarmCalls) }
    private val manager get() = graph.context.getSystemService(NotificationManager::class.java)

    @After fun close() = graph.db.close()

    private fun ms(local: String) = LocalDateTime.parse(local).atZone(clock.zone()).toInstant().toEpochMilli()
    private fun shown(): List<Notification> = shadowOf(manager).allNotifications
    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun text(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    @Suppress("DEPRECATION")
    private fun alarm(moment: Moment): Long? = shadowOf(graph.context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.action == AlarmPlanner.ACTION + moment.name }
        .also { assertTrue(it.size <= 1, "more than one $moment alarm") }.singleOrNull()?.triggerAtTime

    private suspend fun run(action: Action) = graph.runner.run(action)
    private suspend fun timer(id: String) = graph.store.get(Tables.timer, id)!!
    private suspend fun reminder(at: String, label: String = "Call the printer") = run(Action.SetReminder(ms(at), label)).ids.single()

    private suspend fun put(write: suspend dev.oneapp.data.Store.Tx.() -> Unit) {
        graph.store.write(By.ME, Action.CheckNow()) { did = "Set up"; write() }
    }

    // ---- T2.1

    @Test fun countdownsEndingAtTenPastAndHalfPastGetOneAlarmAndThenTheNext() = runTest {
        val first = run(Action.StartCountdown(10, "Tea")).ids.single()
        run(Action.StartCountdown(30, "Rice"))
        graph.alarmPlanner.plan()
        assertEquals(ms("2027-01-04T10:10"), alarm(Moment.RING))

        clock.set("2027-01-04T10:10")
        woken(graph, Moment.RING, listOf(first))
        assertEquals("Tea" to "Time's up", title(shown().single()) to text(shown().single()))
        assertEquals(TimerState.RANG, timer(first).state)
        assertEquals(ms("2027-01-04T10:30"), alarm(Moment.RING))

        woken(graph, Moment.RING, listOf(first))     // the same alarm twice says nothing twice
        assertEquals(1, shown().size)
    }

    @Test fun aReminderUnderAnHourLateRings() = runTest {
        val id = reminder("2027-01-04T14:00")
        clock.set("2027-01-04T14:40")
        graph.alarmPlanner.plan()
        assertEquals(ms("2027-01-04T14:40"), alarm(Moment.RING))
        woken(graph, Moment.RING, listOf(id))
        assertEquals("Call the printer" to "Reminder", title(shown().single()) to text(shown().single()))
        assertEquals(TimerState.RANG, timer(id).state)
        assertNull(alarm(Moment.RING))
    }

    @Test fun aReminderOverAnHourLateIsSaidWithoutSound() = runTest {
        val id = reminder("2027-01-04T14:00")
        clock.set("2027-01-04T15:05")
        woken(graph, Moment.RING, emptyList())
        assertEquals("This was for 14:00.", text(shown().single()))
        assertEquals(TimerState.RANG, timer(id).state)
    }

    @Test fun aReminderOverADayLateIsOnlyMarkedRung() = runTest {
        val id = reminder("2027-01-04T14:00")
        clock.set("2027-01-05T14:01")
        woken(graph, Moment.RING, emptyList())
        assertTrue(shown().isEmpty())
        assertEquals(TimerState.RANG, timer(id).state)
    }

    @Test fun aReminderOnABinnedNoteIsNotPlannedUntilTheDeleteIsUndone() = runTest {
        val note = run(Action.AddNote("Ring the printer")).ids.single()
        val id = run(Action.SetReminder(ms("2027-01-04T14:00"), "Ring the printer", Kind.NOTE, note)).ids.single()
        val deleted = run(Action.Delete(Kind.NOTE, note))
        graph.alarmPlanner.plan()
        assertNull(alarm(Moment.RING))
        clock.set("2027-01-04T14:00")
        woken(graph, Moment.RING, listOf(id))
        assertTrue(shown().isEmpty())
        assertEquals(TimerState.WAITING, timer(id).state)

        clock.set("2027-01-04T13:00")
        graph.store.undo(deleted.logId!!)
        graph.alarmPlanner.plan()
        assertEquals(ms("2027-01-04T14:00"), alarm(Moment.RING))
    }

    @Test fun theTasksOfABinnedProjectNeitherRingNorAreDue() = runTest {
        val project = run(Action.AddProject("Photo book")).ids.single()
        val task = run(Action.AddTask("Send the form", projectId = project, dueOn = "2027-01-15")).ids.single()
        run(Action.SetReminder(ms("2027-01-08T14:00"), "Send the form", Kind.TASK, task))
        run(Action.Delete(Kind.PROJECT, project))
        graph.alarmPlanner.plan()
        assertNull(alarm(Moment.RING))
        deadlinesOn(8)
        assertTrue(shown().isEmpty())
    }

    @Test fun theDailyMomentsFollowTheSettings() = runTest {
        graph.alarmPlanner.plan()
        assertEquals(ms("2027-01-05T08:00"), alarm(Moment.DIGEST))
        assertTrue(alarm(Moment.NIGHT)!! < alarm(Moment.DIGEST)!!)
        assertNull(alarm(Moment.RING))
        assertNull(alarm(Moment.HABIT))
        assertEquals(LocalTime.of(9, 0), AlarmPlanner.deadlinesTime(LocalTime.of(22, 0), LocalTime.of(7, 0)))
        assertEquals(LocalTime.of(9, 30), AlarmPlanner.deadlinesTime(LocalTime.of(22, 0), LocalTime.of(9, 30)))
    }

    // ---- T3.1

    private suspend fun deadlinesOn(day: Int) {
        clock.set("2027-01-%02dT09:00".format(day))
        woken(graph, Moment.DEADLINES, emptyList())
    }

    @Test fun aDateOfTheFifteenthIsSaidOnTheEighthAndTheFourteenthOnly() = runTest {
        run(Action.AddTask("Send the form", dueOn = "2027-01-15"))
        val days = (5..16).filter { day ->
            manager.cancelAll()
            deadlinesOn(day)
            shown().isNotEmpty()
        }
        assertEquals(listOf(8, 14), days)
    }

    @Test fun threeSuchTasksAreOneNotification() = runTest {
        listOf("Send the form", "Print fellowship", "Renew passport").forEach { run(Action.AddTask(it, dueOn = "2027-01-15")) }
        deadlinesOn(8)
        assertEquals("3 dates are coming up", title(shown().single()))
    }

    @Test fun aSensitiveProjectsTaskShowsNeitherItsTextNorTheProject() = runTest {
        val project = run(Action.AddProject("Clinic visit")).ids.single()
        run(Action.TagSensitive(Kind.PROJECT, project, true))
        run(Action.AddTask("Collect the report", projectId = project, dueOn = "2027-01-15"))
        deadlinesOn(8)
        val said = "${title(shown().single())} ${text(shown().single())}"
        assertEquals("Reminder about something you marked as sensitive null", said)
    }

    @Test fun aDateSetUnderAWeekAheadGetsOnlyTheDayBefore() = runTest {
        clock.set("2027-01-12T10:00")
        run(Action.AddTask("Send the form", dueOn = "2027-01-15"))
        deadlinesOn(13)
        assertTrue(shown().isEmpty())
        deadlinesOn(14)
        assertEquals("Due tomorrow", title(shown().single()))
    }

    @Test fun anOpportunityWithATaskMadeFromItIsSaidOnceByTheTask() = runTest {
        put {
            put(Tables.finding, Finding(id = "f", kind = FindingKind.OPPORTUNITY, title = "Print fellowship", what = "A fellowship.", foundAt = now))
            put(Tables.opportunity, Opportunity(id = "f", oppKind = OppKind.entries.first(), deadline = "2027-01-15", state = OppState.INTERESTED))
        }
        deadlinesOn(8)
        assertEquals("Closes in a week" to "Print fellowship · 15 January", title(shown().single()) to text(shown().single()))

        manager.cancelAll()
        run(Action.AddTask("Apply for the fellowship", dueOn = "2027-01-15", fromKind = Kind.FINDING, fromId = "f"))
        deadlinesOn(14)
        assertEquals("Due tomorrow", title(shown().single()))
    }

    // ---- "digest ready"

    private suspend fun digest(day: String, kind: DigestKind = DigestKind.DAILY, id: String = day, opened: Long? = null) = put {
        put(Tables.digest, Digest(id = id, kind = kind, day = day, builtAt = now, openedAt = opened, standing = "2 things close this week."))
    }

    @Test fun theDigestIsSaidReadyOnceAndOnlyWhenItsTimeHasPassed() = runTest {
        digest("2027-01-05")
        clock.set("2027-01-05T07:50")
        graph.taskNight.single { it.name == "notify" }.run(context("2027-01-05"))
        assertTrue(shown().isEmpty())
        clock.set("2027-01-05T08:00")
        woken(graph, Moment.DIGEST, emptyList())
        assertEquals("Today's digest is ready" to "2 things close this week.", title(shown().single()) to text(shown().single()))
        manager.cancelAll()
        graph.taskNight.single { it.name == "notify" }.run(context("2027-01-05"))
        assertTrue(shown().isEmpty())
    }

    private fun context(day: String) = dev.oneapp.data.work.StepContext(day, clock.now() + 60_000, true, clock)

    @Test fun whileIAmAwayTheDigestIsNotSaidReady() = runTest {
        digest("2027-01-05")
        digest("2027-01-05", DigestKind.CATCH_UP, "back-2027-01-05")
        clock.set("2027-01-05T08:00")
        woken(graph, Moment.DIGEST, emptyList())
        assertTrue(shown().isEmpty())
    }

    @Test fun aDigestIAlreadyOpenedIsNotAnnounced() = runTest {
        digest("2027-01-05", opened = 1)
        clock.set("2027-01-05T08:00")
        woken(graph, Moment.DIGEST, emptyList())
        assertTrue(shown().isEmpty())
    }

    @Test fun aDigestHeldByTheQuietHoursIsSaidWhenTheyEnd() = runTest {
        run(Action.ChangeSetting("quiet.until", "\"09:00\""))
        digest("2027-01-05")
        clock.set("2027-01-05T08:00")
        woken(graph, Moment.DIGEST, emptyList())
        assertTrue(shown().isEmpty())
        clock.set("2027-01-05T09:00")
        woken(graph, Moment.QUIET_END, emptyList())
        assertEquals("Today's digest is ready", title(shown().single()))
    }

    // ---- habits, study, a restart

    @Test fun aHabitHiddenFromTodayIsStillReminded() = runTest {
        run(Action.ChangeSetting(Settings.todayBlocks.key, Settings.todayBlocks.write(listOf("next", "-habits"))))
        put { put(Tables.habit, Habit(id = "h", title = "Sketch", remindAt = "18:00", createdOn = "2027-01-01")) }
        graph.alarmPlanner.plan()
        assertEquals(ms("2027-01-04T18:00"), alarm(Moment.HABIT))
    }

    @Test fun habitAndStudyRemindersComeAtTheirTime() = runTest {
        put {
            put(Tables.habit, Habit(id = "h", title = "Sketch", remindAt = "18:00", createdOn = "2027-01-01"))
            put(Tables.studySubject, StudySubject(id = "s", title = "Paper", remindAt = "19:00", createdAt = now))
            (1..5).forEach { put(Tables.studyCard, StudyCard(id = "c$it", subjectId = "s", question = "Q$it", answer = "A", dueAt = now)) }
        }
        graph.alarmPlanner.plan()
        assertEquals(ms("2027-01-04T18:00"), alarm(Moment.HABIT))
        assertEquals(ms("2027-01-04T19:00"), alarm(Moment.STUDY))
        woken(graph, Moment.HABIT, listOf("h"))
        woken(graph, Moment.STUDY, listOf("s"))
        assertEquals(setOf("Sketch" to "Your reminder.", "3 study questions" to "Paper"), shown().map { title(it) to text(it) }.toSet())
    }

    @Test fun afterARestartTheAlarmsAreSetAgainAndWhatWasHeldIsSaid() = runTest {
        run(Action.AddTask("Send the form", dueOn = "2027-01-15"))
        reminder("2027-01-08T14:00")
        clock.set("2027-01-08T11:00")
        replanned(graph, restarted = true)
        assertEquals(ms("2027-01-08T14:00"), alarm(Moment.RING))
        assertEquals("Due in a week", title(shown().single()))
    }

    @Test @Config(application = OneApp::class)
    fun aStartQueuesThePlanningAndThePlanningSetsTheAlarms() = runTest {
        val app = ApplicationProvider.getApplicationContext<OneApp>()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        app.start()
        assertTrue(WorkManager.getInstance(app).getWorkInfosForUniqueWork(AlarmPlanner.WORK).get().isNotEmpty())
        assertEquals(ListenableWorker.Result.success(), TestListenableWorkerBuilder.from(app, PlanWorker::class.java).build().doWork())
        assertTrue(alarm(Moment.DIGEST) != null)
    }

    @Test fun theBootReceiverIsDeclared() {
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            val found = graph.context.packageManager.queryBroadcastReceivers(Intent(action), PackageManager.MATCH_ALL)
            assertTrue(found.any { it.activityInfo.name == BootReceiver::class.java.name }, action)
        }
    }
}
