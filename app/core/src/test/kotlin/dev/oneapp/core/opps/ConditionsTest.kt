package dev.oneapp.core.opps

import dev.oneapp.core.model.Verdict
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConditionsTest {
    private val today: LocalDate = LocalDate.of(2027, 1, 4)
    private val inForty = today.plusDays(40)
    private val inYear = today.plusDays(400)

    private fun one(text: String, profile: Map<String, String>, deadline: LocalDate? = inForty) = Conditions.check(text, profile, today, deadline).single()

    @Test fun ageInsideTheRangeIsMet() {
        val c = one("aged between 18 and 35 years", mapOf("ageBand" to "25 to 29"))
        assertEquals(Verdict.MET, c.verdict)
        assertEquals("You're 25 to 29.", c.why)
    }

    @Test fun ageHalfInsideIsUnknown() {
        val c = one("aged between 27 and 40", mapOf("ageBand" to "25 to 29"))
        assertEquals(Verdict.UNKNOWN, c.verdict)
        assertEquals("Depends on your exact age.", c.why)
    }

    @Test fun usOnlyForAnIndianIsShortAndCantBeDone() {
        val c = Conditions.check("US only", mapOf("country" to "India"), today, inForty)
        assertEquals(Verdict.SHORT, c.single().verdict)
        assertTrue(c.single().why!!.endsWith("Can't be changed in time."))
        assertTrue(Conditions.cantBeDone(c))
    }

    @Test fun usOnlyForAnAmericanIsMet() {
        assertEquals(Verdict.MET, one("US only", mapOf("country" to "United States")).verdict)
    }

    @Test fun aMastersRequiredWithABachelorsIsShortAndCantBeDone() {
        val c = Conditions.check("Master's degree required", mapOf("education" to "Bachelor's"), today, inForty)
        assertEquals(Verdict.SHORT, c.single().verdict)
        assertEquals("It wants a Master's. Can't be changed in time.", c.single().why)
        assertTrue(Conditions.cantBeDone(c))
    }

    @Test fun aMastersOrHigherIsMetAndAStudentIsUnknown() {
        assertEquals(Verdict.MET, one("Master's degree required", mapOf("education" to "PhD")).verdict)
        assertEquals(Verdict.UNKNOWN, one("Master's degree required", mapOf("education" to "Studying: Master's")).verdict)
    }

    @Test fun oneYearOfWorkWithFortyDaysLeftIsShortAndCantBeChanged() {
        val c = Conditions.check("At least 3 years of experience", mapOf("years" to "1"), today, inForty)
        assertEquals(Verdict.SHORT, c.single().verdict)
        assertEquals("It wants 3 years, you have 1. Can't be changed in time.", c.single().why)
        assertTrue(Conditions.cantBeDone(c))
    }

    @Test fun oneYearOfWorkWithAYearLeftThereIsTime() {
        val c = Conditions.check("At least 2 years of experience", mapOf("years" to "1"), today, inYear)
        assertEquals("It wants 2 years, you have 1. There's time to fix it.", c.single().why)
        assertFalse(Conditions.cantBeDone(c))
    }

    @Test fun aFeeWithinWhatICanPutInIsMet() {
        val c = one("Entry Fee: ₹200", mapOf("money" to "₹2,000"))
        assertEquals(Verdict.MET, c.verdict)
        assertEquals("Within what you can put in.", c.why)
    }

    @Test fun aFeeAboveWhatICanPutInIsShortWithTime() {
        val c = Conditions.check("Entry Fee: ₹3,000", mapOf("money" to "₹2,000"), today, today.plusDays(40))
        assertEquals("Above what you can put in. There's time to fix it.", c.single().why)
        assertFalse(Conditions.cantBeDone(c))
    }

    @Test fun aFeeAboveWhatICanPutInWithTenDaysLeftCantBeDone() {
        val c = Conditions.check("Entry Fee: ₹3,000", mapOf("money" to "₹2,000"), today, today.plusDays(10))
        assertEquals(Verdict.SHORT, c.single().verdict)
        assertTrue(Conditions.cantBeDone(c))
    }

    @Test fun noFeeWinsOverAFeeAmount() {
        val c = Conditions.check("There is no registration fee. Application Fee: ₹200", mapOf("money" to "₹2"), today, inForty)
        assertEquals(listOf(Verdict.MET), c.map { it.verdict })
        assertEquals("No fee.", c.single().why)
    }

    @Test fun anEmptyProfileLineIsUnknown() {
        assertEquals("Your profile doesn't say.", one("aged between 18 and 35 years", emptyMap()).why)
        assertEquals(Verdict.UNKNOWN, one("US only", emptyMap()).verdict)
        assertEquals(Verdict.UNKNOWN, one("Entry Fee: ₹200", emptyMap()).verdict)
    }

    @Test fun theEdgesOfAnAgeBandCount() {
        assertEquals(Verdict.MET, one("at least 18 years old", mapOf("ageBand" to "18 to 24")).verdict)
        assertEquals(Verdict.SHORT, one("at least 18 years old", mapOf("ageBand" to "Under 18")).verdict)
        assertEquals(Verdict.MET, one("under 30 years old", mapOf("ageBand" to "25 to 29")).verdict)
    }

    @Test fun aNoDeadlineLeavesNoTimeForAMissingYear() {
        val c = Conditions.check("At least 3 years of experience", mapOf("years" to "1"), today, null)
        assertTrue(Conditions.cantBeDone(c))
    }

    @Test fun theFitExampleScoresZeroPointEightSevenFive() {
        val input = FitInput(
            title = "Paid writing fellowship for photo books, online, no fee", text = "", topicWords = listOf("photo", "book", "writing"),
            profile = mapOf("skills" to "writing, Kotlin", "wants" to "paid writing", "city" to "Mumbai"),
            where = null, remote = true, hours = null, fee = null, declined = emptyList(),
        )
        assertEquals(0.875, OppFit.score(input), 1e-9)
    }
}
