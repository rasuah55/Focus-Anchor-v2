package dev.oneapp.core.projects

import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.TimeEntry
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReturnTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 22)

    private fun at(day: String): Long = LocalDate.parse(day).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun project(lastWork: String, nextStep: String? = null, nextAt: String? = null, purpose: String? = null) = Project(
        id = "p", title = "Balcony garden", stateSince = at(lastWork), lastWorkAt = at(lastWork),
        purpose = purpose, nextStep = nextStep, nextStepAt = nextAt?.let(::at), createdAt = 0, updatedAt = 0)

    private fun task(text: String, state: TaskState = TaskState.OPEN, dueOn: String? = null, doneAt: String? = null) = Task(
        id = text.replace(' ', '-'), text = text, projectId = "p", state = state, dueOn = dueOn,
        doneAt = doneAt?.let(::at), createdAt = 0, updatedAt = 0)

    private fun facts(
        p: Project,
        tasks: List<Task> = emptyList(),
        decisions: List<Decision> = emptyList(),
        notes: List<Note> = emptyList(),
        changes: List<ChangedThing> = emptyList(),
        checkedAt: String? = null,
    ) = ReturnFacts(p, tasks, decisions, notes, changes, checkedAt?.let(::at))

    @Test fun lineThePlantersFinishedThreeWeeksAgoIsWhatWeftOffWas() {
        val f = facts(project("2026-12-01"), tasks = listOf(task("Line the planters", TaskState.DONE, doneAt = "2026-12-01")))
        assertTrue("You finished: \"Line the planters\"" in summary(f, today, zone).lines)
    }

    @Test fun orderSoilIsTheGuessAndNotThisShowsPaintTheRail() {
        val f = facts(project("2026-12-01"), tasks = listOf(task("Order soil", dueOn = "2026-12-27"), task("Paint the rail")))
        val first = summary(f, today, zone)
        assertEquals("Maybe next: Order soil", first.next?.line)
        assertTrue("a guess, from your tasks" in first.lines)
        assertEquals("Paint the rail", summary(f, today, zone, skipped = 1).next?.text)
    }

    @Test fun theTiersChangeWithTheGapInOrder() {
        fun tier(gap: Long) = summary(facts(project(today.minusDays(gap).toString())), today, zone).tier
        assertEquals(Tier.NOW, tier(2))
        assertEquals(Tier.SHORT, tier(3))
        assertEquals(Tier.MEDIUM, tier(14))
        assertEquals(Tier.LONG, tier(60))
    }

    @Test fun nowShowsOnlyTheNextStep() {
        val f = facts(project("2026-12-21", nextStep = "order two more clay pots", nextAt = "2026-12-21"))
        assertEquals(listOf("Next: order two more clay pots"), summary(f, today, zone).lines)
    }

    @Test fun shortShowsLastHereNextAndDueInSevenDays() {
        val f = facts(project("2026-12-16", nextStep = "order two more clay pots", nextAt = "2026-12-21"),
            tasks = listOf(task("Order soil", dueOn = "2026-12-29")))
        assertEquals(listOf("Last here 6 days ago", "Next: order two more clay pots", "Due 29 December: Order soil"), summary(f, today, zone).lines)
    }

    @Test fun mediumShowsTheGuessAndCountsButNotTheDueLineForTheSameTask() {
        val tasks = listOf(
            task("Line the planters", TaskState.DONE, doneAt = "2026-12-01"),
            task("Order soil", dueOn = "2026-12-27"), task("Paint the rail"), task("Mix soil"), task("Buy hose"),
        ) + (1..10).map { task("Done task $it", TaskState.DONE) }
        val f = facts(project("2026-12-01"), tasks = tasks)
        assertEquals(
            listOf(
                "Last here 1 December, 3 weeks ago",
                "You finished: \"Line the planters\"",
                "Maybe next: Order soil",
                "a guess, from your tasks",
                "4 open tasks, 11 done",
            ),
            summary(f, today, zone).lines)
    }

    @Test fun longShowsWhatIWroteTheStepTheChangeAndTheTwoNewestDecisions() {
        val f = facts(
            project("2026-07-24", nextStep = "move the mint to clay", nextAt = "2026-07-24", purpose = "herbs I can cook with all year"),
            tasks = listOf(task("Water"), task("Repot"), task("Feed"), task("Old one 1", TaskState.DONE), task("Old one 2", TaskState.DONE)) +
                (3..9).map { task("Old one $it", TaskState.DONE) },
            decisions = listOf(
                Decision(id = "clay", projectId = "p", choice = "Clay pots, not plastic", reason = "it cracked", decidedAt = at("2026-06-02")),
                Decision(id = "green", projectId = "p", choice = "GreenDrop for watering", decidedAt = at("2026-06-10")),
            ),
            notes = listOf(Note(id = "n1", text = "Basil is fine, the mint died in the plastic pot", createdAt = at("2026-07-24"), updatedAt = 0)),
            changes = listOf(ChangedThing("GreenDrop kit discontinued", "greendrop.in", at("2026-10-03"), "green")),
        )
        assertEquals(
            listOf(
                "Last here 24 July, 5 months ago",
                "You wrote: \"Basil is fine, the mint died in the plastic pot\"",
                "Next: move the mint to clay · written 24 July",
                "For: herbs I can cook with all year",
                "Changed since: GreenDrop kit discontinued (3 October, greendrop.in)",
                "Decided: GreenDrop for watering (10 June). No reason written.",
                "Decided: Clay pots, not plastic, because it cracked (2 June)",
                "3 open tasks, 9 done",
            ),
            summary(f, today, zone).lines)
    }

    @Test fun aLongLineIsCutAtAWordWithAnEllipsis() {
        val long = (1..60).joinToString(" ") { "buy" }
        val lines = summary(facts(project("2026-12-21", nextStep = long, nextAt = "2026-12-21")), today, zone).lines
        assertEquals(1, lines.size)
        assertTrue(lines.single().length <= 110)
        assertTrue(lines.single().endsWith("…"))
        // A tap on it shows all of it.
        assertEquals(listOf("Next: $long"), summary(facts(project("2026-12-21", nextStep = long, nextAt = "2026-12-21")), today, zone).whole)
    }

    @Test fun agoSaysDaysWeeksMonthsAndOverAYear() {
        assertEquals("6 days ago", ago(6))
        assertEquals("3 weeks ago", ago(21))
        assertEquals("5 months ago", ago(151))
        assertEquals("over a year ago", ago(400))
    }

    private fun note(id: String, text: String, day: String, aboutId: String? = null, origin: NoteOrigin = NoteOrigin.TYPED) =
        Note(id = id, text = text, createdAt = at(day), updatedAt = 0, aboutId = aboutId, origin = origin)

    @Test fun aProjectWithOnlyItsNameOrOneNoteSaysSo() {
        val bare = summary(facts(project("2026-12-21")), today, zone)
        assertNull(bare.next)
        assertEquals(listOf("All I have is the name.", "No next step or decisions written."), bare.lines)
        val one = facts(project("2026-07-24"), notes = listOf(note("n", "Basil is fine", "2026-07-24")))
        assertEquals(listOf("All I have is the name and one note from 24 July.", "No next step or decisions written."), summary(one, today, zone).lines)
        val listed = project("2026-12-21").copy(outsideKey = "notion:p3", createdAt = at("2026-01-02"))
        assertEquals(listOf("Added from your list on 2 January. Nothing else yet."), summary(facts(listed), today, zone).lines)
    }

    @Test fun openProblemsAreTheTwoNewestAndTheRestAreCounted() {
        val f = facts(project("2026-12-21", nextStep = "order pots", nextAt = "2026-12-21"), notes = listOf(
            note("a", "finished the intro, stuck on the chart", "2026-12-20"),
            note("b", "the pump is broken", "2026-12-19"),
            note("c", "blocked by the printer", "2026-12-18"),
            note("d", "the timer fails", "2026-12-17"),
            note("e", "soil is stuck", "2026-12-16"),
            note("s", "Solved: soil is stuck", "2026-12-17", aboutId = "e"),
        ))
        val got = summary(f, today, zone)
        assertEquals(listOf("Next: order pots", "Open problem: stuck on the chart", "Open problem: the pump is broken", "2 more"), got.lines)
        assertEquals(listOf(OpenProblem("a", "stuck on the chart"), OpenProblem("b", "the pump is broken")), got.problems)
    }

    @Test fun whatWasLeftOffCanBeSomethingSavedOrTimeWorked() {
        val tasks = listOf(task("a"), task("b"))
        val saved = facts(project("2026-12-01", nextStep = "x", nextAt = "2026-12-01"), tasks = tasks,
            notes = listOf(note("f", "body", "2026-12-01", origin = NoteOrigin.FINDING).copy(title = "Pot guide")))
        assertTrue("You saved: Pot guide" in summary(saved, today, zone).lines)
        val timed = saved.copy(notes = emptyList(), times = listOf(50, 30).mapIndexed { i, m ->
            TimeEntry(id = "t$i", projectId = "p", day = "2026-12-01", minutes = m, createdAt = at("2026-12-01"))
        })
        assertTrue("You worked on it for 1 h 20 minutes" in summary(timed, today, zone).lines)
    }

    @Test fun aClosingOpportunityShowsWhenItIsNearest() {
        val f = facts(project("2026-12-16", nextStep = "x", nextAt = "2026-12-16"), tasks = listOf(task("Order soil", dueOn = "2026-12-29")))
            .copy(closes = listOf(Closing("Writers' fellowship", LocalDate.of(2026, 12, 28))))
        assertEquals("Closes 28 December: Writers' fellowship", summary(f, today, zone).lines.last())
    }

    @Test fun nothingIsSaidAboutChangesThatWereNeverCheckedFor() {
        val p = project("2026-07-24", nextStep = "x", nextAt = "2026-12-21")
        assertTrue(summary(facts(p), today, zone).lines.none { "changed" in it })
        assertTrue("Nothing you rely on changed. Checked 20 December." in summary(facts(p, checkedAt = "2026-12-20"), today, zone).lines)
    }
}
