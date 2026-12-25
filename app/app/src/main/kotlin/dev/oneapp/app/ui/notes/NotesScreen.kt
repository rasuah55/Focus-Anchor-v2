package dev.oneapp.app.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.posts.PostEvent
import dev.oneapp.app.ui.posts.PostIdeasList
import dev.oneapp.app.ui.posts.PostIdeasState
import dev.oneapp.app.ui.projects.Waiting
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Listing
import java.io.File

/**
 * The example for every screen: it gets a state and sends events, and holds no logic. A tap on a note asks to open it.
 * [ideas] is what the chip "Ideas for posts" shows above the kept notes; nothing is drawn there until it is read.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun NotesScreen(state: NotesState, ideas: PostIdeasState = PostIdeasState(), onIdeas: (PostEvent) -> Unit = {}, on: (NotesEvent) -> Unit) {
    val list = rememberLazyListState()
    val showsIdeas = state.chip == NotesChip.IDEAS
    val waiting = state.loading || (showsIdeas && ideas.loading)
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), if (waiting) rememberLazyListState() else list, contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (waiting) {
                item { Waiting() }
                return@LazyColumn
            }
            item { Text("Notes", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
                    NotesChip.entries.forEach { chip -> Chip(chip.label, { on(NotesEvent.Show(chip)) }, selected = state.chip == chip) }
                }
            }
            val nothingYet = state.chip == NotesChip.ALL && !state.filter.any && state.months.isEmpty()
            if (showsIdeas) item(key = "ideas") { PostIdeasList(ideas, onIdeas) }
            else if (!nothingYet) item { FilterRow(state.filter, Listing.NOTES, state.places, { on(NotesEvent.SetFilter(it)) }, today = state.today, use = state.use) }
            if (!showsIdeas && state.months.isEmpty()) item {
                Empty(emptyWords(state), button = "Bring in my Keep notes".takeIf { nothingYet }, onButton = { on(NotesEvent.Import) })
            }
            state.months.forEach { month ->
                item(key = month.name) { Text(month.name, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
                items(month.notes, key = { it.id }) { note ->
                    Card(note.line, null, { on(NotesEvent.Open(note.id)) }, muted = note.muted, tag = "Not sure".takeIf { note.unsure }, end = note.photo?.let { { Picture(it) } })
                }
            }
            if (state.more) item(key = "end") { LaunchedEffect(state.months) { on(NotesEvent.ReachedEnd) } }
        }
    }
}

private fun emptyWords(state: NotesState) = when {
    state.filter.any -> "Nothing matches these filters."
    state.chip == NotesChip.UNSURE -> "Every note has its place."
    state.chip == NotesChip.PHOTOS -> "Notes with a photo show up here."
    state.chip == NotesChip.SENSITIVE -> "Notes you mark sensitive show up here."
    else -> "Everything you add lands here."
}

/** Read at the size it is shown, never the whole photo; one that can't be read stays an empty frame. */
@Composable private fun Picture(file: File) {
    val shape = RoundedCornerShape(Look.space.chipCorner)
    AsyncImage(file, "Photo", Modifier.size(PICTURE.dp).border(1.dp, Look.colors.outline, shape).clip(shape), contentScale = ContentScale.Crop)
}

private const val PICTURE = 56
