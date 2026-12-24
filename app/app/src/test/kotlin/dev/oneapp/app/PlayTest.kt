package dev.oneapp.app

import androidx.room.RoomRawQuery
import dev.oneapp.core.model.DigestKind
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayTest {
    private var played: Play? = null

    @After fun close() {
        played?.close()
    }

    private fun play(scene: String? = null, ai: Boolean = false) = Play(scene = scene, ai = ai).also { played = it }

    private suspend fun Play.faults() = graph.status.all().first().filter { it.id.startsWith("step:") && !it.ok }.map { "${it.id}: ${it.detail}" }

    private suspend fun Play.findings() = graph.db.daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding WHERE deletedAt IS NULL") {})

    @Test fun skippingThreeDaysGivesThreeDailyDigests() = runTest {
        val play = play()
        play.skip(3)
        assertEquals(listOf("2027-01-05", "2027-01-06", "2027-01-07"), play.dailyDigests().map { it.day })
        assertTrue(play.dailyDigests().all { it.kind == DigestKind.DAILY && it.openedAt == null })
        assertEquals(emptyList(), play.faults())
        assertEquals("2027-01-07T07:30", java.time.Instant.ofEpochMilli(play.clock.now()).atZone(play.clock.zone()).toLocalDateTime().toString())
    }

    @Test fun offlineAsksNothingAndTheDigestStillComes() = runTest {
        val play = play(scene = "morning")
        play.news()
        play.night(online = false)
        assertEquals(emptyList(), play.net.asked)
        assertEquals(listOf("2027-01-05"), play.dailyDigests().map { it.day })
        assertEquals(emptyList(), play.faults())
    }

    @Test fun noRequestLeavesTheComputerAndTheNewsComesIn() = runTest {
        val play = play(scene = "morning")
        play.news()
        play.skip(2)
        // The fake is the last stop of every request: it answers or refuses, and passes none on.
        assertSame(play.net, play.graph.net.interceptors.last())
        assertTrue(play.net.asked.isNotEmpty())
        assertTrue(play.findings().isNotEmpty())
        assertEquals(emptyList(), play.faults())
    }

    @Test fun openingTodayAndTheDigestUsesTheScreensOwnModels() = runTest {
        val play = play(scene = "morning")
        play.news()
        play.night()
        assertTrue(play.openToday().title.isNotBlank())
        val state = play.openDigest()
        assertTrue(state.sections.isNotEmpty())
        assertNotNull(play.dailyDigests().single().openedAt)
        assertEquals("2027-01-05T07:31:05", java.time.Instant.ofEpochMilli(play.clock.now()).atZone(play.clock.zone()).toLocalDateTime().toString())
    }

    @Test fun withAiTheFakeModelIsAskedAndWhatItCostIsCounted() = runTest {
        val play = play(scene = "morning", ai = true)
        play.model.cost = 0.005
        play.news()
        play.night()
        assertTrue(play.model.asked.isNotEmpty())
        assertTrue(play.spentInr("2027-01") > 0.0)
        assertEquals(emptyList(), play.faults())
    }

    @Test fun aMailDeliveredIsReadByTheNight() = runTest {
        val play = play()
        play.mail.deliver(
            "From: Print Weekly <news@printweekly.example>\r\nSubject: Paper prices\r\nDate: Mon, 4 Jan 2027 10:00:00 +0530\r\n" +
                "List-Unsubscribe: <https://printweekly.example/stop>\r\nContent-Type: text/plain; charset=utf-8\r\n\r\nMatte paper costs less this year.\r\n",
        )
        play.night()
        val sources = play.graph.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE kind = 'NEWSLETTER'") {})
        assertEquals(listOf("mail:news@printweekly.example"), sources.map { it.address })
        assertEquals(emptyList(), play.faults())
    }
}
