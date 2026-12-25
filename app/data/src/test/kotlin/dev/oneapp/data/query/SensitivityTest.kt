package dev.oneapp.data.query

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.action.linkId
import dev.oneapp.data.memoryStore
import dev.oneapp.data.Store
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SensitivityTest {
    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val sensitivity = Sensitivity(store.db)
    private val now = clock.now()

    @After fun close() = store.db.close()

    private suspend fun <T : KeptRow> save(table: Table<T>, row: T) {
        store.write(By.ME, Action.EditNote("n1", "")) { did = "Added a test row"; put(table, row) }
    }

    private suspend fun <T : KeptRow> drop(table: Table<T>, row: T) {
        store.write(By.ME, Action.EditNote("n1", "")) { did = "Binned a test row"; bin(table, row) }
    }

    private suspend fun link(from: Pair<Kind, String>, to: Pair<Kind, String>, role: LinkRole, state: LinkState = LinkState.ACTIVE) {
        store.write(By.ME, Action.EditNote("n1", "")) {
            did = "Linked"
            put(Tables.link, Link(id = linkId(from.second, to.second, role), fromKind = from.first, fromId = from.second, toKind = to.first,
                toId = to.second, role = role, state = state, createdAt = now))
        }
    }

    private suspend fun project(id: String, tagged: Boolean) =
        save(Tables.project, Project(id = id, title = "Tax papers", stateSince = now, lastWorkAt = now, sensitive = tagged, createdAt = now, updatedAt = now))

    private suspend fun note(id: String, tagged: Boolean = false, aboutKind: Kind? = null, aboutId: String? = null) =
        save(Tables.note, Note(id = id, text = "a line", sensitive = tagged, aboutKind = aboutKind, aboutId = aboutId, createdAt = now, updatedAt = now))

    private suspend fun topic(id: String, tagged: Boolean, parent: String? = null) =
        save(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = "Gold", sentence = "gold", stateSince = now, sensitive = tagged,
            parentId = parent, createdAt = now, updatedAt = now))

    @Test fun aNoteFiledInATaggedProjectIsSensitiveAndNotAfterItIsUntagged(): Unit = runBlocking {
        project("p1", tagged = true)
        note("n1")
        link(Kind.NOTE to "n1", Kind.PROJECT to "p1", LinkRole.IN)
        assertTrue(sensitivity.of(Kind.NOTE, "n1"))
        project("p1", tagged = false)
        assertFalse(sensitivity.of(Kind.NOTE, "n1"))
    }

    @Test fun aNoteTaggedItselfIsSensitive(): Unit = runBlocking {
        note("n1", tagged = true)
        assertTrue(sensitivity.of(Kind.NOTE, "n1"))
        assertFalse(sensitivity.of(Kind.NOTE, "n2"), "a note that isn't there is not sensitive")
    }

    @Test fun aFindingOfATopicUnderATaggedAreaIsSensitive(): Unit = runBlocking {
        topic("area", tagged = true)
        topic("t1", tagged = false, parent = "area")
        save(Tables.finding, Finding(id = "f1", kind = FindingKind.NEWS, title = "Gold rises", what = "Gold rose.", foundAt = now, topicId = "t1"))
        assertTrue(sensitivity.of(Kind.FINDING, "f1"))
        topic("area", tagged = false)
        assertFalse(sensitivity.of(Kind.FINDING, "f1"))
    }

    @Test fun aBinnedTaggedProjectStillMakesItsNotesSensitive(): Unit = runBlocking {
        val tagged = Project(id = "p1", title = "Tax papers", stateSince = now, lastWorkAt = now, sensitive = true, createdAt = now, updatedAt = now)
        save(Tables.project, tagged)
        note("n1")
        link(Kind.NOTE to "n1", Kind.PROJECT to "p1", LinkRole.IN)
        drop(Tables.project, tagged)
        assertTrue(sensitivity.of(Kind.NOTE, "n1"))
    }

    @Test fun aTopicUnderATaggedAreaThroughSeveralLevelsIsSensitive(): Unit = runBlocking {
        topic("area", tagged = true)
        topic("mid", tagged = false, parent = "area")
        topic("leaf", tagged = false, parent = "mid")
        assertTrue(sensitivity.of(Kind.TOPIC, "leaf"))
        assertTrue(sensitivity.of(Kind.TOPIC, "area"))
    }

    @Test fun aParentCycleEndsInsteadOfLooping(): Unit = runBlocking {
        topic("a", tagged = false, parent = "b")
        topic("b", tagged = false, parent = "a")
        assertFalse(sensitivity.of(Kind.TOPIC, "a"))
    }

    @Test fun theThingsOfATaggedProjectAreSensitive(): Unit = runBlocking {
        project("p1", tagged = true)
        save(Tables.task, Task(id = "k1", text = "Send form", projectId = "p1", createdAt = now, updatedAt = now))
        save(Tables.decision, Decision(id = "d1", projectId = "p1", choice = "Pay by cheque", decidedAt = now))
        save(Tables.timer, Timer(id = "m1", kind = TimerKind.WORK, label = "Work", projectId = "p1", createdAt = now))
        save(Tables.timeEntry, TimeEntry(id = "e1", projectId = "p1", day = "2027-01-04", minutes = 20, createdAt = now))
        assertTrue(sensitivity.of(Kind.TASK, "k1"))
        assertTrue(sensitivity.of(Kind.DECISION, "d1"))
        assertTrue(sensitivity.of(Kind.TIMER, "m1"))
        assertTrue(sensitivity.of(Kind.TIME_ENTRY, "e1"))
    }

    @Test fun aTaskMadeFromATaggedNoteIsSensitive(): Unit = runBlocking {
        note("n1", tagged = true)
        save(Tables.task, Task(id = "k2", text = "Call the bank", fromKind = Kind.NOTE, fromId = "n1", createdAt = now, updatedAt = now))
        assertTrue(sensitivity.of(Kind.TASK, "k2"))
    }

    @Test fun aPhotoAndASavedPageOfATaggedNoteAreSensitive(): Unit = runBlocking {
        note("n1", tagged = true)
        save(Tables.photo, Photo(id = "ph1", noteId = "n1", sha = "abc", ext = "jpg", createdAt = now))
        save(Tables.page, Page(id = "pg1", url = "https://example.org/a", canonicalUrl = "https://example.org/a"))
        link(Kind.NOTE to "n1", Kind.PAGE to "pg1", LinkRole.HAS_PAGE)
        assertTrue(sensitivity.of(Kind.PHOTO, "ph1"))
        assertTrue(sensitivity.of(Kind.PAGE, "pg1"))
    }

    @Test fun aNoteAboutATaggedProjectIsSensitive(): Unit = runBlocking {
        project("p1", tagged = true)
        note("n2", aboutKind = Kind.PROJECT, aboutId = "p1")
        assertTrue(sensitivity.of(Kind.NOTE, "n2"))
    }

    @Test fun aFindingThatHelpsATaggedProjectIsSensitive(): Unit = runBlocking {
        project("p1", tagged = true)
        save(Tables.finding, Finding(id = "f2", kind = FindingKind.NEWS, title = "Tax change", what = "Rules moved.", foundAt = now))
        link(Kind.FINDING to "f2", Kind.PROJECT to "p1", LinkRole.HELPS)
        assertTrue(sensitivity.of(Kind.FINDING, "f2"))
    }

    @Test fun aStepOfASensitiveTaskAndATimerOnItAreSensitive(): Unit = runBlocking {
        note("n1", tagged = true)
        save(Tables.task, Task(id = "k1", text = "Call the bank", fromKind = Kind.NOTE, fromId = "n1", createdAt = now, updatedAt = now))
        save(Tables.task, Task(id = "k2", text = "Find the number", parentId = "k1", createdAt = now, updatedAt = now))
        save(Tables.timer, Timer(id = "m1", kind = TimerKind.WORK, label = "Work", targetKind = Kind.TASK, targetId = "k2", createdAt = now))
        assertTrue(sensitivity.of(Kind.TASK, "k2"))
        assertTrue(sensitivity.of(Kind.TIMER, "m1"))
    }

    @Test fun anAnswerThatUsedASensitiveNoteIsSensitive(): Unit = runBlocking {
        note("n1", tagged = true)
        note("n2")
        save(Tables.chatTurn, ChatTurn(id = "c1", askedAt = now, question = "q", answer = "a", sources = listOf(AnswerSource("a note", Kind.NOTE, "n1"))))
        save(Tables.chatTurn, ChatTurn(id = "c2", askedAt = now, question = "q", answer = "a", sources = listOf(AnswerSource("a note", Kind.NOTE, "n2"))))
        assertTrue(sensitivity.of(Kind.CHAT_TURN, "c1"))
        assertFalse(sensitivity.of(Kind.CHAT_TURN, "c2"))
    }

    @Test fun aKindThatIsNeverTaggedIsNotSensitive(): Unit = runBlocking {
        project("p1", tagged = true)
        assertFalse(sensitivity.of(Kind.POST_IDEA, "x"))
        assertFalse(sensitivity.of(Kind.GOAL, "x"))
        assertFalse(sensitivity.of(Kind.SOURCE, "x"))
        assertEquals(false, sensitivity.of(Kind.TASK, "nothing-here"))
    }

    @Test fun aGoalAndItsMilestonesAreSensitiveWhenWhatItWasMadeFromIs(): Unit = runBlocking {
        note("n1")
        save(Tables.goal, Goal(id = "g1", title = "Clear the debt", createdAt = now, updatedAt = now))
        save(Tables.milestone, Milestone(id = "m1", goalId = "g1", title = "Half paid", position = 0))
        link(Kind.GOAL to "g1", Kind.NOTE to "n1", LinkRole.MADE_FROM)
        assertFalse(sensitivity.of(Kind.GOAL, "g1"))
        note("n1", tagged = true)
        assertTrue(sensitivity.of(Kind.GOAL, "g1"))
        assertTrue(sensitivity.of(Kind.MILESTONE, "m1"))
    }

    @Test fun aHabitUnderATaggedProjectAndASubjectForItAreSensitive(): Unit = runBlocking {
        project("p1", tagged = true)
        save(Tables.habit, Habit(id = "h1", title = "Sort receipts", createdOn = "2026-12-01"))
        save(Tables.studySubject, StudySubject(id = "s1", title = "Tax rules", forKind = Kind.PROJECT, forId = "p1", createdAt = now))
        assertFalse(sensitivity.of(Kind.HABIT, "h1"))
        link(Kind.HABIT to "h1", Kind.PROJECT to "p1", LinkRole.UNDER)
        assertTrue(sensitivity.of(Kind.HABIT, "h1"))
        assertTrue(sensitivity.of(Kind.STUDY_SUBJECT, "s1"))
    }
}
