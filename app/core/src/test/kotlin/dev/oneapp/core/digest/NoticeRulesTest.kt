package dev.oneapp.core.digest

import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.tasks.AutoTask
import dev.oneapp.core.tasks.AutoTask.Result
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.assertEquals

class NoticeRulesTest {
    private val today: LocalDate = LocalDate.parse("2027-01-04")
    private val fixed: LocalDate = LocalDate.parse("2027-01-15")

    private fun decide(date: LocalDate?, autoTasks: Boolean, alone: String, origin: NoteOrigin) =
        AutoTask.decide(date, today, autoTasks, alone, origin)

    @Test fun typedNoteWithAFixedDateFollowsMySettingAlone() {
        assertEquals(Result.ADD, decide(fixed, false, "alone", NoteOrigin.TYPED))
        assertEquals(Result.OFFER, decide(fixed, false, "ask", NoteOrigin.TYPED))
        assertEquals(Result.NOTHING, decide(fixed, false, "off", NoteOrigin.TYPED))
        assertEquals(Result.ADD, decide(fixed, true, "off", NoteOrigin.TYPED))
    }

    @Test fun typedTaskLineWithoutADateFollowsTheProject() {
        assertEquals(Result.ADD, decide(null, true, "off", NoteOrigin.TYPED))
        assertEquals(Result.OFFER, decide(null, false, "alone", NoteOrigin.TYPED))
    }

    @Test fun otherOriginsOnlyEverAsk() {
        for (origin in listOf(NoteOrigin.SHARED, NoteOrigin.FILE, NoteOrigin.DESKTOP)) {
            assertEquals(Result.OFFER, decide(fixed, true, "alone", origin))
            assertEquals(Result.OFFER, decide(null, true, "alone", origin))
        }
    }

    @Test fun importedNotesAndPastDatesNeverMakeATask() {
        val past = LocalDate.parse("2027-01-01")
        assertEquals(Result.NOTHING, decide(past, true, "alone", NoteOrigin.KEEP))
        assertEquals(Result.NOTHING, decide(past, false, "alone", NoteOrigin.FOCUSANCHOR))
        assertEquals(Result.NOTHING, decide(fixed, false, "alone", NoteOrigin.KEEP))
        assertEquals(Result.NOTHING, decide(null, true, "alone", NoteOrigin.FOCUSANCHOR))
        assertEquals(Result.NOTHING, decide(past, true, "alone", NoteOrigin.TYPED))
        assertEquals(Result.NOTHING, decide(past, true, "alone", NoteOrigin.SHARED))
    }

    @Test fun sentenceExampleMakesATaskAloneWithItsDueDate() {
        assertEquals(Result.ADD, AutoTask.decide(LocalDate.parse("2027-01-15"), today, false, "alone", NoteOrigin.TYPED))
    }

    private fun cand(
        id: String, sites: Int = 1, new: Int = 0, usual: Double = 0.0, history: Int = 30,
        decision: Boolean = false, trust: Int = 0, announced: Boolean = false,
    ) = BigCandidate(id, sites, new, usual, history, decision, trust, announced)

    private fun big(c: BigCandidate) = BigNews.pick(listOf(c), sentToday = 0, perDay = 5).isNotEmpty()

    @Test fun bigNewsSpreadWithFullHistory() {
        assertEquals(true, big(cand("a", sites = 3, new = 9, usual = 3.0)))
        assertEquals(false, big(cand("a", sites = 3, new = 8, usual = 3.0)))
        assertEquals(false, big(cand("a", sites = 4, new = 4, usual = 0.5)))
    }

    @Test fun bigNewsWithShortHistoryNeedsFiveSites() {
        assertEquals(true, big(cand("a", sites = 5, new = 5, usual = 0.0, history = 3)))
        assertEquals(false, big(cand("a", sites = 4, new = 5, usual = 0.0, history = 3)))
    }

    @Test fun decisionCaseNeedsTrustFour() {
        assertEquals(true, big(cand("a", sites = 1, decision = true, trust = 4)))
        assertEquals(false, big(cand("a", sites = 1, decision = true, trust = 3)))
    }

    @Test fun announcedOrCappedNewsIsNotPicked() {
        assertEquals(emptyList(), BigNews.pick(listOf(cand("a", sites = 5, history = 3, announced = true)), 0, 5))
        assertEquals(listOf("a", "b"), BigNews.pick(listOf(cand("a", sites = 5, history = 3), cand("b", sites = 5, history = 3), cand("c", sites = 5, history = 3)), 0, 2))
        assertEquals(1, BigNews.pick(listOf(cand("a", sites = 5, history = 3), cand("b", sites = 5, history = 3)), 1, 2).size)
    }

    @Test fun decisionCasesComeFirstThenMostSites() {
        val picked = BigNews.pick(
            listOf(cand("sites5", sites = 5, history = 3), cand("decision", sites = 1, decision = true, trust = 5), cand("sites9", sites = 9, history = 3)),
            sentToday = 0, perDay = 2,
        )
        assertEquals(listOf("decision", "sites9"), picked)
    }

    private val midnight = LocalTime.parse("22:00")
    private val morning = LocalTime.parse("08:00")

    @Test fun quietHoursEndAtEight() {
        assertEquals(LocalDateTime.parse("2027-01-05T08:00"), Quiet.until(LocalDateTime.parse("2027-01-04T23:00"), midnight, morning))
        assertEquals(LocalDateTime.parse("2027-01-04T08:00"), Quiet.until(LocalDateTime.parse("2027-01-04T07:59"), midnight, morning))
        assertEquals(null, Quiet.until(LocalDateTime.parse("2027-01-04T08:00"), midnight, morning))
        assertEquals(null, Quiet.until(LocalDateTime.parse("2027-01-04T21:59"), midnight, morning))
    }

    @Test fun equalTimesMeanNoQuietHours() {
        assertEquals(null, Quiet.until(LocalDateTime.parse("2027-01-04T23:00"), midnight, midnight))
    }
}
