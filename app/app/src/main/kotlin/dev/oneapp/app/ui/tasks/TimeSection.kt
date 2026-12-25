package dev.oneapp.app.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import dev.oneapp.app.ui.parts.UndoLine
import java.time.LocalDate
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/**
 * The Time section of a project: what was counted, the entries, Start timing and Add time. Add time opens a sheet for the minutes;
 * its one filled button adds the entry for today. Tap an entry to change it or delete it (Delete moves it to the bin).
 * Nothing counted yet: "No time counted yet."
 */
@Composable fun TimeSection(state: TimeState, on: (TimeEvent) -> Unit, titled: Boolean = true) {
    if (state.loading) return
    var adding by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var changing by remember { mutableStateOf<TimeLine?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        if (titled) Text("Time", style = Look.type.label, color = Look.colors.inkMuted)
        state.totals?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        if (state.entries.isEmpty()) Text("No time counted yet.", style = Look.type.body, color = Look.colors.inkMuted)
        state.entries.forEach { e ->
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = { selected = if (selected == e.id) null else e.id })) {
                Text(e.line, style = Look.type.body, color = Look.colors.ink)
                if (selected == e.id) {
                    BackHandler { selected = null }
                    Row(Modifier.padding(top = Look.space.xs), horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
                        PlainButton("Change", { changing = e })
                        PlainButton("Delete", { on(TimeEvent.Delete(e.id)); selected = null })
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton("Start timing", { on(TimeEvent.StartTiming) })
            PlainButton("Add time", { adding = true })
        }
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(TimeEvent.Undo) } }) }
    }
    if (adding) AddTimeSheet(on) { adding = false }
    changing?.let { e -> ChangeTimeSheet(e, state.today, on) { changing = null; selected = null } }
}

/** The minutes by hand, 1 to 1440, for today or a day I pick. */
@Composable private fun AddTimeSheet(on: (TimeEvent) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var picking by remember { mutableStateOf(false) }
    Sheet(onDone) {
        Text("Add time", style = Look.type.title, color = Look.colors.ink, modifier = Modifier.padding(vertical = Look.space.m))
        OutlinedTextField(text, { text = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Minutes") })
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton(if (day == null) "Today ✓" else "Today", { day = null })
            PlainButton(day?.let { "${it.format(PICKED)} ✓" } ?: "Pick a day", { picking = true })
        }
        MainButton("Add time", onTap = {
            text.toIntOrNull()?.takeIf { it in 1..1440 }?.let { on(TimeEvent.AddTime(it, day)) }
            onDone()
        }, modifier = Modifier.padding(top = Look.space.m))
    }
    if (picking) DayPickerDialog(onPick = { day = it }, onDismiss = { picking = false })
}

/** Change an entry's minutes: the same 1 to 1440, shown with the entry's own minutes to start with. */
@Composable private fun ChangeTimeSheet(entry: TimeLine, today: LocalDate?, on: (TimeEvent) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf(entry.minutes.toString()) }
    var day by remember { mutableStateOf<LocalDate?>(null) }    // null: the entry keeps its day
    var picking by remember { mutableStateOf(false) }
    Sheet(onDone) {
        Text("Change time", style = Look.type.title, color = Look.colors.ink, modifier = Modifier.padding(vertical = Look.space.m))
        Text(entry.line, style = Look.type.caption, color = Look.colors.inkMuted)
        OutlinedTextField(text, { text = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Minutes") })
        val shown = day ?: entry.day
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton(if (shown == today) "Today ✓" else "Today", { day = today })
            PlainButton(shown?.takeIf { it != today }?.let { "${it.format(PICKED)} ✓" } ?: "Pick a day", { picking = true })
        }
        MainButton("Save", onTap = {
            text.toIntOrNull()?.takeIf { it in 1..1440 }?.let { on(TimeEvent.Change(entry.id, it, day)) }
            onDone()
        }, modifier = Modifier.padding(top = Look.space.m))
    }
    if (picking) DayPickerDialog(onPick = { day = it }, onDismiss = { picking = false })
}
