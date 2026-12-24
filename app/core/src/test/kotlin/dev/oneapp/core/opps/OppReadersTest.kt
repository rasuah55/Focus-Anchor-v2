package dev.oneapp.core.opps

import dev.oneapp.core.TestClock
import dev.oneapp.core.model.OppKind
import org.junit.Test
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OppReadersTest {
    private val clock = TestClock()

    private fun src(name: String) = OppSources.ALL.single { it.name == name }
    private fun read(name: String, json: String) = OppReaders.read(src(name), json.toByteArray(), clock)
    private fun iso(s: String) = OffsetDateTime.parse(s).toInstant().toEpochMilli()

    @Test fun jobicyShapeGivesItsFields() {
        val items = read("jobicy", """{"jobs":[
            {"url":"https://jobicy.com/jobs/1","jobTitle":"Writing tutor","companyName":"Acme Learn","jobGeo":"India","pubDate":"2026-12-20T09:00:00+00:00"},
            {"url":"https://jobicy.com/jobs/2","jobTitle":"Copy editor","companyName":"Bee Press","jobGeo":"Anywhere",
             "pubDate":"2026-12-21T09:00:00+00:00"}]}""")
        assertEquals(2, items.size)
        val first = items[0]
        assertEquals("https://jobicy.com/jobs/1", first.url)
        assertEquals("Writing tutor", first.title)
        assertEquals(OppKind.WORK, first.kind)
        assertEquals("Acme Learn", first.organiser)
        assertEquals("India", first.where)
        assertEquals(true, first.remote)
        assertEquals(iso("2026-12-20T09:00:00+00:00"), first.publishedAt)
        assertEquals("Bee Press", items[1].organiser)
    }

    @Test fun himalayasShapeGivesItsFieldsAndSalary() {
        val items = read("himalayas", """{"jobs":[
            {"title":"Technical writer","companyName":"Nova","minSalary":60000,"maxSalary":80000,"currency":"USD","salaryPeriod":"year",
             "locationRestrictions":["India"],"pubDate":1766188800,"applicationLink":"https://himalayas.app/companies/nova/jobs/1"},
            {"title":"Editor","companyName":"Lumen","minSalary":0,"maxSalary":0,"currency":null,"salaryPeriod":null,
             "locationRestrictions":[],"pubDate":1766275200,"applicationLink":"https://himalayas.app/companies/lumen/jobs/2"}]}""")
        assertEquals(2, items.size)
        assertEquals("Technical writer", items[0].title)
        assertEquals("USD 60,000 to 80,000 a year", items[0].pay)
        assertEquals("India", items[0].where)
        assertEquals(1766188800L * 1000, items[0].publishedAt)
        assertNull(items[1].pay)
        assertNull(items[1].where)
    }

    @Test fun unstopShapeGivesItsFieldsAndKeepsARelativeLinkAbsolute() {
        val items = read("unstop-competitions", """{"data":{"data":[
            {"title":"Story contest","organisation":{"name":"Pratham"},"seo_url":"/competitions/story-contest-1","isPaid":true,
             "jobDetail":{"min_salary":5000,"max_salary":5000,"currency":"INR"},"locations":[{"city":"Pune"}],
             "regnRequirements":{"end_regn_dt":"2027-02-01"}},
            {"title":"Quiz","organisation":{"name":"Q"},"seo_url":"https://unstop.com/quiz-2","isPaid":false,"locations":[],"regnRequirements":{}}]}}""")
        assertEquals(2, items.size)
        assertEquals("https://unstop.com/competitions/story-contest-1", items[0].url)
        assertEquals("Pratham", items[0].organiser)
        assertEquals("Pune", items[0].where)
        assertEquals("₹5,000", items[0].pay)
        assertEquals("2027-02-01", items[0].deadlineText)
        assertEquals(OppKind.FUNDING, items[0].kind)
        assertNull(items[1].pay)
    }

    @Test fun devpostShapeTakesPrizesWithoutHtml() {
        val items = read("devpost", """{"hackathons":[
            {"title":"Build with AI","url":"https://ai.devpost.com","organization_name":"Google","submission_period_dates":"Jan 5 - Feb 12, 2027",
             "displayed_location":{"location":"Online"},"prize_amount":"<span>${'$'}10,000</span> in prizes"},
            {"title":"Local hack","url":"https://local.devpost.com","organization_name":"Org","submission_period_dates":"Mar 1 - Mar 2, 2027",
             "displayed_location":{"location":"Mumbai, India"},"prize_amount":""}]}""")
        assertEquals(2, items.size)
        assertEquals("USD 10,000", items[0].pay)
        assertEquals("Online", items[0].where)
        assertEquals("Google", items[0].organiser)
        assertEquals("Mumbai, India", items[1].where)
        assertNull(items[1].pay)
    }

    @Test fun devfolioShapeGivesPlaceAndDates() {
        val items = read("devfolio", """{"result":[
            {"name":"Hack Bengaluru","url":"https://devfolio.co/hackathons/hack-blr","starts_at":"2027-02-01T00:00:00.000Z",
             "ends_at":"2027-02-03T00:00:00.000Z","is_online":false,"city":"Bengaluru","country":"India"},
            {"name":"Online Jam","url":"https://devfolio.co/hackathons/jam","starts_at":"2027-03-01T00:00:00.000Z",
             "ends_at":"2027-03-02T00:00:00.000Z","is_online":true,"city":null,"country":null}]}""")
        assertEquals(2, items.size)
        assertEquals("Bengaluru, India", items[0].where)
        assertEquals("2027-02-01", items[0].startsOn)
        assertEquals("2027-02-03", items[0].endsOn)
        assertEquals(false, items[0].remote)
        assertEquals("Online", items[1].where)
        assertEquals(true, items[1].remote)
    }

    @Test fun confsShapeGivesTheCallDeadline() {
        val items = read("confs", """[
            {"name":"PyCon X","url":"https://pycon.example","startDate":"2027-05-01","endDate":"2027-05-03","online":false,"cfpEndDate":"2027-01-20"},
            {"name":"Web Summit Online","url":"https://ws.example","startDate":"2027-06-01","endDate":"2027-06-02","online":true,"cfpEndDate":"2027-02-10"}]""")
        assertEquals(2, items.size)
        assertEquals("PyCon X", items[0].title)
        assertEquals("2027-01-20", items[0].deadlineText)
        assertEquals("2027-05-01", items[0].startsOn)
        assertEquals(true, items[1].remote)
        assertEquals(OppKind.EVENT, items[1].kind)
    }

    @Test fun aFeedShapeGivesItemsWithPayAndNoAuthor() {
        val rss = """<?xml version="1.0"?><rss version="2.0"><channel><title>WWR</title><link>https://weworkremotely.com/</link>
            <item><title>Acme: Writing Tutor</title><link>https://weworkremotely.com/remote-jobs/acme-writing-tutor</link>
            <description>Pays ${'$'}20 per hour.</description><pubDate>Sun, 20 Dec 2026 09:00:00 +0000</pubDate></item>
            <item><title>Bee: Copy Editor</title><link>https://weworkremotely.com/remote-jobs/bee-copy</link>
            <description>No registration fee. Pays 500 INR a month.</description><pubDate>Mon, 21 Dec 2026 09:00:00 +0000</pubDate></item>
            </channel></rss>"""
        val items = read("wwr", rss)
        assertEquals(2, items.size)
        assertEquals("Acme: Writing Tutor", items[0].title)
        assertEquals("USD 20 an hour", items[0].pay)
        assertNull(items[0].organiser)
        assertFalse(items[1].junk)
    }

    // O1.2 passes when 3 is in OppPagesTest. Here: a changed shape gives none, never a fault.
    @Test fun aChangedShapeGivesNoItems() {
        assertEquals(emptyList<OppItem>(), read("jobicy", """{"job":[{"url":"https://x.example/1","jobTitle":"Writing tutor"}]}"""))
        assertEquals(emptyList<OppItem>(), read("himalayas", """{"jobs":"none"}"""))
        assertEquals(emptyList<OppItem>(), read("devfolio", "<html>not json</html>"))
        assertEquals(emptyList<OppItem>(), read("confs", "{}"))
    }

    @Test fun threeDifferentDeadlinesMarkARoundUp() {
        val rss = """<?xml version="1.0"?><rss version="2.0"><channel><title>Calls</title><link>https://calls.example/</link>
            <item><title>Ten calls this week</title><link>https://calls.example/week</link>
            <description>Deadline: 12 March 2027. Last date: 5 February 2027. Closing date: 1 April 2027.</description></item>
            <item><title>One call</title><link>https://calls.example/one</link>
            <description>Deadline: 12 March 2027. Apply for the grant.</description></item>
            </channel></rss>"""
        val src = OppSource("calls", "https://calls.example/feed", Shape.FEED, OppKind.FUNDING)
        val items = OppReaders.read(src, rss.toByteArray(), clock)
        assertTrue(items[0].roundUp)
        assertFalse(items[1].roundUp)
    }

    @Test fun aWorkOfferWithAFeeTrapIsJunkUnlessItSaysNo() {
        val rss = """<?xml version="1.0"?><rss version="2.0"><channel><title>J</title><link>https://jobs.example/</link>
            <item><title>Earn from home</title><link>https://jobs.example/1</link><description>Earn from home. Pay a training fee first.</description></item>
            <item><title>Tutor</title><link>https://jobs.example/2</link><description>Writing tutor. There is no training fee.</description></item>
            </channel></rss>"""
        val src = OppSource("jobs", "https://jobs.example/feed", Shape.FEED, OppKind.WORK)
        val items = OppReaders.read(src, rss.toByteArray(), clock)
        assertTrue(items[0].junk)
        assertFalse(items[1].junk)
    }

    @Test fun aSourceAddressIsFilledInOrGivesNothing() {
        assertEquals("https://himalayas.app/jobs/api/search?q=photo+book&country=IN&sort=recent",
            OppSources.urlOf(src("himalayas"), mapOf("word" to "photo book")))
        assertNull(OppSources.urlOf(src("himalayas"), emptyMap()))
        assertEquals("https://jobicy.com/api/jobs?count=50&geo=in", OppSources.urlOf(src("jobicy"), mapOf("country" to "in")))
    }

    @Test fun aBrokenRowNeverLosesTheOthers() {
        val items = read("jobicy", """{"jobs":[null,7,{"jobTitle":"No address"},{"url":"https://jobicy.com/jobs/9","jobTitle":"Tutor","pubDate":"soon"}]}""")
        assertEquals(listOf("Tutor"), items.map { it.title })
        val feed = """<?xml version="1.0"?><rss version="2.0"><channel><title>J</title><link>https://jobs.example/</link>
            <item><title>Odd time</title><link>https://jobs.example/1</link><description>Deadline: 12 March 2027 13:75 pm</description></item>
            <item><title>Tutor</title><link>https://jobs.example/2</link><description>Writing.</description></item></channel></rss>"""
        assertEquals(2, read("wwr", feed).size)
    }

    @Test fun jobicyWordsAreReadAndAListedDenialIsNoTrap() {
        val items = read("jobicy", """{"jobs":[
            {"url":"https://jobicy.com/jobs/1","jobTitle":"Tutor","jobDescription":"<p>Pay a security deposit first.</p>"},
            {"url":"https://jobicy.com/jobs/2","jobTitle":"Editor","jobExcerpt":"We ask no payment, security deposit or training fee."},
            {"url":"https://jobicy.com/jobs/3","jobTitle":"Typist","jobExcerpt":"No experience needed. Pay a training fee."}]}""")
        assertEquals("Pay a security deposit first.", items[0].text)
        assertEquals(listOf(true, false, true), items.map { it.junk })
    }

    @Test fun confsKeepsTheCity() {
        val items = read("confs", """[{"name":"X","url":"https://x.example","online":false,"city":"Mumbai","country":"India"}]""")
        assertEquals("Mumbai, India", items[0].where)
        assertTrue(OppPages.eventFits(items[0], "Mumbai"))
    }

    @Test fun gapListsGiveComplaintsWithoutNames() {
        val hn = """{"hits":[{"objectID":"1","author":"priya","comment_text":"I wish there was a <i>watering</i> timer.","created_at_i":1798000000},
            {"objectID":"2"}]}"""
        val one = OppReaders.complaints(src("hn"), hn.toByteArray()).single()
        assertEquals("I wish there was a watering timer.", one.text)
        assertEquals("https://news.ycombinator.com/item?id=1", one.url)
        assertEquals(1798000000_000, one.at)
        assertFalse("priya" in one.toString())
        val stack = """{"items":[{"title":"Is there an app for watering?","link":"https://softwarerecs.example/q/1",
            "creation_date":1798000000,"owner":{"user_id":42}}]}"""
        assertTrue(one.author != null)
        assertEquals("Is there an app for watering?", OppReaders.complaints(src("softwarerecs"), stack.toByteArray()).single().text)
        val github = """{"items":[{"title":"Feature request: watering","body":null,"html_url":"https://github.com/a/b/issues/1",
            "created_at":"2026-12-20T09:00:00Z","user":{"login":"priya"}}]}"""
        assertEquals("Feature request: watering", OppReaders.complaints(src("github"), github.toByteArray()).single().text)
        assertEquals(emptyList<Complaint>(), OppReaders.complaints(src("github"), "<html>".toByteArray()))
        assertEquals(emptyList<OppItem>(), read("hn", hn))
    }

    @Test fun cityAddressesAreWrittenAsEachSiteWantsThem() {
        assertEquals("https://lu.ma/mumbai", OppSources.urlOf(src("luma"), mapOf("city" to "Mumbai")))
        assertEquals("https://www.meetup.com/find/?location=in--Mumbai&source=EVENTS", OppSources.urlOf(src("meetup"), mapOf("city" to "mumbai")))
        assertEquals(Shape.PAGE_LIST, src("inlaks").shape)
    }
}
