package dev.oneapp.core.projects

import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.DecisionState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.notes.Place
import org.junit.Test
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimilarTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = TestClock("2026-12-22T10:00")
    private val now = clock.now()
    private val april = TestClock("2026-04-10T10:00").now()

    private fun place(id: String, title: String, words: Map<String, Double>) = Place(Kind.PROJECT, id, title, emptyList(), words, emptySet(), now)

    private fun project(id: String, title: String, endReason: String? = null) =
        Project(id = id, title = title, state = ProjectState.ACTIVE, stateSince = april, lastWorkAt = april, endReason = endReason, createdAt = april, updatedAt = april)

    private fun decision(id: String, projectId: String, choice: String, reason: String, at: Long = april) =
        Decision(id = id, projectId = projectId, choice = choice, reason = reason, state = DecisionState.STANDS, decidedAt = at)

    @Test fun cosineOfPointTwoIsNotSimilarAndFivePastLessonsGiveThree() {
        val mine = place("me", "Kiln notes", mapOf("clay" to 1.0))
        val quiet = place("q", "Garden", mapOf("clay" to 0.2, "pot" to Math.sqrt(1 - 0.04)))
        assertTrue(Similar.of(mine, listOf(quiet)).isEmpty())
        assertTrue(Similar.lessons(mine, listOf(Past(project("q", "Garden"), quiet, listOf(decision("d", "q", "x", "y")), emptyList())), now, zone).isEmpty())

        val close = place("c", "Balcony garden", mapOf("clay" to 1.0))
        val decisions = (1..5).map { decision("d$it", "c", "pot $it", "reason $it") }
        val lessons = Similar.lessons(mine, listOf(Past(project("c", "Balcony garden"), close, decisions, emptyList())), now, zone)
        assertEquals(3, lessons.size)
    }

    @Test fun aDecisionOfAprilIsSeenInDecemberAsLastSpring() {
        val mine = place("me", "Photo book", mapOf("clay" to 1.0))
        val balcony = place("b", "Balcony garden", mapOf("clay" to 1.0))
        val past = Past(project("b", "Balcony garden"), balcony,
            listOf(decision("d", "b", "clay pots", "plastic cracked")), emptyList())
        val lessons = Similar.lessons(mine, listOf(past), now, zone)
        assertEquals("Balcony garden, last spring: chose clay pots because plastic cracked.", Similar.line(lessons.single(), now, zone))
    }

    @Test fun aNoteIsQuotedWithTheMonthAfterAYear() {
        val at = TestClock("2025-03-05T10:00").now()
        assertEquals("Tax papers, in March 2025: “Scanning first worked.”", Similar.line(Lesson("Tax papers", at, "Scanning first worked.", true, 1.0), now, zone))
    }
}
