package dev.oneapp.data.query

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppQueriesTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val q = db.appQueries()

    @After fun close() = db.close()

    private suspend fun project(id: String, lastWorkAt: Long, state: ProjectState = ProjectState.ACTIVE, deletedAt: Long? = null) =
        db.project().add(Project(id = id, title = "Project $id", state = state, stateSince = 0, lastWorkAt = lastWorkAt, createdAt = 0, updatedAt = 0, deletedAt = deletedAt))

    @Test fun theLaterWorkedProjectReturnsAndBinnedNeverDoes() = runTest {
        project("p1", lastWorkAt = 100)
        project("p2", lastWorkAt = 200)
        project("p3", lastWorkAt = 300, deletedAt = 5)
        project("p4", lastWorkAt = 400, state = ProjectState.FINISHED)
        assertEquals("p2", q.resumeProject("").first()!!.id)
        assertEquals("p1", q.resumeProject("p2").first()!!.id)
    }

    @Test fun onlyTheNewestNoteFirstLineIsLeftOff() = runTest {
        project("p1", lastWorkAt = 100)
        db.note().add(Note(id = "n1", text = "Old first line\nold rest", createdAt = 1, updatedAt = 1))
        db.note().add(Note(id = "n2", text = "New first line\nrest", createdAt = 2, updatedAt = 2))
        db.note().add(Note(id = "n3", text = "Binned newest", createdAt = 3, updatedAt = 3, deletedAt = 9))
        listOf("n1", "n2", "n3").forEach { id ->
            db.link().add(Link(id = "l-$id", fromKind = Kind.NOTE, fromId = id, toKind = Kind.PROJECT, toId = "p1", role = LinkRole.IN, createdAt = 1))
        }
        val row = q.resumeProject("").first()!!
        assertEquals("New first line", row.leftOff)
        assertEquals("Project p1", row.title)
        assertNull(row.nextStep)
    }

    @Test fun noProjectGivesNull() = runTest {
        project("p1", lastWorkAt = 100, state = ProjectState.DROPPED)
        assertNull(q.resumeProject("").first())
    }

    @Test fun theNewestDigestOfEitherKindIsKeptAndBinnedNeverIs() = runTest {
        db.digest().add(Digest(id = "2026-12-22", kind = DigestKind.DAILY, day = "2026-12-22", builtAt = 10, standing = "A"))
        db.digest().add(Digest(id = "back-2026-12-23", kind = DigestKind.CATCH_UP, day = "2026-12-23", builtAt = 20, standing = "B"))
        db.digest().add(Digest(id = "2026-12-24", kind = DigestKind.DAILY, day = "2026-12-24", builtAt = 30, standing = "C", deletedAt = 5))
        assertEquals("back-2026-12-23", q.newestDigest().first()!!.id)
    }

    @Test fun aRunningOrPausedCountdownOrWorkTimerIsReturned() = runTest {
        db.timer().add(Timer(id = "t1", kind = TimerKind.REMINDER, label = "Remind", state = TimerState.RUNNING, createdAt = 1))
        db.timer().add(Timer(id = "t2", kind = TimerKind.COUNTDOWN, label = "Old", state = TimerState.DONE, createdAt = 2, startedAt = 50))
        db.timer().add(Timer(id = "t3", kind = TimerKind.WORK, label = "Work", state = TimerState.PAUSED, createdAt = 3, startedAt = 40))
        db.timer().add(Timer(id = "t4", kind = TimerKind.COUNTDOWN, label = "Binned", state = TimerState.RUNNING, createdAt = 4, startedAt = 60, deletedAt = 7))
        assertEquals("t3", q.runningTimer().first()!!.id)
    }

    @Test fun partCountsLeaveOutBinnedRows() = runTest {
        db.goal().add(Goal(id = "g1", title = "Goal", createdAt = 1, updatedAt = 1))
        db.goal().add(Goal(id = "g2", title = "Binned", createdAt = 1, updatedAt = 1, deletedAt = 3))
        db.habit().add(Habit(id = "h1", title = "Walk", createdOn = "2026-12-01"))
        db.studySubject().add(StudySubject(id = "s1", title = "Maths", createdAt = 1))
        db.studySubject().add(StudySubject(id = "s2", title = "Binned", createdAt = 1, deletedAt = 3))
        db.postIdea().add(PostIdea(id = "i1", point = "Point", whyNow = "Now", subject = "Gold", createdAt = 1))
        db.opportunity().add(Opportunity(id = "o1", oppKind = OppKind.WORK))
        db.opportunity().add(Opportunity(id = "o2", oppKind = OppKind.EVENT, deletedAt = 3))
        db.topic().add(Topic(id = "t1", kind = TopicKind.OPPORTUNITY, title = "Grants", sentence = "grants", stateSince = 0, createdAt = 0, updatedAt = 0))
        assertEquals(PartCounts(goals = 1, habits = 1, subjects = 1, ideas = 1, opportunities = 2), q.partCounts().first())
    }

    @Test fun standingCountsAreTakenFromToday() = runTest {
        val today = "2026-12-23"
        db.task().add(Task(id = "k1", text = "Today", dueOn = "2026-12-23", createdAt = 1, updatedAt = 1))
        db.task().add(Task(id = "k2", text = "Tomorrow", dueOn = "2026-12-24", createdAt = 1, updatedAt = 1))
        db.task().add(Task(id = "k3", text = "Friday", dueOn = "2026-12-30", createdAt = 1, updatedAt = 1))
        db.task().add(Task(id = "k4", text = "Too far", dueOn = "2027-01-05", createdAt = 1, updatedAt = 1))
        db.task().add(Task(id = "k5", text = "Done", dueOn = "2026-12-23", state = TaskState.DONE, createdAt = 1, updatedAt = 1))
        db.ask().add(Ask(id = "a1", kind = AskKind.LINK, title = "Link", why = "Why", action = "{}", createdAt = 1, fadesAt = 9))
        db.ask().add(Ask(id = "a2", kind = AskKind.PROFILE, title = "Other", why = "Why", action = "{}", createdAt = 1, fadesAt = 9))
        db.ask().add(Ask(id = "a3", kind = AskKind.LINK, title = "Held", why = "Why", action = "{}", state = AskState.HELD, createdAt = 1, fadesAt = 9))
        db.link().add(Link(id = "l1", fromKind = Kind.FINDING, fromId = "f1", toKind = Kind.PROJECT, toId = "p1", role = LinkRole.HELPS,
            state = LinkState.SUGGESTED, createdAt = 1))
        db.opportunity().add(Opportunity(id = "k1", oppKind = OppKind.WORK, deadline = "2026-12-23"))
        assertEquals(StandingCounts(urgent = 2, links = 2, otherAsks = 1), q.standingCounts(today).first())
        assertEquals(listOf("2026-12-23", "2026-12-24", "2026-12-30"), q.deadlineDays(today).first())
    }

    @Test fun aFindingIReportedAsWrongHasNoDeadlineAnyMore() = runTest {
        db.finding().add(Finding(id = "f", kind = FindingKind.NEWS, title = "Wrong", what = "Wrong", deadline = "2026-12-24", foundAt = 1, reportedAt = 2))
        assertEquals(StandingCounts(urgent = 0, links = 0, otherAsks = 0), q.standingCounts("2026-12-23").first())
        assertEquals(emptyList(), q.deadlineDays("2026-12-23").first())
    }
}
