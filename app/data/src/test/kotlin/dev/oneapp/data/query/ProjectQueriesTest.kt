package dev.oneapp.data.query

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.ChangedThing
import dev.oneapp.data.Store
import dev.oneapp.data.StatusBook
import dev.oneapp.data.action.link
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectQueriesTest {
    private val clock = TestClock("2027-01-04T10:00")
    private val store: Store = memoryStore(clock)
    private val queries get() = store.db.projectQueries()

    @After fun close() = store.db.close()

    private suspend fun project(id: String, state: ProjectState = ProjectState.ACTIVE, lastWorkAt: Long = 0, deleted: Boolean = false) =
        store.write(By.ME, Action.BackUp) {
            did = "Seeded a project"
            val row = Project(id = id, title = "Project $id", state = state, stateSince = 0, lastWorkAt = lastWorkAt, createdAt = 0, updatedAt = 0)
            put(Tables.project, if (deleted) row.copy(deletedAt = 1) else row)
        }

    @Test fun threeActiveAndFortyAsleepGiveThreeRowsAndAsleepCount40() = runTest {
        for (i in 1..3) project("a$i", lastWorkAt = i.toLong())
        for (i in 1..40) project("s$i", ProjectState.ASLEEP, lastWorkAt = i.toLong())
        val sections = queries.list(50).first().sections()
        assertEquals(3, sections.working.rows.size)
        assertEquals(40, sections.asleep.count)
        assertEquals(40, sections.asleep.rows.size)
        assertEquals("a3", sections.working.rows.first().id)
    }

    @Test fun eachSectionShowsItsLimitButCountsAll() = runTest {
        for (i in 1..60) project("s$i", ProjectState.ASLEEP, lastWorkAt = i.toLong())
        val sections = queries.list(50).first().sections()
        assertEquals(50, sections.asleep.rows.size)
        assertEquals(60, sections.asleep.count)
        assertEquals(60, queries.list(100).first().sections().asleep.rows.size)
    }

    @Test fun aBinnedProjectIsNotListed() = runTest {
        project("a1")
        project("a2", deleted = true)
        assertEquals(listOf("a1"), queries.list(50).first().sections().working.rows.map { it.id })
    }

    @Test fun returnFactsHoldEveryFieldOfTheProject() = runTest {
        val checked = clock.now()
        store.write(By.ME, Action.BackUp) {
            did = "Seeded a project"
            put(Tables.project, Project(id = "p1", title = "Photo book", stateSince = 0, lastWorkAt = 1000, nextStep = "Order soil", createdAt = 0, updatedAt = 0))
            put(Tables.task, Task(id = "t1", text = "Order soil", projectId = "p1", dueOn = "2027-01-06", createdAt = 1, updatedAt = 1))
            put(Tables.task, Task(id = "t2", text = "Line the planters", projectId = "p1", state = TaskState.DONE, doneAt = 5000, createdAt = 2, updatedAt = 2))
            put(Tables.task, Task(id = "t3", text = "Old", projectId = "p1", createdAt = 3, updatedAt = 3, deletedAt = 9))
            put(Tables.decision, Decision(id = "d1", projectId = "p1", choice = "Clay pots", decidedAt = 2000))
            put(Tables.decision, Decision(id = "d2", projectId = "p1", choice = "Gone", decidedAt = 2100, deletedAt = 9))
            put(Tables.note, Note(id = "n1", text = "Problem: stuck on the chart", createdAt = 10, updatedAt = 10))
            put(Tables.note, Note(id = "n2", text = "Solved: the chart", aboutKind = Kind.NOTE, aboutId = "n1", createdAt = 11, updatedAt = 11))
            put(Tables.note, Note(id = "n3", text = "Binned", createdAt = 12, updatedAt = 12, deletedAt = 9))
            put(Tables.note, Note(id = "n4", text = "Not filed", createdAt = 13, updatedAt = 13))
            link(Kind.NOTE to "n1", Kind.PROJECT to "p1", LinkRole.IN, By.ME)
            link(Kind.NOTE to "n3", Kind.PROJECT to "p1", LinkRole.IN, By.ME)
            put(Tables.timeEntry, TimeEntry(id = "te1", projectId = "p1", day = "2027-01-02", minutes = 80, createdAt = 100))
            put(Tables.timeEntry, TimeEntry(id = "te2", projectId = "p1", day = "2027-01-02", minutes = 5, createdAt = 101, deletedAt = 9))
            put(Tables.finding, Finding(id = "f1", kind = FindingKind.NEWS, title = "GreenDrop kit discontinued", what = "Gone", foundAt = 3000))
            put(Tables.findingSource, FindingSource(id = "fs1", findingId = "f1", position = 0, url = "https://greendrop.in/x",
                canonicalUrl = "https://greendrop.in/x", title = "GreenDrop", site = "greendrop.in"))
            link(Kind.FINDING to "f1", Kind.DECISION to "d1", LinkRole.CHANGES, By.APP)
            put(Tables.finding, Finding(id = "f2", kind = FindingKind.OPPORTUNITY, title = "Garden fellowship", what = "Open", foundAt = 4000))
            put(Tables.opportunity, Opportunity(id = "f2", oppKind = OppKind.FUNDING, deadline = "2027-01-05"))
            link(Kind.FINDING to "f2", Kind.PROJECT to "p1", LinkRole.HELPS, By.APP)
        }
        StatusBook(store.db, clock).ok("outside:p1")

        val facts = assertNotNull(queries.returnFacts("p1"))
        assertEquals("Photo book", facts.project.title)
        assertEquals(listOf("t1", "t2"), facts.tasks.map { it.id }.sorted())
        assertEquals(listOf("d1"), facts.decisions.map { it.id })
        assertEquals(listOf("n1", "n2"), facts.notes.map { it.id }.sorted())
        assertEquals(listOf(ChangedThing("GreenDrop kit discontinued", "greendrop.in", 3000, "d1")), facts.changes)
        assertEquals(checked, facts.checkedAt)
        assertEquals(listOf("te1"), facts.times.map { it.id })
        assertEquals(listOf("Garden fellowship" to "2027-01-05"), facts.closes.map { it.title to it.day.toString() })
    }

    @Test fun thePageShowsItsPartsAndTheLinksThatWait() = runTest {
        project("p1")
        project("p3", ProjectState.FINISHED)
        store.write(By.ME, Action.BackUp) {
            did = "Seeded a page"
            put(Tables.task, Task(id = "done", text = "a", projectId = "p1", state = TaskState.DONE, createdAt = 3, updatedAt = 3))
            put(Tables.task, Task(id = "later", text = "b", projectId = "p1", createdAt = 2, updatedAt = 2))
            put(Tables.task, Task(id = "due", text = "c", projectId = "p1", dueOn = "2027-01-09", createdAt = 1, updatedAt = 1))
            put(Tables.decision, Decision(id = "old", projectId = "p1", choice = "x", state = DecisionState.WITHDRAWN, decidedAt = 9))
            put(Tables.decision, Decision(id = "new", projectId = "p1", choice = "y", decidedAt = 1))
            put(Tables.finding, Finding(id = "f", kind = FindingKind.NEWS, title = "Sorting", what = "w", foundAt = 1))
            link(Kind.FINDING to "f", Kind.PROJECT to "p1", LinkRole.HELPS, By.APP, LinkState.SUGGESTED, "mentions sorting")
            link(Kind.FINDING to "f", Kind.PROJECT to "p3", LinkRole.HELPS, By.APP, LinkState.SUGGESTED)
        }
        assertEquals(listOf("due", "later", "done"), queries.taskList("p1", 50).first().map { it.id })
        assertEquals(listOf("new", "old"), queries.decisionList("p1", 50).first().map { it.id })
        assertEquals(ProjectCounts(decisions = 1, oldDecisions = 1, openTasks = 2, doneTasks = 1, notes = 0, findings = 0, minutes = 0),
            queries.counts("p1").first())
        assertEquals(listOf("p1" to "mentions sorting"), queries.suggestions(null).first().map { it.projectId to it.why })
    }

    @Test fun aBinnedProjectGivesNoFactsAtAll() = runTest {
        project("p2", deleted = true)
        store.write(By.ME, Action.BackUp) {
            did = "Seeded a task"
            put(Tables.task, Task(id = "t9", text = "Child", projectId = "p2", createdAt = 1, updatedAt = 1))
        }
        assertNull(queries.returnFacts("p2"))
        assertNull(queries.returnFacts("nothing-here"))
    }

}
