package dev.oneapp.core.notes

import dev.oneapp.core.model.UpdateKind
import org.junit.Test
import kotlin.test.assertEquals

/** The words that say something is done, and the lines that only look as if they did. */
class DoneWordsTest {
    @Test fun doneWordsMakeANoteProgress() {
        val lines = listOf(
            "Shipped the invoice tool", "launched the shop", "released version two", "published the essay", "solved the login problem",
            "Fixed the broken export", "figured out the jam", "the export works now", "it finally works", "I finally solved the sync problem",
        )
        for (line in lines) assertEquals(UpdateKind.PROGRESS, noteKind(line), line)
    }

    @Test fun theOppositeAQuestionAndWhatIsStillToComeAreNot() {
        val lines = listOf(
            "I never shipped it", "never shipped", "not solved yet", "haven't launched it", "it isn't fixed", "nothing works now",
            "how was this solved?", "will be released on Friday", "no release, not published",
        )
        for (line in lines) assertEquals(UpdateKind.NONE, noteKind(line), line)
    }

    @Test fun somethingWrongStaysAProblem() {
        assertEquals(UpdateKind.PROBLEM, noteKind("the shipped version is broken"))
        assertEquals(UpdateKind.PROBLEM, noteKind("fixed costs are a problem"))
    }

    @Test fun saysDoneReadsOnlyTheSideThatSaysSo() {
        val words = Regex("(?i)shipped|solved")
        assertEquals(true, saysDone("not solved yet, but shipped", words))
        for (line in listOf("I never shipped it", "not solved yet", "how was this solved?", "the shipped version is broken")) {
            assertEquals(false, saysDone(line, words), line)
        }
    }
}
