package dev.oneapp.app.ui.growth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.tasks.DayPickerDialog
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** Every habit, with its days and its buttons. New habit and Change share one form. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun HabitsSheet(state: HabitsState, on: (HabitsEvent) -> Unit, onDismiss: () -> Unit) {
    var form by rememberSaveable { mutableStateOf<String?>(null) }   // "" = a new habit, else the id being changed
    var breakFor by rememberSaveable { mutableStateOf<String?>(null) }

    Sheet(onDismiss = onDismiss) {
        Text("Habits", Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        if (state.habits.isEmpty()) Empty("Nothing here yet.")
        else Age("You can tick today and the 7 days before.")
        state.habits.forEach { h ->
            Column(Modifier.padding(vertical = Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                Text(h.title, style = Look.type.label, color = Look.colors.ink)
                Age(h.line)
                h.dots.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { dot -> Dot(dot, Modifier.weight(1f)) { on(HabitsEvent.Tick(h.id, dot.day, !dot.ticked)) } }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                    PlainButton(if (h.doneToday) "Done today ✓" else "Done today", { on(HabitsEvent.Tick(h.id, h.dots.last().day, !h.doneToday)) })
                    PlainButton("Take a break", { breakFor = h.id })
                    PlainButton("Change", { form = h.id })
                    PlainButton("Delete", { on(HabitsEvent.Delete(h.id)) })
                }
            }
        }
        PlainButton("New habit", { form = "" })
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(HabitsEvent.Undo) } }) }
    }

    form?.let { id ->
        val editing = state.habits.firstOrNull { it.id == id }
        HabitForm(editing, onDismiss = { form = null }) { title, times, windowDays, remindAt ->
            if (editing == null) on(HabitsEvent.Add(title, times, windowDays, remindAt)) else on(HabitsEvent.Change(editing.id, title, times, windowDays, remindAt))
            form = null
        }
    }
    breakFor?.let { id ->
        val today = state.habits.firstOrNull { it.id == id }?.dots?.last()?.day ?: return@let
        BreakForm(today, onDismiss = { breakFor = null }) { from, until ->
            on(HabitsEvent.Break(id, from, until))
            breakFor = null
        }
    }
}

/** One day: filled when ticked, a soft mark when it is paused. Only today and the 7 days before can be tapped. */
@Composable private fun Dot(dot: DayDot, modifier: Modifier, onTap: () -> Unit) {
    val color = when {
        dot.ticked -> Look.colors.accent
        dot.paused -> Look.colors.surfaceAlt
        else -> Look.colors.outline
    }
    val words = DAY.format(dot.day)
    Box(
        modifier.height(Look.space.touch).clickable(enabled = dot.tappable, role = Role.Checkbox, onClick = onTap)
            .semantics { contentDescription = words; stateDescription = if (dot.ticked) "Done" else "Not done" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(if (dot.tappable) 20.dp else 12.dp).background(color, CircleShape))
    }
}

/** Name, "4 days in 7", "Remind me" and Save. A habit counts 1 to 30 days; the action refuses anything else. */
@Composable internal fun HabitForm(editing: HabitLine?, onDismiss: () -> Unit, onSave: (String, Int, Int, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(editing?.title.orEmpty()) }
    var times by rememberSaveable { mutableStateOf((editing?.times ?: 4).toString()) }
    var windowDays by rememberSaveable { mutableStateOf((editing?.windowDays ?: 7).toString()) }
    var remindAt by rememberSaveable { mutableStateOf(editing?.remindAt.orEmpty()) }
    Sheet(onDismiss = onDismiss) {
        OutlinedTextField(title, { title = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(times, { times = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Days") })
            Text("days in", style = Look.type.body, color = Look.colors.ink)
            OutlinedTextField(windowDays, { windowDays = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Out of") })
        }
        RemindRow(remindAt) { remindAt = it }
        MainButton("Save", { onSave(title.trim(), times.toIntOrNull() ?: 0, windowDays.toIntOrNull() ?: 0, remindAt) }, Modifier.padding(top = Look.space.m))
    }
}

/** A break, filled in from today to three days on. */
@Composable private fun BreakForm(today: LocalDate, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var from by rememberSaveable { mutableStateOf(today.toString()) }
    var until by rememberSaveable { mutableStateOf(today.plusDays(3).toString()) }
    Sheet(onDismiss = onDismiss) {
        var picking by rememberSaveable { mutableStateOf<String?>(null) }   // "From" or "Until"
        Line("From", { picking = "From" }, end = DAY.format(LocalDate.parse(from)))
        Line("Until", { picking = "Until" }, end = DAY.format(LocalDate.parse(until)))
        MainButton("Take a break", { onSave(from, until) }, Modifier.padding(top = Look.space.m))
        picking?.let { which ->
            DayPickerDialog(onPick = { pickedDay -> val day = pickedDay.toString(); when (which) { "From" -> from = day; else -> until = day } },
                onDismiss = { picking = null }, start = LocalDate.parse(if (which == "From") from else until))
        }
    }
}

private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
