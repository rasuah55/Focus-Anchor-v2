package dev.oneapp.app.ui.source

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Age
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Tag
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.*

/** One source: how far it is trusted and why, what it brought, and what I can do about it. */
@Composable fun SourceScreen(state: SourceState, on: (SourceEvent) -> Unit, go: (Route) -> Unit) {
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            // Nothing until it is loaded: a list drawn empty first loses the place when the app opens again.
            if (state.loading || state.gone) return@LazyColumn
            item { Head(state, on) }
            if (state.cards == 0 && state.issues.isEmpty()) item { Empty("Nothing from here yet.") }
            if (state.issues.isNotEmpty()) {
                item { Label("Issues") }
                items(state.issues, key = { "issue:" + it.id }) { c -> Brought(c) { go(Route.OneThing(Kind.PAGE, c.id)) } }
            }
            if (state.latest.isNotEmpty()) item { Label("Latest") }
            items(state.latest, key = { it.id }) { c -> Brought(c) { go(Route.OneThing(Kind.FINDING, c.id)) } }
            if (state.latest.isNotEmpty()) item { Line("All from here", { on(SourceEvent.AllFromHere) }, open = state.allOpen) }
            items(state.all, key = { "all:" + it.id }) { c -> Brought(c) { go(Route.OneThing(Kind.FINDING, c.id)) } }
            if (state.more) item { PlainButton("More", { on(SourceEvent.More) }) }
            state.topics?.let { topics -> if (topics.isNotEmpty() || state.addable.isNotEmpty()) item { Topics(topics, state.addable, on, go) } }
        }
        state.undo?.let { u ->
            Box(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(SourceEvent.Undo) } }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Head(state: SourceState, on: (SourceEvent) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
    Text(state.title, Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
    state.age?.let { Age(it) }
    state.quiet?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    Tag(state.trust)
    state.why?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    if (state.cards > 0) {
        val cards = if (state.cards == 1) "1 card" else "${state.cards} cards"
        Text("What it brought: $cards, ${state.confirmed} confirmed elsewhere", style = Look.type.body, color = Look.colors.ink)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
        if (state.rule == SourceRule.NONE) PlainButton("Trust it", { on(SourceEvent.Judge(SourceRule.TRUST)) })
        if (state.rule == SourceRule.TRUST) PlainButton("Stop trusting it", { on(SourceEvent.Judge(SourceRule.NONE)) })
        if (state.rule == SourceRule.BLOCK) PlainButton("Unblock it", { on(SourceEvent.Judge(SourceRule.NONE)) })
        else PlainButton("Block it", { on(SourceEvent.Judge(SourceRule.BLOCK)) })
        if (state.canStop) PlainButton("Stop", { on(SourceEvent.Stop) })
        if (state.notFor) PlainButton("Not for this topic", { on(SourceEvent.NotForTopic) })
    }
}

@Composable private fun Label(text: String) =
    Text(text, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)

/** The topics it is under, and the way to put it under another. */
@Composable private fun Topics(topics: List<Named>, addable: List<Named>, on: (SourceEvent) -> Unit, go: (Route) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Column {
        Label("Topics")
        topics.forEach { t -> Line(t.title, { go(Route.TopicOf(t.id)) }) }
        if (addable.isNotEmpty()) PlainButton("Add to a topic", { picking = true })
    }
    if (picking) Sheet({ picking = false }) {
        addable.forEach { t -> Line(t.title, { picking = false; on(SourceEvent.AddTo(t.id)) }, leads = false) }
    }
}

/** A card as one row: tapping opens it whole. */
@Composable private fun Brought(card: BroughtCard, onOpen: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) {}
            .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Look.space.m)) {
            Text(card.title, style = Look.type.body, color = Look.colors.ink)
            Text(card.age, style = Look.type.caption, color = Look.colors.inkMuted)
        }
        Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
    }
    HorizontalDivider(color = Look.colors.divider)
}
