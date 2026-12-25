package dev.oneapp.core.digest

import dev.oneapp.core.model.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** The first line says how many of the top things are neither urgent nor a deadline. Today is Monday 4 January 2027. */
class FirstLineTest {
    private val monday = LocalDate.parse("2027-01-04")

    /** Five findings of five topics, so that all of them go on top; deadlines by id. */
    private fun line(vararg deadlines: Pair<String, String>): String {
        val by = deadlines.toMap()
        val candidates = (1..5).map { n ->
            val f = Finding(id = "f$n", kind = FindingKind.NEWS, title = "Story $n", what = "Story $n happened.", topicId = "t$n", foundAt = 0, deadline = by["f$n"])
            DigestCandidate(f, 0.5, null, false, false, null)
        }
        val topics = (1..5).associate { "t$it" to DigestTopic("t$it", "Topic $it", null, null, null, monday.minusDays(30), emptyList(), 0.0) }
        return build(DigestInput(day = monday, now = 0, zone = ZoneId.of("Asia/Kolkata"), candidates = candidates, topics = topics,
            urgentOpportunities = emptySet(), dayItems = emptyList(), links = 0, asks = 0, settings = DigestSettings(top = 5))).standing
    }

    @Test fun oneUrgentOneDeadlineAndThreeWorthALook() {
        assertEquals("One thing is urgent. One deadline on Wednesday. Three things are worth a look.", line("f1" to "2027-01-04", "f2" to "2027-01-06"))
        // A deadline tomorrow is urgent too, as Carry counts it.
        assertEquals("Two things are urgent. Three things are worth a look.", line("f1" to "2027-01-04", "f2" to "2027-01-05"))
    }

    @Test fun aDeadlineFarOffIsStillWorthALook() {
        assertEquals("Nothing urgent. Five things are worth a look.", line("f1" to "2027-03-01"))
    }

    @Test fun oneThingAQuietDayAndNeverAFourthSentence() {
        assertEquals("Nothing urgent. One thing is worth a look.", Carry.standing(0, emptyList(), 0, 0, monday, worth = 1))
        assertEquals("Nothing urgent. A quiet day.", Carry.standing(0, emptyList(), 0, 0, monday, quiet = true))
        assertEquals("Nothing urgent. One thing is waiting for a yes.", Carry.standing(0, emptyList(), 0, 1, monday, quiet = true))
        assertEquals("Nothing urgent. Three things are worth a look. One link is waiting for a yes.", Carry.standing(0, emptyList(), 1, 0, monday, worth = 3))
        assertEquals("One thing is urgent. One deadline on Friday. One link is waiting for a yes.", Carry.standing(1, listOf(0, 4), 1, 0, monday, worth = 3))
    }
}
