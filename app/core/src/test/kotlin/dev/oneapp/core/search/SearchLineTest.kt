package dev.oneapp.core.search

import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.SearchEntry
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchLineTest {
    private val today = LocalDate.of(2027, 1, 10)

    @Test fun kindWordsAndLastMonthFilter() {
        val ask = parse("notes about printers last month", today)
        assertEquals(setOf(Kind.NOTE), ask.kinds)
        assertEquals(listOf("printer"), ask.words)
        assertEquals(LocalDate.of(2026, 12, 1), ask.from)
        assertEquals(LocalDate.of(2026, 12, 31), ask.until)
    }

    @Test fun aMonthAfterTodaysIsLastYears() {
        assertEquals(LocalDate.of(2026, 3, 1), parse("in March", today).from)
        assertEquals(LocalDate.of(2026, 3, 31), parse("in March", today).until)
        assertEquals(LocalDate.of(2026, 12, 1), parse("in december", today).from)
        assertEquals(LocalDate.of(2027, 1, 1), parse("in january", today).from)
    }

    @Test fun aYearAndRelativeDays() {
        val year = parse("in 2026", today)
        assertEquals(LocalDate.of(2026, 1, 1) to LocalDate.of(2026, 12, 31), year.from to year.until)
        assertEquals(today to today, parse("today", today).from to parse("today", today).until)
        assertEquals(LocalDate.of(2027, 1, 9), parse("yesterday", today).from)
    }

    @Test fun weeksRunMondayToSunday() {
        val week = parse("this week", today)
        assertEquals(LocalDate.of(2027, 1, 4), week.from)
        assertEquals(LocalDate.of(2027, 1, 10), week.until)
        assertEquals(LocalDate.of(2026, 12, 28), parse("last week", today).from)
    }

    @Test fun stopWordsAreNotSearched() {
        assertEquals(listOf("printer"), parse("about the printers", today).words)
        assertEquals(listOf("may"), parse("may", today).words)
        assertEquals(listOf("cafe"), parse("Café", today).words)
    }

    @Test fun oneLetterOff() {
        assertTrue(oneApart("printr", "printer"))
        assertTrue(oneApart("cafes", "cafe"))
        assertTrue(oneApart("cafe", "cafa"))
        assertFalse(oneApart("prin", "printer"))
        assertFalse(oneApart("cafe", "cafe"))
        assertFalse(oneApart("cafe", "plant"))
    }

    @Test fun cjkWords() {
        assertTrue(isCjkWord("政策"))
        assertFalse(isCjkWord("cafe"))
    }

    @Test fun exactTitleThenTitleThenRestNewerFirst() {
        val ask = parse("cafe", today)
        val exact = entry("exact", "Cafe", at = 0)
        val inTitle = entry("inTitle", "Plan for cafe", at = 1)
        val newerInTitle = entry("newer", "cafe ideas", at = 9)
        val rest = entry("rest", "Other", at = 5)
        assertEquals(listOf("exact", "newer", "inTitle", "rest"), rank(ask, listOf(inTitle, rest, newerInTitle, exact)).map { it.refId })
        assertNull(parse("", today).from)
    }

    private fun entry(id: String, title: String, at: Long) = SearchEntry(kind = Kind.NOTE, refId = id, title = title, body = "", at = at)
}
