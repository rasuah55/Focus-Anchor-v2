package dev.oneapp.core.digest

import dev.oneapp.core.model.*
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class ShortenTest {
    private val today = LocalDate.parse("2027-01-04")
    private val text = "Subscribe to our newsletter for more. The Reserve Bank of India bought 12 tonnes of gold in December. It was a busy month. " +
        "Analysts at Acme expect more purchases in 2027. Shops were quiet. Central banks together bought 1,100 tonnes last year, says the World Gold Council."

    @Test fun picksTheSentencesThatCarryTheNews() = assertEquals(
        listOf("The Reserve Bank of India bought 12 tonnes of gold in December.", "Central banks together bought 1,100 tonnes last year, says the World Gold Council."),
        Shorten.keySentences(text, 2, title = "Central banks bought more gold", today = today))

    private val card = Finding(id = "f", kind = FindingKind.OPPORTUNITY, title = "Climate fellowship opens", foundAt = 0, deadline = "2027-01-08",
        what = "A new fellowship for climate journalists in India has opened. It pays ₹60,000 a month for six months.", keep = KeyFacts(numbers = listOf("₹60,000")))

    @Test fun deadlineAndNumberSurviveEveryCut() {
        assertEquals("A new fellowship for climate journalists in India has opened · closes on Friday · ₹60,000", Shorten.line(card, Form.TWO_LINES, today))
        assertEquals("Climate fellowship opens · closes on Friday · ₹60,000", Shorten.line(card, Form.ONE_LINE, today))
    }

    @Test fun shrinksStepByStep() {
        fun walk(importance: Double) = generateSequence(1 to Form.FULL) { (n, f) -> if (f == Form.RESTED) null else n + 1 to Shorten.next(f, importance, n) }.map { it.second }.toList()
        assertEquals(listOf(Form.FULL, Form.TWO_LINES, Form.ONE_LINE, Form.RESTED), walk(0.3))
        assertEquals(listOf(Form.FULL, Form.ONE_LINE, Form.RESTED), walk(0.1))
        assertEquals(listOf(Form.FULL, Form.FULL, Form.TWO_LINES, Form.TWO_LINES, Form.ONE_LINE, Form.ONE_LINE, Form.RESTED), walk(0.7))
    }

    @Test fun daysInWords() {
        val expected = mapOf("2027-01-04" to "today", "2027-01-05" to "tomorrow", "2027-01-08" to "on Friday", "2027-01-11" to "on 11 January", "2028-03-12" to "on 12 March 2028", "soon" to "soon")
        for ((iso, words) in expected) assertEquals(words, Shorten.dayWords(iso, today))
    }
}
