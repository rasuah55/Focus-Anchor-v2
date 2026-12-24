package dev.oneapp.core

import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.mail.ImapBox
import dev.oneapp.core.model.Place
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.net.Unsendable
import dev.oneapp.core.research.PlanByRules
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMemory
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.research.search.Hit
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LeavesThePhoneTest {
    private val clock = TestClock()
    private val net = FakeNet()
    private val noRest = object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }
    private val http = Http(net.client(), Pacer(noRest, clock) { })
    private var key = "k"
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.EXA || name == KeyName.TAVILY } }
    private val used = mutableListOf<String>()
    private var money = true
    private val meter = object : SearchMeter {
        override suspend fun freeLeftToday(name: String) = 0
        override suspend fun order() = listOf("exa", "tavily")
        override suspend fun mayPay(usd: Double) = true
        override suspend fun used(name: String, usd: Double): Double? = if (money) { used.add(name); 1.0 } else null
        override suspend fun down(name: String, why: String?) {}
    }
    private val memory = object : SearchMemory {
        override suspend fun get(key: String): Pair<Long, List<Hit>>? = null
        override suspend fun put(key: String, hits: List<Hit>) {}
    }
    private val desk = SearchDesk(http, keys, meter, memory, clock)
    private val web = PlanQuery("kiln", Place.WEB)

    @Test fun anAddressOrANumberTypedAsASourceIsNotSearched(): Unit = runBlocking {
        for (typed in listOf("ravi.k@gmail.com", "call 98765 43210")) SourceFinder(http, desk, clock).find(typed)
        assertEquals(emptyList(), net.asked.map { it.url.toString() })
    }

    @Test fun anAddressOrALinkInTheSentenceDoesNotReachTheQueries() {
        for (sentence in listOf("Follow news about ravi.k@gmail.com pottery", "grant from https://intranet.example.org/p?id=ravi pottery")) {
            val plan = PlanByRules.plan(sentence, emptyList(), "India", LocalDate.parse("2027-01-04")).plan
            val sent = (plan.queries.map { it.text } + plan.must + plan.may).joinToString(" ")
            assertFalse("gmail" in sent || "intranet" in sent || "ravi" in sent, sent)
            assertTrue("pottery" in sent, sent)
        }
    }

    @Test fun theMailboxCertificateMustBeForItsHost() {
        assertEquals("true", ImapBox.properties("imap.gmail.com").getProperty("mail.imaps.ssl.checkserveridentity"))
    }

    @Test fun aKeyThatCannotBeSentIsNeverInTheErrorText(): Unit = runBlocking {
        val e = assertFailsWith<Unsendable> { http.get("https://api.exa.ai/search", mapOf("x-api-key" to "SECRET\u200B9f3k")) }
        assertFalse("SECRET" in e.message.orEmpty())
        assertTrue(net.asked.isEmpty())
    }

    @Test fun noMoneyAtTheLastMomentSendsNothing(): Unit = runBlocking {
        money = false
        desk.look(web, 0L)
        assertTrue(net.asked.isEmpty(), net.asked.toString())
    }

    @Test fun aServiceThatGaveNoAnswerIsNotPaidAgainThisRun(): Unit = runBlocking {
        net.silent = true
        desk.look(web, 0L)
        desk.look(PlanQuery("glaze", Place.WEB), 0L)
        assertEquals(listOf("exa", "tavily"), used)
    }
}
