package dev.oneapp.app.ui.likes

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** The six choices under a row, in the order of the sheet. A weight of null hands the row back to the app. */
private val CHOICES = listOf(
    "Much less" to -0.8, "Less" to -0.4, "As usual" to 0.0, "More" to 0.4, "Much more" to 0.8, "Let the app decide" to null,
)

/** What it thinks I like. Only the state is drawn here; each tap is an event. */
@Composable fun LikesScreen(state: LikesState, on: (LikesEvent) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Back closes the open line first.
    BackHandler(enabled = open != null) { open = null }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("What it thinks I like", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            if (!state.loading && state.groups.isEmpty()) item { Empty("Nothing to show yet. It learns from what you open.") }
            state.groups.forEach { group ->
                item(key = group.title) { Text(group.title, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
                items(group.rows, key = { it.id }) { row ->
                    Column(Modifier.fillMaxWidth()) {
                        Line(row.name, { open = if (open == row.id) null else row.id }, open = open == row.id, under = row.words)
                        if (open == row.id) CHOICES.forEach { (label, weight) -> PlainButton(label, { on(LikesEvent.Set(row.id, weight)); open = null }) }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(LikesEvent.Undo) } }) }
        }
    }
}
