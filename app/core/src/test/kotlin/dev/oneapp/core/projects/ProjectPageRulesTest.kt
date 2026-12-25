package dev.oneapp.core.projects

import dev.oneapp.core.action.Action
import dev.oneapp.core.assistant.RouteContext
import dev.oneapp.core.assistant.route
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.TimeEntry
import dev.oneapp.core.ai.FoundDecision
import dev.oneapp.core.notes.decisionTyped
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a project's page does: a typed decision, "N more", where it stands after timed work, and a task typed in the box. */
class ProjectPageRulesTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 22)

    private fun at(time: String): Long = LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli()

    private fun note(id: String, text: String, time: String) =
        Note(id = id, text = text, origin = NoteOrigin.TYPED, createdAt = at(time), updatedAt = at(time))

    private fun facts(notes: List<Note>, times: List<TimeEntry> = emptyList(), lastWork: String = "2026-12-22T10:00") = ReturnFacts(
        Project(id = "p", title = "Photo book", stateSince = at("2026-11-01T10:00"), lastWorkAt = at(lastWork),
            createdAt = at("2026-11-01T10:00"), updatedAt = at(lastWork)),
        tasks = emptyList(), decisions = emptyList(), notes = notes, changes = emptyList(), times = times,
    )

    private fun session(time: String, byHand: Boolean = false) =
        TimeEntry(id = "t", projectId = "p", day = time.take(10), minutes = 45, byHand = byHand, createdAt = at(time))

    @Test fun aTypedDecisionFillsAllThree() {
        assertEquals(FoundDecision("matte", listOf("gloss"), "it hides marks"), decisionTyped("matte instead of gloss because it hides marks"))
        assertEquals(FoundDecision("matte", emptyList(), "it hides marks"), decisionTyped("matte because it hides marks"))
        assertEquals(FoundDecision("matte paper", emptyList(), null), decisionTyped("I decided on matte paper"))
        assertEquals(FoundDecision("Printly", emptyList(), null), decisionTyped("Printly"))
        // Words before the verb are mine to keep.
        assertEquals("Keep what we chose", decisionTyped("Keep what we chose").choice)
        assertEquals("decided", decisionTyped("decided").choice)
    }

    @Test fun theProblemsBehindNMoreAreKept() {
        val notes = (1..4).map { note("n$it", "stuck on part $it", "2026-12-2${it}T09:00") }
        val s = summary(facts(notes), today, zone)
        assertEquals(listOf("stuck on part 4", "stuck on part 3"), s.problems.map { it.part })
        assertEquals("2 more", s.lines.last())
        assertEquals(listOf("stuck on part 2", "stuck on part 1"), s.moreProblems.map { it.part })
    }

    @Test fun aLineAfterTimedWorkStandsFirst() {
        val line = note("n", "cover is done, pages next", "2026-12-22T10:00")
        val first = "You wrote: \"cover is done, pages next\""
        assertEquals(first, summary(facts(listOf(line), listOf(session("2026-12-22T09:59"))), today, zone).lines.first())
        // Written before the work, or no timed work at all, or time added by hand: nothing extra.
        assertEquals(false, first in summary(facts(listOf(line), listOf(session("2026-12-22T10:01"))), today, zone).lines)
        assertEquals(false, first in summary(facts(listOf(line)), today, zone).lines)
        assertEquals(false, first in summary(facts(listOf(line), listOf(session("2026-12-22T09:00", byHand = true))), today, zone).lines)
    }

    private fun task(line: String, here: Pair<Kind, String>?): Action.AddTask {
        val things = listOf(dev.oneapp.core.assistant.Named(Kind.PROJECT, "p", "Photo book"), dev.oneapp.core.assistant.Named(Kind.PROJECT, "g", "Balcony garden"))
        val ctx = RouteContext(here, things, LocalDateTime.of(2026, 12, 22, 9, 0), zone, null, 25)
        return route(line, ctx, emptyMap()).actions.single() as Action.AddTask
    }

    @Test fun aTaskTypedOnAProjectsPageGoesIntoIt() {
        val t = task("call the printer tomorrow", Kind.PROJECT to "p")
        assertEquals("p", t.projectId)
        assertEquals("2026-12-23", t.doOn)
        assertEquals("g", task("call the printer for Balcony garden tomorrow", Kind.PROJECT to "p").projectId)
        assertEquals(null, task("call the printer tomorrow", Kind.TOPIC to "x").projectId)
        assertEquals(null, task("call the printer tomorrow", null).projectId)
    }
}
