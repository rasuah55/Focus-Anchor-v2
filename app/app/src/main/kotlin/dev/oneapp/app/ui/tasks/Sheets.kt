package dev.oneapp.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.ProjectChoices
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The sheet over Tasks, if one is open, and the "Smaller steps" sheet. Each closes by its own button or by swiping, and changes nothing by that. */
@Composable fun TaskSheets(state: TasksState, on: (TasksEvent) -> Unit) {
    when (val s = state.sheet) {
        null -> Unit
        is TaskSheet.Move -> MoveSheet(s.taskId, state, on)
        is TaskSheet.Field -> FieldSheet(s.taskId, s.field, state, on)
        is TaskSheet.Remind -> RemindSheet(state.nowMs, state.zone, onPick = { day, time -> on(TasksEvent.Remind(s.taskId, day, time)) }) { on(TasksEvent.CloseSheet) }
        is TaskSheet.CheckBack -> CheckBackSheet(today(state), onPick = { on(TasksEvent.CheckBackOn(s.taskId, it)) }) { on(TasksEvent.CloseSheet) }
    }
    state.smaller?.let { SmallerSheet(it, on) }
}

/** The day a picked date means, in the zone the phone uses. */
private fun today(state: TasksState): LocalDate = Instant.ofEpochMilli(state.nowMs).atZone(state.zone).toLocalDate()

/** A calendar for one day. Save hands the day to the caller; Cancel or swiping away changes nothing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DayPickerDialog(onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, start: LocalDate? = null, onNone: (() -> Unit)? = null) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = start?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            PlainButton("Save", {
                picker.selectedDateMillis?.let { ms -> onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            })
        },
        dismissButton = onNone?.let { none -> { PlainButton("No day", { none(); onDismiss() }) } },
    ) { DatePicker(state = picker) }
}

/** Move: three days, and Pick a day, which opens the calendar. Each choice moves the task and closes the sheet. */
@Composable private fun MoveSheet(taskId: String, state: TasksState, on: (TasksEvent) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val close = { on(TasksEvent.CloseSheet) }
    Sheet(close) {
        Text("Move", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        PlainButton("Tomorrow", { on(TasksEvent.MoveTask(taskId, MoveTo.TOMORROW)); close() })
        PlainButton("This weekend", { on(TasksEvent.MoveTask(taskId, MoveTo.THIS_WEEKEND)); close() })
        PlainButton("Next week", { on(TasksEvent.MoveTask(taskId, MoveTo.NEXT_WEEK)); close() })
        PlainButton("Pick a day", { picking = true })
    }
    if (picking) DayPickerDialog(onPick = { on(TasksEvent.Save(taskId, TaskField.DAY, it.toString())); close() }, onDismiss = { picking = false })
}

/** One field of a task: its words, its project, its day, its deadline, its length, its energy or its repeat. Each choice saves and closes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FieldSheet(taskId: String, field: TaskField, state: TasksState, on: (TasksEvent) -> Unit) {
    val close = { on(TasksEvent.CloseSheet) }
    fun save(value: String) { on(TasksEvent.Save(taskId, field, value)); close() }
    var picking by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(if (field == TaskField.TEXT) state.detail?.text.orEmpty() else "") }
    Sheet(close) {
        Text(
            when (field) { TaskField.TEXT -> "Edit"; TaskField.PROJECT -> "Project"; TaskField.DAY -> "Day"; TaskField.DEADLINE -> "Deadline"
                TaskField.LENGTH -> "Length"; TaskField.ENERGY -> "Energy"; TaskField.REPEAT -> "Repeat" },
            Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink,
        )
        when (field) {
            TaskField.TEXT -> {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth())
                MainButton("Save", onTap = { if (text.isNotBlank()) save(text.trim()) }, modifier = Modifier.padding(top = Look.space.m))
            }
            TaskField.PROJECT -> {
                ProjectChoices(state.projects) { some -> some.forEach { p -> PlainButton(p.title, { save(p.id) }) } }
                PlainButton("No project", { save("") })
            }
            TaskField.DAY -> {
                PlainButton("Tomorrow", { on(TasksEvent.MoveTask(taskId, MoveTo.TOMORROW)); close() })
                PlainButton("Next week", { on(TasksEvent.MoveTask(taskId, MoveTo.NEXT_WEEK)); close() })
                PlainButton("Pick a day", { picking = true })
                PlainButton("No day", { save("") })
            }
            TaskField.DEADLINE -> {
                PlainButton("Pick a day", { picking = true })
                PlainButton("No deadline", { save("") })
            }
            TaskField.LENGTH -> {
                OutlinedTextField(text, { text = it.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth(), label = { Text("Minutes") })
                MainButton("Save", onTap = { text.toIntOrNull()?.takeIf { it in 1..1440 }?.let { save(it.toString()) } }, modifier = Modifier.padding(top = Look.space.m))
            }
            TaskField.ENERGY -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                    dev.oneapp.core.model.Energy.entries.forEach { e -> Chip(energyWords(e), { save(e.name) }) }
                }
            }
            TaskField.REPEAT -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                    dev.oneapp.core.model.Repeat.entries.forEach { r -> Chip(repeatWords(r), { save(r.name) }) }
                }
            }
        }
    }
    if (picking) DayPickerDialog(onPick = { save(it.toString()) }, onDismiss = { picking = false })
}

/** Remind me: a day (today, tomorrow or one picked) and a time (HH:mm). A time that has passed says so, and offers no button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun RemindSheet(nowMs: Long, zone: ZoneId, at: Long? = null, onPick: (LocalDate, LocalTime) -> Unit, onDismiss: () -> Unit) {
    val now = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val set = at?.let { Instant.ofEpochMilli(it).atZone(zone) }     // moving one: its day and time to start with
    var day by remember { mutableStateOf(set?.toLocalDate() ?: now) }
    var clock by remember { mutableStateOf(set?.toLocalTime()?.format(CLOCK) ?: "09:00") }
    var picking by remember { mutableStateOf(false) }
    val time = runCatching { LocalTime.parse(clock) }.getOrNull()
    val then = time?.let { day.atTime(it).atZone(zone).toInstant().toEpochMilli() }
    Sheet(onDismiss) {
        Text("Remind me", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton(if (day == now) "Today ✓" else "Today", { day = now })
            PlainButton(if (day == now.plusDays(1)) "Tomorrow ✓" else "Tomorrow", { day = now.plusDays(1) })
            PlainButton(if (day == now || day == now.plusDays(1)) "Pick a day" else "${day.format(PICKED)} ✓", { picking = true })
        }
        OutlinedTextField(clock, { clock = it.take(5) }, Modifier.fillMaxWidth().padding(top = Look.space.s), label = { Text("Time, like 09:00") })
        when {
            time == null -> Text("Use a time like 09:00.", style = Look.type.caption, color = Look.colors.inkMuted)
            then != null && then <= nowMs -> Text("That time has passed.", style = Look.type.caption, color = Look.colors.inkMuted)
            else -> MainButton("Remind me", onTap = { onPick(day, time); onDismiss() }, modifier = Modifier.padding(top = Look.space.m))
        }
    }
    if (picking) DayPickerDialog(onPick = { day = it }, onDismiss = { picking = false })
}

/** Check back: In a week, In two weeks (the one filled button), In a month, or Pick a day. The thing comes back on that day. */
@Composable fun CheckBackSheet(today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    fun back(day: LocalDate) { onPick(day); onDismiss() }
    Sheet(onDismiss) {
        Text("Check back", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        PlainButton("In a week", { back(today.plusWeeks(1)) })
        MainButton("In two weeks", { back(today.plusWeeks(2)) })
        PlainButton("In a month", { back(today.plusMonths(1)) })
        PlainButton("Pick a day", { picking = true })
    }
    if (picking) DayPickerDialog(onPick = { back(it) }, onDismiss = { picking = false })
}

private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
internal val PICKED: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
