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
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Listing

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
    val send: (OppEvent) -> Unit = { e -> if (e is OppEvent.OpenPage) uri.openUri(e.url); on(e) }
    val total = state.open.size + state.notForMe.size + state.done.size + state.declined.size
    fun tap(id: String) { open = if (open == id) null else id }

    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Opportunities", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                    OppChip.entries.forEach { c -> Chip(c.label, { send(OppEvent.Chip(if (state.chip == c) null else c)) }, selected = state.chip == c) }
                }
            }
            item { FilterRow(state.filter, Listing.OPPORTUNITIES, FilterPlaces(), { send(OppEvent.SetFilter(it)) }, today = state.today) }
            if (!state.loading && total == 0) item {
                if (state.filter.any || state.chip != null) Empty("Nothing matches these filters.")
                else Empty("Nothing yet that fits you.", button = "Look for opportunities", onButton = { send(OppEvent.Look) })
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
}
