package dev.oneapp.app.ui.posts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.PostPlace

/** "Places and formats": the list, and in its place the form of the one tapped or of a new one. */
@Composable fun PlacesSheet(state: PostIdeasState, on: (PostEvent) -> Unit, onDismiss: () -> Unit) {
    // null = the list; "" = a new place.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Sheet(onDismiss = onDismiss) {
        val id = editing
        if (id == null) {
            Text("Places and formats", style = Look.type.title, color = Look.colors.ink)
            state.places.forEach { place -> Line(placeName(place), { editing = place.id }, end = "Off".takeIf { !place.on }) }
            PlainButton("Add a place", { editing = "" })
        } else {
            PlaceForm(state.places.firstOrNull { it.id == id }) { event ->
                editing = null
                on(event)
            }
        }
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(PostEvent.Undo) } }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ColumnScope.PlaceForm(old: PostPlace?, done: (PostEvent) -> Unit) {
    val key = old?.id.orEmpty()
    var name by rememberSaveable(key) { mutableStateOf(old?.name.orEmpty()) }
    var format by rememberSaveable(key) { mutableStateOf(old?.format.orEmpty()) }
    var account by rememberSaveable(key) { mutableStateOf(old?.account.orEmpty()) }
    var subjects by rememberSaveable(key) { mutableStateOf(old?.subjects.orEmpty().joinToString(", ")) }
    var shape by rememberSaveable(key) { mutableStateOf(old?.shape.orEmpty()) }
    var use by rememberSaveable(key) { mutableStateOf(old?.on ?: true) }
    var refused by rememberSaveable(key) { mutableStateOf(false) }
    Field("Place", name) { name = it.take(40) }
    Field("Format", format) { format = it.take(40) }
    Field("Account", account) { account = it.take(40) }
    Field("Only these subjects", subjects) { subjects = it }
    Field("Usual length", shape) { shape = it }
    Row(Modifier.fillMaxWidth().toggleable(value = use, role = Role.Switch) { use = it }.heightIn(min = Look.space.touch), verticalAlignment = Alignment.CenterVertically) {
        Text("Use it", Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
        Switch(checked = use, onCheckedChange = null)
    }
    if (refused) Text("Give it a name and a format.", style = Look.type.body, color = Look.colors.ink)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
        MainButton("Save", {
            if (name.isBlank() || format.isBlank()) refused = true
            else done(PostEvent.SavePlace(Action.SetPostPlace(old?.id, name.trim(), format.trim(), account.trim().takeIf { it.isNotEmpty() },
                subjects.split(',').map { it.trim() }.filter { it.isNotEmpty() }, shape.trim(), use)))
        })
        if (old != null) PlainButton("Remove", { done(PostEvent.RemovePlace(old.id)) })
    }
}

@Composable private fun Field(label: String, value: String, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) })
