package dev.oneapp.core.mail

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConfirmTest {
    // I8.3, 1: a confirm mail gives its https confirm link.
    @Test fun aConfirmMailGivesItsHttpsLink() {
        val html = """<p>Thanks for signing up to The Browser.</p><p><a href="https://thebrowser.example/confirm?t=abc123">Confirm your subscription</a></p>"""
        assertEquals("https://thebrowser.example/confirm?t=abc123", Confirm.link("Please confirm your subscription", html))
    }

    @Test fun anIssueThatOnlyMentionsVerifyingIsNoConfirmMail() {
        val html = """<p>Please verify your email, the scam says.</p><a href="https://thebrowser.example/story">Scientists confirm water</a>"""
        assertNull(Confirm.link("This week in The Browser", html))
        assertEquals("https://x.example/c", Confirm.link("Confirm your sign-up", """<a href="https://x.example/c">Yes, subscribe me</a>"""))
    }

    @Test fun onlyAnHttpsLinkCounts() {
        val html = """<a href="http://thebrowser.example/confirm?t=1">Confirm</a>"""
        assertNull(Confirm.link("Please confirm your subscription", html))
    }

    @Test fun anOrdinaryMailHasNoConfirmLink() {
        val html = """<p>This week: three long reads.</p><a href="https://thebrowser.example/story">Read the story</a>"""
        assertNull(Confirm.link("This week in The Browser", html))
    }

    // I8.3, 2: one-click is posted only with the One-Click header and a DKIM pass; otherwise the browser opens.
    private val listHeader = "<mailto:list@thebrowser.example?subject=unsubscribe>, <https://thebrowser.example/u?id=9>"

    @Test fun oneClickWithDkimPassIsPosted() {
        assertEquals(
            Way.OneClick("https://thebrowser.example/u?id=9"),
            Unsubscribe.way(listHeader, "List-Unsubscribe=One-Click", "mx.example; dkim=pass header.d=thebrowser.example"),
        )
    }

    @Test fun withoutDkimPassTheBrowserOpens() {
        assertEquals(
            Way.Browser("https://thebrowser.example/u?id=9"),
            Unsubscribe.way(listHeader, "List-Unsubscribe=One-Click", "mx.example; dkim=fail header.d=thebrowser.example"),
        )
        assertEquals(Way.Browser("https://thebrowser.example/u?id=9"), Unsubscribe.way(listHeader, "List-Unsubscribe=One-Click", null))
    }

    @Test fun withoutTheOneClickHeaderTheBrowserOpens() {
        assertEquals(Way.Browser("https://thebrowser.example/u?id=9"), Unsubscribe.way(listHeader, null, "dkim=pass"))
    }

    @Test fun aMailtoOnlyLinkGivesNothingTheAppUses() {
        assertEquals(Way.None, Unsubscribe.way("<mailto:list@thebrowser.example?subject=unsubscribe>", "List-Unsubscribe=One-Click", "dkim=pass"))
        assertEquals(Way.None, Unsubscribe.way(null, null, null))
    }
}
