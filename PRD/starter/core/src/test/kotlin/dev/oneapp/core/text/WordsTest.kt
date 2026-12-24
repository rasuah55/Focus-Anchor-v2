package dev.oneapp.core.text

import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WordsTest {
    private val today = LocalDate.parse("2027-01-04")

    @Test fun cutsTextIntoPlainStems() {
        assertEquals(listOf("central", "bank", "policy", "rose", "1200", "gpt", "5.1", "cafe"), Words.of("The central banks’ policies rose 1,200: GPT-5.1 at a Café"))
        assertEquals(listOf("c++", "c#", "s23", "v2.3"), Words.of("C++ and C# on S23, v2.3"))
        assertEquals(listOf("日本", "本銀", "銀行"), Words.of("日本銀行"))
        assertEquals(listOf("सोना", "महंगा"), Words.of("सोना महंगा"))
    }

    @Test fun aPhraseMustBeWholeWords() {
        val words = Words.all("Heavy rain hits Japan’s repair shops as central bank waits").toSet()
        assertFalse(Words.has(words, "AI"))
        assertTrue(Words.has(words, "central banks"))
        assertFalse(Words.has(words, "the"), "a phrase of stop words matches nothing")
    }

    @Test fun sentencesSurviveShortForms() = assertEquals(
        listOf("Dr. Rao joined Acme Inc. in Pune.", "It pays Rs. 40,000 a month.", "Apply by 5 Feb. 2027!"),
        Words.sentences("Dr. Rao joined Acme Inc. in Pune. It pays Rs. 40,000 a month. Apply by 5 Feb. 2027!"))

    @Test fun findsDates() {
        assertEquals(listOf("2027-03-12", "2027-02-05"), Facts.dates("Closes 12 March 2027, early round Feb 5th", today).map { it.toString() })
        assertEquals(listOf("2026-12-20"), Facts.dates("announced on 20 December", today).map { it.toString() })
        assertEquals(listOf("2027-11-02"), Facts.dates("on November 2", today).map { it.toString() })
        assertEquals(emptyList(), Facts.dates("rose in March 25% more", today))
    }

    @Test fun findsNumbersAndNames() {
        assertEquals(listOf("₹2,500 crore", "25 basis points", "3.5%", "40 million users"), Facts.numbers("₹2,500 crore raised; cut by 25 basis points to 3.5% for 40 million users"))
        assertEquals(listOf("Reserve Bank of India", "RBI", "Mumbai"), Facts.names("Reserve Bank of India spoke. The RBI met in Mumbai. Rates fell."))
    }

    @Test fun oneAndManyAreTheSameWord() {
        for ((one, many) in listOf("FPI" to "FPIs", "ETF" to "ETFs", "launch" to "launches", "niche" to "niches", "loss" to "losses", "tax" to "taxes", "release" to "releases", "policy" to "policies", "crash" to "crashes"))
            assertEquals(Words.all(one), Words.all(many), many)
        assertEquals(listOf("analysis"), Words.all("analysis"))
    }
}
