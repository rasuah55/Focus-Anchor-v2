package dev.oneapp.core.log

import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.Undo
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One line of the diary: neighbours of one kind, by the same one, that can be undone or not. */
data class DiaryRow(val line: String, val entries: List<LogEntry>) {
    /** Undo is offered when one of the entries can still be taken back. */
    val canUndo: Boolean get() = entries.any { it.undo == Undo.CAN }
}

data class DiaryDay(val day: LocalDate, val rows: List<DiaryRow>)

/** The log as the diary shows it: newest first, by day, and neighbours of one kind grouped. */
object Diary {
    /** How a group of one kind reads: verb, then the noun of what it touched. */
    private val GROUPS = mapOf(
        "file_note" to ("Filed" to "notes"),
        "add_note" to ("Saved" to "notes"),
        "delete" to ("Deleted" to "things"),
        "link_finding" to ("Linked" to "findings"),
        "dismiss_finding" to ("Dismissed" to "findings"),
        "pause_topic" to ("Paused" to "topics"),
    )

    /** The entries grouped by day in [zone], days and rows newest first. The order of [entries] doesn't matter. */
    fun days(entries: List<LogEntry>, zone: ZoneId): List<DiaryDay> {
        val newestFirst = entries.sortedWith(compareByDescending<LogEntry> { it.at }.thenByDescending { it.rev })
        return newestFirst.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
            .map { (day, dayEntries) -> DiaryDay(day, rows(dayEntries)) }
    }

    /** The kind of an entry: the "type" of its action, such as "file_note". */
    fun type(entry: LogEntry): String = runCatching { RowJson.parseToJsonElement(entry.action).jsonObject["type"]?.jsonPrimitive?.content.orEmpty() }.getOrDefault("")

    private fun rows(entries: List<LogEntry>): List<DiaryRow> {
        val groups = mutableListOf<MutableList<LogEntry>>()
        for (entry in entries) {
            val last = groups.lastOrNull()?.last()
            if (last != null && sameGroup(last, entry)) groups.last() += entry else groups += mutableListOf(entry)
        }
        return groups.map { DiaryRow(line(it), it) }
    }

    private fun sameGroup(a: LogEntry, b: LogEntry) = type(a) == type(b) && a.by == b.by && a.undo == b.undo

    private fun line(group: List<LogEntry>): String {
        val newest = group.first().did
        if (group.size == 1) return newest
        val (verb, noun) = GROUPS[type(group.first())] ?: return "$newest and ${group.size - 1} more like it"
        return "$verb ${group.size} $noun"
    }
}
