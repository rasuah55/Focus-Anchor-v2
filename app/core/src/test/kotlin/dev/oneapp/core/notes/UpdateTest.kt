package dev.oneapp.core.notes

import dev.oneapp.core.ai.FoundDecision
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.UpdateKind
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UpdateTest {
    private fun task(text: String, state: TaskState = TaskState.OPEN) = Task(id = text, text = text, state = state, createdAt = 0, updatedAt = 0)

    // P3.1, check 1: the sample line
    @Test fun sampleLineGivesProgressAndProblem() {
        assertEquals(
            listOf(UpdateKind.PROGRESS to "finished the intro", UpdateKind.PROBLEM to "stuck on the chart"),
            kindsOf("finished the intro, stuck on the chart"),
        )
    }

    // P3.1, check 2: the decision example
    @Test fun decisionExampleGivesChoiceRejectedAndReason() {
        assertEquals(
            FoundDecision("matte paper", listOf("gloss"), "it hides marks"),
            decisionFrom("going with matte paper instead of gloss because it hides marks"),
        )
    }

    // Section 3, DECISION row: every phrase
    @Test fun decisionPhrasesGiveDecision() {
        val lines = listOf(
            "decided matte", "decided on matte", "decided to print", "going with matte", "went with gloss", "chose matte", "choosing matte",
            "settled on matte", "will use matte", "switching to matte", "not using gloss", "dropping gloss", "matte instead of gloss",
        )
        for (line in lines) assertEquals(listOf(UpdateKind.DECISION to line), kindsOf(line), line)
    }

    // Section 3, PROBLEM row: every phrase
    @Test fun problemPhrasesGiveProblem() {
        val lines = listOf(
            "stuck on it", "blocked by mail", "can't see it", "cannot open it", "doesn't work", "it's not working", "the lid is broken",
            "the print fails", "the print failed", "a problem with ink", "waiting for paper", "unclear how to bind",
        )
        for (line in lines) assertEquals(listOf(UpdateKind.PROBLEM to line), kindsOf(line), line)
    }

    // Section 3, NEXT_STEP row: starts with
    @Test fun nextStepPhrasesAtTheStartGiveNextStep() {
        val lines = listOf("next: the cover", "next step is the cover", "next time the binding", "then I'll ask Mia")
        for (line in lines) assertEquals(listOf(UpdateKind.NEXT_STEP to line), kindsOf(line), line)
    }

    @Test fun nextStepNeedsTheWordAtTheStartAndWholeWords() {
        assertEquals(emptyList(), kindsOf("the plan is next"))
        assertEquals(emptyList(), kindsOf("nextdoor shop"))
    }

    // Section 3, TASK row: starts with the listed words
    @Test fun taskPhrasesAtTheStartGiveTask() {
        val lines = listOf(
            "todo: paper", "to do paper", "need to order paper", "needs paper", "must print it", "have to print it", "should print it",
            "remember to pay", "don't forget the lid", "- [ ] buy paper",
        )
        for (line in lines) assertEquals(listOf(UpdateKind.TASK to line), kindsOf(line), line)
    }

    // Section 3, TASK row: every verb of DOING, at the start, with at most 12 words
    @Test fun doingVerbsAtTheStartGiveTask() {
        val verbs = listOf(
            "buy", "call", "email", "write", "send", "book", "fix", "check", "finish", "read", "ask", "order", "pay", "print", "measure", "draft",
            "review", "update", "clean", "plan", "find", "make", "test", "submit", "apply", "register", "renew", "cancel", "upload", "install", "prepare",
        )
        for (verb in verbs) assertEquals(listOf(UpdateKind.TASK to "$verb the cover"), kindsOf("$verb the cover"), verb)
    }

    @Test fun doingVerbStopsBeingATaskAfterTwelveWords() {
        assertEquals(listOf(UpdateKind.TASK to "buy one two three four five six seven eight nine ten eleven"),
            kindsOf("buy one two three four five six seven eight nine ten eleven"))
        assertEquals(emptyList(), kindsOf("buy one two three four five six seven eight nine ten eleven twelve"))
        assertEquals(emptyList(), kindsOf("the cover buy"))
    }

    // Section 3, PROGRESS row: every word
    @Test fun progressWordsGiveProgress() {
        val words = listOf("finished", "done", "completed", "fixed", "wrote", "made", "built", "sent", "published", "started", "tested", "tried", "got")
        for (word in words) assertEquals(listOf(UpdateKind.PROGRESS to "$word the intro"), kindsOf("$word the intro"), word)
        assertEquals(listOf(UpdateKind.PROGRESS to "the intro is done"), kindsOf("the intro is done"))
    }

    // Section 3, NONE row: anything else gives no kind
    @Test fun anythingElseGivesNothing() {
        assertEquals(emptyList(), kindsOf("the photos look nice"))
        assertEquals(emptyList(), kindsOf("सोना खरीदा"))
    }

    // Section 3, first match wins within a part, in table order
    @Test fun decisionBeatsProblemWithinOnePart() {
        assertEquals(listOf(UpdateKind.DECISION to "decided it is broken"), kindsOf("decided it is broken"))
    }

    // Section 3, splitting
    @Test fun splitsAtCommaSemicolonPeriodAndBut() {
        assertEquals(
            listOf(UpdateKind.PROGRESS to "finished the intro", UpdateKind.PROBLEM to "stuck on the chart"),
            kindsOf("finished the intro; stuck on the chart."),
        )
        assertEquals(
            listOf(UpdateKind.PROGRESS to "finished the intro", UpdateKind.PROBLEM to "stuck on the chart"),
            kindsOf("finished the intro but stuck on the chart"),
        )
    }

    @Test fun doesNotSplitNumbers() {
        assertEquals(listOf(UpdateKind.PROGRESS to "finished the intro"), kindsOf("1,200 pages, finished the intro"))
        assertEquals(listOf(UpdateKind.PROGRESS to "wrote 2.5 pages"), kindsOf("wrote 2.5 pages"))
    }

    @Test fun splitsAtDevanagariAndCjkFullStops() {
        assertEquals(
            listOf(UpdateKind.PROGRESS to "finished the intro", UpdateKind.PROBLEM to "stuck on the chart"),
            kindsOf("finished the intro\u0964 stuck on the chart"),
        )
        assertEquals(
            listOf(UpdateKind.PROGRESS to "finished the intro", UpdateKind.PROBLEM to "stuck on the chart"),
            kindsOf("finished the intro\u3002stuck on the chart"),
        )
    }

    // Decision details
    @Test fun decisionWithoutReasonOrRejectedChoice() {
        assertEquals(FoundDecision("matte paper", emptyList(), null), decisionFrom("decided on matte paper"))
    }

    @Test fun decisionNeedsAChoice() {
        assertNull(decisionFrom("decided"))
        assertNull(decisionFrom("finished the intro"))
    }

    @Test fun decisionStripsTheVerbOnceAndKeepsItsWords() {
        assertEquals(FoundDecision("gloss", emptyList(), "it looks cheap"), decisionFrom("chose gloss because it looks cheap"))
    }

    // Task match: looksFinished
    @Test fun progressPartMatchesTheOpenTaskOfTheSameWords() {
        val write = task("Write the intro")
        assertEquals(write, looksFinished("finished the intro", listOf(write)))
    }

    @Test fun startedTaskCountsAsOpen() {
        val write = task("Write the intro", TaskState.STARTED)
        assertEquals(write, looksFinished("finished the intro", listOf(write)))
    }

    @Test fun doneAndDroppedTasksDoNotMatch() {
        val tasks = listOf(task("Write the intro", TaskState.DONE), task("Write the intro", TaskState.DROPPED))
        assertNull(looksFinished("finished the intro", tasks))
    }

    @Test fun matchNeedsCosineOfAtLeastPointSixAfterDroppingVerbs() {
        assertEquals(task("Write the intro"), looksFinished("finished the chart and the intro", listOf(task("Write the intro"))))
        assertNull(looksFinished("finished the chart and the intro and the cover", listOf(task("Write the intro"))))
    }

    @Test fun bestMatchWins() {
        val intro = task("Write the intro")
        val introChart = task("Write the intro chart")
        assertEquals(introChart, looksFinished("finished the intro chart", listOf(intro, introChart)))
    }

    @Test fun nothingLeftAfterDroppingVerbsMatchesNothing() {
        assertNull(looksFinished("finished", listOf(task("Write the intro"))))
    }

    @Test fun theSampleNoteIsAProblemAndTheStrongestKindWins() {
        assertEquals(UpdateKind.PROBLEM, noteKind("finished the intro, stuck on the chart"))
        assertEquals(UpdateKind.DECISION, noteKind("next: cover, chose matte"))
        assertEquals(UpdateKind.NEXT_STEP, noteKind("buy paper, next: cover"))
        assertEquals(UpdateKind.TASK, noteKind("finished the intro, buy paper"))
        assertEquals(UpdateKind.NONE, noteKind("the photos look nice"))
    }

    @Test fun splitsAfterANumberButNotInsideAWebAddress() {
        assertEquals(listOf(UpdateKind.PROGRESS to "finished chapter 3", UpdateKind.PROBLEM to "stuck on the chart"), kindsOf("finished chapter 3, stuck on the chart"))
        assertEquals(listOf(UpdateKind.TASK to "read https://a.example/post.html"), kindsOf("read https://a.example/post.html"))
    }
}
