package dev.oneapp.core.posts

import dev.oneapp.core.model.Kind
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals

/** What was finished, and a finding I only read. Friday, 1 January 2027; today is the Sunday after. */
class DoneAndReadTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2027, 1, 3)
    private val friday = LocalDate.of(2027, 1, 1)

    private fun ideas(vararg m: Material) = byRules(m.toList(), today, zone)

    private fun progress(text: String) = Material(Kind.NOTE, "n", MaterialType.NOTE_PROGRESS, text, friday)

    @Test fun aFinishedProjectGivesAnIdeaWithItsName() {
        val idea = ideas(Material(Kind.PROJECT, "p", MaterialType.TASK_DONE, "Photo book", friday, projectId = "p", project = "Photo book")).single()
        assertEquals("You finished Photo book. What it took, and what you'd do differently.", idea.point)
        assertEquals("You did this on Friday.", idea.whyNow)
    }

    @Test fun releasedIsFinishedAndTheOppositeIsNot() {
        assertEquals("finished", ideas(progress("Released the invoice tool")).single().type)
        assertEquals(emptyList(), ideas(progress("wrote the page, not shipped yet")))
    }

    @Test fun aReadFindingSaysReadAndASavedOneSaved() {
        val finding = Material(Kind.FINDING, "f", MaterialType.FINDING, "Paper prices\nThey rose.", friday)
        val saved = ideas(finding).single()
        assertEquals("You saved Paper prices. What you make of it.", saved.point)
        assertEquals("You saved this on Friday.", saved.whyNow)
        val read = ideas(finding.copy(readOnly = true)).single()
        assertEquals("You read Paper prices. What you make of it.", read.point)
        assertEquals("You read this on Friday.", read.whyNow)
    }
}
