package dev.oneapp.core.research

import dev.oneapp.core.HOUR_MS
import org.junit.Test
import kotlin.test.assertEquals

class SameStoryTest {
    private fun same(a: String, b: String, hours: Long = 5, siteB: String = "b.com", urlB: String = "https://b.com/1") =
        SameStory.same(Story(a, "https://a.com/1", "a.com", 0), Story(b, urlB, siteB, hours * HOUR_MS))

    @Test fun pairs() {
        val cases = listOf(
            Triple("RBI cuts repo rate by 25 basis points - The Hindu", "RBI cuts repo rate by 25 basis points | Mint", true),
            Triple("RBI cuts repo rate by 25 basis points", "RBI cuts repo rate by 50 basis points", false),
            Triple("Bank of Japan holds rates, signals hike in January", "Bank of Japan holds rates steady but signals January hike", true),
            Triple("Gemma 5.1 released with longer context", "Gemma 5.2 released with longer context", false),
            Triple("Gold hits record as central banks keep buying", "Gold hits fresh record high as central banks buying continues", true),
            Triple("Gold hits record as central banks keep buying", "Gold slips from record as dollar firms", false),
            Triple("Samsung Galaxy S27 price in India leaks", "Samsung Galaxy S27 India price leaked ahead of launch", true),
            Triple("OpenAI raises $10 billion", "OpenAI raises $40 billion", false),
            Triple("Weekly roundup", "Weekly roundup", true),
            Triple("New fellowship for climate journalists opens", "Climate journalists fellowship opens applications", true),
        )
        val wrong = cases.filter { (a, b, expected) -> same(a, b) != expected }
        assertEquals(emptyList(), wrong)
    }

    @Test fun oldNewsIsNotTheSameNews() = assertEquals(false, same("RBI cuts repo rate again", "RBI cuts repo rate again", hours = 80))
    @Test fun theSameLinkAlwaysIs() = assertEquals(true, same("Something", "Quite different words", hours = 500, urlB = "https://a.com/1"))
}
