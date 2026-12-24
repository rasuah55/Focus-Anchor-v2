package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import dev.oneapp.data.work.MadeIdeas
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PostActionsTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private var asked: Pair<String?, By>? = null
    private var made = MadeIdeas(emptyList(), null)
    private val runner = ActionRunner(store, listOf(PostActions { about, by -> asked = about to by; made }, CommonActions()))

    @After fun close() = db.close()

    private suspend fun seeded() = runner.run(Action.SuggestPosts())

    private suspend fun livePlaces(): List<PostPlace> = db.postPlace().many(RoomRawQuery("SELECT * FROM post_place WHERE deletedAt IS NULL ORDER BY position"))

    private suspend fun logEntries(): List<LogEntry> = db.logEntry().many(RoomRawQuery("SELECT * FROM log"))

    private suspend fun idea(id: String, state: PostIdeaState = PostIdeaState.NEW, fits: List<PostFit> = emptyList(), point: String = "Balcony planters", whyNow: String = "Spring is here.") =
        store.write(By.APP, Action.SuggestPosts()) {
            did = "Came up with an idea for posts"
            put(Tables.postIdea, PostIdea(id = id, point = point, whyNow = whyNow, fits = fits, subject = "plants", state = state, createdAt = 0))
        }

    private val substack = PostFit("place-substack", "The whole argument, starting with why it matters to you.", "800 to 1,500 words")
    private val linkedIn = PostFit("place-linkedin", "", "under 3,000 characters")

    private fun notesFromIdeas(notes: List<Note>) = notes.filter { it.origin == NoteOrigin.POST_IDEA }

    // ---- SuggestPosts: the maker does the work, the handler says what came out

    @Test fun suggestingHandsOverToTheMakerAndSaysWhatCameOut() = runTest {
        made = MadeIdeas(listOf("idea-1", "idea-2"), "log-1")
        val out = runner.run(Action.SuggestPosts("plants"), by = By.AI)
        assertEquals("Came up with 2 ideas for posts", out.line)
        assertEquals("log-1", out.logId)
        assertEquals(listOf("idea-1", "idea-2"), out.ids)
        assertEquals("plants" to By.AI, asked)
    }

    @Test fun oneIdeaIsSingular() = runTest {
        made = MadeIdeas(listOf("idea-1"), null)
        assertEquals("Came up with 1 idea for posts", runner.run(Action.SuggestPosts()).line)
    }

    @Test fun noIdeasSayWhatIsMissing() = runTest {
        assertEquals("Nothing new worth posting about this week.", runner.run(Action.SuggestPosts()).line)
        assertEquals("Nothing on plants to build an idea on yet.", runner.run(Action.SuggestPosts("plants")).line)
    }

    // ---- seeding the usual places (A2.2)

    @Test fun theUsualPlacesAreAddedOnceAndTheNewsletterStartsOff() = runTest {
        seeded()
        val live = livePlaces()
        assertEquals(9, live.size)
        assertEquals(false, live.single { it.id == "place-newsletter" }.on)
        assertEquals(listOf("Added the usual places for posts"), logEntries().map { it.did })
        assertEquals(Undo.NEVER, logEntries().single().undo)
    }

    @Test fun aSecondRunAddsNothingAndLogsNothing() = runTest {
        seeded(); seeded()
        assertEquals(9, livePlaces().size)
        assertEquals(1, logEntries().size)
    }

    @Test fun aRemovedStartingPlaceStaysGoneAfterTheNextRun() = runTest {
        seeded()
        val out = runner.run(Action.Delete(Kind.POST_PLACE, "place-tweet"))
        assertEquals("Deleted a place for posts", out.line)
        seeded()
        assertNull(store.get(Tables.postPlace, "place-tweet"))
        assertEquals(8, livePlaces().size)
    }

    @Test fun binnedPlacesCountSoNothingIsSeededAgain() = runTest {
        seeded()
        for (p in livePlaces()) runner.run(Action.Delete(Kind.POST_PLACE, p.id))
        seeded()
        assertEquals(0, livePlaces().size)
        assertEquals(1, logEntries().count { it.did == "Added the usual places for posts" })
    }

    @Test fun deletingAPlaceCanBeUndone() = runTest {
        seeded()
        val out = runner.run(Action.Delete(Kind.POST_PLACE, "place-substack"))
        runner.run(Action.UndoEntry(out.logId!!))
        assertNotNull(store.get(Tables.postPlace, "place-substack"))
    }

    // ---- SetPostIdea (A1.3)

    @Test fun keepingMakesOneNoteWithThePointTheWhyAndEachPlace() = runTest {
        seeded()
        idea("i1", fits = listOf(substack, linkedIn))
        val out = runner.run(Action.SetPostIdea("i1", PostIdeaState.KEPT))
        assertEquals("Kept an idea for a post", out.line)
        assertNotNull(out.logId)
        val noteId = Ids.from("postnote|i1")
        val note = assertNotNull(store.get(Tables.note, noteId))
        assertEquals(
            "Balcony planters\nSpring is here.\nSubstack essay · 800 to 1,500 words: The whole argument, starting with why it matters to you.\nLinkedIn post · under 3,000 characters",
            note.text,
        )
        assertEquals(NoteOrigin.POST_IDEA, note.origin)
        assertEquals(Filing.BY_ME, note.filing)
        val kept = assertNotNull(store.get(Tables.postIdea, "i1"))
        assertEquals(PostIdeaState.KEPT, kept.state)
        assertEquals(noteId, kept.noteId)
        assertEquals(clock.now(), kept.decidedAt)
        assertNotNull(store.get(Tables.link, linkId(noteId, "i1", LinkRole.MADE_FROM)))
    }

    @Test fun keepingTwiceGivesOneNote() = runTest {
        seeded()
        idea("i1", fits = listOf(substack))
        runner.run(Action.SetPostIdea("i1", PostIdeaState.KEPT))
        val again = runner.run(Action.SetPostIdea("i1", PostIdeaState.KEPT))
        assertNull(again.logId)
        assertEquals(1, notesFromIdeas(db.note().many(RoomRawQuery("SELECT * FROM note"))).size)
    }

    @Test fun undoingAKeepBinsTheNoteAndKeepingAgainGivesTheSameNote() = runTest {
        seeded()
        idea("i1", fits = listOf(substack))
        val noteId = Ids.from("postnote|i1")
        val kept = runner.run(Action.SetPostIdea("i1", PostIdeaState.KEPT))
        runner.run(Action.UndoEntry(kept.logId!!))
        assertNull(store.get(Tables.note, noteId))
        assertNull(store.get(Tables.link, linkId(noteId, "i1", LinkRole.MADE_FROM)))
        val back = assertNotNull(store.get(Tables.postIdea, "i1"))
        assertEquals(PostIdeaState.NEW, back.state)
        assertNull(back.noteId)
        assertNull(back.decidedAt)

        runner.run(Action.SetPostIdea("i1", PostIdeaState.KEPT))
        assertNotNull(store.get(Tables.note, noteId))
        assertEquals(1, notesFromIdeas(db.note().many(RoomRawQuery("SELECT * FROM note"))).size)
    }

    @Test fun aNoteWithNoAngleHasNoColonAfterTheShape() = runTest {
        seeded()
        idea("i1", fits = listOf(linkedIn))
        runner.run(Action.SetPostIdea("i1", PostIdeaState.KEPT))
        assertEquals("Balcony planters\nSpring is here.\nLinkedIn post · under 3,000 characters", store.get(Tables.note, Ids.from("postnote|i1"))!!.text)
    }

    @Test fun usedTurnedDownFadedAndNewEachSetTheStateAndItsLine() = runTest {
        seeded()
        idea("i1")
        val used = runner.run(Action.SetPostIdea("i1", PostIdeaState.USED))
        assertEquals("Marked as used", used.line)
        assertEquals(PostIdeaState.USED, store.get(Tables.postIdea, "i1")!!.state)
        assertEquals(clock.now(), store.get(Tables.postIdea, "i1")!!.decidedAt)
        assertNull(store.get(Tables.note, Ids.from("postnote|i1")))
        runner.run(Action.UndoEntry(used.logId!!))
        assertEquals(PostIdeaState.NEW, store.get(Tables.postIdea, "i1")!!.state)

        assertEquals("Turned down an idea", runner.run(Action.SetPostIdea("i1", PostIdeaState.TURNED_DOWN)).line)
        assertEquals(PostIdeaState.TURNED_DOWN, store.get(Tables.postIdea, "i1")!!.state)

        clock.forward(days = 1)
        idea("i2")
        val faded = runner.run(Action.SetPostIdea("i2", PostIdeaState.FADED))
        assertEquals("Faded an idea", faded.line)
        assertEquals(PostIdeaState.FADED, store.get(Tables.postIdea, "i2")!!.state)
        assertNull(store.get(Tables.postIdea, "i2")!!.decidedAt)

        assertEquals("Brought an idea back", runner.run(Action.SetPostIdea("i2", PostIdeaState.NEW)).line)
        assertEquals(PostIdeaState.NEW, store.get(Tables.postIdea, "i2")!!.state)
    }

    @Test fun settingTheStateAgainWritesNothing() = runTest {
        seeded()
        idea("i1")
        runner.run(Action.SetPostIdea("i1", PostIdeaState.USED))
        val decided = store.get(Tables.postIdea, "i1")!!.decidedAt
        clock.forward(days = 2)
        val again = runner.run(Action.SetPostIdea("i1", PostIdeaState.USED))
        assertNull(again.logId)
        assertEquals(decided, store.get(Tables.postIdea, "i1")!!.decidedAt)
        assertEquals(3, logEntries().size)
    }

    @Test fun aMissingOrDeletedIdeaIsGone() = runTest {
        seeded()
        val missing = assertFailsWith<CantDo> { runner.run(Action.SetPostIdea("nope", PostIdeaState.KEPT)) }
        assertEquals("That idea is gone.", missing.message)
        idea("i9")
        store.write(By.ME, Action.Delete(Kind.POST_IDEA, "i9")) { did = "Deleted an idea"; bin(Tables.postIdea, any(Tables.postIdea, "i9")!!) }
        val deleted = assertFailsWith<CantDo> { runner.run(Action.SetPostIdea("i9", PostIdeaState.USED)) }
        assertEquals("That idea is gone.", deleted.message)
    }

    // ---- SetPostPlace (A2.2)

    @Test fun aBlankNameOrFormatIsRefused() = runTest {
        seeded()
        assertEquals("Give it a name and a format.", assertFailsWith<CantDo> { runner.run(Action.SetPostPlace(name = "  ", format = "essay")) }.message)
        assertEquals("Give it a name and a format.", assertFailsWith<CantDo> { runner.run(Action.SetPostPlace(name = "Zine", format = "")) }.message)
    }

    @Test fun aNewPlaceIsTrimmedCutAndTakesTheNeedsAndShapeOfItsFormat() = runTest {
        seeded()
        val out = runner.run(Action.SetPostPlace(name = "   Balcony plants with a very long name that is cut   ", format = " essay ",
            account = "  balcony  ", subjects = listOf(" plants ", " "), shape = ""))
        assertEquals("Added a place for posts", out.line)
        val place = assertNotNull(store.get(Tables.postPlace, out.ids.single()))
        assertEquals("Balcony plants with a very long name tha", place.name)
        assertEquals("essay", place.format)
        assertEquals("balcony", place.account)
        assertEquals(listOf("plants"), place.subjects)
        assertEquals(listOf("steps", "story", "opinion"), place.needs)
        assertEquals("800 to 1,500 words", place.shape)
        assertTrue(place.on)
    }

    @Test fun aNewPlaceGoesBeforeLinkedInAndPushesItAndTheOnesAfterIt() = runTest {
        seeded()
        val out = runner.run(Action.SetPostPlace(name = "Forum", format = "thread post", shape = "a short list"))
        assertEquals(8, store.get(Tables.postPlace, out.ids.single())!!.position)
        assertEquals(9, store.get(Tables.postPlace, "place-linkedin")!!.position)
        assertEquals(7, store.get(Tables.postPlace, "place-newsletter")!!.position)
        assertEquals(listOf("opinion", "story"), store.get(Tables.postPlace, out.ids.single())!!.needs)
        assertEquals(10, livePlaces().size)
    }

    @Test fun aNewPlaceWithAnUnknownFormatGetsTheDefaultNeeds() = runTest {
        seeded()
        val out = runner.run(Action.SetPostPlace(name = "Zine", format = "zine", shape = "a folded page"))
        val place = store.get(Tables.postPlace, out.ids.single())!!
        assertEquals(listOf("opinion", "story"), place.needs)
        assertEquals("a folded page", place.shape)
    }

    @Test fun aNewPlaceWithoutLinkedInGoesLast() = runTest {
        seeded()
        runner.run(Action.Delete(Kind.POST_PLACE, "place-linkedin"))
        val out = runner.run(Action.SetPostPlace(name = "Zine", format = "zine", shape = "a folded page"))
        assertEquals(9, store.get(Tables.postPlace, out.ids.single())!!.position)
    }

    @Test fun editingKeepsPositionAndNeedsUnlessTheFormatChanges() = runTest {
        seeded()
        val thread = store.get(Tables.postPlace, "place-thread")!!
        val edited = runner.run(Action.SetPostPlace(placeId = "place-thread", name = "X thread", format = "thread", shape = "", on = false))
        assertEquals("Changed a place for posts", edited.line)
        val kept = store.get(Tables.postPlace, "place-thread")!!
        assertEquals("X thread", kept.name)
        assertEquals(thread.position, kept.position)
        assertEquals(thread.needs, kept.needs)
        assertEquals(thread.shape, kept.shape)
        assertEquals(false, kept.on)

        runner.run(Action.SetPostPlace(placeId = "place-thread", name = "X thread", format = "tweet", on = false))
        assertEquals(listOf("opinion", "number"), store.get(Tables.postPlace, "place-thread")!!.needs)
    }

    @Test fun nothingChangedWritesNothing() = runTest {
        seeded()
        val same = store.get(Tables.postPlace, "place-medium")!!
        val out = runner.run(Action.SetPostPlace(placeId = "place-medium", name = same.name, format = same.format, shape = same.shape, on = same.on))
        assertNull(out.logId)
        assertEquals(1, logEntries().size)
    }

    @Test fun aPlaceThatIsGoneIsRefused() = runTest {
        seeded()
        val e = assertFailsWith<CantDo> { runner.run(Action.SetPostPlace(placeId = "nope", name = "Zine", format = "zine")) }
        assertEquals("That place is gone.", e.message)
    }

    @Test fun undoingANewPlaceRemovesItAndPutsTheOthersBack() = runTest {
        seeded()
        val out = runner.run(Action.SetPostPlace(name = "Forum", format = "thread post", shape = "a short list"))
        runner.run(Action.UndoEntry(out.logId!!))
        assertNull(store.get(Tables.postPlace, out.ids.single()))
        assertEquals(8, store.get(Tables.postPlace, "place-linkedin")!!.position)
    }
}
