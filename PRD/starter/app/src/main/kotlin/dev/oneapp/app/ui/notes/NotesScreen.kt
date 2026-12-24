package dev.oneapp.app.ui.notes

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Tag
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** The example for every screen: it gets a state and sends events, and holds no logic. Only which card is open is remembered here. */
@Composable fun NotesScreen(state: NotesState, on: (NotesEvent) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Notes", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            item { Line(if (state.unsureOnly) "Show all notes" else "Not sure where", { on(NotesEvent.ShowUnsure(!state.unsureOnly)) }) }
            if (!state.loading && state.months.isEmpty()) item { Empty(if (state.unsureOnly) "Every note has its place." else "Everything you add lands here.") }
            state.months.forEach { month ->
                item(key = month.name) { Text(month.name, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
                items(month.notes, key = { it.id }) { note ->
                    Card(note.line, open == note.id, { open = if (open == note.id) null else note.id }, muted = note.muted) { PlainButton("Delete", { on(NotesEvent.Delete(note.id)) }) }
                    if (note.unsure) Tag("Not sure", Modifier.padding(top = Look.space.xs))
                }
            }
            if (state.more) item(key = "end") { LaunchedEffect(state.months) { on(NotesEvent.ReachedEnd) } }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(NotesEvent.Undo) } }) } }
    }
}
