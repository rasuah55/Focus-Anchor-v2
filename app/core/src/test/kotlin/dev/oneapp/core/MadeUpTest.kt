package dev.oneapp.core

import dev.oneapp.core.model.*
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class MadeUpTest {
    private val now = TestClock().now()

    @Test fun equalSeedsGiveEqualRowsAndAnotherSeedGivesOthers() {
        assertEquals(MadeUp.data(MadeUp.Size.SMALL, now, 1), MadeUp.data(MadeUp.Size.SMALL, now, 1))
        assertNotEquals(MadeUp.data(MadeUp.Size.SMALL, now, 1), MadeUp.data(MadeUp.Size.SMALL, now, 2))
    }

    @Test fun smallCountsHold() = checkCounts(MadeUp.Size.SMALL, projects = 3, active = 2, notes = 25, photos = 4, tasks = 8, decisions = 4,
        topics = 3, sources = 8, digests = 7, findings = 105, logs = 60, opportunities = 2, postIdeas = 6, goals = 0, habits = 0, times = 5)

    @Test fun normalCountsHold() = checkCounts(MadeUp.Size.NORMAL, projects = 30, active = 6, notes = 1500, photos = 200, tasks = 300,
        decisions = 90, topics = 30, sources = 60, digests = 365, findings = 10950, logs = 5000, opportunities = 40, postIdeas = 150,
        goals = 3, habits = 4, times = 500)

    @Test fun fullCountsHold() = checkCounts(MadeUp.Size.FULL, projects = 100, active = 12, notes = 10000, photos = 1500, tasks = 2000,
        decisions = 400, topics = 100, sources = 100, digests = 1095, findings = 65700, logs = 30000, opportunities = 200, postIdeas = 500,
        goals = 10, habits = 10, times = 3000)

    private fun checkCounts(size: MadeUp.Size, projects: Int, active: Int, notes: Int, photos: Int, tasks: Int, decisions: Int, topics: Int,
        sources: Int, digests: Int, findings: Int, logs: Int, opportunities: Int, postIdeas: Int, goals: Int, habits: Int, times: Int) {
        val made = MadeUp.data(size, now)
        assertEquals(projects, made.projects.size)
        assertEquals(active, made.projects.count { it.state == ProjectState.ACTIVE })
        assertEquals(notes, made.notes.size)
        assertEquals(photos, made.photos.size)
        assertEquals(tasks, made.tasks.size)
        assertEquals(decisions, made.decisions.size)
        assertEquals(topics, made.topics.size)
        assertEquals(sources, made.sources.size)
        assertEquals(digests, made.digests.size)
        assertEquals(findings, made.findings.size)
        assertEquals(logs, made.logs.size)
        assertEquals(opportunities, made.opportunities.size)
        assertEquals(postIdeas, made.postIdeas.size)
        assertEquals(goals, made.goals.size)
        assertEquals(habits, made.habits.size)
        assertEquals(times, made.timeEntries.size)
        assertEquals(findings / digests, made.digests[0].parts.single().entries.size)
    }

    @Test fun everyLinkAndReferenceEndsAtARowThatExists() {
        val made = MadeUp.data(MadeUp.Size.SMALL, now)
        val kinds = mapOf(
            Kind.NOTE to made.notes.map { it.id }.toSet(), Kind.PROJECT to made.projects.map { it.id }.toSet(),
            Kind.TOPIC to made.topics.map { it.id }.toSet(), Kind.SOURCE to made.sources.map { it.id }.toSet(),
            Kind.GOAL to made.goals.map { it.id }.toSet())
        assertTrue(made.links.all { l -> l.fromId in kinds.getValue(l.fromKind) && l.toId in kinds.getValue(l.toKind) })
        assertEquals(21, made.links.count { it.role == LinkRole.IN })
        assertEquals(8, made.links.count { it.role == LinkRole.LOOKS_IN })
        val projectIds = made.projects.map { it.id }.toSet()
        assertTrue(made.tasks.all { it.projectId == null || it.projectId in projectIds })
        assertTrue(made.timeEntries.all { it.projectId in projectIds })
        val topicIds = made.topics.map { it.id }.toSet()
        assertTrue(made.findings.all { it.topicId in topicIds })
        val findingIds = made.findings.map { it.id }.toSet()
        assertTrue(made.findingSources.all { it.findingId in findingIds })
        assertTrue(made.photos.all { p -> made.notes.any { it.id == p.noteId } })
    }

    @Test fun newsIsTheSameForTheSameDayAndNewTheNextDay() {
        val first = MadeUp.news("Gold", "2027-01-04", 3, 1)
        assertTrue(first.contentEquals(MadeUp.news("Gold", "2027-01-04", 3, 1)))
        assertFalse(first.contentEquals(MadeUp.news("Gold", "2027-01-05", 3, 1)))
        assertEquals(3, String(first, Charsets.UTF_8).split("<item>").size - 1)
    }
}
