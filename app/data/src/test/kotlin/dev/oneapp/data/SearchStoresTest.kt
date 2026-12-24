package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.SettingRow
import dev.oneapp.core.money.For
import dev.oneapp.core.money.Level
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.model.Place
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.Tables
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchStoresTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val net = FakeNet()
    private val status = StatusBook(store.db, clock)
    private val settings = SettingsBook(store)
    private val http = Http(net.client(), Pacer(RestStore(status), clock) {})
    private val keyed = mutableSetOf(KeyName.EXA)
    private val keys = object : Keys {
        override fun get(name: KeyName): String? = if (name in keyed) "test-key" else null
    }
    private val money = MoneyBook(store, settings, Rates(http))
    private val meter = SearchMeterStore(store, settings, money, status, keys)
    private val desk = SearchDesk(http, keys, meter, SearchMemoryStore(status), clock)
    private val query = PlanQuery("gold price", Place.NEWS, "en")
    private val since = clock.now() - 24 * 60 * 60 * 1000L

    @After fun close() = store.db.close()

    private suspend fun limit(inr: String) {
        store.write(By.ME, Action.EditNote("n1", "")) { did = "Changed a setting"; put(Tables.setting, SettingRow(Settings.monthLimitInr.key, inr)) }
    }

    private fun laidFreeNews(exa: String, code: Int = 200) {
        net.on("news.google.com", EMPTY_RSS).on("bing.com/news", EMPTY_RSS).on("api.exa.ai", exa, code = code)
    }

    private suspend fun spendRows() = store.db.daoOf(Tables.spend).many(RoomRawQuery("SELECT * FROM spend WHERE deletedAt IS NULL") { })

    private suspend fun logLines() = store.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log WHERE deletedAt IS NULL") { }).map { it.did }

    @Test fun aFreeSearchLeavesASpendRowOfZero(): Unit = runBlocking {
        laidFreeNews(EXA_ONE_HIT)
        val looked = desk.look(query, since)
        assertEquals(1, looked.items.size)
        assertEquals(true, looked.usedPaid)
        val rows = spendRows()
        assertEquals(listOf("exa"), rows.map { it.service })
        assertEquals(0.0, rows.single().usd)
        assertEquals(0.0, rows.single().inr)
    }

    @Test fun theSameQueryIsRememberedAndNotSentAgain(): Unit = runBlocking {
        laidFreeNews(EXA_ONE_HIT)
        desk.look(query, since)
        val asked = net.asked.size
        val again = desk.look(query, since)
        assertEquals(asked, net.asked.size)
        assertEquals(1, again.items.size)
        assertEquals(1, spendRows().size)
    }

    @Test fun aSwitchOfServiceWritesOneLine(): Unit = runBlocking {
        keyed += KeyName.TAVILY
        laidFreeNews(EXA_NO_HIT, code = 429)
        net.on("api.tavily.com", TAVILY_NO_HIT)
        val looked = desk.look(query, since)
        assertEquals(true, looked.usedPaid)
        assertEquals(listOf("Searching with Tavily: Exa didn't answer."), logLines())
        assertEquals(false, status.get("search:exa")?.ok)
        assertEquals(true, status.get("search:tavily")?.ok)
    }

    @Test fun aKeyThatIsRefusedIsSaidSo(): Unit = runBlocking {
        keyed += KeyName.TAVILY
        laidFreeNews(EXA_NO_HIT, code = 401)
        net.on("api.tavily.com", TAVILY_NO_HIT)
        desk.look(query, since)
        assertEquals(listOf("Searching with Tavily: Exa didn't accept the key."), logLines())
        assertEquals("didn't accept the key", status.get("search:exa")?.detail)
    }

    @Test fun aServiceThatStaysDownIsSaidOnce(): Unit = runBlocking {
        keyed += KeyName.TAVILY
        meter.down("exa", "didn't answer")
        meter.down("exa", "didn't answer")
        assertEquals(1, logLines().size)
    }

    /** "The limit is never crossed": money taken between mayPay and the call means the call isn't made. */
    @Test fun aPaidCallIsRefusedWhenTheMoneyWentMeanwhile(): Unit = runBlocking {
        limit("0")
        assertEquals(false, meter.mayPay(0.004))
        assertEquals(null, meter.used("brave", 0.004))
        assertEquals(0, spendRows().size)
    }

    /** ₹310 a month from 1 January: a day's share is about ₹11, of which ₹6.6 is for anything but the digest. */
    @Test fun atCarefulPaidSearchesGetHalfTheirPart(): Unit = runBlocking {
        limit("310")
        money.book(money.hold(1.3, "openrouter:x", "read_note", For.MINE)!!, 1.3, 1)
        clock.forward(days = 1)
        assertEquals(Level.CAREFUL, money.now().level)
        var calls = 0
        while (calls < 100 && meter.mayPay(0.004)) { meter.used("brave", 0.004); calls++ }
        val budget = money.now()
        assertEquals(true, calls > 0)
        assertEquals(true, budget.otherToday <= budget.dayShare * (1 - budget.digestReserve) / 2 + 0.001)
    }

    private companion object {
        const val EMPTY_RSS = "<?xml version=\"1.0\"?><rss version=\"2.0\"><channel><title>x</title></channel></rss>"
        const val EXA_ONE_HIT = "{\"results\":[{\"title\":\"Gold price rises\",\"url\":\"https://example.com/gold\"}]}"
        const val EXA_NO_HIT = "{\"results\":[]}"
        const val TAVILY_NO_HIT = "{\"results\":[]}"
    }
}
