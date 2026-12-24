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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** Every habit, with its days and its buttons. New habit and Change share one form. */
@Composable fun HabitsSheet(state: HabitsState, on: (HabitsEvent) -> Unit, onDismiss: () -> Unit) {
    var form by rememberSaveable { mutableStateOf<String?>(null) }   // "" = a new habit, else the id being changed
    var formOpen by rememberSaveable { mutableStateOf(false) }

    Sheet(onDismiss = onDismiss) {
        Text("Habits", Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        if (state.habits.isEmpty()) Empty("Nothing here yet.")
        state.habits.forEach { h ->
            Column(Modifier.padding(vertical = Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                Text(h.title, style = Look.type.label, color = Look.colors.ink)
                Age(h.line)
                Row(horizontalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                    h.dots.forEach { dot -> Dot(dot) { on(HabitsEvent.Tick(h.id, dot.day, !dot.ticked)) } }
                }
                PlainButton(if (h.doneToday) "Done today ✓" else "Done today", { on(HabitsEvent.Tick(h.id, h.dots.last().day, !h.doneToday)) })
                PlainButton("Take a break", { on(HabitsEvent.Break(h.id)) })
                PlainButton("Change", { form = h.id; formOpen = true })
                PlainButton("Delete", { on(HabitsEvent.Delete(h.id)) })
            }
        }
        PlainButton("New habit", { form = ""; formOpen = true })
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(HabitsEvent.Undo) } }) }
    }

    if (formOpen) {
        val editing = state.habits.firstOrNull { it.id == form }
        HabitForm(editing, onDismiss = { formOpen = false }) { title, times, windowDays ->
            if (editing == null) on(HabitsEvent.Add(title, times, windowDays)) else on(HabitsEvent.Change(editing.id, title, times, windowDays))
            formOpen = false
        }
    }
}

/** One day: filled when ticked, a soft mark when it is paused. Only today and the 7 days before can be tapped. */
@Composable private fun Dot(dot: DayDot, onTap: () -> Unit) {
    val color = when {
        dot.ticked -> Look.colors.accent
        dot.paused -> Look.colors.surfaceAlt
        else -> Look.colors.outline
    }
    Box(
        Modifier.size(12.dp).background(color, CircleShape)
            .clickable(enabled = dot.tappable, onClick = onTap)
            .semantics { stateDescription = if (dot.ticked) "Done" else "Not done" },
    )
}

/** Name, "4 days in 7", and Save. A habit counts 1 to 30 days; the action refuses anything else. */
@Composable private fun HabitForm(editing: HabitLine?, onDismiss: () -> Unit, onSave: (String, Int, Int) -> Unit) {
    var title by rememberSaveable { mutableStateOf(editing?.title.orEmpty()) }
    var times by rememberSaveable { mutableStateOf((editing?.times ?: 4).toString()) }
    var windowDays by rememberSaveable { mutableStateOf((editing?.windowDays ?: 7).toString()) }
    Sheet(onDismiss = onDismiss) {
        OutlinedTextField(title, { title = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            OutlinedTextField(times, { times = it.filter(Char::isDigit) }, label = { Text("Days") })
            Text("days in", Modifier.padding(top = Look.space.m), style = Look.type.body, color = Look.colors.ink)
            OutlinedTextField(windowDays, { windowDays = it.filter(Char::isDigit) }, label = { Text("Window") })
        }
        MainButton("Save", { onSave(title.trim(), times.toIntOrNull() ?: 0, windowDays.toIntOrNull() ?: 0) }, Modifier.padding(top = Look.space.m))
    }
}
