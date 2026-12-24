package dev.oneapp.app.ui.following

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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.theme.Look

/**
 * Following: the question that waits, then areas with their topics, then what is suggested, paused, ended. It gets a state and sends events,
 * and holds no logic. A tap on a topic or a chip asks to open it; the question's buttons answer it.
 */
@Composable fun FollowingScreen(state: FollowingState, on: (FollowingEvent) -> Unit) {
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Following", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            state.question?.let { q ->
                item(key = "question") { Question(q.title, q.why, q.yes, q.no, onYes = { on(FollowingEvent.Answer(q.askId, true)) }, onNo = { on(FollowingEvent.Answer(q.askId, false)) }) }
            }
            state.problem?.let { problem -> item(key = "problem") { Text(problem, style = Look.type.caption, color = Look.colors.inkMuted) } }
            if (!state.loading && !state.following) item(key = "empty") { Empty("Tell me what you want to keep up with.") }
            state.areas.forEach { group ->
                item(key = "area:${group.title}") { Text(group.title, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
                items(group.topics, key = { it.id }) { Topic(it, on) }
            }
            items(state.loose, key = { it.id }) { Topic(it, on) }
            radar(state, on)
            folded(FollowSection.NOT_STARTED, state.notStarted, state, on)
            folded(FollowSection.PAUSED, state.paused, state, on)
            folded(FollowSection.ENDED, state.ended, state, on)
        }
    }
}

/** A topic's card: its name, and when it was last checked. Opens the topic. */
@Composable private fun Topic(topic: TopicItem, on: (FollowingEvent) -> Unit) = Card(topic.title, null, { on(FollowingEvent.Open(topic.id)) }, muted = topic.age)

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

/** The suggested topics as chips, eight at first, then the rest on a tap; and the one button that follows them all. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Radar(state: FollowingState, on: (FollowingEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            state.radarShown.forEach { topic -> Chip(topic.title, { on(FollowingEvent.Open(topic.id)) }) }
        }
        if (state.radarMore > 0) Line("${state.radarMore} more", { on(FollowingEvent.MoreRadar) })
        MainButton("Follow all of these", { on(FollowingEvent.FollowAll) })
    }
}

/** A folded group of topics with its count; nothing is drawn for an empty one. */
private fun LazyListScope.folded(name: String, topics: List<TopicItem>, state: FollowingState, on: (FollowingEvent) -> Unit) {
    if (topics.isEmpty()) return
    item(key = "section:$name") {
        Section(name, topics.size, name in state.open, { on(FollowingEvent.Fold(name)) }) {
            Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) { topics.forEach { Topic(it, on) } }
        }
    }
}
