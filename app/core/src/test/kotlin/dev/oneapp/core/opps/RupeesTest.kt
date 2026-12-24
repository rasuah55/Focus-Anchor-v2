package dev.oneapp.core.opps

import dev.oneapp.core.TestClock
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RupeesTest {
    private val rate92 = { c: String -> if (c == "USD") 92.5 else null }
    private val noRate = { _: String -> null }
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val london = ZoneId.of("Europe/London")
    private val now = TestClock().now()

    private fun one(text: String): Amount = Rupees.find(text).single()
    private fun shown(text: String, rate: (String) -> Double? = rate92): String = Rupees.show(one(text), rate)
    private fun at(local: String, zone: ZoneId): Long = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    // O2.5 passes when 1
    @Test fun usdMonthlyAtTheRateShowsRupeesAndTheOriginal() {
        assertEquals("about ₹42,000 a month (USD 450)", shown("USD 450 a month"))
    }

    @Test fun aRangeShowsBothEndsInRupeesAndInTheOriginal() {
        assertEquals("about ₹42,000 to ₹56,000 a month (USD 450 to 600)", shown("USD 450 to 600 a month"))
    }

    @Test fun aFeeInDollarsRoundsToTheHundredsOfRupees() {
        assertEquals("about ₹1,900 (USD 20)", shown("USD 20 application fee"))
    }

    @Test fun roundingIsHalfUpAtEachStep() {
        assertEquals("about ₹93 (USD 1)", shown("USD 1 application fee"))
    }

    @Test fun withoutARateTheOriginalAloneIsShown() {
        assertEquals("USD 450 a month", shown("USD 450 a month", noRate))
        assertEquals("USD 450 to 600 a month", shown("USD 450 to 600 a month", noRate))
    }

    @Test fun rupeesAreShownExactlyWithIndianGrouping() {
        assertEquals("₹15,000 a month", shown("₹15,000 a month"))
        assertEquals("₹7,000 to ₹10,000 a month", shown("₹ 7,000 - 10,000 /month"))
        assertEquals("₹4,63,000 a year", shown("salary INR 4,63,000 a year"))
    }

    @Test fun lakhAndCroreAreMultiplied() {
        assertEquals("₹5,00,000 a year", shown("₹5 lakh a year"))
        assertEquals("₹3,00,000 a year", shown("INR 3,00,000/- for a period of one year"))
        assertEquals(10_000_000.0, one("₹1 crore prize").low, 1e-9)
    }

    @Test fun kMultipliesByAThousand() {
        assertEquals(5_000.0, one("salary $5k a month").low, 1e-9)
    }

    @Test fun aBareNumberIsNotMoney() {
        // O2.5 passes when 4
        assertTrue(Rupees.find("followers. 5").isEmpty())
    }

    @Test fun anAdvertPriceWithNoPeriodOrMoneyWordIsNotPay() {
        assertTrue(Rupees.find("₹599 Custom job alerts").isEmpty())
    }

    @Test fun aZeroApplicationFeeIsNoFee() {
        assertTrue(Rupees.find("Application Fee 0 US Dollar").isEmpty())
    }

    @Test fun aFeeInUsDollarWordsIsAFeeInDollars() {
        val a = one("Application Fee 400 US Dollar")
        assertEquals(Amount(400.0, null, "USD", null), a)
        assertEquals("about ₹37,000 (USD 400)", Rupees.show(a, rate92))
    }

    @Test fun anEntryFeeInRupeesIsCountedOnce() {
        assertEquals(Amount(200.0, null, "INR", null), one("Entry Fee: ₹200"))
    }

    // O2.5 passes when 2
    @Test fun anAoeDeadlineGivesTheInstantInMyZone() {
        val d = Deadlines.read("Deadline: 23:59 AoE, Thursday 14 January 2027", null, kolkata, now)!!
        assertEquals(at("2027-01-15T17:29", kolkata), d.instant)
        assertEquals("2027-01-15", d.day)
    }

    // O2.5 passes when 3
    @Test fun aDeadlineWithNoTimeIsTheEndOfItsDayInTheOrganisersZone() {
        val d = Deadlines.read("Deadline: 12 March 2027", "IN", london, now)!!
        assertEquals(at("2027-03-12T18:29", london), d.instant)
        assertEquals("2027-03-12", d.day)
        assertEquals("closes 12 March", d.words)
    }

    @Test fun eodIsTheEndOfTheDay() {
        val d = Deadlines.read("Deadline: EOD 12 March 2027", null, kolkata, now)!!
        assertEquals(at("2027-03-12T23:59", kolkata), d.instant)
    }

    @Test fun noonIsTwelve() {
        val d = Deadlines.read("Deadline: noon 12 March 2027", null, kolkata, now)!!
        assertEquals(at("2027-03-12T12:00", kolkata), d.instant)
    }

    @Test fun aDeadlineWithNoYearIsItsNextFutureDate() {
        val d = Deadlines.read("Deadline: 12 March", null, kolkata, now)!!
        assertEquals("2027-03-12", d.day)
        assertEquals("closes 12 March, no year given", d.words)
    }

    @Test fun aDayThatHasPassedThisYearIsNextYear() {
        val d = Deadlines.read("Deadline: 2 January", null, kolkata, now)!!
        assertEquals("2028-01-02", d.day)
        assertEquals("closes 2 January 2028, no year given", d.words)
    }

    @Test fun ofSeveralDeadlinesTheEarliestFutureOneCounts() {
        val d = Deadlines.read("Deadline: 12 March 2027. Deadline: 5 February 2027.", null, kolkata, now)!!
        assertEquals("2027-02-05", d.day)
    }

    @Test fun ifAllAreGoneTheLatestPastOneCounts() {
        val d = Deadlines.read("Deadline: 1 December 2026 and deadline: 2 December 2026", null, kolkata, now)!!
        assertEquals("2026-12-02", d.day)
        assertTrue(d.instant < now)
    }

    @Test fun aDateWithoutADeadlineWordIsNoDeadline() {
        assertEquals(null, Deadlines.read("The event is on 12 March 2027", null, kolkata, now))
    }

    @Test fun rollingAndOngoingAreNoDeadline() {
        assertEquals(null, Deadlines.read("Deadline: rolling", null, kolkata, now))
        assertEquals(null, Deadlines.read("Applications are ongoing", null, kolkata, now))
    }

    @Test fun aMonthAloneIsNotADay() {
        assertEquals(null, Deadlines.read("Deadline: March 2027", null, kolkata, now))
    }

    @Test fun upToStaysAMaximum() {
        assertEquals("up to ₹5,00,000", shown("Grant of up to ₹5 lakh"))
        assertEquals("up to about ₹46,000 (USD 500)", shown("Prize: upto USD 500"))
    }

    @Test fun aRangeSharesItsUnitOnlyWhenTheFiguresRise() {
        assertEquals("₹5,00,000 to ₹10,00,000 a year", shown("₹5-10 lakh a year"))
        assertEquals("₹50,000 to ₹1,00,000 a year", shown("Stipend ₹50,000 to 1 lakh a year"))
        assertEquals("₹6,00,000 a year", shown("Salary ₹6 LPA"))
    }

    @Test fun millionsAreNotOnes() {
        assertEquals(1_000_000.0, one("a $1 million prize").low, 1e-9)
        assertEquals(5_000_000.0, one("a grant of $5M").low, 1e-9)
    }

    @Test fun twoCurrenciesAreNeverOneRange() {
        assertEquals(Amount(450.0, 600.0, "USD", "month"), one("USD 450 - USD 600 a month"))
        assertEquals(null, one("prize of £500 to $600").high)
        assertEquals(null, one("Prize $500 to 3 winners").high)
    }

    @Test fun otherWaysOfSayingHowOften() {
        assertEquals("hour", one("$20 an hour").per)
        assertEquals("month", one("₹15,000 p.m.").per)
        assertEquals("month", one("₹15,000 monthly").per)
        assertEquals("year", one("₹4,00,000 per annum").per)
    }

    @Test fun aFeeIsNeverThePay() {
        assertEquals(50_000.0, Rupees.pay("Entry fee: ₹200. Prize: ₹50,000")?.low)
        assertEquals(200.0, Rupees.fee("Entry fee: ₹200. Prize: ₹50,000")?.low)
        assertEquals(null, Rupees.pay("Participation fee of ₹300"))
    }

    @Test fun noFeeWinsAndIsSaidApartFromUnknown() {
        assertTrue(Rupees.free("There is no application fee."))
        assertTrue(Rupees.free("Application Fee: No Fee"))
        assertEquals(null, Rupees.fee("Free to apply. Late application fee: $20"))
        assertEquals(false, Rupees.free("Application fee: $0.50"))
        assertEquals(false, Rupees.free("A grant for writers"))
    }

    private fun closes(text: String, country: String? = null, mine: ZoneId = kolkata) = Deadlines.read(text, country, mine, now)

    @Test fun theLineShownGivesMyTimeAndThePagesOwn() {
        assertEquals("closes 15 January at 17:29 your time (23:59 AoE)", closes("Deadline: 23:59 AoE, Thursday 14 January 2027")!!.words)
        assertEquals("closes 12 March", closes("Deadline: 12 March 2027")!!.words)
        assertEquals("closes 12 March at 17:00", closes("Deadline: 12 March 2027, 5 p.m. IST")!!.words)
        assertEquals("closes Friday", closes("Apply by 8 January 2027")!!.words)
    }

    @Test fun indianAndOtherWaysOfWritingADate() {
        for (written in listOf("31st January, 2027", "31 Jan' 27", "31-Jan-2027", "31/01/2027", "2027-01-31", "31st of January 2027")) {
            assertEquals("2027-01-31", closes("Last date to apply – $written")?.day, written)
        }
    }

    @Test fun theDateNearestTheDeadlineWordCounts() {
        assertEquals("2027-03-12", closes("The course starts 1 February 2027. Deadline: 12 March 2027")?.day)
        assertEquals("2027-03-12", closes("Event on 1 February 2027\nDeadline: 12 March 2027")?.day)
        assertEquals(null, closes("Deadline: rolling\nStarts 1 June 2027"))
        assertEquals(null, closes("Starts 1 February 2027. Deadline: to be announced"))
    }

    @Test fun aRangeClosesAtItsEnd() {
        assertEquals("2027-03-15", closes("Apply by: 1 March to 15 March 2027")?.day)
        assertEquals("2027-02-12", closes("Deadline: Jan 5 - Feb 12, 2027")?.day)
    }

    @Test fun zonesAndStampsAreReadAsWritten() {
        assertEquals(at("2027-03-12T23:59", kolkata), closes("Deadline: 2027-03-12T23:59:00+05:30", mine = london)!!.instant)
        assertEquals(at("2027-03-12T17:00", ZoneId.of("UTC")), closes("Deadline: 12 March 2027, 17:00 GMT")!!.instant)
        assertEquals(at("2027-03-12T23:59", kolkata), closes("Deadline: 11:59 pm IST 12 March 2027", "US")!!.instant)
        assertEquals(at("2027-07-12T17:00", ZoneId.of("America/New_York")), closes("Deadline: 12 July 2027 5pm ET")!!.instant)
        val again = closes("Deadline: 23:59 AoE, 14 January 2027")!!
        assertEquals(again.instant, closes("Deadline: " + again.written)!!.instant)
    }

    @Test fun aTimeOfSomethingElseIsNotTheDeadlines() {
        assertEquals(at("2027-03-12T23:59", kolkata), closes("Talk at 10:00 am. Deadline: 12 March 2027")!!.instant)
    }
}
