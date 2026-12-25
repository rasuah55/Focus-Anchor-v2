package dev.oneapp.core.research

import dev.oneapp.core.model.*
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanByRulesTest {
    private val today = LocalDate.parse("2026-12-22")

    @Test fun followUntilMarchMakesATitleADateAndNews() {
        val p = PlanByRules.plan("I want to follow what moves gold until March", First.topics, "IN", today)
        assertEquals("What moves gold", p.title)
        assertEquals("2027-03-01", p.plan.untilDate)
        assertTrue(p.plan.queries.any { it.place == Place.NEWS })
        assertEquals(TopicKind.INTEREST, p.kind)
        assertNull(p.ask)
    }

    @Test fun aWordWithTwoMeaningsAsksOnceAndSkippingTakesTheFirst() {
        val p = PlanByRules.plan("gold", First.topics, "IN", today)
        assertEquals("Gold prices, or gold mining companies?", p.ask)
        assertEquals(listOf("Gold prices", "Mining companies"), p.answers)
        assertTrue(PlanQuery("gold price", Place.NEWS, "en") in p.plan.queries)
        assertEquals("gold price", PlanByRules.answered("gold", 0, today))
        assertNull(PlanByRules.plan("gold price", emptyList(), "IN", today).ask)
    }

    @Test fun movementWordsAreNoTermsButASubjectStaysWhole() {
        val p = PlanByRules.plan("private equity moving into new niches", emptyList(), "IN", today)
        assertEquals(listOf("private equity"), p.plan.must)
        assertEquals(listOf("niches"), p.plan.may)
        assertEquals(listOf("climate change"), PlanByRules.plan("climate change", emptyList(), "IN", today).plan.must)
    }

    @Test fun untilADayIsADateAndTheAnswerJoinsTheSubject() {
        assertEquals("2027-03-15", PlanByRules.plan("solar pumps until 15 March", emptyList(), "IN", today).plan.untilDate)
        assertEquals("gold mining companies until March", PlanByRules.answered("gold until March", 1, today))
    }

    @Test fun theSecondMeaningGetsItsOwnPlanAndNotTheReadyOneAboutTheFirst() {
        val prices = PlanByRules.plan(PlanByRules.answered("gold", 0, today), First.topics, "IN", today)
        assertEquals("What moves gold", prices.title)
        val mining = PlanByRules.plan(PlanByRules.answered("gold until March", 1, today), First.topics, "IN", today)
        assertNull(mining.preset)
        assertNull(mining.ask)
        assertEquals("Gold mining companies", mining.title)
        assertEquals(listOf("gold mining companies"), mining.plan.must)
        assertEquals(PlanByRules.plan("gold until March", First.topics, "IN", today).plan.untilDate, mining.plan.untilDate)
    }

    @Test fun hindiGivesOneNewsQueryOfTheFirstSixWords() {
        val p = PlanByRules.plan("भारत में सोने की कीमत आज क्या है", emptyList(), "IN", today)
        assertEquals("भारत में सोने की कीमत आज", p.plan.queries.single().text)
        assertTrue(p.plan.must.isEmpty())
    }

    @Test fun aQuestionIsAQuestion() {
        assertEquals(TopicKind.QUESTION, PlanByRules.plan("Who runs the central bank?", emptyList(), "IN", today).kind)
    }

    @Test fun jobsAreOpportunitiesOfKindWork() {
        val p = PlanByRules.plan("remote data jobs", emptyList(), "IN", today)
        assertEquals(TopicKind.OPPORTUNITY, p.kind)
        assertEquals(OppKind.WORK, p.plan.opp)
        assertTrue(PlanQuery("remote data jobs remote", Place.WEB) in p.plan.queries || PlanQuery("remote data jobs IN", Place.WEB) in p.plan.queries)
    }

    @Test fun noRuleWordGivesOneNewsQueryOfTheFirstSixWords() {
        val p = PlanByRules.plan("日本の金利について知りたい", emptyList(), "IN", today)
        assertEquals(1, p.plan.queries.size)
        assertEquals(Place.NEWS, p.plan.queries.single().place)
    }

    @Test fun titleIsCutToFortyLetters() {
        val p = PlanByRules.plan("a very long sentence about many different topics that goes on and on forever and ever", emptyList(), "IN", today)
        assertTrue(p.title.length <= 40)
    }

    @Test fun readyPlanFitsTheSentence() {
        val p = PlanByRules.plan("what moves the price of gold", First.topics, "IN", today)
        assertNotNull(p.preset)
    }

    @Test fun aSentenceThatSaysVideoOrPodcastSearchesThereToo() {
        fun places(s: String) = PlanByRules.plan(s, emptyList(), "IN", today).plan.queries.map { it.place }.toSet()
        for (s in listOf("videos on sourdough bread", "a channel on sourdough bread")) assertEquals(setOf(Place.NEWS, Place.VIDEOS), places(s), s)
        for (s in listOf("podcasts on sourdough bread", "episodes on sourdough bread")) assertEquals(setOf(Place.NEWS, Place.PODCASTS), places(s), s)
        assertEquals(setOf(Place.NEWS), places("sourdough bread"))
        // Where to look is not what about.
        assertEquals(listOf("gold"), PlanByRules.plan("podcasts about gold", emptyList(), "IN", today).plan.must)
    }
}
