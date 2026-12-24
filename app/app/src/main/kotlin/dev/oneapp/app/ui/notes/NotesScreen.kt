package dev.oneapp.app.ui.notes

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.theme.Look

/** The example for every screen: it gets a state and sends events, and holds no logic. A tap on a note asks to open it. */
@Composable fun NotesScreen(state: NotesState, on: (NotesEvent) -> Unit) {
    val list = rememberLazyListState()
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), if (state.loading) rememberLazyListState() else list, contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Notes", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            state.search?.let { words -> item(key = "search") { SearchField(words, on) } }
            item { Line(if (state.unsureOnly) "Show all notes" else "Not sure where", { on(NotesEvent.ShowUnsure(!state.unsureOnly)) }) }
            if (!state.loading && state.months.isEmpty()) item { Empty(when {
                !state.search.isNullOrBlank() -> "No note matches."
                state.unsureOnly -> "Every note has its place."
                else -> "Everything you add lands here."
            }) }
            state.months.forEach { month ->
                item(key = month.name) { Text(month.name, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
                items(month.notes, key = { it.id }) { note ->
                    Card(note.line, null, { on(NotesEvent.Open(note.id)) }, muted = note.muted, tag = "Not sure".takeIf { note.unsure })
                }
            }
            if (state.more) item(key = "end") { LaunchedEffect(state.months) { on(NotesEvent.ReachedEnd) } }
        }
    }
}

/** Ready to type: the keyboard is up as soon as the screen is. */
@Composable private fun SearchField(words: String, on: (NotesEvent) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(words, { on(NotesEvent.Search(it)) }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, placeholder = { Text("Find a note") })
}
