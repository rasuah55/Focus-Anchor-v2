package dev.oneapp.core.projects

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Project
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BranchTest {
    private val now = java.time.Instant.parse("2026-12-23T10:00:00Z").toEpochMilli()
    private val project = Project(id = "p1", title = "Balcony garden", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0)

    /** [drip] notes say "Drip irrigation"; the rest are digits only, so they make no candidate. [recent] of the drip notes are from the last 60 days. */
    private fun notes(drip: Int, recent: Int, others: Int = 60 - drip): List<Note> {
        val dripNotes = (0 until drip).map { i ->
            Note(id = "d$i", text = "Drip irrigation $i", createdAt = if (i < recent) now - 5 * DAY_MS else now - 100 * DAY_MS, updatedAt = 0)
        }
        val other = (0 until others).map { i -> Note(id = "o$i", text = "${i + 1}", createdAt = now - 100 * DAY_MS, updatedAt = 0) }
        return dripNotes + other
    }

    @Test fun twentyFourOfSixtyNotesWithEightRecentMakeABranch() {
        val got = branch(project, notes(drip = 24, recent = 8), splitNotes = 20, now = now)
        assertEquals("drip irrigation", got?.phrase)
        assertEquals("Drip irrigation", got?.words)
        assertEquals(24, got?.noteIds?.size)
    }

    @Test fun nineteenNotesMakeNothing() {
        assertNull(branch(project, notes(drip = 19, recent = 8), splitNotes = 20, now = now))
    }

    @Test fun sevenRecentNotesMakeNothing() {
        assertNull(branch(project, notes(drip = 24, recent = 7), splitNotes = 20, now = now))
    }

    @Test fun seventyPercentOrMoreMakesNothing() {
        assertNull(branch(project, notes(drip = 43, recent = 8), splitNotes = 20, now = now))
    }

    @Test fun aPhraseOfTheProjectsOwnTitleIsNotABranch() {
        val titled = project.copy(title = "Drip irrigation")
        assertNull(branch(titled, notes(drip = 24, recent = 8), splitNotes = 20, now = now))
    }

    @Test fun digitsAndShortWordsAreSkipped() {
        val short = (0 until 24).map { i -> Note(id = "s$i", text = "Go 2025 $i", createdAt = now - DAY_MS, updatedAt = 0) }
        val others = (0 until 36).map { i -> Note(id = "o$i", text = "${i + 1}", createdAt = now - DAY_MS, updatedAt = 0) }
        assertNull(branch(project, short + others, splitNotes = 20, now = now))
    }
}
