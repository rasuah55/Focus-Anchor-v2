package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DigTest {
    private val now = 1_800_000_000_000L

    private fun topic(id: String, lastDigAt: Long?) = Topic(
        id = id, kind = TopicKind.INTEREST, title = "Gold", sentence = "gold", state = TopicState.ACTIVE, stateSince = 0,
        lastDigAt = lastDigAt, createdAt = 0, updatedAt = 0,
    )

    private fun finding(id: String, importance: Double, unclear: String? = "Whether the price holds", topicId: String? = "gold") = Finding(
        id = id, kind = FindingKind.NEWS, title = "Gold rises", what = "Gold rose.", foundAt = now, topicId = topicId,
        unclear = unclear, importance = importance,
    )

    // R1.2, 3: an important finding with something unclear is dug when its topic's last dig was 8 days ago, not 6.
    @Test fun aTopicDugEightDaysAgoIsDugByItselfButNotAfterSix() {
        val f = finding("f", importance = 0.7)
        assertSame(f, Dig.byItself(listOf(f), listOf(topic("gold", now - 8 * DAY_MS)), now))
        assertNull(Dig.byItself(listOf(f), listOf(topic("gold", now - 6 * DAY_MS)), now))
    }

    @Test fun onlyImportantFindingsWithSomethingUnclearAreDug() {
        val topics = listOf(topic("gold", null))
        assertNull(Dig.byItself(listOf(finding("low", importance = 0.59)), topics, now))
        assertNull(Dig.byItself(listOf(finding("settled", importance = 0.9, unclear = null)), topics, now))
        assertEquals("most", Dig.byItself(listOf(finding("some", 0.7), finding("most", 0.95)), topics, now)?.id)
    }

    @Test fun aDismissedFindingOrOneWithoutATopicIsNotDug() {
        val topics = listOf(topic("gold", null))
        assertNull(Dig.byItself(listOf(finding("no topic", 0.9, topicId = null)), topics, now))
        assertNull(Dig.byItself(listOf(finding("gone", 0.9).copy(state = FindingState.DISMISSED)), topics, now))
    }

    @Test fun aQuestionsThirdQueryIsItsOwnWordsWhole() {
        assertEquals("causes inflation Japan", Dig.roundOne("What causes inflation in Japan?", emptyList(), question = true).last())
    }

    // R1.2, 4: 0 free searches, 5 rounds, rate 95, fee 5.5 %, tax 18 %: 16.56 rupees.
    @Test fun aFiveRoundDigCostsAboutSixteenRupees() {
        assertEquals(16.56, Dig.roughInr(0, 5, 95.0, 5.5, 18.0), 0.005)
    }

    @Test fun freeSearchesComeOffTheCost() {
        // 15 free searches cover all 5 rounds: only the fixed page fee is left, 0.02 USD.
        assertEquals(2.37, Dig.roughInr(15, 5, 95.0, 5.5, 18.0), 0.01)
    }

    // R1.2: a round with 1 new fact stops.
    @Test fun aRoundWithOneNewFactStops() {
        val seen = setOf("12 tonnes", "Reserve Bank of India", "2027-01-04")
        assertFalse(Dig.worthAnotherRound(seen, setOf("12 tonnes", "Reserve Bank of India", "Acme")))
    }

    @Test fun aRoundWithTwoNewFactsAndAtLeastATenthGoesOn() {
        val seen = (1..40).map { "fact $it" }.toSet()
        assertTrue(Dig.worthAnotherRound(seen, setOf("fact 1", "fact 2", "new a", "new b", "fact 3")))
        val old = (1..28).map { "fact $it" }
        assertFalse(Dig.worthAnotherRound(seen, (old + listOf("new a", "new b")).toSet()))
    }

    @Test fun roundOneIsTheSubjectItsHeaviestWordsAndAnalysis() {
        assertEquals(
            listOf("gold reserves", "gold reserves central banks", "gold reserves analysis"),
            Dig.roundOne("gold reserves", listOf("reserves", "central", "banks"), question = false),
        )
    }

    @Test fun nextQueriesAreTheNamesAndNumbersNoQueryUsedYet() {
        val pages = listOf(
            "The Reserve Bank of India bought 12 tonnes of gold. Acme expects more.",
            "The Reserve Bank of India bought 12 tonnes of gold in December.",
        )
        // seen twice first, then once; "Acme" is in a query already, so it is left out
        assertEquals(listOf("12 tonnes", "Reserve Bank of India", "December"), Dig.nextQueries(pages, asked = listOf("gold reserves Acme")))
    }

    @Test fun accountKeepsTheTextsAndNamesTheSubject() {
        assertEquals("# Gold\n\nGold rose.\n\nIt fell later.", Dig.account("Gold", listOf("Gold rose.", " ", "It fell later.", "Gold rose.")))
        assertEquals("", Dig.account("Gold", emptyList()))
    }
}
