package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import dev.oneapp.data.RunBook
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NightTest {
    private val clock = TestClock("2027-01-05T05:00")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val runs = RunBook(store.db, clock, status)
    private val ran = mutableListOf<String>()
    private val online = Conditions(online = true, batteryPct = 80, charging = false)

    @After fun close() = store.db.close()

    private fun step(name: String, also: suspend (StepContext) -> Unit = {}) = NightStep(name) { ran += name; also(it) }

    private fun night(vararg steps: NightStep) = Night(store, runs, status, SettingsBook(store), clock, steps.toList())

    private suspend fun started() = status.ok("first:end")

    @Test fun theNightOfADayBeginsLeadMinutesBeforeItsReadyTime() = runTest {
        started()
        clock.set("2027-01-05T04:59")
        assertEquals("2027-01-04", night().due())
        clock.set("2027-01-05T05:00")
        assertEquals("2027-01-05", night().due())
    }

    @Test fun nothingIsDueBeforeTheFirstStartIsDone() = runTest {
        val night = night(step("digest"))
        assertNull(night.due())
        night.run(online)
        assertEquals(emptyList(), ran)
    }

    @Test fun stepsRunInTheTablesOrderOnceADayAlsoWithTheClockSetBack() = runTest {
        started()
        val night = night(step("notify"), step("looks"), step("alarm"), step("digest"))
        night.run(online)
        night.run(online)
        assertEquals(listOf("alarm", "looks", "digest", "notify"), ran)
        assertEquals("2027-01-05", status.get("night")?.detail)
        clock.set("2027-01-04T07:00")
        assertNull(night.due())
    }

    @Test fun aNightStoppedAfterLooksDoesNotLookAgain() = runTest {
        started()
        var kill = true
        val night = night(step("looks"), step("judge") { if (kill) throw CancellationException("killed") })
        assertFailsWith<CancellationException> { night.run(online) }
        kill = false
        night.run(online)
        assertEquals(listOf("looks", "judge", "judge"), ran)
        assertNull(night.due())
    }

    @Test fun aLowBatteryBuildsTheDigestWithoutSearchingAndTheNightStaysDue() = runTest {
        started()
        val night = night(step("looks"), step("judge"), step("digest"))
        val low = Conditions(online = true, batteryPct = 12, charging = false)
        night.run(low)
        night.run(low)
        assertEquals(listOf("judge", "digest"), ran)
        assertEquals("2027-01-05", night.due())
        ran.clear()
        night.run(Conditions(online = true, batteryPct = 12, charging = true))
        assertEquals(listOf("looks", "judge", "digest"), ran)
        assertNull(night.due())
    }

    @Test fun offlineIsNotedAndSearchesNothing() = runTest {
        started()
        night(step("feeds"), step("digest")).run(Conditions(online = false, batteryPct = 90, charging = false))
        assertEquals(listOf("digest"), ran)
        assertEquals(false, status.get("net")?.ok)
    }

    @Test fun aThrowingStepDoesNotStopTheNextNorTheOtherPartOfItsOwnStep() = runTest {
        started()
        night(step("looks") { error("broken") }, step("tidy") { error("first part") }, step("tidy"), step("digest")).run(online)
        assertEquals(listOf("looks", "tidy", "tidy", "digest"), ran)
        assertEquals(false, status.get("step:looks")?.ok)
    }

    @Test fun begunAtFiveItGoesToTidyAtTwentyToEight() = runTest {
        started()
        var looksEnd = 0L
        night(
            step("feeds") { looksEnd = it.endsAt; clock.set("2027-01-05T07:40") },
            step("looks"), step("posts"), step("tidy"), step("digest"), step("notify"),
        ).run(online)
        assertEquals(listOf("feeds", "tidy", "digest", "notify"), ran)
        assertEquals(clock.now() - 145 * MINUTE_MS, looksEnd)   // 05:15: a step's own minutes
    }

    @Test fun begunLaterItGoesToTidyTenMinutesAfterItsStart() = runTest {
        started()
        clock.set("2027-01-05T09:00")
        var end = 0L
        night(step("feeds") { end = it.endsAt; clock.forward(minutes = 10) }, step("looks"), step("digest")).run(online)
        assertEquals(listOf("feeds", "digest"), ran)
        assertEquals(clock.now(), end)
    }

    @Test fun afterFiveStartsOnlyTheDigestBackupAndNotice() = runTest {
        started()
        var kill = true
        val dies: suspend (StepContext) -> Unit = { if (kill) throw CancellationException("killed") }
        // Three steps that die, since RunBook leaves out one that was cut off twice.
        val night = night(step("alarm", dies), step("judge", dies), step("cards", dies), step("digest"), step("backup"), step("notify"))
        repeat(5) { assertFailsWith<CancellationException> { night.run(online) } }
        ran.clear()
        kill = false
        night.run(online)
        assertEquals(listOf("digest", "backup", "notify"), ran)
    }

    @Test fun theNightWritesOneLineAboutWhatItChecked() = runTest {
        started()
        night(step("looks") {
            val topic = Topic(id = "t", kind = TopicKind.INTEREST, title = "Gold", sentence = "gold", stateSince = 0, createdAt = 0, updatedAt = 0, lastCheckedAt = clock.now())
            store.db.daoOf(Tables.topic).add(topic)
        }).run(online)
        val lines = store.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log"))
        assertEquals(listOf("Checked 1 topic, found 0 things"), lines.map { it.did })
        assertEquals(Undo.NEVER, lines.single().undo)
    }

    @Test fun everyTwoHoursWhatDidNotFitComesFirstNextTime() = runTest {
        val feeds = Feeds(runs, clock, night(), listOf(
            FeedsStep("due") { ran += "due" },
            FeedsStep("picked") { ran += "picked"; clock.forward(minutes = 8) },
        ))
        feeds.run(online)
        assertEquals(listOf("picked"), ran)
        clock.forward(hours = 2)
        feeds.run(online)
        assertEquals(listOf("picked", "due", "picked"), ran)
        assertEquals(true, status.get("feeds")?.ok)
    }

    @Test fun everyTwoHoursNothingSearchesOfflineOrWhileTheNightWorks() = runTest {
        val night = night()
        val feeds = Feeds(runs, clock, night, listOf(FeedsStep("picked") { ran += "picked" }))
        feeds.run(Conditions(online = false, batteryPct = 90, charging = false))
        night.lock.lock()
        feeds.run(online)
        assertEquals(emptyList(), ran)
    }
}
