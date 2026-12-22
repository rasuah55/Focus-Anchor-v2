package dev.oneapp.core.projects

import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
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
    }

    @Test fun agoSaysDaysWeeksMonthsAndOverAYear() {
        assertEquals("6 days ago", ago(6))
        assertEquals("3 weeks ago", ago(21))
        assertEquals("5 months ago", ago(151))
        assertEquals("over a year ago", ago(400))
    }

    @Test fun noNextStepIsSaidPlainly() {
        assertNull(summary(facts(project("2026-12-21")), today, zone).next)
        assertEquals(listOf("No next step written."), summary(facts(project("2026-12-21")), today, zone).lines)
    }
}
