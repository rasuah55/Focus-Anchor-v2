package dev.oneapp.app.ui.note

import dev.oneapp.app.ui.parts.Tick
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/** Where does this belong: the sheet over a note. Swiping it away is "not now". */
@Composable fun FilingSheet(state: FilingState, on: (NoteEvent) -> Unit) {
    Sheet(onDismiss = { on(NoteEvent.ShowFiling(false)) }) { FilingContent(state, on) }
}

/** The filing sheet's words and buttons, without the sheet around them (so a picture can show them). */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun FilingContent(state: FilingState, on: (NoteEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        if (state.open.isNotEmpty()) Column { state.open.forEach { place -> Line("Open ${place.title}", { on(NoteEvent.OpenPlace(place)) }) } }
        Text("Where does this belong?", Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            state.guesses.forEachIndexed { i, place ->
                if (i == 0) MainButton(place.title, { on(NoteEvent.FileTo(place)) }) else PlainButton(place.title, { on(NoteEvent.FileTo(place)) })
            }
            PlainButton("Nowhere", { on(NoteEvent.FileNowhere) })
        }
        Section("Another place, or several", null, state.another, { on(NoteEvent.Another(!state.another)) }) {
            Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
                OutlinedTextField(state.query, { on(NoteEvent.Search(it)) }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Search projects and topics") })
                state.places.forEach { place ->
                    val ticked = place in state.ticked
                    Row(Modifier.fillMaxWidth().toggleable(value = ticked, role = Role.Checkbox) { on(NoteEvent.Tick(place, it)) }.heightIn(min = Look.space.touch),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                        Tick(ticked)
                        Text(place.title, style = Look.type.body, color = Look.colors.ink)
                    }
                    Divider()
                }
                PlainButton("Done", { on(NoteEvent.FileTicked) })
            }
        }
    }
}

/** More on a note: Sensitive, make it a task or a project, check back, delete. The rest comes later. */
@Composable fun MoreSheet(sensitive: Boolean, on: (NoteEvent) -> Unit, onShare: (() -> Unit)?, onAddPhoto: () -> Unit, pinned: Boolean = false, archived: Boolean = false, onRemind: () -> Unit = {}) {
    Sheet(onDismiss = { on(NoteEvent.More(false)) }) { MoreContent(sensitive, onShare, onAddPhoto, pinned, archived, onRemind, on) }
}

@Composable fun MoreContent(sensitive: Boolean, onShare: (() -> Unit)? = {}, onAddPhoto: () -> Unit = {}, pinned: Boolean = false, archived: Boolean = false,
    onRemind: () -> Unit = {}, on: (NoteEvent) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().toggleable(value = sensitive, role = Role.Switch) { on(NoteEvent.Sensitive(it)) }.heightIn(min = Look.space.row), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Sensitive", style = Look.type.body, color = Look.colors.ink)
            Switch(sensitive, null)
        }
        Divider()
        MoreRow("Add a photo", onAddPhoto)
        MoreRow(if (pinned) "Unpin" else "Pin") { on(NoteEvent.Pin(!pinned)) }
        MoreRow(if (archived) "Take out of the archive" else "Archive") { on(NoteEvent.Archive(!archived)) }
        MoreRow("Earlier wording") { on(NoteEvent.ShowEarlier(true)) }
        MoreRow("Make it a task") { on(NoteEvent.MakeTask) }
        MoreRow("Make it a project") { on(NoteEvent.MakeProject) }
        MoreRow("Make it a topic") { on(NoteEvent.Plan(opportunities = false)) }
        MoreRow("Make it a goal") { on(NoteEvent.MakeGoal) }
        MoreRow("Look for opportunities") { on(NoteEvent.Plan(opportunities = true)) }
        MoreRow("Remind me", onRemind)
        MoreRow("Check back") { on(NoteEvent.CheckBack) }
        if (onShare != null) MoreRow("Share", onShare)
        MoreRow("Delete") { on(NoteEvent.Delete) }
    }
}

@Composable private fun MoreRow(text: String, onTap: () -> Unit) {
    Column {
        Text(text, Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = Look.space.row).wrapContentHeight(Alignment.CenterVertically).padding(vertical = Look.space.s),
            style = Look.type.body, color = Look.colors.ink)
        Divider()
    }
}

@Composable private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Look.colors.divider))
