package dev.oneapp.app.ui.opps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/**
 * My profile: each line as "City · Mumbai", the ones not filled in folded under a count. A tap opens the line's sheet: what it is used for, Save or Remove.
 * The screen holds no logic; it only remembers which sheet is open.
 */
@Composable fun ProfileScreen(state: ProfileState, on: (ProfileEvent) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var notFilledOpen by rememberSaveable { mutableStateOf(false) }
    val all = state.filled + state.notFilled
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            item { Text("My profile", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            item { Text("No name, address or number goes in here.", style = Look.type.body, color = Look.colors.inkMuted) }
            items(state.filled, key = { it.key }) { line -> Line("${line.label} · ${line.value}", { editing = line.key }) }
            if (state.notFilled.isNotEmpty()) {
                item(key = "not-filled") { Line("Not filled in", { notFilledOpen = !notFilledOpen }, end = state.notFilled.size.toString(), open = notFilledOpen) }
                if (notFilledOpen) items(state.notFilled, key = { "empty-${it.key}" }) { line -> Line(line.label, { editing = line.key }) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(ProfileEvent.Undo) } }) }
        }
    }
    editing?.let { key ->
        all.firstOrNull { it.key == key }?.let { line ->
            ProfileSheet(line, onDismiss = { editing = null }, onSave = { value -> editing = null; on(ProfileEvent.Save(key, value)) },
                onRemove = { editing = null; on(ProfileEvent.Remove(key)) })
        }
    }
}

/** The sheet of one line: its label, what it is used for, the field, Save and Remove. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ProfileSheet(line: ProfileLineItem, onDismiss: () -> Unit, onSave: (String) -> Unit, onRemove: () -> Unit) {
    var draft by rememberSaveable(line.key) { mutableStateOf(line.value.orEmpty()) }
    Sheet(onDismiss = onDismiss) {
        Text(line.label, style = Look.type.title, color = Look.colors.ink)
        Text(line.usedFor, style = Look.type.body, color = Look.colors.inkMuted)
        // Where only certain words can be judged, they are there to tap; "Studying: …" can still be typed.
        if (line.choices.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                line.choices.forEach { choice -> Chip(choice, { draft = choice }, selected = draft == choice) }
            }
        }
        OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            MainButton("Save", { onSave(draft.trim()) })
            if (line.value != null) PlainButton("Remove", onRemove)
        }
    }
}
