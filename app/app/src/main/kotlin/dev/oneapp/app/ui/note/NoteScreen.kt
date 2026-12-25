package dev.oneapp.app.ui.note

import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.parts.RemindAsk
import dev.oneapp.core.model.Kind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.projects.FieldSheet
import dev.oneapp.app.ui.tasks.CheckBackSheet
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.parts.ShareOut
import dev.oneapp.app.ui.parts.plain
import dev.oneapp.app.ui.parts.Tag
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.notes.Block
import dev.oneapp.core.notes.Bold
import dev.oneapp.core.notes.Checkbox
import dev.oneapp.core.notes.Heading
import dev.oneapp.core.notes.Hyperlink
import dev.oneapp.core.notes.Italic
import dev.oneapp.core.notes.Numbered
import dev.oneapp.core.notes.Bullet
import dev.oneapp.core.notes.Para
import dev.oneapp.core.notes.Plain
import dev.oneapp.core.notes.Span
import dev.oneapp.core.notes.blocks

/**
 * A note (07-screens.md, "A note"). The text is shown as its blocks and edited when tapped; the filing is chips above it.
 * Only the filing sheet and the More sheet open over it, and they are drawn by FilingSheet.kt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun NoteScreen(state: NoteState, on: (NoteEvent) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var summaryOpen by rememberSaveable { mutableStateOf(false) }
    var pageOpen by rememberSaveable { mutableStateOf(false) }
    var linesOpen by rememberSaveable { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var reminding by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(if (state.loading) rememberScrollState() else scroll).padding(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m),
        ) {
            if (state.loading) return@Column
            if (state.gone) {
                Empty(if (state.deleted) "You deleted this note." else "That note is gone.")
                if (state.deleted) PlainButton("Undo", { on(NoteEvent.Undo) })
                return@Column
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(state.day, style = Look.type.caption, color = Look.colors.inkMuted)
                PlainButton("More", { on(NoteEvent.More(true)) })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                if (state.filed.isEmpty()) Chip("Not filed", { on(NoteEvent.ShowFiling(true)) })
                state.filed.forEach { place -> Chip(place.title, { on(NoteEvent.ShowFiling(true)) }, selected = state.unsure) }
                if (state.unsure) {
                    state.nearby.forEach { place -> Chip(place.title, { on(NoteEvent.FileTo(place)) }) }
                    Chip("Somewhere else", { on(NoteEvent.ShowFiling(true)) })
                }
            }
            if (state.unsure) Tag("Not sure")
            Reminded(Kind.NOTE, state.id)
            state.idea?.let { id -> Line("The idea for a post", { on(NoteEvent.OpenIdea(id)) }) }
            NoteText(state.text, editing, onEdit = { editing = true }, onType = { on(NoteEvent.Typed(it)) }, onDone = { editing = false; on(NoteEvent.Done) }, onToggle = { on(NoteEvent.ToggleBox(it)) })
            if (state.labels.isNotEmpty()) Text("Labels: " + state.labels.joinToString(", "), style = Look.type.caption, color = Look.colors.inkMuted)
            if (state.photos.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
                state.photos.forEachIndexed { i, file ->
                    // Turns a camera's picture the right way up and keeps it small; one that can't be read stays an empty frame.
                    AsyncImage(file, "Photo ${i + 1}", Modifier.size(PHOTO.dp).border(1.dp, Look.colors.outline, RoundedCornerShape(Look.space.chipCorner))
                        .clip(RoundedCornerShape(Look.space.chipCorner)), contentScale = ContentScale.Crop)
                }
            }
            state.page?.let { page ->
                Section("Saved page", null, pageOpen, { pageOpen = !pageOpen }) {
                    Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
                        page.why?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
                        page.title?.let { Text(it, style = Look.type.label, color = Look.colors.ink) }
                        page.text?.let { Text(it, style = Look.type.reading, color = Look.colors.ink) }
                    }
                }
            }
            state.summary?.let { summary ->
                Section("Short version", null, summaryOpen, { summaryOpen = !summaryOpen }) { Text(summary, style = Look.type.reading, color = Look.colors.ink) }
            }
            if (state.asks.isNotEmpty()) {
                Text("Tasks in this note", Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
                // One question on a screen at most; the others wait for their own yes.
                state.asks.take(1).forEach { ask ->
                    Question(ask.title, ask.why, yes = "Add it", no = "No", onYes = { on(NoteEvent.Answer(ask.id, true)) }, onNo = { on(NoteEvent.Answer(ask.id, false)) })
                }
            }
            if (state.lines.isNotEmpty()) {
                Section("Lines about it", state.lines.size, linesOpen, { linesOpen = !linesOpen }) {
                    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
                        state.lines.forEach { line ->
                            Column {
                                Text(line.text, style = Look.type.body, color = Look.colors.ink)
                                Age(line.muted)
                            }
                        }
                    }
                }
            }
        }
        state.undo?.let { u ->
            Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(NoteEvent.Undo) } }) }
        }
        if (state.filing != null) FilingSheet(state.filing, on)
        if (state.more) MoreSheet(state.sensitive, on, {
            on(NoteEvent.More(false))
            sharing = true
        }.takeIf { plain(state).isNotBlank() }, state.pinned, state.archived, onRemind = { on(NoteEvent.More(false)); reminding = true })   // a note of photos alone has nothing to pass on
        if (reminding) RemindAsk(Kind.NOTE, state.id, state.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()) { reminding = false }
        if (sharing) ShareOut(plain(state), state.askFirst) { sharing = false }
        state.earlier?.let { EarlierSheet(it, on) }
        if (state.plan != null && state.plan.sentence == null) {
            FieldSheet("In a few words, what should I look for?", "Look for", "Look", onDismiss = { on(NoteEvent.NoWords) }) { on(NoteEvent.LookFor(it)) }
        }
        state.checkBackFrom?.let { from -> CheckBackSheet(from, onPick = { on(NoteEvent.CheckBackOn(it)) }) { on(NoteEvent.CloseCheckBack) } }
    }
}

private const val PHOTO = 120
