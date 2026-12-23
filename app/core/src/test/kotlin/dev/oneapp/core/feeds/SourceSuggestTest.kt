package dev.oneapp.core.feeds

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SourceSuggestTest {
    private fun opens(site: String, vararg topics: String?) = topics.map { site to it }

    // I7.3, 1

    @Test fun fiveOpensFromTwoTopicsAreOffered() {
        assertEquals("a.com", SourceSuggest.pick(opens("a.com", "t1", "t1", "t1", "t1", "t2"), emptySet()))
    }

    @Test fun nineFromOneTopicAreNot() {
        assertNull(SourceSuggest.pick(opens("a.com", *Array(9) { "t1" }), emptySet()))
    }

    @Test fun fourOpensAreTooFew() {
        assertNull(SourceSuggest.pick(opens("a.com", "t1", "t1", "t2", "t2"), emptySet()))
    }

    @Test fun aKnownSiteIsNeverOfferedAndTheMostOpenedGoesFirst() {
        val all = opens("a.com", "t1", "t2", "t1", "t2", "t1", "t2") + opens("b.com", "t1", "t2", "t1", "t2", "t1")
        assertEquals("a.com", SourceSuggest.pick(all, emptySet()))
        assertEquals("b.com", SourceSuggest.pick(all, setOf("a.com")))
    }
}
