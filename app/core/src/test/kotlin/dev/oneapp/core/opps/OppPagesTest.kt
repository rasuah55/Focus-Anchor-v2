package dev.oneapp.core.opps

import dev.oneapp.core.money.Rates
import java.time.ZoneId
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.today
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OppPagesTest {
    private val clock = TestClock()

    private val lumaPage = """<html><head><title>Lu.ma Pune</title>
        <script type="application/ld+json">{"@context":"https://schema.org","@type":"Event","name":"Writers Meetup",
        "url":"/events/writers","startDate":"2027-02-10T18:00:00+05:30","endDate":"2027-02-10T20:00:00+05:30",
        "eventAttendanceMode":"https://schema.org/OfflineEventAttendanceMode",
        "location":{"@type":"Place","name":"Cafe Pune","address":{"addressLocality":"Pune"}},
        "organizer":{"name":"Pen Club"},"offers":{"price":"0","priceCurrency":"INR"}}</script></head>
        <body><main><p>Free meetup for writers in Pune.</p></main></body></html>"""

    private fun events(html: String = lumaPage) = OppPages.events(html, "https://lu.ma/pune", clock)

    @Test fun anEventPageGivesItsEventWithPlaceDatesAndOrganiser() {
        val items = events()
        assertEquals(1, items.size)
        val e = items[0]
        assertEquals("Writers Meetup", e.title)
        assertEquals("https://lu.ma/events/writers", e.url)
        assertEquals(OppKind.EVENT, e.kind)
        assertEquals("Cafe Pune", e.where)
        assertEquals("Pen Club", e.organiser)
        assertEquals("2027-02-10", e.startsOn)
        assertEquals("2027-02-10", e.endsOn)
        assertEquals(false, e.remote)
        assertNull(e.pay)
    }

    // O1.2 passes when 3: with my city Mumbai, an offline event in Pune is left out.
    @Test fun withMyCityMumbaiAnOfflineEventInPuneIsLeftOut() {
        val pune = events()[0]
        assertFalse(OppPages.eventFits(pune, "Mumbai"))
    }

    @Test fun anEventInMyCityOrOnlineIsKept() {
        val pune = events()[0]
        assertTrue(OppPages.eventFits(pune.copy(where = "Mumbai, India"), "Mumbai"))
        assertTrue(OppPages.eventFits(pune.copy(where = "Online", remote = true), "Mumbai"))
        assertTrue(OppPages.eventFits(pune.copy(where = "Online", remote = true), null))
    }

    @Test fun withNoCityAnOfflineEventIsLeftOut() {
        assertFalse(OppPages.eventFits(events()[0], null))
    }

    @Test fun aNonEventIsAlwaysKept() {
        val work = OppItem("https://jobs.example/1", "Tutor", "", OppKind.WORK, where = "Pune")
        assertTrue(OppPages.eventFits(work, "Mumbai"))
    }

    @Test fun aPageWithNoEventGivesNothing() {
        val plain = "<html><head><title>Hi</title></head><body><p>Nothing here.</p></body></html>"
        assertEquals(emptyList<OppItem>(), OppPages.events(plain, "https://lu.ma/pune", clock))
    }

    @Test fun aListPageKeepsOnlyLinksDeeperInTheSameSite() {
        val html = """<html><head><title>Open calls</title></head><body><main>
            <ul>
            <li><a href="/directory/open-calls/residency-a">Residency A is open for applications this spring</a></li>
            <li><a href="/directory/open-calls">All open calls on this page</a></li>
            <li><a href="/about/us">About the people who run this list</a></li>
            <li><a href="https://other.example/directory/open-calls/x">Somewhere else entirely with words</a></li>
            </ul></main></body></html>"""
        val items = OppPages.listLinks(html.toByteArray(), "https://artistcommunities.org/directory/open-calls", "Artist calls", clock.today(), OppKind.FUNDING)
        assertEquals(listOf("https://artistcommunities.org/directory/open-calls/residency-a"), items.map { it.url })
        assertEquals(OppKind.FUNDING, items[0].kind)
    }

    @Test fun aWholePageIsOneItemWithItsOwnDeadlineWords() {
        val html = """<html><head><title>Inlaks scholarship</title></head><body><main>
            <p>Deadline: 12 March 2027. The scholarship pays a stipend of INR 15,000 a month.</p></main></body></html>"""
        val item = OppPages.onePage(html, "https://www.inlaksfoundation.org/opportunities/", OppKind.FUNDING, clock)
        assertEquals("Inlaks scholarship", item.title)
        assertEquals(OppKind.FUNDING, item.kind)
        assertEquals("12 March 2027", item.deadlineText)
        assertEquals("₹15,000 a month", item.pay)
    }

    @Test fun aPageWithNoTitleIsStillAnItemWithItsAddress() {
        val item = OppPages.onePage("<html><body><p>Apply by 12 March 2027.</p></body></html>", "https://example.org/call", OppKind.FUNDING, clock)
        assertEquals("https://example.org/call", item.title)
    }

    @Test fun eventsInAListAreReadAndAVenueKeepsItsTown() {
        val html = """<html><head><script type="application/ld+json">{"@type":"ItemList","itemListElement":[
            {"@type":"ListItem","item":{"@type":"Event","name":"Open mic","location":{"@type":"Place","name":"Blue Room",
            "address":{"addressLocality":"Mumbai"}}}},
            {"@type":"ListItem","item":{"@type":"Event","name":"Webinar","location":[{"@type":"VirtualLocation"}]}}]}</script></head><body></body></html>"""
        val items = events(html)
        assertEquals(listOf("Blue Room, Mumbai", "Online"), items.map { it.where })
        assertTrue(items.all { OppPages.eventFits(it, "Mumbai") })
    }

    @Test fun aStartHasItsTimeInMyZoneWhereThePageGivesOne() {
        val india = ZoneId.of("Asia/Kolkata")
        assertEquals("2027-03-12" to "19:30", OppPages.start("2027-03-12T14:00:00Z", india))
        assertEquals("2027-03-13" to "01:30", OppPages.start("2027-03-12T20:00:00+00:00", india))
        assertEquals("2027-03-12" to "18:30", OppPages.start("2027-03-12T18:30:00+05:30", india))
        assertEquals("2027-03-12" to "18:30", OppPages.start("2027-03-12 18:30:00", india))
        assertEquals("2027-03-12" to null, OppPages.start("2027-03-12", india))
        assertEquals("2027-03-12" to null, OppPages.start("2027-03-12T00:00:00.000Z", india))
        assertEquals(null to null, OppPages.start(null, india))
    }

    @Test fun theRupeeRatesOfEuroAndPoundComeWithTheDollars() {
        val rates = Rates.parseAll("""{"rates":{"INR":90.0,"EUR":0.9,"GBP":0.75}}""")!!
        assertEquals(90.0, rates["USD"])
        assertEquals(100.0, rates["EUR"])
        assertEquals(120.0, rates["GBP"])
        assertEquals(setOf("USD"), Rates.parseAll("""{"rates":{"INR":90.0}}""")!!.keys)
        assertEquals(null, Rates.parseAll("""{"rates":{"INR":9.0,"EUR":0.9}}"""))
    }
}
