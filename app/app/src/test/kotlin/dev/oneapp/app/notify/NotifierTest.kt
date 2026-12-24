package dev.oneapp.app.notify

import android.app.Notification
import android.app.NotificationManager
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
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotifierTest {
    private val clock = TestClock("2027-01-01T09:00")
    private val graph = testGraph(clock)
    private val notifier get() = graph.notifier
    private val manager get() = graph.context.getSystemService(NotificationManager::class.java)

    @After fun close() = graph.db.close()

    private fun day(n: Int) = clock.set("2027-01-%02dT09:00".format(n))
    private fun shown(): List<Notification> = shadowOf(manager).allNotifications
    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun text(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private fun due(id: String, title: String, sensitive: Boolean = false) =
        Due(DueKind.TASK, id, title, LocalDate.of(2027, 1, 15), sensitive)

    @Test fun deadlinesPostOnlyAWeekBeforeAndTheDayBefore() = runTest {
        val posts = mutableListOf<Int>()
        for (n in 1..15) {
            day(n)
            if (notifier.deadlines(listOf(due("t1", "Send the form"))) == 1) {
                posts += n
                if (n == 8) assertEquals("Due in a week", title(shown().single()))
            }
        }
        assertEquals(listOf(8, 14), posts)
        assertEquals("Due tomorrow", title(shown().single()))
        assertEquals("Send the form · 15 January", text(shown().single()))
        assertEquals(dev.oneapp.app.R.drawable.ic_notify, shown().single().smallIcon.resId)
    }

    @Test fun threeDatesAreOneNotification() = runTest {
        day(8)
        val items = listOf(due("a", "Send the form"), due("b", "Print fellowship"), due("c", "Renew passport"))
        assertEquals(1, notifier.deadlines(items))
        assertEquals(1, shown().size)
        assertEquals("3 dates are coming up", title(shown().single()))
        assertEquals("Send the form, Print fellowship and 1 more", text(shown().single()))
    }

    @Test fun aSensitiveProjectsTaskShowsNeitherItsTextNorTheProjectName() = runTest {
        graph.store.write(By.ME, Action.AddProject("Secret plan")) {
            did = "Started Secret plan"
            put(Tables.project, Project(id = "secret", title = "Secret plan", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        val task = graph.runner.run(Action.AddTask("Call the lawyer", projectId = "secret")).ids.single()
        graph.runner.run(Action.TagSensitive(Kind.PROJECT, "secret", true))
        val sensitive = graph.sensitivity.of(Kind.TASK, task)
        assertTrue(sensitive)

        day(8)
        assertEquals(1, notifier.deadlines(listOf(due(task, "Call the lawyer", sensitive))))
        val n = shown().single()
        assertEquals(Words.SENSITIVE_TITLE, title(n))
        assertNull(text(n))
        assertFalse(title(n)!!.contains("lawyer") || title(n)!!.contains("Secret"))
    }

    @Test fun quietHoursHoldDeadlinesAndTheDigestButNotARingingTimer() = runTest {
        clock.set("2027-01-08T23:00")
        assertEquals(0, notifier.deadlines(listOf(due("t1", "Send the form"))))
        notifier.digest(LocalDate.of(2027, 1, 8), "Gold, and two more.")
        assertTrue(shown().isEmpty())

        clock.set("2027-01-09T02:00")
        notifier.ringing("tm1", "Tea", countdown = true, sensitive = false)
        assertEquals("Tea", title(shown().single()))
        assertEquals("Time's up", text(shown().single()))

        clock.set("2027-01-09T08:00")
        assertEquals(1, notifier.deadlines(listOf(due("t1", "Send the form"))))
    }

    @Test fun aSwitchedOffDigestPostsNothingAndDeadlinesStillPost() = runTest {
        graph.runner.run(Action.ChangeSetting("notify.digest", "false"))
        day(8)
        notifier.digest(LocalDate.of(2027, 1, 8), "Gold, and two more.")
        assertTrue(shown().isEmpty())
        assertEquals(1, notifier.deadlines(listOf(due("t1", "Send the form"))))
    }

    @Test fun aMissedReminderSaysWhenItWasForAndAMovedDateIsAnnouncedAgain() = runTest {
        clock.set("2027-01-08T15:05")
        notifier.missed("tm", "Call the printer", clock.now() - 65 * 60_000L, sensitive = false)
        assertEquals("This was for 14:00.", text(shown().single()))
        notifier.missed("tm", "Call the printer", clock.now() - 25 * 3_600_000L - 5 * 60_000L, sensitive = false)
        assertEquals("This was for yesterday, 14:00.", text(shown().single()))

        assertEquals(1, notifier.deadlines(listOf(due("t1", "Send the form"))))
        assertEquals(1, notifier.deadlines(listOf(due("t1", "Send the form").copy(day = LocalDate.of(2027, 1, 12)))))
    }

    @Test fun bigNewsShowsItsTopicOrNothingOfItWhenSensitive() = runTest {
        notifier.bigNews("f1", "Gold", "Central banks buy more", sensitive = false)
        assertEquals("Gold", title(shadowOf(manager).getNotification("news:f1", 0)))
        assertEquals("Central banks buy more", text(shadowOf(manager).getNotification("news:f1", 0)))

        notifier.bigNews("f2", "Oil", "Secret deal", sensitive = true)
        val n = shadowOf(manager).getNotification("news:f2", 0)
        assertEquals(Words.SENSITIVE_BIG_NEWS, title(n))
        assertNull(text(n))
    }
}
