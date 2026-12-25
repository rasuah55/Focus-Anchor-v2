package dev.oneapp.app.ui.digest

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.routeTo
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.*

/** A thing to tap: what closes (with its day below) or what mattered (the title alone). */
data class CatchUpThing(val kind: Kind, val id: String, val title: String, val day: String? = null)

/** A topic's line. topicId "" = my sources without a topic. */
data class CatchUpTopic(val topicId: String, val line: String)

data class CatchUpState(
    val id: String,
    val closing: List<CatchUpThing> = emptyList(),
    val mattered: List<CatchUpThing> = emptyList(),
    val topics: List<CatchUpTopic> = emptyList(),
    val quieterLine: String? = null,                    // "And 11 quieter topics"
    val quieter: List<CatchUpTopic> = emptyList(),      // what that line opens
    val away: List<String> = emptyList(),
    val end: String = "",
)

sealed interface CatchUpEvent {
    /** The catch-up is on screen: whoever handles this calls digestOpens.opened(id). */
    data class Shown(val id: String) : CatchUpEvent
    data class Open(val to: Route) : CatchUpEvent
}

/** A saved catch-up digest as the view draws it; only the quieter topics' names are looked up. */
suspend fun catchUpState(graph: AppGraph, digest: Digest): CatchUpState {
    fun part(key: String) = digest.parts.firstOrNull { it.key == key }
    fun entries(key: String) = part(key)?.entries.orEmpty()
    fun things(key: String) = entries(key).map { CatchUpThing(it.kind, it.id, it.line, it.why) }
    val (more, lines) = entries("topics").partition { it.groupIds.isNotEmpty() }
    val quieter = more.flatMap { it.groupIds }.mapNotNull { id ->
        val name = if (id.isEmpty()) "Your sources" else graph.store.get(Tables.topic, id)?.title
        name?.let { CatchUpTopic(id, it) }
    }
    return CatchUpState(
        id = digest.id, closing = things("closing"), mattered = things("mattered"), topics = lines.map { CatchUpTopic(it.id, it.line) },
        quieterLine = more.firstOrNull()?.line, quieter = quieter, away = entries("away").map { it.line }, end = part("end")?.title.orEmpty(),
    )
}

/** An older catch-up on its own, opened from Older digests. state = null while it is read. */
@Composable fun CatchUpPage(title: String, state: CatchUpState?, onShown: () -> Unit, go: (Route) -> Unit) {
    Column(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding().verticalScroll(rememberScrollState())
        .padding(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Text(title, Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        state?.let { s -> CatchUpView(s) { if (it is CatchUpEvent.Open) go(it.to) else onShown() } }
    }
}

/**
 * The catch-up after weeks away (S1.2), a part of Today: Today's first line already welcomes me back, and Today pads the sides.
 */
@Composable fun CatchUpView(state: CatchUpState, on: (CatchUpEvent) -> Unit) {
    val send by rememberUpdatedState(on)
    LifecycleStartEffect(state.id) {
        send(CatchUpEvent.Shown(state.id))
        onStopOrDispose {}
    }
    var more by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        if (state.closing.isNotEmpty()) Heading("Closing soon")
        state.closing.forEach { Thing(it) { send(CatchUpEvent.Open(routeTo(it.kind, it.id))) } }
        if (state.mattered.isNotEmpty()) Heading("What mattered")
        state.mattered.forEach { Thing(it) { send(CatchUpEvent.Open(routeTo(it.kind, it.id))) } }
        if (state.topics.isNotEmpty()) Heading("The rest, by topic")
        state.topics.forEach { t -> Line(t.line, { send(CatchUpEvent.Open(findingsOf(t.topicId))) }) }
        state.quieterLine?.let { Line(it, { more = !more }, open = more) }
        if (more) state.quieter.forEach { t -> Line(t.line, { send(CatchUpEvent.Open(findingsOf(t.topicId))) }) }
        if (state.away.isNotEmpty()) Heading("While you were away")
        state.away.forEach { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
        Text(state.end, style = Look.type.reading, color = Look.colors.ink)
    }
}

private fun findingsOf(topicId: String): Route = if (topicId.isEmpty()) Route.Findings("", "other") else Route.Findings(topicId)

@Composable private fun Heading(text: String) = Text(text, Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)

@Composable private fun Thing(thing: CatchUpThing, onTap: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {}.heightIn(min = Look.space.touch)) {
        // What closes is one line with its day below; what mattered is the title alone, two lines at most.
        Text(thing.title, style = Look.type.body, color = Look.colors.ink, maxLines = if (thing.day == null) 2 else 1, overflow = TextOverflow.Ellipsis)
        thing.day?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
    }
}
