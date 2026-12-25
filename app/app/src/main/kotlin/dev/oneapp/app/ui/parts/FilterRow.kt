package dev.oneapp.app.ui.parts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.UpdateKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A name behind an id, so a chip can say "Photo book" instead of an id. */
data class FilterPlace(val id: String, val name: String)

/** The topics, projects and sources a filter can pick from. */
data class FilterPlaces(val topics: List<FilterPlace> = emptyList(), val projects: List<FilterPlace> = emptyList(), val sources: List<FilterPlace> = emptyList(),
    /** The labels there are on notes, most used first. */
    val labels: List<String> = emptyList())

/**
 * The filter chips of a list: the three most used (use = days used in 30 days), then Filter for the rest; Clear filters when anything is set.
 * A chip opens a sheet of its choices; a choice tapped again is taken off. The row holds no data: it says each new Filter through on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun FilterRow(
    filter: Filter, listing: Listing, places: FilterPlaces, on: (Filter) -> Unit, today: LocalDate,
    use: Map<FilterKey, Int> = emptyMap(), modifier: Modifier = Modifier,
) {
    var sheetKeys by rememberSaveable { mutableStateOf<List<FilterKey>?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // A filter with nothing to choose from isn't there.
    val none = if (places.labels.isEmpty()) setOf(FilterKey.LABEL) else emptySet()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Filters.inView(use, listing, none).forEach { key ->
                Chip(chipText(filter, key, listing, places, today), { sheetKeys = listOf(key) }, selected = isSet(filter, key))
            }
            Chip("Filter", { sheetKeys = Filters.offered(listing) - none }, selected = false)
            if (filter.any) PlainButton("Clear filters", { on(Filter()) })
        }
    }
    sheetKeys?.let { keys ->
        Sheet(onDismiss = { sheetKeys = null }) {
            keys.forEach { key ->
                Text(keyName(key), style = Look.type.label, color = Look.colors.inkMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                    choices(key, listing, places, today).forEach { c ->
                        Chip(c.label, { sheetKeys = null; on(c.toggle(filter)) }, selected = c.selected(filter))
                    }
                    if (key == FilterKey.DATE) Chip("Pick dates", { sheetKeys = null; picking = true })
                }
            }
        }
    }
    if (picking) PickDates(onDismiss = { picking = false }) { from, to -> picking = false; on(filter.copy(from = from, to = to)) }
}

/** A calendar for two days; one day picked alone means that day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun PickDates(onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    val state = rememberDateRangePickerState()
    fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()     // the picker's days are in UTC
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            PlainButton("Save", {
                val from = state.selectedStartDateMillis
                if (from == null) onDismiss() else onPick(day(from), day(state.selectedEndDateMillis ?: from))
            })
        },
    ) { DateRangePicker(state = state, modifier = Modifier.weight(1f)) }
}

/** One choice in a sheet: how it reads, whether it is on, and what tapping it does to the filter. */
private class Choice(val label: String, val selected: (Filter) -> Boolean, val set: (Filter) -> Filter, val unset: (Filter) -> Filter) {
    fun toggle(f: Filter) = if (selected(f)) unset(f) else set(f)
}

private fun choices(key: FilterKey, listing: Listing, places: FilterPlaces, today: LocalDate): List<Choice> = when (key) {
    FilterKey.TOPIC -> places.topics.map { p -> Choice(p.name, { it.topicId == p.id }, { it.copy(topicId = p.id) }, { it.copy(topicId = null) }) }
    FilterKey.PROJECT -> places.projects.map { p -> Choice(p.name, { it.projectId == p.id }, { it.copy(projectId = p.id) }, { it.copy(projectId = null) }) }
    FilterKey.SOURCE -> places.sources.map { p -> Choice(p.name, { it.sourceId == p.id }, { it.copy(sourceId = p.id) }, { it.copy(sourceId = null) }) }
    FilterKey.KIND -> kindNames(listing).map { (name, label) -> Choice(label, { name in it.kinds }, { it.copy(kinds = setOf(name)) }, { it.copy(kinds = it.kinds - name) }) }
    FilterKey.LABEL -> places.labels.map { l -> Choice(l, { it.label == l }, { it.copy(label = l) }, { it.copy(label = null) }) }
    FilterKey.DATE -> listOf(
        dateChoice("Today", today), dateChoice("Last 7 days", today.minusDays(6)),
        dateChoice("Last 30 days", today.minusDays(29)), dateChoice("This year", LocalDate.of(today.year, 1, 1)),
    )
    FilterKey.DEADLINE -> listOf(
        Choice("In the next 7 days", { it.deadline == 7 }, { it.copy(deadline = 7) }, { it.copy(deadline = null) }),
        Choice("In the next 30 days", { it.deadline == 30 }, { it.copy(deadline = 30) }, { it.copy(deadline = null) }),
        Choice("Has one", { it.deadline == 0 }, { it.copy(deadline = 0) }, { it.copy(deadline = null) }),
    )
    FilterKey.OPENED -> listOf(
        Choice("Opened", { it.opened == true }, { it.copy(opened = true) }, { it.copy(opened = null) }),
        Choice("Not opened", { it.opened == false }, { it.copy(opened = false) }, { it.copy(opened = null) }),
    )
}

private fun dateChoice(label: String, from: LocalDate) = Choice(label, { it.from == from && it.to == null }, { it.copy(from = from, to = null) }, { it.copy(from = null, to = null) })

/** The kinds a list can be filtered on, with the words the card uses. */
private fun kindNames(listing: Listing): List<Pair<String, String>> = when (listing) {
    Listing.FINDINGS, Listing.DIGESTS -> FindingKind.entries.map { it.name to words(it.name) }
    Listing.OPPORTUNITIES -> OppKind.entries.map { it.name to if (it == OppKind.GAP) "To build for" else if (it == OppKind.EVENT) "Events" else words(it.name) }
    Listing.NOTES -> UpdateKind.entries.filter { it != UpdateKind.NONE }.map { it.name to words(it.name) }
    Listing.PROJECTS -> ProjectState.entries.map { it.name to words(it.name) }
}

private fun words(name: String) = name.split('_').joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }

/** A chip's words: the name of the choice once it is set, else the key's own word. */
private fun chipText(f: Filter, key: FilterKey, listing: Listing, places: FilterPlaces, today: LocalDate): String = when (key) {
    FilterKey.TOPIC -> places.topics.firstOrNull { it.id == f.topicId }?.name ?: "Topic"
    FilterKey.PROJECT -> places.projects.firstOrNull { it.id == f.projectId }?.name ?: "Project"
    FilterKey.SOURCE -> places.sources.firstOrNull { it.id == f.sourceId }?.name ?: "Source"
    FilterKey.KIND -> f.kinds.singleOrNull()?.let { n -> kindNames(listing).firstOrNull { it.first == n }?.second } ?: "Kind"
    FilterKey.DATE -> choices(key, listing, places, today).firstOrNull { it.selected(f) }?.label
        ?: listOfNotNull(f.from, f.to).map { dayWords(it, today) }.distinct().joinToString(" to ").ifEmpty { "Date" }
    FilterKey.DEADLINE -> choices(key, listing, places, today).firstOrNull { it.selected(f) }?.label ?: "Deadline"
    FilterKey.OPENED -> choices(key, listing, places, today).firstOrNull { it.selected(f) }?.label ?: "Opened"
    FilterKey.LABEL -> f.label ?: "Label"
}

private fun dayWords(d: LocalDate, today: LocalDate) = "${d.dayOfMonth} ${d.month.name.lowercase().replaceFirstChar { it.uppercase() }}" + if (d.year == today.year) "" else " ${d.year}"

private fun isSet(f: Filter, key: FilterKey): Boolean = when (key) {
    FilterKey.TOPIC -> f.topicId != null
    FilterKey.PROJECT -> f.projectId != null
    FilterKey.SOURCE -> f.sourceId != null
    FilterKey.KIND -> f.kinds.isNotEmpty()
    FilterKey.DATE -> f.from != null || f.to != null
    FilterKey.DEADLINE -> f.deadline != null
    FilterKey.OPENED -> f.opened != null
    FilterKey.LABEL -> f.label != null
}

private fun keyName(key: FilterKey) = when (key) {
    FilterKey.TOPIC -> "Topic"; FilterKey.PROJECT -> "Project"; FilterKey.KIND -> "Kind"; FilterKey.SOURCE -> "Source"
    FilterKey.DATE -> "Date"; FilterKey.DEADLINE -> "Deadline"; FilterKey.OPENED -> "Opened"; FilterKey.LABEL -> "Label"
}
