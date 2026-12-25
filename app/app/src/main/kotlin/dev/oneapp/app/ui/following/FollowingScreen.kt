package dev.oneapp.app.ui.following

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Quiet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.theme.Look

/**
 * Following: the question that waits, then areas with their topics, the sources and newsletters, the opportunities, and what is folded away.
 * It gets a state and sends events, and holds no logic; the two blocks with models of their own are handed in.
 */
@Composable fun FollowingScreen(
    state: FollowingState, sources: @Composable () -> Unit = {}, newsletters: @Composable () -> Unit = {}, mailbox: @Composable () -> Unit = {},
    on: (FollowingEvent) -> Unit,
) {
    val list = rememberLazyListState()
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        // While it loads the list has a place of its own, so the one I left is still there afterwards.
        LazyColumn(Modifier.fillMaxSize(), if (state.loading) rememberLazyListState() else list,
            contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Following", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            if (state.loading) return@LazyColumn
            if (state.noKey) item(key = "keys") { Quiet("What a key adds") { on(FollowingEvent.Keys) } }
            state.look?.let { line -> item(key = "look") { Text(line, style = Look.type.body, color = Look.colors.ink) } }
            state.question?.let { q ->
                item(key = "question") { Question(q.title, q.why, q.yes, q.no, onYes = { on(FollowingEvent.Answer(q.askId, true)) }, onNo = { on(FollowingEvent.Answer(q.askId, false)) }) }
            }
            if (!state.following) item(key = "empty") { Text("Tell me what you want to keep up with.", style = Look.type.reading, color = Look.colors.ink) }
            topics(state, on)
            if (state.ready.isNotEmpty()) item(key = "ready") { Ready(state, on) }
            radar(state, on)
            if (state.readyLeft.isNotEmpty()) {
                val open = FollowSection.READY in state.open
                item(key = "readyLeft") { Line("${FollowSection.READY} · ${state.readyLeft.size}", { on(FollowingEvent.Fold(FollowSection.READY)) }, open = open) }
                if (open) item(key = "readyChips") { ReadyLeft(state, on) }
            }
            // Without blocks there is still a way to the newsletters' mailbox.
            if (!state.blocks) item(key = "mailbox") { mailbox() }
            if (state.blocks) {
                item(key = "sources") { sources() }
                item(key = "newsletters") { newsletters() }
                item(key = "opportunities") { Opportunities(state.interested, on) }
            }
            folded(FollowSection.ANSWERS, state.answers, state, on)
            folded(FollowSection.NOT_STARTED, state.notStarted, state, on)
            folded(FollowSection.PAUSED, state.paused, state, on)
            folded(FollowSection.ENDED, state.ended, state, on)
            if (state.blocks && state.settings.isNotEmpty()) {
                item(key = "more") { Line("More", { on(FollowingEvent.More) }, open = state.moreOpen) }
                if (state.moreOpen) item(key = "settings") { SettingRows(state.settings, { on(FollowingEvent.Change(it)) }) }
            }
            item(key = "findings") { Line("All findings", { on(FollowingEvent.Findings) }) }
        }
        state.undo?.let { u ->
            UndoLine(u.line, u.logId?.let { { on(FollowingEvent.Undo) } }, Modifier.align(Alignment.BottomCenter).padding(horizontal = Look.space.side, vertical = Look.space.m))
        }
    }
}

/** Areas with their topics, then the topics under none. **Follow something new** stands at the top of the first group. */
private fun LazyListScope.topics(state: FollowingState, on: (FollowingEvent) -> Unit) {
    if (state.following && state.areas.isEmpty()) item(key = "new") { Row(Modifier.fillMaxWidth(), Arrangement.End) { New(on) } }
    state.areas.forEachIndexed { i, group ->
        item(key = "area:${group.id}:${group.title}") { AreaHeading(group, i == 0, on) }
        items(group.topics, key = { it.id }) { Topic(it, on) }
        if (group.also.isNotEmpty()) item(key = "also:${group.id}:${group.title}") { AlsoIn(group, on) }
    }
    items(state.loose, key = { it.id }) { Topic(it, on) }
}

@Composable private fun New(on: (FollowingEvent) -> Unit) = PlainButton("Follow something new", { on(FollowingEvent.New) })

/** An area's name opens its page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun AreaHeading(group: TopicGroup, first: Boolean, on: (FollowingEvent) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(top = Look.space.l), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clickable(role = Role.Button, onClickLabel = "Open the area") { on(FollowingEvent.Open(group.id)) }.semantics(mergeDescendants = true) { heading() }
                .heightIn(min = Look.space.touch), horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(group.title, style = Look.type.label, color = Look.colors.inkMuted)
            Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
        }
        if (first) New(on)
    }
}

@Composable private fun Topic(topic: TopicItem, on: (FollowingEvent) -> Unit) = Entry(topic.title, topic.age) { on(FollowingEvent.Open(topic.id)) }

/** One line of a list: the name, what is muted under it, an arrow and a thin line below. */
@Composable private fun Entry(title: String, muted: String?, onTap: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {}
                .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
            horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Look.type.body, color = Look.colors.ink)
                muted?.let { Age(it) }
            }
            Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
        }
        HorizontalDivider(color = Look.colors.divider)
    }
}

/** The way to all opportunities, with those I'm interested in right under its name. */
@Composable private fun Opportunities(interested: List<InterestedItem>, on: (FollowingEvent) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Line("Opportunities", { on(FollowingEvent.Opportunities) })
        interested.forEach { o -> Entry(o.title, o.by) { on(FollowingEvent.Opportunity(o.id)) } }
    }
}

/** The suggested topics, as a section once something is followed; before that, under the sentence on its own. */
private fun LazyListScope.radar(state: FollowingState, on: (FollowingEvent) -> Unit) {
    if (state.radar.isEmpty()) return
    if (!state.following) {
        item(key = "radar") { Radar(state, on) }
    } else {
        item(key = "section:${FollowSection.RADAR}") {
            Section(FollowSection.RADAR, state.radar.size, FollowSection.RADAR in state.open, { on(FollowingEvent.Fold(FollowSection.RADAR)) }) { Radar(state, on) }
        }
    }
}

/** What came from my radar, as chips, eight at first; and the one button that follows them all. */
@Composable private fun Radar(state: FollowingState, on: (FollowingEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Chips { state.radarShown.forEach { topic -> Chip(topic.title, { on(FollowingEvent.Open(topic.id)) }) } }
        if (state.radarMore > 0) Line("${state.radarMore} more", { on(FollowingEvent.MoreRadar) })
        FollowAllButton(state.question == null) { on(FollowingEvent.FollowAll) }
    }
}

/** The ready plans, as chips. */
@Composable private fun Ready(state: FollowingState, on: (FollowingEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Chips { state.readyShown.forEach { plan -> Chip(plan.title, { on(FollowingEvent.Plan(plan.sentence)) }) } }
        if (state.readyMore > 0) Line("${state.readyMore} more", { on(FollowingEvent.MoreReady) })
        FollowAllButton(state.question == null && state.radar.isEmpty()) { on(FollowingEvent.FollowAllReady) }
    }
}

/** What is still ready to follow, unfolded. */
@Composable private fun ReadyLeft(state: FollowingState, on: (FollowingEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Chips { state.readyLeft.forEach { plan -> Chip(plan.title, { on(FollowingEvent.Plan(plan.sentence)) }) } }
        PlainButton("Follow all of these", { on(FollowingEvent.FollowAllReady) })
    }
}

/** A screen has one filled button at most: a waiting question's comes first, then the radar's. */
@Composable private fun FollowAllButton(filled: Boolean, onTap: () -> Unit) {
    if (filled) MainButton("Follow all of these", onTap) else PlainButton("Follow all of these", onTap)
}

@Composable private fun AlsoIn(group: TopicGroup, on: (FollowingEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Text("Also in ${group.title.replaceFirstChar { it.lowercase() }}: ", style = Look.type.caption, color = Look.colors.inkMuted)
        Chips { group.also.forEach { plan -> Chip(plan.title, { on(FollowingEvent.Plan(plan.sentence)) }) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) { content() }

/** A folded group of topics with its count; nothing is drawn for an empty one. */
private fun LazyListScope.folded(name: String, topics: List<TopicItem>, state: FollowingState, on: (FollowingEvent) -> Unit) {
    if (topics.isEmpty()) return
    item(key = "section:$name") {
        Section(name, topics.size, name in state.open, { on(FollowingEvent.Fold(name)) }) {
            Column { topics.forEach { Topic(it, on) } }
        }
    }
}
