package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.today
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.DigestBook
import dev.oneapp.data.RunBook
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The night's steps "likes" (L2.1) and "digest" (D5.1) with the real store. 4 January 2027 is a Monday. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DigestStepTest {
    private val clock = TestClock("2027-01-04T08:00")
    private val store = memoryStore(clock)
    private val settings = SettingsBook(store)
    private val status = StatusBook(store.db, clock)
    private val likes = LikesStep(store, settings, status)

    @After fun close() = store.db.close()

    private fun digestStep(bootedAt: String) = DigestStep(store, settings, DigestBook(store)) { TestClock(bootedAt).now() }

    private suspend fun notice(day: String) = assertNotNull(store.get(Tables.digest, day)).notice

    // D5.1, passes when 4: booted after the planned start (05:00), built after digest.readyAt (08:00).
    @Test fun aPhoneThatWasOffSaysSoInTheFirstNotice() = runTest {
        clock.set("2027-01-05T08:30")
        digestStep("2027-01-05T08:20").run("2027-01-05")
        assertEquals("Ready a little later today: the phone was off.", notice("2027-01-05"))
    }

    @Test fun lateForAnotherReasonSaysOnlyThatItIsLater() = runTest {
        clock.set("2027-01-05T08:30")
        digestStep("2027-01-05T04:50").run("2027-01-05")
        assertEquals("Ready a little later today.", notice("2027-01-05"))
    }

    @Test fun aDigestOnTimeHasNoNoticeAlsoWhenRebuiltLater() = runTest {
        clock.set("2027-01-05T08:00")
        digestStep("2027-01-05T07:00").run("2027-01-05")
        clock.forward(hours = 2)
        digestStep("2027-01-05T07:00").run("2027-01-05")
        assertNull(notice("2027-01-05"))
    }

    // D5.1: a night begun late reaches "digest" soon, however long the searching would take.
    @Test fun aLateNightReachesTheDigestWithinTwelveMinutes() = runTest {
        status.ok("first:end")
        clock.set("2027-01-05T09:00")
        val start = clock.now()
        var reached = 0L
        fun slow(name: String) = NightStep(name) { while (!it.over()) clock.forward(minutes = 1) }
        val steps = listOf(slow("feeds"), slow("looks"), slow("judge"), NightStep("tidy") { clock.forward(minutes = 1) },
            NightStep("digest") { reached = clock.now() })
        Night(store, RunBook(store.db, clock, status), status, settings, clock, steps).run(Conditions(online = true, batteryPct = 80, charging = false))
        assertTrue(reached in start..start + 12 * MINUTE_MS, "${(reached - start) / MINUTE_MS} minutes")
    }

    private suspend fun topic(id: String, title: String) = mine {
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, stateSince = now, createdAt = now, updatedAt = now))
    }

    /** What I add or change myself. */
    private suspend fun mine(block: suspend Store.Tx.() -> Unit) {
        store.write(By.ME, Action.AddProject("test")) { did = "Set up"; undo = Undo.NEVER; block() }
    }

    private suspend fun signals(topic: String, kind: SignalKind, n: Int, tag: String = "") = store.quiet {
        for (i in 1..n) put(Tables.signal, Signal(id = "$topic-$kind-$i-$tag${now}", at = now, kind = kind, itemKind = Kind.TOPIC, itemId = topic, topicId = topic))
    }

    /** n findings of the topic shown now, the first opened of them opened. */
    private suspend fun shown(topic: String, n: Int, opened: Int) = store.quiet {
        for (i in 1..n) put(Tables.finding, Finding(id = "$topic-f$i", kind = FindingKind.NEWS, title = "Story $i", what = "Story $i.", topicId = topic,
            foundAt = now, relevance = 0.5, lastShownAt = now, openedAt = now.takeIf { i <= opened }))
    }

    private suspend fun weight(topic: String) = store.get(Tables.taste, "topic:$topic")?.weight ?: 0.0

    private suspend fun lines() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE action LIKE '%set_taste%' ORDER BY at"))

    /** Runs the step the night after today, then moves to the next morning. */
    private suspend fun night() {
        likes.run(clock.today().toString())
        clock.forward(days = 1)
    }

    // L2.1, passes when 1: the month of the table, through the step, one night a day.
    @Test fun thePlayedBackMonthGivesTheTable() = runTest {
        topic("gold", "gold")
        topic("japan", "Japanese policy")
        val table = listOf(0.31 to -0.19, 0.46 to -0.30, 0.55 to -0.38, 0.61 to -0.44)
        for ((gold, japan) in table) {
            signals("gold", SignalKind.OPENED, 4)
            signals("japan", SignalKind.LEFT_CLOSED, 5)
            repeat(6) { night() }
            likes.run(clock.today().toString())      // read on Sunday
            assertEquals(gold, weight("gold"), 0.01)
            assertEquals(japan, weight("japan"), 0.01)
            clock.forward(days = 1)
        }
    }

    // L2.1, passes when 2, and safe twice: one night, one move of 0.1 at most.
    @Test fun aNightMovesAWeightOnceByATenth() = runTest {
        topic("gold", "gold")
        signals("gold", SignalKind.LINKED, 6)
        likes.run("2027-01-04")
        likes.run("2027-01-04")
        assertEquals(0.1, weight("gold"), 1e-9)
    }

    @Test fun offChangesNothingAndMyOwnWeightStays() = runTest {
        topic("gold", "gold")
        signals("gold", SignalKind.LINKED, 6)
        mine { put(Tables.setting, SettingRow(Settings.aloneLearn.key, Settings.aloneLearn.write("off"))) }
        night()
        assertEquals(0.0, weight("gold"), 1e-9)
        mine {
            put(Tables.setting, SettingRow(Settings.aloneLearn.key, Settings.aloneLearn.write("alone")))
            put(Tables.taste, Taste(id = "topic:gold", label = "gold", weight = -0.8, evidence = 0, by = By.ME, updatedAt = now))
        }
        repeat(30) { night() }
        assertEquals(-0.8, weight("gold"), 1e-9)
    }

    // L2.1: a line once the weight is 0.2 away from a week ago, weekly at most; undone, it holds 30 days.
    @Test fun anUndoneWeightHoldsForThirtyDays() = runTest {
        topic("gold", "gold")
        shown("gold", 10, opened = 8)
        signals("gold", SignalKind.LINKED, 6)
        night()
        assertEquals(emptyList(), lines())
        night()
        val line = lines().single()
        assertEquals("Showing more about gold: you opened 8 of 10", line.did)
        night()                                       // moves on to 0.3 without a second line
        assertEquals(1, lines().size)
        store.undo(line.id)
        repeat(29) { night() }
        assertEquals(0.1, weight("gold"), 1e-9)       // where it stood before the line
        night()
        night()
        assertTrue(weight("gold") > 0.15)
    }

    @Test fun askFirstAsksOnceAMonthAndMovesNothing() = runTest {
        topic("gold", "gold")
        mine { put(Tables.setting, SettingRow(Settings.aloneLearn.key, Settings.aloneLearn.write("ask"))) }
        shown("gold", 10, opened = 8)
        signals("gold", SignalKind.OPENED, 8)
        repeat(3) { night() }
        val asks = store.db.ask().many(RoomRawQuery("SELECT * FROM ask"))
        assertEquals(listOf("Show more about gold?" to "You opened 8 of 10."), asks.map { it.title to it.why })
        assertEquals(0.0, weight("gold"), 1e-9)
    }

    @Test fun aMoveUpWithNothingOpenedIsMadeWithoutALine() = runTest {
        topic("gold", "gold")
        shown("gold", 5, opened = 0)
        signals("gold", SignalKind.LINKED, 6)
        repeat(3) { night() }
        assertTrue(weight("gold") > 0.15)
        assertEquals(emptyList(), lines())
    }

    @Test fun askFirstDoesNotAskForMoreWithNothingOpened() = runTest {
        topic("gold", "gold")
        mine { put(Tables.setting, SettingRow(Settings.aloneLearn.key, Settings.aloneLearn.write("ask"))) }
        shown("gold", 5, opened = 0)
        signals("gold", SignalKind.LINKED, 6)
        night()
        assertEquals(0, store.db.ask().many(RoomRawQuery("SELECT * FROM ask")).size)
    }
}
