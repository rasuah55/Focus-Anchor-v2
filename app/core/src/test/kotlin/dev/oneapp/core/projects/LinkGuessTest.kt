package dev.oneapp.core.projects

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Fact
import dev.oneapp.core.model.Kind
import dev.oneapp.core.notes.Place
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinkGuessTest {
    private val now = TestClock("2026-12-22T10:00").now()

    private fun place(id: String, title: String, words: Map<String, Double> = emptyMap()) =
        Place(Kind.PROJECT, id, title, emptyList(), words, emptySet(), now - 90 * DAY_MS)

    @Test fun aFindingNamingAChoiceAProjectLeansOnIsSuggestedAsTouchingIt() {
        val photo = place("p1", "Photo book")
        val finding = FindingForGuess("f1", "Printly launches matte paper sizes", emptyList(), topicId = null)
        val got = LinkGuess.suggest(finding, listOf(LinkCandidate(photo, leansOn = listOf("Printly"), planTopics = emptySet())), emptySet(), now)
        assertEquals(listOf(LinkSuggestion("p1", 6.0, "Touches your choice of Printly")), got)
    }

    @Test fun aFindingFoundForThePlanOfAProjectGetsThreePoints() {
        val photo = place("p1", "Photo book")
        val finding = FindingForGuess("f1", "Paper weights for prints", emptyList(), topicId = "t1")
        val got = LinkGuess.suggest(finding, listOf(LinkCandidate(photo, emptyList(), planTopics = setOf("t1"))), emptySet(), now)
        assertEquals(listOf(LinkSuggestion("p1", 3.0, "Found for Photo book's plan")), got)
    }

    @Test fun aFindingWithNothingToSayIsNotSuggested() {
        val photo = place("p1", "Photo book")
        val finding = FindingForGuess("f1", "Weather in Oslo", emptyList(), topicId = null)
        assertTrue(LinkGuess.suggest(finding, listOf(LinkCandidate(photo, emptyList(), emptySet())), emptySet(), now).isEmpty())
    }

    @Test fun aProjectAlreadyLinkedInAnyStateIsSkippedForGood() {
        val photo = place("p1", "Photo book")
        val finding = FindingForGuess("f1", "Printly launches matte paper sizes", emptyList(), topicId = null)
        val candidates = listOf(LinkCandidate(photo, leansOn = listOf("Printly"), planTopics = emptySet()))
        assertTrue(LinkGuess.suggest(finding, candidates, skip = setOf("p1"), now = now).isEmpty())
    }

    @Test fun theMatchedFactIsTheOneThatNamesSomethingOfTheProject() {
        val facts = listOf(Fact("Paper got dearer.", 0, "q"), Fact("Printly adds matte sizes.", 0, "q"))
        assertEquals("Printly adds matte sizes.", LinkGuess.matchedFact(facts, listOf("Photo book", "Printly")))
        assertNull(LinkGuess.matchedFact(facts, listOf("Balcony")))
    }
}
