package dev.oneapp.core.search

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpotsTest {
    @Test fun theWaysToAskForAKeyFindTheKeys() {
        for (line in listOf("key", "keys", "api key", "API keys", "deepseek", "deepseek key", "openrouter", "tavily", "brave", "exa", "web search key", "deeps"))
            assertTrue(Spot.KEYS in spotsFor(line), line)
    }

    @Test fun settingsAreFoundByTheBeginningOfTheWord() {
        assertEquals(Spot.SETTINGS, spotsFor("settings").first())
        assertEquals(Spot.SETTINGS, spotsFor("sett").first())
        assertEquals(Spot.BACKUP, spotsFor("backup").first())
        assertTrue(settingsFor("rupees").isNotEmpty())
        assertTrue(settingsFor("model").any { it.label == "Model" })
    }

    @Test fun aLineOfMyOwnFindsNoPlaceAndStaysWhatItIs() {
        for (line in listOf("buy film for the camera", "ab", "", "the key to the garden shed is under the pot")) {
            assertEquals(emptyList(), spotsFor(line), line)
            assertFalse(isKeyWords(line), line)
        }
        assertTrue(isKeyWords("my deepseek key"))
        assertFalse(isKeyWords("search"))
    }
}
