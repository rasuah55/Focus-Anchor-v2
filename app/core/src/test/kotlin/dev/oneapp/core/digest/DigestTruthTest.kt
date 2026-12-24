package dev.oneapp.core.digest

import dev.oneapp.core.model.*
import dev.oneapp.core.research.Judge
import dev.oneapp.core.research.Shift
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** Lines the app says about what it found, in the states where they were not true. */
class DigestTruthTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2027, 1, 4)
    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private fun finding(id: String, what: String, numbers: List<String> = emptyList()) = Finding(
        id = id, kind = FindingKind.NEWS, title = "Rates", what = what, foundAt = at("2027-01-04T08:00"), keep = KeyFacts(numbers = numbers))

    @Test fun aNumberInsideAnotherNumberIsStillAdded() {
        val f = finding("a", "Rates for home loans rose 15% last year. The bank then cut them by 5%.", listOf("15%", "5%"))
        assertEquals("Rates for home loans rose 15% last year · 5%", Shorten.line(f, Form.TWO_LINES, today))
    }

    @Test fun japaneseSentencesAreSentences() {
        val text = "日本銀行は政策金利を引き上げることを決めました。市場では円を買う動きが強まっています。"
        assertEquals(listOf("日本銀行は政策金利を引き上げることを決めました。", "市場では円を買う動きが強まっています。"), Shorten.keySentences(text, 2, today = today))
    }

    @Test fun aNumberAYearApartNamesTheYears() {
        val old = finding("a", "US card late payments were 3.2% in December 2025.")
        val new = finding("b", "US card late payments were 3.5% in December 2026.")
        assertEquals("Cards: 3.2% in December 2025, 3.5% in December 2026", Shift.find("Cards", listOf(old, new), today)?.title)
    }

    @Test fun nothingNewSinceAWeekdayOnlyWithinTheWeek() {
        val now = at("2027-01-04T09:00")
        fun line(found: String) = Judge.newsLine(at(found), at("2027-01-04T08:00"), now, zone)
        assertEquals("Nothing new since 10 December 2026.", line("2026-12-10T10:00"))
        assertEquals("Nothing new since 28 December 2026.", line("2026-12-28T10:00"))
        assertEquals("Nothing new since Tuesday.", line("2026-12-29T10:00"))
        assertEquals("Nothing new since this morning.", line("2027-01-04T07:00"))
    }
}
