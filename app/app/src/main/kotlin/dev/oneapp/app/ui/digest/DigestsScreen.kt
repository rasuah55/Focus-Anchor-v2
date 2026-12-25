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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.routeTo
import dev.oneapp.core.model.Kind
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Listing

/** Older digests (D4.1): one line per day, newest first, by month. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun DigestsScreen(state: DigestsState, on: (DigestsEvent) -> Unit, go: (Route) -> Unit) {
    var clearing by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val close = { clearing = false; on(DigestsEvent.Keep) }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        // While it loads the list has a state of its own, so that my place isn't lost on the empty one.
        LazyColumn(Modifier.fillMaxSize(), if (state.loading) rememberLazyListState() else list,
            contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (state.loading) return@LazyColumn
            item { Text("Older digests", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            if (!state.any) {
                item { Empty("Your first digest will be here tomorrow morning.") }
                return@LazyColumn
            }
            item { FilterRow(state.filter, Listing.DIGESTS, state.places, { on(DigestsEvent.SetFilter(it)) }, state.today, state.filterUse) }
            if (state.months.isEmpty()) item { Empty("Nothing matches these filters.") }
            state.months.forEach { m ->
                item(key = m.month) { Line(m.name, { on(DigestsEvent.Fold(m.month)) }, open = m.open) }
                m.days.forEach { d ->
                    item(key = d.id) { Line(d.line, { go(Route.DigestOf(d.id)) }) }
                    items(d.found, key = { "${d.id}:${it.id}" }) { f ->
                        Line(f.title, { go(routeTo(Kind.FINDING, f.id)) }, Modifier.padding(start = Look.space.l))
                    }
                }
            }
            item(key = "clear") { Line("Clear digests older than …", { clearing = true }) }   // a button clips these words at 200%
        }
        state.undo?.let { u ->
            Box(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(DigestsEvent.Undo) } }) }
        }
    }
    if (clearing) Sheet(onDismiss = close) {
        Text("Clear digests older than …", style = Look.type.title, color = Look.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            ClearSpan.entries.forEach { s -> Chip(s.label, { on(DigestsEvent.Ask(s)) }) }
        }
        state.ask?.let { ask ->
            if (ask.count == 0) Text("Nothing to clear", style = Look.type.body, color = Look.colors.inkMuted)
            else Question(
                "Clear ${ask.count} ${if (ask.count == 1) "digest" else "digests"}?", "What they showed stays in search.",
                yes = "Clear them", no = "Keep them", onYes = { clearing = false; on(DigestsEvent.Clear) }, onNo = close,
            )
        }
    }
}
