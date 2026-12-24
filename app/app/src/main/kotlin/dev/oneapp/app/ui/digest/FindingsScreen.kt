package dev.oneapp.app.ui.digest

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.opps.label
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.DeckCard
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.digest.Sort

/** All findings (F1.1, F2.1): the filter, the sort, then the cards, 50 at a time. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun FindingsScreen(state: FindingsState, on: (FindingsEvent) -> Unit, go: (Route) -> Unit) {
    var sorting by rememberSaveable { mutableStateOf(false) }
    Cards(state, on, go) {
        item { Text(state.title, Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
        item { FilterRow(state.filter, Listing.FINDINGS, state.places, { on(FindingsEvent.SetFilter(it)) }, today = state.today, use = state.filterUse) }
        item { Chip(state.sort.label, { sorting = true }) }
        if (state.cards.isEmpty()) item { Empty(if (state.filter.any) "Nothing matches these filters." else "Nothing from here yet.") }
    }
    if (sorting) Sheet(onDismiss = { sorting = false }) {
        Text("Sort", style = Look.type.title, color = Look.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Sort.entries.forEach { s -> Chip(s.label, { sorting = false; on(FindingsEvent.SetSort(s)) }, selected = state.sort == s) }
        }
    }
}

/** One finding on its own, already open: from a notification or a search result. */
@Composable fun FindingOneScreen(state: FindingsState, on: (FindingsEvent) -> Unit, go: (Route) -> Unit) {
    Cards(state, on, go, closesOnBack = false) {
        if (state.cards.isEmpty()) item { Empty("The full version isn't there any more.") }
    }
}

@Composable private fun Cards(
    state: FindingsState, on: (FindingsEvent) -> Unit, go: (Route) -> Unit, closesOnBack: Boolean = true, head: LazyListScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (state.loading) return@LazyColumn
            head()
            items(state.cards, key = { it.id }) { c ->
                DeckCard(c.view, c.open, { on(FindingsEvent.Card(c.id, it)) }, { on(FindingsEvent.Remind(c.id, it)) }, go, closesOnBack = closesOnBack)
            }
            if (state.more) item(key = "end") { LaunchedEffect(state.cards.size) { on(FindingsEvent.ReachedEnd) } }
        }
        state.undo?.let { u ->
            Box(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(FindingsEvent.Undo) } }) }
        }
    }
}
