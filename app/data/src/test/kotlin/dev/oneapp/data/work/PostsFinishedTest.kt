package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.notes.noteKind
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.signal
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.PostMaterial
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What was brought to an end becomes an idea: projects, milestones, "shipped"; and read is not saved. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PostsFinishedTest {
    @get:Rule val folder = TemporaryFolder()

    // 4 January 2027 is a Monday, so only something finished makes ideas.
    private val clock = TestClock("2027-01-04T06:00")
    private val store: Store = memoryStore(clock)
    private val db = store.db
    private val day = 86_400_000L
    private val HOUR = 3_600_000L
    private val now = clock.now()

    private val status = StatusBook(db, clock)
    private val http = Http(OkHttpClient.Builder().addInterceptor(FakeNet()).build(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private val keys = object : Keys { override fun get(name: KeyName): String? = null }
    private val maker by lazy { PostMaker(store, clock, AiDesk(http, keys, money, settings, store, folder.root, { true }), money, settings) }
    private val guard = PostGuard(store)
    private val step by lazy { PostsStep(store, settings, status, guard, maker) }
    private val material = PostMaterial(db, clock)

    @After fun close() = db.close()

    private suspend fun night(day: String = "2027-01-04") = step.run(StepContext(day, clock.now() + 180_000, false, clock))

    private suspend fun edit(block: suspend Store.Tx.() -> Unit) {
        store.write(By.ME, Action.EditNote("x", "")) { did = "Added a test row"; block() }
    }

    private suspend fun note(text: String) = edit {
        put(Tables.note, Note(id = "n", text = text, updateKind = noteKind(text), createdAt = now - 3_600_000, updatedAt = now))
    }

    private suspend fun project(id: String, since: Long, tagged: Boolean = false) = edit {
        put(Tables.project, Project(id = id, title = "Photo book $id", state = ProjectState.FINISHED, stateSince = since, lastWorkAt = since,
            sensitive = tagged, createdAt = since, updatedAt = since))
    }

    private suspend fun ideas() = db.postIdea().many(RoomRawQuery("SELECT * FROM post_idea WHERE deletedAt IS NULL"))

    @Test fun shippedGivesAnIdeaThatNight() = runBlocking<Unit> {
        note("Shipped the invoice tool")
        night()
        assertEquals("You finished Shipped the invoice tool. What it took, and what you'd do differently.", ideas().single().point)
    }

    @Test fun neverShippedGivesNone() = runBlocking<Unit> {
        note("I never shipped it")
        night()
        assertEquals(emptyList(), ideas())
    }

    @Test fun aFinishedProjectGivesAnIdeaWithItsNameAndItsRowUnderBasedOn() = runBlocking<Unit> {
        project("one", now - HOUR)
        night()
        val idea = ideas().single()
        assertEquals("You finished Photo book one. What it took, and what you'd do differently.", idea.point)
        val source = db.postQueries().sources("").first().single()
        assertEquals(Triple(Kind.PROJECT, "Photo book one", now - HOUR), Triple(source.kind, source.title, source.at))
    }

    @Test fun projectsAndMilestonesOfFourteenDaysCountAndOlderOrTaggedOnesDoNot() = runBlocking<Unit> {
        project("in", now - 13 * day)
        project("old", now - 15 * day)
        project("tagged", now - day, tagged = true)
        edit {
            put(Tables.goal, Goal(id = "g", title = "Make a book", createdAt = now, updatedAt = now))
            put(Tables.milestone, Milestone(id = "m", goalId = "g", title = "Proofs printed", doneAt = now - 13 * day))
            put(Tables.milestone, Milestone(id = "older", goalId = "g", title = "Paper chosen", doneAt = now - 15 * day))
            put(Tables.milestone, Milestone(id = "open", goalId = "g", title = "Cover"))
        }
        assertEquals(setOf("in", "m"), material.gather(now - 7 * day, null).map { it.id }.toSet())
        assertEquals(listOf("m"), material.gather(now - 90 * day, "Make a book").filter { it.kind == Kind.MILESTONE && it.id == "m" }.map { it.id })
        // A Tuesday, so the night makes ideas even though nothing finished in its last day.
        night("2027-01-05")
        val source = db.postQueries().sources("").first().first { it.kind == Kind.MILESTONE }
        assertEquals("Proofs printed", source.title)
    }

    @Test fun deletingAMilestoneBinsItsIdea() = runBlocking<Unit> {
        edit {
            put(Tables.goal, Goal(id = "g", title = "Make a book", createdAt = now, updatedAt = now))
            put(Tables.milestone, Milestone(id = "m", goalId = "g", title = "Proofs printed", doneAt = now - HOUR))
        }
        night()
        assertNull(ideas().single().deletedAt)
        edit { bin(Tables.milestone, get(Tables.milestone, "m")!!) }
        guard.check()
        assertEquals(emptyList(), ideas())
    }

    @Test fun openedOnlyIsReadAndSavedLongAgoStaysSaved() = runBlocking<Unit> {
        edit {
            for (id in listOf("read", "saved")) {
                put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = id, what = "w", foundAt = now - 40 * day, openedAt = now - day))
            }
            signal(SignalKind.SAVED, Kind.FINDING to "saved")
        }
        clock.set("2027-01-20T06:00")
        edit { put(Tables.finding, get(Tables.finding, "saved")!!.copy(openedAt = clock.now() - day)) }
        edit { put(Tables.finding, get(Tables.finding, "read")!!.copy(openedAt = clock.now() - day)) }
        val found = material.gather(clock.now() - 7 * day, null).associateBy { it.id }
        assertEquals(true, found.getValue("read").readOnly)
        assertEquals(false, found.getValue("saved").readOnly)
        assertEquals(clock.dayOf(now), found.getValue("saved").day)
    }
}
