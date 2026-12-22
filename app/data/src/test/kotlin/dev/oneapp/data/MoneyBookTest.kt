package dev.oneapp.data

import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.For
import dev.oneapp.core.money.Level
import dev.oneapp.core.money.Rates
import dev.oneapp.core.money.inrOf
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MoneyBookTest {
    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val net = FakeNet()
    private val money = moneyBook(store, net)

    @After fun close() = store.db.close()

    private fun moneyBook(store: Store, net: FakeNet) =
        MoneyBook(store, SettingsBook(store), Rates(Http(net.client(), Pacer(RestStore(StatusBook(store.db, clock)), clock) {})))

    /** Dollars that cost these rupees at the fallback rate (no rate answers in these tests) and the default fees. */
    private fun usdFor(inr: Double) = inr / inrOf(1.0, 95.0, 5.5, 18.0)

    private suspend fun setting(on: Store, s: Setting<*>, text: String) {
        on.write(By.ME, Action.EditNote("n1", "")) { did = "Changed a setting"; put(Tables.setting, SettingRow(s.key, text)) }
    }

    /** Spends these rupees at once, under the given kind of money. */
    private suspend fun spend(inr: Double, what: For = For.MINE) {
        val held = assertNotNull(money.hold(usdFor(inr), "openrouter:test", "job", what))
        money.book(held, usdFor(inr), 1)
    }

    @Test fun twoHoldsAtOnceWithOneRupeeLeftGrantOnlyOne(): Unit = runBlocking {
        spend(1999.0)
        val holds = listOf(
            async(Dispatchers.Default) { money.hold(usdFor(0.6), "exa", "t1", For.MINE) },
            async(Dispatchers.Default) { money.hold(usdFor(0.6), "exa", "t2", For.MINE) },
        ).awaitAll()
        assertEquals(1, holds.count { it != null })
        assertEquals(1, holds.count { it == null })
    }

    @Test fun fiftyCallsAtOnceNeverPassTheLimit(): Unit = runBlocking {
        spend(1999.0)
        val granted = (1..50).map { n -> async(Dispatchers.Default) { money.hold(usdFor(0.3), "exa", "t$n", For.MINE) } }.awaitAll().filterNotNull()
        assertEquals(3, granted.size, "0.90 of the 1.00 fits; a fourth (1.20) does not")
        val b = money.now()
        assertTrue(b.spent + b.held <= 2000.0 + 1e-6, "spent ${b.spent} + held ${b.held}")
    }

    @Test fun bookingTwiceCountsOnce(): Unit = runBlocking {
        val held = assertNotNull(money.hold(usdFor(10.0), "exa", "t", For.MINE))
        money.book(held, usdFor(10.0), 1)
        money.book(held, usdFor(10.0), 1)
        assertEquals(10.0, money.now().spent, 0.01)
    }

    @Test fun releasingAHoldFreesItsMoneyAndABookedOneIsLeftAlone(): Unit = runBlocking {
        setting(store, Settings.monthLimitInr, "100")
        val held = assertNotNull(money.hold(usdFor(60.0), "exa", "t", For.MINE))
        assertNull(money.hold(usdFor(50.0), "exa", "t", For.MINE))
        money.release(held)
        assertEquals(0.0, money.now().held, 0.01)
        val again = assertNotNull(money.hold(usdFor(60.0), "exa", "t", For.MINE))
        money.book(again, usdFor(60.0), 1)
        money.release(again)
        assertEquals(60.0, money.now().spent, 0.01)
    }

    @Test fun aHoldNeverBookedStillCountsAfterTwoHours(): Unit = runBlocking {
        setting(store, Settings.monthLimitInr, "100")
        assertNotNull(money.hold(usdFor(60.0), "exa", "t", For.MINE))
        clock.forward(minutes = 30)
        assertEquals(60.0, money.now().held, 0.01, "young: held")
        clock.forward(hours = 2)
        val later = money.now()
        assertEquals(0.0, later.held, 0.01)
        assertEquals(60.0, later.spent, 0.01, "after two hours it is spent")
        assertNull(money.hold(usdFor(50.0), "exa", "t", For.MINE), "60 is spent, so 50 more passes the 100")
        assertNotNull(money.hold(usdFor(40.0), "exa", "t", For.MINE))
    }

    @Test fun aCostAtTheEndOfJanuaryAndOneAtTheStartOfFebruaryCountInDifferentMonths(): Unit = runBlocking {
        clock.set("2027-01-31T23:59")
        val january = assertNotNull(money.hold(usdFor(10.0), "exa", "t", For.MINE))
        money.book(january, usdFor(10.0), 1)
        assertEquals("2027-01", assertNotNull(store.get(Tables.spend, january.id)).month)
        clock.forward(minutes = 2)
        val feb = money.now()
        assertEquals(0.0, feb.spent, 0.01, "January's cost is not February's")
        assertEquals(1, feb.dayOfMonth)
        assertEquals(28, feb.daysInMonth)
        val february = assertNotNull(money.hold(usdFor(10.0), "exa", "t", For.MINE))
        money.book(february, usdFor(10.0), 1)
        assertEquals("2027-02", assertNotNull(store.get(Tables.spend, february.id)).month)
        assertEquals(10.0, money.now().spent, 0.01)
    }

    @Test fun aClockSetBackToJanuaryFreesNoMoney(): Unit = runBlocking {
        setting(store, Settings.monthLimitInr, "100")
        clock.set("2027-02-10T09:00")
        spend(40.0)
        clock.set("2027-01-15T09:00")
        val b = money.now()
        assertEquals(40.0, b.spent, 0.01)
        assertEquals(1, b.dayOfMonth)
        assertNull(money.hold(usdFor(70.0), "exa", "t", For.MINE), "40 + 70 is over 100 though the clock says January")
        val january = assertNotNull(money.hold(usdFor(50.0), "exa", "t", For.MINE))
        assertEquals("2027-02", assertNotNull(store.get(Tables.spend, january.id)).month, "a new row counts in the month that is still open")
    }

    @Test fun aFreeCallIsAlwaysGranted(): Unit = runBlocking {
        setting(store, Settings.monthLimitInr, "0")
        assertNotNull(money.hold(0.0, "search", "t", For.DIGEST))
        assertNull(money.hold(usdFor(0.10), "search", "t", For.DIGEST))
    }

    @Test fun theRateAnswerIsUsedWhenItIsInRange(): Unit = runBlocking {
        net.on("open.er-api.com", """{"rates":{"INR":80.0}}""")
        val held = assertNotNull(moneyBook(store, net).hold(1.0, "exa", "t", For.MINE))
        assertEquals(inrOf(1.0, 80.0, 5.5, 18.0), assertNotNull(store.get(Tables.spend, held.id)).inr, 0.001)
    }

    @Test fun aRateOutsideFiftyToTwoHundredIsRefusedForTheSetting(): Unit = runBlocking {
        net.on("open.er-api.com", """{"rates":{"INR":900.0}}""").on("frankfurter", """{"rates":{"INR":40.0}}""")
        val held = assertNotNull(moneyBook(store, net).hold(1.0, "exa", "t", For.MINE))
        assertEquals(inrOf(1.0, 95.0, 5.5, 18.0), assertNotNull(store.get(Tables.spend, held.id)).inr, 0.001)
    }

    // ---- the played month: 30 days of fixed prices, each run on its own database

    private class Played(val spent: Double, val levels: List<Level>, val overOnDay: Int?)

    /** One pass through April (30 days) at this limit. Each day: cards at the level read first, then paid searches (stopping at TIGHT or NONE), a dig at NORMAL, two questions. */
    private suspend fun playMonth(limit: Int): Played {
        val own = memoryStore(clock)
        try {
            clock.set("2027-04-01T08:00")
            setting(own, Settings.monthLimitInr, limit.toString())
            val book = moneyBook(own, FakeNet())
            val levels = mutableListOf<Level>()
            var overOnDay: Int? = null
            repeat(30) { day ->
                if (day > 0) clock.forward(days = 1)
                val start = book.now().level
                levels += start
                val cards = when (start) { Level.NORMAL -> 12; Level.CAREFUL -> 3; Level.TIGHT -> 1; Level.NONE -> 0 }
                repeat(cards) { i -> pay(book, 0.10, "openrouter:test", "topic-${(day * 12 + i) % 60 + 1}", For.DIGEST) }
                val middle = book.now().level
                val searches = when (middle) { Level.NORMAL -> 20; Level.CAREFUL -> 10; else -> 0 }
                for (i in 1..searches) {
                    if (book.now().level.let { it == Level.TIGHT || it == Level.NONE }) break
                    pay(book, 0.50, "exa", "search", For.OTHER)
                }
                if (book.now().level == Level.NORMAL) pay(book, 3.0, "openrouter:test", "dig", For.OTHER)
                if (book.now().level != Level.NONE) repeat(2) { pay(book, 0.20, "openrouter:test", "ask", For.MINE) }
                val b = book.now()
                if (overOnDay == null && b.spent + b.held > limit + 1e-6) overOnDay = day + 1
            }
            return Played(book.now().spent, levels, overOnDay)
        } finally {
            own.db.close()
        }
    }

    /** One paid call: held, then booked at the same rupee price. A refused hold is skipped. */
    private suspend fun pay(book: MoneyBook, inr: Double, service: String, job: String, what: For) {
        val held = book.hold(usdFor(inr), service, job, what) ?: return
        book.book(held, usdFor(inr), 1)
    }

    @Test fun theMonthAt2000IsNormalEveryDayAndSpendsWhatTheTableSays(): Unit = runBlocking {
        val played = playMonth(2000)
        assertTrue(played.levels.all { it == Level.NORMAL }, "NORMAL every day: ${played.levels}")
        assertEquals(438.0, played.spent, 5.0)
        assertNull(played.overOnDay)
    }

    @Test fun theMonthAt600SpendsWhatTheTableSaysAndNeverPassesIt(): Unit = runBlocking {
        val played = playMonth(600)
        assertNull(played.overOnDay)
        assertEquals(423.0, played.spent, 5.0)
    }

    @Test fun theMonthAt300SpendsWhatTheTableSaysAndNeverPassesIt(): Unit = runBlocking {
        val played = playMonth(300)
        assertNull(played.overOnDay)
        assertEquals(278.0, played.spent, 5.0)
    }

    @Test fun theMonthAt100SpendsWhatTheTableSaysAndNeverPassesIt(): Unit = runBlocking {
        val played = playMonth(100)
        assertNull(played.overOnDay)
        assertEquals(99.0, played.spent, 5.0)
    }

    @Test fun theMonthAt10PassesAllFourLevelsAndNeverGoesOver(): Unit = runBlocking {
        val played = playMonth(10)
        assertNull(played.overOnDay)
        assertEquals(9.0, played.spent, 5.0)
        assertEquals(setOf(Level.NORMAL, Level.CAREFUL, Level.TIGHT, Level.NONE), played.levels.toSet())
    }

    @Test fun theMonthAt0SpendsNothing(): Unit = runBlocking {
        val played = playMonth(0)
        assertEquals(0.0, played.spent, 0.0)
        assertTrue(played.levels.all { it == Level.NONE })
    }
}
