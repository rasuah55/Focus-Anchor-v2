package dev.oneapp.core.assistant

import dev.oneapp.core.text.Words
import org.junit.Test
import kotlin.test.assertEquals

class PassageTest {
    private fun words(question: String) = Words.of(question).toSet()

    @Test fun takesTheSentenceWithTheMostWordsOfTheQuestion() {
        val text = "The kiln ran hot. Paper for the photo book is cheaper at Printly. Rain is due."
        assertEquals("Paper for the photo book is cheaper at Printly.", Passage.best(text, words("paper printly")))
    }

    @Test fun aTieGoesToTheEarlierSentence() {
        assertEquals("First about paper.", Passage.best("First about paper. Second about paper.", words("paper")))
    }

    @Test fun noMatchGivesTheFirstSentence() {
        assertEquals("Alpha one.", Passage.best("Alpha one. Beta two.", words("zebra")))
    }

    @Test fun aSentenceIsCutAtFortyWords() {
        val long = (1..60).joinToString(" ") { "word$it" }
        val best = Passage.best("Paper $long.", words("paper"))
        assertEquals(40, best.split(" ").size)
        assertEquals("Paper word1 word2 word3 word4 word5 word6 word7 word8 word9 word10 word11 word12 word13 word14 word15 word16 word17 word18 word19 word20 word21 word22 word23 word24 word25 word26 word27 word28 word29 word30 word31 word32 word33 word34 word35 word36 word37 word38 word39", best)
    }

    @Test fun anEmptyTextGivesNothing() {
        assertEquals("", Passage.best("", words("paper")))
        assertEquals("", Passage.first("   ", 300))
    }

    @Test fun anAbbreviationDoesNotEndASentence() {
        assertEquals("Dr. Rao wrote about paper.", Passage.best("Dr. Rao wrote about paper. It was cheap.", words("paper")))
    }

    @Test fun aNumberWithAPointDoesNotEndASentence() {
        assertEquals("Paper costs more.", Passage.best("The price is 1.5 lakh. Paper costs more.", words("paper")))
    }

    @Test fun firstKeepsOnlyTheFirstWords() {
        val text = (1..400).joinToString(" ") { "w$it" }
        assertEquals(300, Passage.first(text, 300).split(" ").size)
        assertEquals("a b c", Passage.first("a\n  b\tc d", 3))
    }
}
