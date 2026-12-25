package dev.oneapp.app.ui.opps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.projects.FieldSheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.digest.Sort

/**
 * The list of opportunities: the chips and the filter over it, then the open ones, then the groups that are folded.
 * It holds no logic; the model sorts and words everything. Opening a page goes to the browser, the only link the screen opens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun OpportunitiesScreen(state: OppsState, on: (OppEvent) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var notForMeOpen by rememberSaveable { mutableStateOf(false) }
    var doneOpen by rememberSaveable { mutableStateOf(false) }
    var declinedOpen by rememberSaveable { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val send: (OppEvent) -> Unit = { e -> if (e is OppEvent.OpenPage) runCatching { uri.openUri(e.url) }; on(e) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    fun tap(id: String) { open = if (open == id) null else id }

    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Opportunities", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            item(key = "profile") {
                Line(if (state.profileEmpty) "Add your city and skills, so I can tell what fits." else "My profile", { send(OppEvent.Profile) })
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                    OppChip.entries.forEach { c -> Chip(c.label, { send(OppEvent.Chip(if (state.chip == c) null else c)) }, selected = state.chip == c) }
                }
            }
            item { FilterRow(state.filter, Listing.OPPORTUNITIES, state.places, { send(OppEvent.SetFilter(it)) }, today = state.today, use = state.filterUse) }
            item { Chip(state.sort.label, { sorting = true }) }
            if (!state.loading && state.all.isEmpty()) item {
                val narrowed = state.filter.any || state.chip != null
                Empty(
                    when {
                        narrowed -> "Nothing matches these filters."
                        state.searching -> "The first look is tonight."
                        else -> "Nothing yet that fits you."
                    },
                    button = "Look for opportunities".takeIf { !narrowed && !state.searching }, onButton = { asking = true },
                )
            }
            items(state.open, key = { "open-${it.id}" }) { OppCard(it, open == it.id, { tap(it.id) }, send) }
            if (state.notForMe.isNotEmpty()) {
                item(key = "not-for-me") { Line("Not for me, as far as I can tell · ${state.notForMe.size}", { notForMeOpen = !notForMeOpen }, open = notForMeOpen) }
                if (notForMeOpen) items(state.notForMe, key = { "nfm-${it.id}" }) { OppCard(it, open == it.id, { tap(it.id) }, send) }
            }
            if (state.done.isNotEmpty()) {
                item(key = "done") { Line("Done and closed · ${state.done.size}", { doneOpen = !doneOpen }, open = doneOpen) }
                if (doneOpen) items(state.done, key = { "done-${it.id}" }) { OppCard(it, open == it.id, { tap(it.id) }, send) }
            }
            if (state.declined.isNotEmpty()) {
                item(key = "declined") { Line("You said no · ${state.declined.size}", { declinedOpen = !declinedOpen }, open = declinedOpen) }
                if (declinedOpen) items(state.declined, key = { "declined-${it.id}" }) { OppCard(it, open == it.id, { tap(it.id) }, send) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(OppEvent.Undo) } }) }
        }
    }
    if (asking) {
        FieldSheet("In a few words, what should I look for?", "Look for", "Look", onDismiss = { asking = false }) { send(OppEvent.LookFor(it)) }
    }
    if (sorting) {
        Sheet(onDismiss = { sorting = false }) {
            Text("Sort", style = Look.type.title, color = Look.colors.ink)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                Sort.entries.forEach { s -> Chip(s.label, { sorting = false; on(OppEvent.SetSort(s)) }, selected = state.sort == s) }
            }
        }
    }
}
