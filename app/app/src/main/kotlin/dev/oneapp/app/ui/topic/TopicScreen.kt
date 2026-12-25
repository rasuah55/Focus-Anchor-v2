package dev.oneapp.app.ui.topic

import dev.oneapp.app.ui.parts.SensitiveTag
import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.parts.RemindAsk
import dev.oneapp.core.model.Kind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.DeckCard
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.following.WEB_NEEDS_KEY
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.projects.FieldSheet
import dev.oneapp.app.ui.tasks.CheckBackSheet
import dev.oneapp.app.ui.tasks.DayPickerDialog
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState as Following

private enum class Over { NONE, MORE, CHECK_BACK, REMIND, PAUSE, STOP, MOVE, NEW_AREA }

/** A topic: what has it found? An area shows its topics instead. */
@Composable fun TopicScreen(state: TopicState, on: (TopicEvent) -> Unit, go: (Route) -> Unit) {
    var over by rememberSaveable { mutableStateOf(Over.NONE) }
    var leftOpen by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            // Nothing until it is loaded: a list drawn empty first loses the place when the app opens again.
            if (state.loading || state.gone) return@LazyColumn
            item { Head(state, { over = Over.MORE }) }
            state.marked?.let { m -> item(key = "sensitive") { SensitiveTag(m.from) } }
            if (state.kind == TopicKind.AREA) area(state, on, go)
            else {
                item { Top(state, on, go) }
                state.account?.let { a -> item(key = a.card.id) { Account(a, on, go) } }
                found(state, on, go)
                plan(state, on, go, leftOpen) { leftOpen = !leftOpen }
            }
        }
        state.undo?.let { u ->
            Box(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(TopicEvent.Undo) } }) }
        }
    }
    Sheets(state, over, { over = it }, on)
    if (state.askWords) FieldSheet("In a few words, what should I look for?", "Look for", "Look", onDismiss = { on(TopicEvent.NoWords) }) { on(TopicEvent.LookFor(it)) }
}

@Composable private fun Head(state: TopicState, onMore: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(state.title, Modifier.weight(1f).semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
    PlainButton("More", onMore)
}

/** How old it is, where it stands, and the two buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Top(state: TopicState, on: (TopicEvent) -> Unit, go: (Route) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
    Age(state.age)
    state.stateLine?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    state.decision?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    state.look?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
        if (state.state == Following.ACTIVE && !state.looking) PlainButton(if (state.online) "Look now" else "Needs a connection", { on(TopicEvent.LookNow) })
        if (state.state != Following.STOPPED) PlainButton("Change", { on(TopicEvent.Change) })
    }
    if (state.needsKey) Line(WEB_NEEDS_KEY, { go(Route.LogStatus("search")) })
    state.digging?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    state.digAsk?.let { Question(it, null, "Dig", "Not now", onYes = { on(TopicEvent.DigNow) }, onNo = { on(TopicEvent.NoDig) }) }
    Reminded(Kind.TOPIC, state.id)
}

/** "Where things stand", on top: shown until I have opened it, then folded to one line with its date. */
@Composable private fun Account(a: Standing, on: (TopicEvent) -> Unit, go: (Route) -> Unit) {
    val card = a.card
    if (a.opened && !card.open) Line("Where things stand", { on(TopicEvent.Card(card.id, FindingEvent.Tap)) }, end = a.day, open = false)
    else Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text(a.day, style = Look.type.caption, color = Look.colors.inkMuted)
        DeckCard(card.view, card.open, { on(TopicEvent.Card(card.id, it)) }, { on(TopicEvent.Remind(card.id, it)) }, go)
    }
}

private fun LazyListScope.found(state: TopicState, on: (TopicEvent) -> Unit, go: (Route) -> Unit) {
    (state.quiet ?: state.news)?.let { item { Text(it, style = Look.type.body, color = Look.colors.ink) } }
    if (state.cards.isEmpty() && state.account == null && !state.looked) item { Empty("Nothing yet. The first look is tonight.") }
    items(state.cards, key = { it.id }) { c ->
        DeckCard(c.view, c.open, { on(TopicEvent.Card(c.id, it)) }, { on(TopicEvent.Remind(c.id, it)) }, go)
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.plan(state: TopicState, on: (TopicEvent) -> Unit, go: (Route) -> Unit, leftOpen: Boolean, onLeft: () -> Unit) {
    if (state.older) item { Line("Older", { go(Route.Findings(state.id, "")) }) }
    if (state.lookFor.isNotEmpty()) item {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Heading("What it looks for")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                state.lookFor.forEach { Chip(it, { if (state.state != Following.STOPPED) on(TopicEvent.Change) }) }
            }
        }
    }
    if (state.left.isNotEmpty()) item { Line("Left out · ${state.left.size}", onLeft, open = leftOpen) }
    if (leftOpen) items(state.left, key = { "left:" + it.id }) { l ->
        Column(Modifier.fillMaxWidth()) {
            Text(l.title, style = Look.type.body, color = Look.colors.ink)
            Text(l.why, style = Look.type.caption, color = Look.colors.inkMuted)
        }
    }
    item {
        Column {
            Heading("Where it looks")
            Text(state.places, Modifier.padding(vertical = Look.space.s), style = Look.type.body, color = Look.colors.ink)
            state.sources.forEach { s ->
                Line(s.title, { go(Route.SourceOf(s.id, topicId = state.id)) })
                s.quiet?.let { Age(it) }
            }
            if (state.state != Following.STOPPED) PlainButton("Add a source", { on(TopicEvent.AddSource) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.area(state: TopicState, on: (TopicEvent) -> Unit, go: (Route) -> Unit) {
    items(state.own, key = { it.id }) { t -> Line(t.title, { go(Route.TopicOf(t.id)) }) }
    if (state.also.isNotEmpty()) item {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Text("Also in ${state.title.replaceFirstChar { it.lowercase() }}: ", style = Look.type.caption, color = Look.colors.inkMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                state.also.forEach { plan -> Chip(plan.title, { on(TopicEvent.Ready(plan.sentence)) }) }
            }
        }
    }
}

@Composable private fun Heading(text: String) = Text(text, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)

/** More, and what its lines open. Swiping any of them away changes nothing. */
@Composable private fun Sheets(state: TopicState, over: Over, show: (Over) -> Unit, on: (TopicEvent) -> Unit) {
    val close = { show(Over.NONE) }
    var picking by rememberSaveable { mutableStateOf(false) }
    when (over) {
        Over.NONE -> Unit
        Over.MORE -> More(state, show, on)
        Over.REMIND -> RemindAsk(Kind.TOPIC, state.id, state.title, close)
        Over.CHECK_BACK -> CheckBackSheet(state.today, onPick = { on(TopicEvent.CheckBack(it)) }, onDismiss = close)
        Over.PAUSE -> Sheet(close) {
            PlainButton("Until I say", { on(TopicEvent.Pause(null)); close() })
            PlainButton("Until a date", { picking = true })
        }
        Over.STOP -> Sheet(close) {
            Text("What it found stays searchable.", Modifier.padding(vertical = Look.space.m), style = Look.type.body, color = Look.colors.ink)
            MainButton("Stop", { on(TopicEvent.Stop); close() })
        }
        Over.MOVE -> Sheet(close) {
            state.areas.forEach { a -> Line(a.title, { on(TopicEvent.Move(a.id)); close() }, leads = false) }
            Line("New area", { show(Over.NEW_AREA) })
            Line("No area", { on(TopicEvent.Move("")); close() }, leads = false)
        }
        Over.NEW_AREA -> FieldSheet("New area", "Name", "Move it there", onDismiss = close) { on(TopicEvent.NewArea(it)) }
    }
    if (picking) DayPickerDialog(onPick = { on(TopicEvent.Pause(it)); close() }, onDismiss = { picking = false })
}

@Composable private fun More(state: TopicState, show: (Over) -> Unit, on: (TopicEvent) -> Unit) = Sheet({ show(Over.NONE) }) {
    fun act(event: TopicEvent) {
        on(event)
        show(Over.NONE)
    }
    val topic = state.kind != TopicKind.AREA
    val stopped = state.state == Following.STOPPED
    if (topic && !stopped) Line("Dig into this", { act(TopicEvent.Dig) }, end = if (state.online) null else "Needs a connection", leads = false)
    if (topic && !stopped) Line("Look for opportunities", { act(TopicEvent.Opportunities) })
    Line("Remind me", { show(Over.REMIND) })
    Line("Check back", { show(Over.CHECK_BACK) })
    if (topic && state.state == Following.ACTIVE) Line("Pause", { show(Over.PAUSE) })
    if (topic && (state.state == Following.PAUSED || state.state == Following.ENDED)) Line("Follow again", { act(TopicEvent.Resume) }, leads = false)
    if (topic && !stopped) Line("Stop", { show(Over.STOP) }, leads = false)
    Line("Sensitive", { act(TopicEvent.Sensitive(!state.sensitive)) }, end = if (state.sensitive) "On" else "Off", leads = false)
    // A project's watch hangs under its project, and an area goes under nothing.
    if (topic && state.kind != TopicKind.PROJECT_WATCH) Line("Move under an area", { show(Over.MOVE) })
    if (topic) Line("Study this", { act(TopicEvent.Study) })
}
