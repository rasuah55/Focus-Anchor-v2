package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.DigestBook
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.action.Ctx
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** C2.1 and C2.2 · money comes back, the cards of the last 14 days are written again once, and a second night does nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MoneyBackStepTest {
    private val clock = TestClock("2027-01-05T07:30")
    private val store = memoryStore(clock)
    private val net = FakeNet()
    private val status = StatusBook(store.db, clock)
    private val http = Http(net.client(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private val keys = object : Keys { override fun get(name: KeyName): String? = null }
    private val asked = mutableListOf<List<String>>()
    private var written = 20
    private val step = MoneyBackStep(store, settings, status, money) { ids -> asked += ids; written }

    @After fun close() = store.db.close()

    private val now get() = clock.now()
    private fun at(text: String): Long = LocalDateTime.parse(text).atZone(clock.zone()).toInstant().toEpochMilli()

    private suspend fun limit(inr: Int) = store.write(By.ME, Action.ChangeSetting(Settings.monthLimitInr.key, inr.toString())) {
        did = "Set the monthly limit"
        put(Tables.setting, SettingRow(Settings.monthLimitInr.key, inr.toString()))
    }

    private suspend fun spent(inr: Double) = store.quiet {
        put(Tables.spend, Spend(id = "spend-1", at = at("2027-01-03T10:00"), month = "2027-01", service = "openrouter:usual", job = "write_card",
            units = 1, usd = inr / 90, inr = inr))
    }

    private suspend fun finding(id: String, foundDaysAgo: Long = 2, importance: Double = 0.8, deadline: String? = null, by: WroteBy = WroteBy.RULES,
        state: FindingState = FindingState.NEW, reportedAt: Long? = null) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Gold $id", what = "Gold moved.", foundAt = now - foundDaysAgo * DAY_MS,
            deadline = deadline, importance = importance, by = by, state = state, reportedAt = reportedAt))
    }

    private suspend fun said() = status.get("money:said")?.detail
    private suspend fun memory() = status.get("moneyback")?.detail
    private suspend fun log() = store.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log ORDER BY at, rev"))
    private suspend fun wroteUp() = log().filter { it.did.startsWith("Wrote up") }

    // C2.2 · 30 findings, 25 matching: 20, every deadline among them
    @Test fun thirtyFindingsTwentyFiveMatchingGiveTwentyWithEveryDeadline() {
        val today = LocalDate.of(2027, 1, 5)
        val deadlined = (1..6).map { Finding(id = "d$it", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now - DAY_MS,
            deadline = "2027-01-${9 + it}", importance = 0.1) }
        val important = (1..19).map { Finding(id = "i$it", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now - 2 * DAY_MS, importance = 0.8) }
        val notMatching = listOf(
            Finding(id = "ai", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now, importance = 0.9, by = WroteBy.AI),
            Finding(id = "dismissed", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now, importance = 0.9, state = FindingState.DISMISSED),
            Finding(id = "old", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now - 20 * DAY_MS, importance = 0.9),
            Finding(id = "reported", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now, importance = 0.9, reportedAt = now),
            Finding(id = "passed", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now, importance = 0.1, deadline = "2027-01-01"),
        )
        val all = deadlined + important + notMatching
        assertEquals(30, all.size)
        val picked = toRedo(all, today, now)
        assertEquals(20, picked.size)
        assertEquals((1..6).map { "d$it" }, picked.take(6))
        assertTrue(picked.none { it in listOf("ai", "dismissed", "old", "reported", "passed") })
    }

    @Test fun anImportanceOfExactlySixTenthsCounts() {
        val f = Finding(id = "edge", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = now, importance = 0.6)
        assertEquals(listOf("edge"), toRedo(listOf(f), LocalDate.of(2027, 1, 5), now))
        assertEquals(emptyList(), toRedo(listOf(f.copy(importance = 0.59)), LocalDate.of(2027, 1, 5), now))
    }

    // C2.2 · the night after money ran low rewrites once; a second night does nothing
    @Test fun aSecondNightAfterMoneyIsBackDoesNothing() = runBlocking {
        limit(0)
        finding("f1", deadline = "2027-01-12"); finding("f2")
        step.run("2027-01-05")
        assertEquals("2027-01:NONE:2027-01-05", said())
        assertEquals("2027-01", memory())
        assertTrue(asked.isEmpty())

        spent(1200.0); limit(2000)
        step.run("2027-01-06")
        assertEquals("2027-01:CAREFUL:2027-01-06", said())
        assertEquals(listOf(listOf("f1", "f2")), asked)
        val line = wroteUp().single()
        assertEquals("Wrote up 20 findings now there's money again", line.did)
        assertEquals(Undo.NEVER, line.undo)
        assertNull(memory())

        step.run("2027-01-07")
        assertEquals(1, asked.size)
        assertEquals(1, wroteUp().size)
    }

    @Test fun noMoneyAtAllAsksNoAiAndKeepsTheMemory() = runBlocking {
        limit(0)
        finding("f1")
        step.run("2027-01-05")
        assertEquals("2027-01:NONE:2027-01-05", said())
        assertEquals("2027-01", memory())
        assertTrue(asked.isEmpty())
        assertTrue(wroteUp().isEmpty())
    }

    @Test fun aRunThatWritesNothingKeepsTheMemoryForTheNextNight() = runBlocking {
        limit(0)
        step.run("2027-01-05")
        spent(1200.0); limit(2000)
        finding("f1")
        written = 0
        step.run("2027-01-06")
        assertEquals("2027-01", memory())
        written = 1
        step.run("2027-01-07")
        assertNull(memory())
        assertEquals("Wrote up 1 finding now there's money again", wroteUp().single().did)
    }

    // money:said holds the one day Today shows the line: a later night of the same month and level leaves it
    @Test fun theDayTheLineWasSaidStays() = runBlocking {
        limit(0)
        step.run("2027-01-05")
        step.run("2027-01-09")
        assertEquals("2027-01:NONE:2027-01-05", said())
    }

    // C2.2 · money:said was TIGHT without a night having seen it, and the limit is raised
    @Test fun whatTodaySaidIsCaughtUpOnce() = runBlocking {
        status.ok("money:said", "2027-01:TIGHT:2027-01-05")
        finding("f1")
        step.run("2027-01-06")
        finding("f2")
        step.run("2027-01-07")
        assertEquals(listOf(listOf("f1")), asked)
        assertEquals(1, wroteUp().size)
    }

    // C2.1 · with limit 0 a note saves and a digest is built, with no request to openrouter.ai
    @Test fun withLimitNothingANoteSavesAndADigestIsBuilt() = runBlocking {
        limit(0)
        finding("f1")
        NoteActions().run(Action.AddNote("Buy film"), Ctx(store, By.ME, null))
        DigestBook(store).build("2027-01-05")
        step.run("2027-01-05")
        assertEquals(1, store.db.daoOf(Tables.note).many(RoomRawQuery("SELECT * FROM note")).size)
        assertEquals(1, store.db.daoOf(Tables.digest).many(RoomRawQuery("SELECT * FROM digest")).size)
        assertTrue(net.asked.none { it.url.host == "openrouter.ai" })
    }

    @Test fun withAiOffNothingIsDone() = runBlocking {
        store.write(By.ME, Action.ChangeSetting(Settings.aiOn.key, "false")) {
            did = "Turned AI off"
            put(Tables.setting, SettingRow(Settings.aiOn.key, "false"))
        }
        limit(0)
        step.run("2027-01-05")
        assertNull(said())
        assertTrue(asked.isEmpty())
    }
}
