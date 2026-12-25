package dev.oneapp.data.work

import kotlin.test.assertFalse
import dev.oneapp.data.query.Sensitivity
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
import dev.oneapp.data.action.link
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PostsStepTest {
    @get:Rule val folder = TemporaryFolder()

    // 4 January 2027 is a Monday.
    private val clock = TestClock("2027-01-04T06:00")
    private val store: Store = memoryStore(clock)
    private val db = store.db
    private val day = 86_400_000L

    private val status = StatusBook(db, clock)
    private val http = Http(OkHttpClient.Builder().addInterceptor(FakeNet()).build(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private val keys = object : Keys { override fun get(name: KeyName): String? = null }
    private val maker by lazy { PostMaker(store, clock, AiDesk(http, keys, money, settings, store, folder.root, { true }), money, settings) }
    private val guard = PostGuard(store)
    private val step by lazy { PostsStep(store, settings, status, guard, maker) }

    @After fun close() = db.close()

    private suspend fun night(date: String) {
        clock.set("${date}T06:00")
        step.run(StepContext(date, clock.now() + 180_000, false, clock))
    }

    private suspend fun edit(block: suspend Store.Tx.() -> Unit) {
        store.write(By.ME, Action.EditNote("x", "")) { did = "Added a test row"; block() }
    }

    private suspend fun project(id: String, state: ProjectState = ProjectState.ACTIVE, since: Long = clock.now() - 30 * day) = edit {
        put(Tables.project, Project(id = id, title = "Photo book $id", state = state, stateSince = since, lastWorkAt = since, createdAt = since, updatedAt = since))
    }

    private suspend fun decision(id: String, choice: String = "Printly", at: Long = clock.now() - day, noteId: String? = null) = edit {
        put(Tables.decision, Decision(id = id, projectId = "p1", choice = choice, rejected = listOf("Inkhouse"), reason = "matte paper is cheaper",
            state = DecisionState.STANDS, decidedAt = at, noteId = noteId))
    }

    private suspend fun note(id: String, text: String, origin: NoteOrigin = NoteOrigin.TYPED, kind: UpdateKind = UpdateKind.NONE) = edit {
        put(Tables.note, Note(id = id, text = text, origin = origin, updateKind = kind, createdAt = clock.now() - 3_600_000, updatedAt = clock.now()))
    }

    private suspend fun idea(
        id: String, source: Pair<Kind, String>?, state: PostIdeaState = PostIdeaState.NEW, noteId: String? = null, age: Long = 0,
    ) = edit {
        val at = clock.now() - age * day
        put(Tables.postIdea, PostIdea(id = id, point = "A point", whyNow = "Now.", subject = "matte paper", state = state, noteId = noteId, createdAt = at))
        if (source != null) link(Kind.POST_IDEA to id, source, LinkRole.BASED_ON, By.APP)
    }

    private suspend fun row(id: String) = store.any(Tables.postIdea, id)!!
    private suspend fun tagNote(id: String, on: Boolean = true) = edit { put(Tables.note, get(Tables.note, id)!!.copy(sensitive = on)) }
    private suspend fun live() = db.postIdea().many(RoomRawQuery("SELECT * FROM post_idea WHERE deletedAt IS NULL"))
    private suspend fun logs() = db.logEntry().many(RoomRawQuery("SELECT * FROM log"))

    @Test fun afterASourceNoteIsTaggedTheCheckBinsItsIdea() = runBlocking<Unit> {
        note("n1", "Compared two printers")
        note("n2", "Something else")
        idea("a", Kind.NOTE to "n1")
        idea("b", Kind.NOTE to "n2")
        guard.check()
        assertNull(row("a").deletedAt)

        tagNote("n1")
        guard.check()

        assertNotNull(row("a").deletedAt)
        assertNull(row("b").deletedAt)
    }

    @Test fun aTaggedProjectOrSensitiveDecisionNoteBinsToo() = runBlocking<Unit> {
        project("p1")
        note("why", "The reason")
        decision("d1", noteId = "why")
        decision("d2")
        idea("a", Kind.DECISION to "d1")
        idea("b", Kind.DECISION to "d2")

        tagNote("why")
        guard.check()
        assertNotNull(row("a").deletedAt)
        assertNull(row("b").deletedAt)

        edit { put(Tables.project, get(Tables.project, "p1")!!.copy(sensitive = true)) }
        guard.check()
        assertNotNull(row("b").deletedAt)
    }

    @Test fun aKeptIdeasNoteIsTaggedOnceAndTheIdeaBinned() = runBlocking<Unit> {
        note("n1", "Compared two printers")
        note("kept", "A point", origin = NoteOrigin.POST_IDEA)
        idea("a", Kind.NOTE to "n1", PostIdeaState.KEPT, noteId = "kept")
        tagNote("n1")

        guard.check()
        guard.check()

        assertTrue(store.get(Tables.note, "kept")!!.sensitive)
        assertNotNull(row("a").deletedAt)
        assertEquals(1, logs().count { it.did == "Marked as sensitive" })
    }

    @Test fun aUsedIdeaStaysAndMyUntaggingOfItsNoteStands() = runBlocking<Unit> {
        note("n1", "Compared two printers")
        note("kept", "A point", origin = NoteOrigin.POST_IDEA)
        idea("a", Kind.NOTE to "n1", PostIdeaState.USED, noteId = "kept")
        tagNote("n1")
        guard.check()
        assertTrue(store.get(Tables.note, "kept")!!.sensitive)
        assertNull(row("a").deletedAt)

        tagNote("kept", on = false)
        guard.check()

        assertEquals(false, store.get(Tables.note, "kept")!!.sensitive)
    }

    @Test fun aTaskAndAProjectMadeFromAnIdeaAreSensitiveOnceItsSourceIs() = runBlocking<Unit> {
        note("n1", "Compared two printers")
        idea("a", Kind.NOTE to "n1", PostIdeaState.USED)
        project("made")
        edit {
            link(Kind.PROJECT to "made", Kind.POST_IDEA to "a", LinkRole.MADE_FROM, By.ME)
            put(Tables.task, Task(id = "t", text = "Write: A point", fromKind = Kind.POST_IDEA, fromId = "a", createdAt = now, updatedAt = now))
        }
        val sensitivity = Sensitivity(db)
        guard.check()
        assertFalse(sensitivity.of(Kind.TASK, "t"))
        assertFalse(sensitivity.of(Kind.PROJECT, "made"))

        tagNote("n1")
        guard.check()
        guard.check()

        assertTrue(sensitivity.of(Kind.TASK, "t"))
        assertTrue(sensitivity.of(Kind.PROJECT, "made"))
        assertEquals(1, logs().count { it.did == "Marked as sensitive" })
    }

    @Test fun aDeletedSourceBinsANewIdeaAndLeavesAKeptOne() = runBlocking<Unit> {
        note("n1", "Compared two printers")
        idea("a", Kind.NOTE to "n1")
        idea("b", Kind.NOTE to "n1", PostIdeaState.KEPT)

        edit { bin(Tables.note, get(Tables.note, "n1")!!) }
        guard.check()

        assertNotNull(row("a").deletedAt)
        assertNull(row("b").deletedAt)
    }

    @Test fun followingBinsAtOnce() = runBlocking<Unit> {
        note("n1", "Compared two printers")
        idea("a", Kind.NOTE to "n1")
        val scope = CoroutineScope(Dispatchers.Default)
        val following = guard.follow(store.changed, scope)
        val binned = async(start = CoroutineStart.UNDISPATCHED) { store.changed.first { "post_idea" in it } }

        tagNote("n1")
        withTimeout(10_000) { binned.await() }
        following.cancelAndJoin()

        assertNotNull(row("a").deletedAt)
    }

    @Test fun aNewIdeaEightDaysOldFadesAndAKeptOneStays() = runBlocking<Unit> {
        idea("old", null, age = 8)
        idea("week", null, age = 7)
        idea("kept", null, PostIdeaState.KEPT, age = 8)

        night("2027-01-04")

        assertEquals(PostIdeaState.FADED, row("old").state)
        assertEquals(PostIdeaState.NEW, row("week").state)
        assertEquals(PostIdeaState.KEPT, row("kept").state)
        assertTrue(logs().none { it.did.startsWith("Faded") })
    }

    @Test fun ideasAreMadeOnTuesdayAndFridayAndNotOnMonday() = runBlocking<Unit> {
        project("p1")
        decision("d1")
        night("2027-01-04")
        assertEquals(0, live().size)

        night("2027-01-05")
        assertEquals(1, live().size)
        assertTrue(db.postPlace().many(RoomRawQuery("SELECT * FROM post_place")).isNotEmpty())

        decision("d2", choice = "Drip line")
        night("2027-01-06")
        night("2027-01-07")
        assertEquals(1, live().size)
        night("2027-01-08")
        assertEquals(2, live().size)
    }

    @Test fun theMorningAfterAProjectWasFinishedItMakesIdeasOnAnyDay() = runBlocking<Unit> {
        project("p1")
        decision("d1")
        project("done", ProjectState.FINISHED, since = clock.now() - 3_600_000)

        // The decision (its reason) and the finished project each make one idea.
        val morning = setOf(
            "You decided Printly instead of Inkhouse because matte paper is cheaper. Someone choosing between them would like to know.",
            "You finished Photo book done. What it took, and what you'd do differently.",
        )
        night("2027-01-04")
        assertEquals(morning, live().map { it.point }.toSet())

        // Old news by now: only what happened since the last run counts.
        decision("d2", choice = "Drip line")
        night("2027-01-06")
        assertEquals(morning, live().map { it.point }.toSet())
    }

    @Test fun aTickedMilestoneOrAShippedNoteCountsAndOtherNotesDont() = runBlocking<Unit> {
        project("p1")
        night("2027-01-04")
        clock.forward(hours = 2)
        decision("d1", at = clock.now())
        note("n1", "Still unfinished")
        note("n2", "You finished the cover. What it took.", origin = NoteOrigin.POST_IDEA)
        note("n3", "Apple launched a printer", origin = NoteOrigin.SHARED)
        clock.forward(hours = 1)
        night("2027-01-06")
        assertEquals(0, live().size)

        clock.set("2027-01-06T20:00")
        edit { put(Tables.milestone, Milestone(id = "m", goalId = "g", title = "Proof", doneAt = clock.now())) }
        night("2027-01-07")
        assertEquals(1, live().size)

        clock.set("2027-01-09T20:00")
        decision("d2", choice = "Drip line")
        note("n4", "Shipped, at last.")
        night("2027-01-10")
        assertTrue(live().any { "Drip line" in it.point })
    }

    @Test fun twiceInANightOrCutOffAfterSavingAddsNothing() = runBlocking<Unit> {
        project("p1")
        (1..12).forEach { decision("d$it", choice = "Choice $it") }
        // Cut off: the ideas are saved, the step's mark is not.
        clock.set("2027-01-05T06:00")
        maker.make(null, By.APP)
        assertEquals(8, live().size)

        night("2027-01-05")
        night("2027-01-05")

        assertEquals(8, live().size)
    }

    @Test fun theDigestsSectionHoldsTheWaitingIdeas() = runBlocking<Unit> {
        assertNull(ideasSection(store, 0))
        idea("post:decision:1", null)
        idea("post:decision:2", null, PostIdeaState.KEPT)

        val part = ideasSection(store, clock.now() - day)!!

        assertEquals("Ideas for posts", part.title)
        assertEquals(listOf("post:decision:1"), part.entries.map { it.id })
    }
}
