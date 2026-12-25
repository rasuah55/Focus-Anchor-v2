package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.*
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrustTest {
    private val known = First.known

    // R4.1, 1: a starter site, a blog platform's own subdomain, and a site nothing is known about.
    @Test fun aSiteIsGradedByWhatIsKnownAboutIt() {
        assertEquals(Trust(5, "Official source"), Trust.of("rbi.org.in", null, known))
        assertEquals(Trust(5, "Official source"), Trust.of("https://www.rbi.org.in/x", null, known))
        assertEquals(Trust(2, "A personal blog"), Trust.of("asha.wordpress.com", null, known))
        assertEquals(Trust(1, "Not judged yet"), Trust.of("example.com", null, known))
    }

    @Test fun aForumIsDiscussionAndNeverMarkedDown() {
        assertEquals(Trust(3, "Discussion"), Trust.of("forum.example.org", SourceKind.FORUM, known))
    }

    @Test fun aPressReleaseSiteAndAMadeUpBlogAreTwo() {
        assertEquals(Trust(2, "A press-release site"), Trust.of("www.prnewswire.com", null, known))
        assertEquals(Trust(2, "A personal blog"), Trust.of("notes.blogspot.com", null, known))
    }

    @Test fun myTrustMakesASiteAtLeastFour() {
        val mine = known + ("example.com" to Known(1, "Not judged yet", name = "Mine", rule = SourceRule.TRUST))
        assertEquals(Trust(4, "You trust it"), Trust.of("example.com", null, mine))
    }

    // R4.1, 4: youtube.com says nothing about a channel on it; the channel's own source does.
    @Test fun aChannelGoesByItsOwnSource() {
        val channel = Source(id = "c", kind = SourceKind.FEED, title = "Fireship", address = "https://www.youtube.com/feeds/videos.xml?channel_id=UCx", createdAt = 0)
        assertEquals(Trust(4, "You trust it"), Trust.ofItsOwn(channel.copy(myRule = SourceRule.TRUST)))
        assertEquals(Trust(3, "From your plan"), Trust.ofItsOwn(channel.copy(trust = 3, trustWhy = "From your plan")))
        assertEquals(null, Trust.ofItsOwn(channel))
        assertEquals(null, Trust.ofItsOwn(channel.copy(address = "https://asha.example/feed", trust = 3, trustWhy = "From your plan")))
        assertEquals(null, Trust.ofItsOwn(null))
    }

    // R4.1, 2: a card from a level 2 site with nothing to confirm it is highlighted; with a second site it isn't.
    @Test fun aLowSiteAloneIsHighlighted() {
        assertTrue(Trust.highlighted(best = 2, confirms = 1, on = true))
        assertFalse(Trust.highlighted(best = 2, confirms = 2, on = true))
        assertFalse(Trust.highlighted(best = 2, confirms = 1, on = false))
    }

    // R4.1, 3: after 20 findings, 12 of them confirmed, a level 2 source goes up to 3.
    @Test fun aSourceUsuallyConfirmedGoesUpOneLevel() {
        val s = Source(id = "s", kind = SourceKind.FEED, title = "Blog", address = "https://blog.example/feed", trust = 2, createdAt = 0)
        val learned = Trust.learned(s, findings = 20, confirmed = 12, reported = 0)
        assertEquals(3, learned.trust)
        assertEquals("Usually confirmed by others", learned.trustWhy)
        assertEquals(2, Trust.learned(s, findings = 19, confirmed = 12, reported = 0).trust)
        // The next night sees the same counts: still one level up, not two.
        assertEquals(3, Trust.learned(learned, findings = 21, confirmed = 13, reported = 0).trust)
    }

    @Test fun twoCardsIReportedWrongGoDownOneLevelAndMyRuleWins() {
        val s = Source(id = "s", kind = SourceKind.FEED, title = "Blog", address = "https://blog.example/feed", trust = 3, createdAt = 0)
        val down = Trust.learned(s, findings = 20, confirmed = 12, reported = 2)
        assertEquals(2, down.trust)
        assertEquals(2, Trust.learned(down, findings = 20, confirmed = 12, reported = 2).trust)
        val mine = s.copy(myRule = SourceRule.TRUST)
        assertEquals(3, Trust.learned(mine, findings = 20, confirmed = 12, reported = 2).trust)
    }
}
