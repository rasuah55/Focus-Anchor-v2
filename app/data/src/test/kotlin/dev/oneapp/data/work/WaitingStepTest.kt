package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlin.test.assertEquals

/** S1.5 · the night's "waiting" step: questions fade, the day before's AI line is written, and a second run changes nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WaitingStepTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-05T07:30")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val http = Http(OkHttpClient.Builder().addInterceptor(FakeNet()).build(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val keys = object : Keys { override fun get(name: KeyName): String? = null }
    private val money = MoneyBook(store, settings, Rates(http))
    private val desk by lazy { AiDesk(http, keys, money, settings, store, folder.root, { true }) }
    private val step by lazy { WaitingStep(store, settings, desk) }

    @After fun close() = store.db.close()

    private fun at(text: String): Long = LocalDateTime.parse(text).atZone(clock.zone()).toInstant().toEpochMilli()
    private val asked = Action.BuildDigest("2027-01-01")

    private suspend fun question(id: String, askedAt: String, state: AskState = AskState.WAITING, heldBy: String? = null) = store.quiet {
        val day = at(askedAt)
        put(Tables.ask, Ask(id = id, kind = AskKind.LINK, title = "Link $id", why = "Because", action = RowJson.encodeToString(Action.serializer(), asked),
            state = state, heldBy = heldBy, createdAt = day, fadesAt = day + 14 * DAY))
    }

    private suspend fun project(id: String, state: ProjectState) = store.write(By.ME, Action.AddProject("Photo book")) {
        did = "Added Photo book"
        put(Tables.project, Project(id = id, title = "Photo book", state = state, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
    }

    private suspend fun asks() = store.db.daoOf(Tables.ask).many(RoomRawQuery("SELECT * FROM ask ORDER BY id")).map { it.id to it.state }
    private suspend fun log() = store.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log ORDER BY at, rev"))

    @Test fun aFifteenDayOldQuestionFadesAndAThreeDayOldOneStays() = runBlocking {
        question("old", "2026-12-21T09:00")
        question("young", "2027-01-02T09:00")
        step.run("2027-01-05")
        assertEquals(listOf("old" to AskState.FADED, "young" to AskState.WAITING), asks())
    }

    @Test fun aSleepingProjectsQuestionIsHeldAndReturnsWhenItWakes() = runBlocking {
        project("p1", ProjectState.ASLEEP)
        question("held", "2026-12-01T09:00", state = AskState.HELD, heldBy = "p1")
        step.run("2027-01-05")
        assertEquals(listOf("held" to AskState.HELD), asks())
        store.write(By.ME, Action.SetProjectState("p1", ProjectState.ACTIVE)) {
            did = "Woke Photo book"
            put(Tables.project, get(Tables.project, "p1")!!.copy(state = ProjectState.ACTIVE))
        }
        step.run("2027-01-05")
        assertEquals(listOf("held" to AskState.WAITING), asks())
    }

    @Test fun aSecondRunChangesNothing() = runBlocking {
        project("p1", ProjectState.ASLEEP)
        question("old", "2026-12-21T09:00")
        question("held", "2026-12-01T09:00", state = AskState.HELD, heldBy = "p1")
        spend("2027-01-04T10:00", 1.5)
        step.run("2027-01-05")
        val afterFirst = asks() to log().map { it.did }
        step.run("2027-01-05")
        assertEquals(afterFirst, asks() to log().map { it.did })
    }

    @Test fun theDayBeforesAiLineIsWrittenButNotTodays() = runBlocking {
        spend("2027-01-04T10:00", 1.5)
        spend("2027-01-05T10:00", 9.0)
        step.run("2027-01-05")
        assertEquals(listOf("Asked AI 1 time, ₹1.50, 1 provider"), log().map { it.did })
    }

    private suspend fun spend(at: String, inr: Double) = store.quiet {
        put(Tables.spend, Spend(id = "s-$at", at = at(at), month = "2027-01", service = "openrouter:deepseek", job = "understand", units = 1,
            usd = 0.02, inr = inr))
    }

    private companion object { const val DAY = 86_400_000L }
}
