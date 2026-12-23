package dev.oneapp.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/**
 * The Time section of a project: what was counted, the entries, Start timing and Add time. Add time opens a sheet for the minutes;
 * its one filled button adds the entry for today. Nothing counted yet: "No time counted yet."
 */
@Composable fun TimeSection(state: TimeState, on: (TimeEvent) -> Unit) {
    if (state.loading) return
    var adding by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Text("Time", style = Look.type.label, color = Look.colors.inkMuted)
        state.totals?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        if (state.entries.isEmpty()) Text("No time counted yet.", style = Look.type.body, color = Look.colors.inkMuted)
        state.entries.forEach { Text(it.line, style = Look.type.body, color = Look.colors.ink) }
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton("Start timing", { on(TimeEvent.StartTiming) })
            PlainButton("Add time", { adding = true })
        }
    }
    if (adding) AddTimeSheet(on) { adding = false }
}

/** The minutes by hand: 1 to 1440, or nothing happens. */
@Composable private fun AddTimeSheet(on: (TimeEvent) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Sheet(onDone) {
        Text("Add time", style = Look.type.title, color = Look.colors.ink, modifier = Modifier.padding(vertical = Look.space.m))
        OutlinedTextField(text, { text = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Minutes") })
        MainButton("Add time", onTap = {
            text.toIntOrNull()?.takeIf { it in 1..1440 }?.let { on(TimeEvent.AddTime(it)) }
            onDone()
        }, modifier = Modifier.padding(top = Look.space.m))
    }
}
