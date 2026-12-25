package dev.oneapp.app.ui.digest

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.DeckCard
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.PullRow
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** One thing in the list; key "row:<section>:<id>" is what tells which cards are on screen. */
private class Item(val key: String, val section: SectionView? = null, val row: DigestRow? = null, val kind: String)

private fun items(state: DigestState): List<Item> = buildList {
    add(Item("title", kind = "title"))
    state.sections.forEach { s ->
        add(Item("head:${s.key}", s, kind = "head"))
        s.rows.forEach { add(Item("row:${s.key}:${it.id}", s, it, "row")) }
        if (s.open && s.seeAll != null) add(Item("all:${s.key}", s, kind = "all"))
    }
    add(Item("end", kind = "end"))
}

/** The daily digest (07-screens, "Digest: what's new?"): nothing left out, nearly all folded. */
@Composable fun DigestScreen(state: DigestState, on: (DigestEvent) -> Unit, go: (Route) -> Unit) {
    val send by rememberUpdatedState(on)
    LifecycleStartEffect(Unit) {
        send(DigestEvent.Shown)
        onStopOrDispose { send(DigestEvent.Left) }
    }
    var more by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf(false) }
    var jumpTo by remember { mutableStateOf<String?>(null) }
    var jumped by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val shown = items(state)
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { (it.key as? String)?.takeIf { key -> key.startsWith("row:") }?.substringAfterLast(':') }.toSet() }
            .collect { if (it.isNotEmpty()) send(DigestEvent.Saw(it)) }
    }
    LaunchedEffect(jumpTo, shown.size) {
        val at = shown.indexOfFirst { it.key == "head:$jumpTo" }
        if (at >= 0) { list.scrollToItem(at); jumpTo = null }
    }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            if (scrolled && state.sections.isNotEmpty()) {
                val current = shown.take(list.firstVisibleItemIndex + 1).lastOrNull { it.section != null }?.section?.key
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Look.space.side, vertical = Look.space.s),
                    horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                    state.sections.forEach { s ->
                        Chip(s.name, {
                            if (!s.open) send(DigestEvent.Fold(s.key))
                            jumped = true
                            jumpTo = s.key
                        }, selected = s.key == current)
                    }
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), state = list,
                contentPadding = PaddingValues(start = Look.space.side, end = Look.space.side, top = Look.space.xl, bottom = Look.space.xl),
                verticalArrangement = Arrangement.spacedBy(Look.space.m),
            ) {
                if (state.loading) return@LazyColumn
                shown.forEach { e ->
                    item(key = e.key) {
                        when (e.kind) {
                            "title" -> Top(state) { more = true }
                            "head" -> Head(e.section!!) { send(DigestEvent.Fold(e.section.key)) }
                            "row" -> RowView(e.row!!, send, go)
                            "all" -> Line("See all", { go(e.section!!.seeAll!!) })
                            else -> if (state.end.isEmpty()) Empty("A quiet day. Nothing new worth your time.")
                            else Text(state.end, style = Look.type.reading, color = Look.colors.ink)
                        }
                    }
                }
                // After a jump, room below so that the last section can reach the top too.
                if (jumped) item(key = "room") { Spacer(Modifier.fillParentMaxHeight(0.8f)) }
            }
        }
        state.undo?.let { u ->
            Box(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { send(DigestEvent.Undo) } }) }
        }
    }
    if (more) Sheet({ more = false }) {
        Line("Change this digest", { more = false; changing = true })
        Line("Older digests", { more = false; go(Route.Digests) })
        Line("All findings", { more = false; go(Route.Findings("")) })
        Line("What it thinks I like", { more = false; go(Route.Likes) })
        Line("Search in digests", { more = false; go(Route.BoxScreen("")) })
    }
    if (changing) ChangeSheet(state.change, on) { changing = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Top(state: DigestState, onMore: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(state.title, Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
            PlainButton("More", onMore)
        }
        if (state.standing.isNotEmpty()) Text(state.standing, style = Look.type.title, color = Look.colors.ink)
        state.notice?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
    }
}

/** "Most important" and "Your day" are only named; a section is a line that folds, with its count. */
@Composable private fun Head(s: SectionView, onTap: () -> Unit) {
    if (s.count == null) Text(s.name, Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
    else Line(s.name, onTap, end = s.count.toString(), open = s.open)
}

@Composable private fun RowView(row: DigestRow, on: (DigestEvent) -> Unit, go: (Route) -> Unit) {
    when (row) {
        is DigestRow.Finding -> Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            row.onTop?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
            DeckCard(row.view, row.open, { on(DigestEvent.Card(row.id, it)) }, { on(DigestEvent.Remind(row.id, it)) }, go)
        }
        is DigestRow.Plain -> {
            val tap = row.to?.let { to -> Modifier.clickable(role = Role.Button) { go(to) }.heightIn(min = Look.space.touch) } ?: Modifier
            val line: @Composable (Modifier) -> Unit = { actions ->
                val color = if (row.muted) Look.colors.inkMuted else Look.colors.ink
                if (row.under == null) Text(row.text, Modifier.fillMaxWidth().then(tap).then(actions), style = Look.type.body, color = color)
                else Column(Modifier.fillMaxWidth().then(tap).then(actions).semantics(mergeDescendants = true) {}) {
                    Text(row.text, style = Look.type.body, color = color)
                    Text(row.under, style = Look.type.caption, color = Look.colors.inkMuted)
                }
            }
            if (row.task) PullRow({ on(DigestEvent.Done(row.id)) }, { on(DigestEvent.Tomorrow(row.id)) }, line) else line(Modifier)
        }
        is DigestRow.Group -> Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            Text(row.text, Modifier.fillMaxWidth().clickable(role = Role.Button) { on(DigestEvent.Unfold(row.id)) }
                .semantics { stateDescription = if (row.open) "Open" else "Closed" }.heightIn(min = Look.space.touch),
                style = Look.type.body, color = Look.colors.inkMuted)
            row.members.forEach { m ->
                val to = m.to
                if (to != null) Line(m.text, { go(to) }, Modifier.padding(start = Look.space.l))
                else Text(m.text, Modifier.padding(start = Look.space.l), style = Look.type.body, color = Look.colors.inkMuted)
            }
            row.all?.let { all -> Line(all.text, { go(all.to!!) }) }
        }
        is DigestRow.More -> Line(row.text, { on(DigestEvent.Unfold(row.id)) })
    }
}
