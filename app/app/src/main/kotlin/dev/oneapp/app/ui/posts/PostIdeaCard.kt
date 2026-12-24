package dev.oneapp.app.ui.posts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.PostIdeaState

/** An idea for a post: closed its point and where it fits best; open why now, what it is based on, where it could go and the answers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun PostIdeaCard(item: IdeaItem, open: Boolean, onTap: () -> Unit, on: (PostEvent) -> Unit) {
    var more by rememberSaveable(item.id) { mutableStateOf(false) }
    Card(item.point, open, onTap, line = item.whyNow.takeIf { open }, muted = item.muted.takeIf { !open }, tag = item.urgency.takeIf { open }) {
        item.toWait?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
        item.missing?.let { Text("Still missing: $it", style = Look.type.body, color = Look.colors.ink) }
        if (item.sources.isNotEmpty()) {
            Heading("Based on")
            Column {
                item.sources.forEach { source -> SourceRow(source) { on(PostEvent.Open(source.kind, source.id)) } }
            }
        }
        if (item.places.isNotEmpty()) {
            Heading("Where it could go")
            item.places.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
        }
        val waiting = item.state == PostIdeaState.NEW || item.state == PostIdeaState.FADED
        if (waiting || item.state == PostIdeaState.KEPT) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                if (waiting) MainButton("Keep", { on(PostEvent.Set(item.id, PostIdeaState.KEPT)) })
                PlainButton("Used it", { on(PostEvent.Set(item.id, PostIdeaState.USED)) })
                PlainButton("Not this one", { on(PostEvent.Set(item.id, PostIdeaState.TURNED_DOWN)) })
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { PlainButton(if (more) "Less" else "More", { more = !more }) }
        if (more) FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            PlainButton("Make it a task", { on(PostEvent.MakeTask(item.id, item.point)) })
            PlainButton("Make it a project", { on(PostEvent.MakeProject(item.id, item.point)) })
        }
    }
}

@Composable private fun Heading(text: String) =
    Text(text, Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)

@Composable private fun SourceRow(source: SourceItem, onTap: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {}.heightIn(min = Look.space.row)
            .padding(vertical = Look.space.s), horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(source.title, style = Look.type.body, color = Look.colors.ink)
                Text(source.muted, style = Look.type.caption, color = Look.colors.inkMuted)
            }
            Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
        }
        HorizontalDivider(color = Look.colors.divider)
    }
}

/** One idea on its own, its card already open. */
@Composable fun PostIdeaScreen(state: PostIdeasState, on: (PostEvent) -> Unit) {
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side, vertical = Look.space.xl)) {
            val item = state.ideas.firstOrNull()
            if (item != null) {
                // It starts open; closed, Back goes on to where I came from.
                var open by rememberSaveable(item.id) { mutableStateOf(true) }
                PostIdeaCard(item, open, { open = !open }, on)
            } else if (!state.loading) {
                Empty("That idea is gone.")
            }
        }
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(PostEvent.Undo) } }, Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) }
    }
}
