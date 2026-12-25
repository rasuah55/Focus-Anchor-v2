package dev.oneapp.app

import androidx.room.RoomRawQuery
import dev.oneapp.core.MadeUp
import dev.oneapp.core.at
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.Fill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** What the pretend months count, read from the database as it stands. Binned digests are left out. */
internal class Counted(
    val daily: List<Digest>, val catchUps: List<Digest>, val findings: List<Finding>, val topics: List<Topic>, val spend: List<Spend>,
    val nights: List<Run>, val faults: List<String>,
)

internal suspend fun Play.counted(): Counted = withContext(Dispatchers.Default) {
    suspend fun <T : KeptRow> rows(table: Table<T>) = graph.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} WHERE deletedAt IS NULL") {})
    Counted(
        daily = dailyDigests(),
        catchUps = rows(Tables.digest).filter { it.kind == DigestKind.CATCH_UP },
        findings = rows(Tables.finding), topics = rows(Tables.topic), spend = rows(Tables.spend),
        nights = graph.db.run().many(RoomRawQuery("SELECT * FROM run WHERE kind = 'NIGHT' ORDER BY startedAt") {}),
        faults = graph.status.all().first().filter { it.id.startsWith("step:") && !it.ok }.map { "${it.id}: ${it.detail}" },
    )
}

/**
 * The pretend months of 09-tests.md. What is laid ready is the made-up data without its digests: the app hasn't run yet,
 * so every digest there is at the end was built by these nights, and none was opened by anyone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MonthsTest {
    private var played: Play? = null

    @After fun close() {
        played?.close()
    }

    private suspend fun months(size: MadeUp.Size, ai: Boolean): Play {
        val play = Play(ai = ai).also { played = it }
        withContext(Dispatchers.Default) {
            Fill.into(play.graph.db, MadeUp.data(size, play.clock.now()).copy(digests = emptyList()))
            if (!ai) play.graph.db.daoOf(Tables.setting).add(SettingRow(Settings.aiOn.key, Settings.aiOn.write(false)))
        }
        play.news()
        return play
    }

    @Test fun fourteenNightsNeverOpened() = runTest(timeout = 10.minutes) {
        val play = months(MadeUp.Size.SMALL, ai = false)
        val laid = play.counted().findings.size
        val days = (0 until 14).map { LocalDate.parse("2027-01-05").plusDays(it.toLong()) }

        for ((i, day) in days.withIndex()) {
            play.night()
            val morning = play.counted()
            assertEquals(days.take(i + 1).map { "$it" }, morning.daily.map { it.day })
            assertEquals(play.clock.at(day, LocalTime.of(5, 0)), morning.daily.last().builtAt, "built that night: $day")
            // Three days after the first digest, never opened, the catch-up takes over: one, the newest.
            val away = if (day >= LocalDate.parse("2027-01-08")) listOf("back-$day") else emptyList()
            assertEquals(away, morning.catchUps.map { it.id }, "catch-up on $day")
        }

        val end = play.counted()
        assertEquals(listOf("back-2027-01-18"), end.catchUps.map { it.id })
        assertTrue(end.findings.size > laid, "the nights found nothing")
        assertEquals(emptyList(), end.findings.filter { it.form != Form.FULL || it.shown != 0 }.map { "${it.id}: ${it.form} ${it.shown}" })
        assertEquals(emptyList(), end.topics.filter { it.state == TopicState.PAUSED }.map { it.title })
        assertEquals(emptyList(), end.spend.filter { it.inr > 0.0 || it.usd > 0.0 })
        assertEquals(14, end.nights.size)
        assertEquals(emptyList(), end.nights.filter { it.state == RunState.FAILED }.map { "${it.day}: ${it.error}" })
        assertEquals(emptyList(), end.faults)
        assertTrue(play.model.asked.isEmpty())
    }
}
