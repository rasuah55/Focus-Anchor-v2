package dev.oneapp.core.log

import dev.oneapp.core.model.By
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.Undo
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiaryTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.parse("2027-01-04")
    private fun at(time: String) = day.atTime(java.time.LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()
    private var seq = 0

    private fun entry(type: String, did: String, time: String = "10:00", by: By = By.APP, undo: Undo = Undo.CAN, at: Long = at(time)) = LogEntry(
        id = "e${seq++}", at = at, by = by, did = did, action = """{"type":"$type"}""", undo = undo, rev = seq.toLong())

    @Test fun threeAppFilingsInADayAreOneLine() {
        val rows = Diary.days(listOf(entry("file_note", "Filed under Photo book", "09:00"), entry("file_note", "Filed under Photo book", "09:01"),
            entry("file_note", "Filed under Tax", "09:02")), zone).single().rows
        assertEquals(listOf("Filed 3 notes"), rows.map { it.line })
        assertEquals(3, rows.single().entries.size)
    }

    @Test fun otherKindsOrOthersOrUndoStatesDoNotGroup() {
        val rows = Diary.days(listOf(entry("file_note", "a", "09:00"), entry("file_note", "b", "09:01", by = By.ME),
            entry("file_note", "c", "09:02", undo = Undo.NEVER)), zone).single().rows
        assertEquals(3, rows.size)
    }

    @Test fun neighboursOnlyGroup() {
        val rows = Diary.days(listOf(entry("file_note", "a", "09:00"), entry("delete", "b", "09:01"), entry("file_note", "c", "09:02")), zone).single().rows
        assertEquals(listOf("c", "b", "a"), rows.map { it.line })
    }

    @Test fun anEntryThatCantBeUndoneHasNoUndo() {
        val rows = Diary.days(listOf(entry("delete", "Deleted a note", undo = Undo.NEVER), entry("file_note", "Filed a note")), zone).single().rows
        assertFalse(rows.single { it.entries.single().undo == Undo.NEVER }.canUndo)
        assertTrue(rows.single { it.entries.single().undo == Undo.CAN }.canUndo)
    }

    @Test fun aGroupOfAnotherKindSaysTheNewestAndHowManyMore() {
        val rows = Diary.days(listOf(entry("set_taste", "Less of Solar", "09:00"), entry("set_taste", "More of Tax", "09:01"), entry("set_taste", "Less of Gold", "09:02")), zone)
            .single().rows
        assertEquals(listOf("Less of Gold and 2 more like it"), rows.map { it.line })
    }

    @Test fun deletesAreAlsoGrouped() {
        val rows = Diary.days(listOf(entry("delete", "Deleted a note", "09:00"), entry("delete", "Deleted a project", "09:01"), entry("delete", "Deleted a task", "09:02")), zone).single().rows
        assertEquals(listOf("Deleted 3 things"), rows.map { it.line })
    }

    @Test fun daysSplitAtMidnightInTheZone() {
        val oneDay = 86_400_000L
        val days = Diary.days(listOf(entry("file_note", "late yesterday", at = at("23:30") - oneDay), entry("file_note", "early today", at = at("00:30"))), zone)
        assertEquals(listOf(day, day.minusDays(1)), days.map { it.day })
        assertEquals(listOf(listOf("early today"), listOf("late yesterday")), days.map { d -> d.rows.flatMap { r -> r.entries.map { it.did } } })
    }

    @Test fun newestFirstWithinADay() {
        val rows = Diary.days(listOf(entry("delete", "first", "09:00"), entry("set_taste", "second", "11:00")), zone).single().rows
        assertEquals(listOf("second", "first"), rows.map { it.line })
    }

    @Test fun noEntriesNoDays() {
        assertEquals(emptyList(), Diary.days(emptyList(), zone))
    }
}
