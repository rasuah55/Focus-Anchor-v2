package dev.oneapp.core.research

import java.time.LocalDate
import dev.oneapp.core.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Test
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FirstTest {
    @Serializable private data class Case(val topic: String, val title: String, val summary: String = "", val fits: Boolean)

    private val cases: List<Case> = Json.decodeFromString(
        FirstTest::class.java.getResourceAsStream("/first/cases.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() })
    private val keys = First.topics.map { it.key }.toSet()

    @Test fun daysInAnAddressMove() {
        assertEquals("q=created:%3E2026-12-22&to=2027-01-05", movingDays("q=created:%3E{day-14}&to={day}", LocalDate.parse("2027-01-05")))
        assertTrue(First.sources.none { Regex("""20\d\d-\d\d-\d\d""").containsMatchIn(it.address) }, "an address with a fixed day goes stale")
    }

    @Test fun `everything parses`() {
        assertTrue(First.topics.isNotEmpty() && First.sources.isNotEmpty() && First.known.isNotEmpty())
    }

    @Test fun `keys and addresses are unique`() {
        assertEquals(First.topics.size, keys.size)
        assertEquals(First.sources.size, First.sources.map { it.address }.toSet().size)
    }

    @Test fun `every plan is within its limits`() {
        for (t in First.topics) {
            assertTrue(t.queries.size in 3..5, "${t.key}: ${t.queries.size} queries")
            for (q in t.queries) assertTrue(q.text.trim().split(Regex("\\s+")).size in 2..6, "${t.key}: ${q.text}")
            assertTrue(t.queries.any { it.place != Place.NEWS }, t.key)
            assertTrue(t.must.size in 1..5, "${t.key}: must")
            assertTrue(t.everyDays >= 1, t.key)
            assertTrue(t.area in setOf("Finance", "Tech and AI", "Science and society"), t.key)
        }
    }

    @Test fun `sources point at real topics`() {
        for (s in First.sources) {
            assertTrue(keys.containsAll(s.topics), "${s.address}: ${s.topics - keys}")
            assertEquals(s.opp == null, s.topics.isNotEmpty(), s.address)
        }
        for (key in keys) {
            val (heard, read) = First.sources.filter { key in it.topics && !it.spare }
                .partition { it.kind == SourceKind.YOUTUBE || it.kind == SourceKind.PODCAST }
            assertTrue(read.size in 2..12, "$key: ${read.size} sources")
            assertTrue(heard.size <= 4, "$key: ${heard.size} channels and podcasts")
        }
    }

    @Test fun `addresses are https and trust is 1 to 5`() {
        for (s in First.sources) {
            assertTrue(s.address.startsWith("https://"), s.address)
            assertTrue(s.home == null || s.home.startsWith("https://"), s.address)
            assertTrue(s.trust in 1..5, s.address)
        }
        for ((site, k) in First.known) assertTrue(k.trust in 1..5, site)
    }

    @Test fun `every source's site is known`() {
        for (s in First.sources) {
            val parts = URI(s.home ?: s.address.substringBefore('?')).host.removePrefix("www.").split('.')
            assertTrue((0 until parts.size - 1).any { parts.drop(it).joinToString(".") in First.known }, s.address)
        }
    }

    /** A title that must fit does so even from a feed; one that must not is dropped even from the topic's own search. */
    @Test fun `the cases agree with Fits`() {
        assertEquals(keys, cases.map { it.topic }.toSet())
        val wrong = cases.filter { c ->
            val t = First.topics.first { it.key == c.topic }
            val item = Item(id = "i", url = "https://example.org/a", canonicalUrl = "https://example.org/a", title = c.title, summary = c.summary, seenAt = 0)
            (Fits.of(item, t.title, t.plan, now = 0, ownSearch = !c.fits).drop == null) != c.fits
        }
        assertEquals(emptyList(), wrong.map { "${it.topic}: ${it.title}" })
        for (key in keys) assertEquals(3 to 2, cases.filter { it.topic == key }.let { c -> c.count { it.fits } to c.count { !it.fits } }, key)
    }
}
