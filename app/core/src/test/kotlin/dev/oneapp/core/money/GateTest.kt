package dev.oneapp.core.money

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GateTest {
    @Test fun cardsByAiGivesAllFifteenFiveAndNone() {
        assertEquals(Int.MAX_VALUE, cardsByAi(Level.NORMAL))
        assertEquals(15, cardsByAi(Level.CAREFUL))
        assertEquals(5, cardsByAi(Level.TIGHT))
        assertEquals(0, cardsByAi(Level.NONE))
    }

    @Test fun whatRunsAtEachLevel() {
        assertTrue(allows(Level.NORMAL, Doing.AUTO_DIG))
        assertFalse(allows(Level.CAREFUL, Doing.AUTO_DIG))
        assertTrue(allows(Level.CAREFUL, Doing.PAID_SEARCH))
        assertFalse(allows(Level.TIGHT, Doing.PAID_SEARCH))
        assertFalse(allows(Level.TIGHT, Doing.AUTO_EXTRA))
        assertTrue(allows(Level.CAREFUL, Doing.AUTO_EXTRA))
        assertTrue(allows(Level.TIGHT, Doing.ASKED))
        assertTrue(allows(Level.TIGHT, Doing.AI_CARD))
        assertFalse(allows(Level.NONE, Doing.AI_CARD))
        assertFalse(allows(Level.NONE, Doing.ASKED))
    }
}
