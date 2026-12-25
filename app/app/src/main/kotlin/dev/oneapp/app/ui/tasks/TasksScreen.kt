package dev.oneapp.app.ui.tasks

import dev.oneapp.app.ui.Route
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import dev.oneapp.app.ui.parts.PullRow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.ReminderRow
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.today.TimerView
import dev.oneapp.app.ui.theme.Look
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

/**
 * Tasks (07-screens: "Tasks: what needs doing?"). Running timer first, then the question about a task that keeps slipping,
 * then Soon, Started and Next steps. "N more" opens the rest. "Add a task" at the bottom opens a sheet that shows what the line will set.
 */
@Composable fun TasksScreen(state: TasksState, on: (TasksEvent) -> Unit, readLine: (String) -> List<String> = { emptyList() }, go: (Route) -> Unit = {}) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var reminders by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding().verticalScroll(if (state.loading) rememberScrollState() else scroll).padding(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.m),
    ) {
        if (state.loading) return@Column
        Text("Tasks", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        state.timers.forEach { TimerLine(it, on) }
        state.slipping?.let { s ->
            Question(
                s.title, s.why, yes = "Make it smaller", no = "Pick a day", third = "Let it go",
                onYes = { on(TasksEvent.Answer(s.askId, s.taskId, SlipChoice.SMALLER)) },
                onNo = { on(TasksEvent.Answer(s.askId, s.taskId, SlipChoice.DAY)) },
                onThird = { on(TasksEvent.Answer(s.askId, s.taskId, SlipChoice.LET_GO)) },
                yesFilled = state.timers.isEmpty(),
            )
        }
        if (state.empty) Empty("Nothing to do right now.")
        val startFilled = state.slipping == null && state.timers.isEmpty()
        Group("Soon", state.soon, state, on, startFilled, go)
        Group("Started", state.started, state, on, startFilled, go)
        Group("Next steps", state.next, state, on, startFilled, go)
        if (state.more > 0) {
            Text(
                if (state.showMore) "Show fewer" else "${state.more} more",
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = { on(TasksEvent.ShowMore) }).padding(vertical = Look.space.s),
                style = Look.type.body, color = Look.colors.inkMuted,
            )
        }
        if (state.showMore) Group("More", state.moreRows, state, on, startFilled = false, go = go)
        Text("Add a task", Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = { adding = true }).padding(vertical = Look.space.s), style = Look.type.body, color = Look.colors.accent)
        if (state.settings.isNotEmpty()) {
            Line("Settings", { settingsOpen = !settingsOpen }, open = settingsOpen)
            if (settingsOpen) SettingRows(state.settings, { on(TasksEvent.Change(it)) })
        }
        if (state.reminders.isNotEmpty()) {
            Line("Reminders · ${state.reminders.size}", { reminders = !reminders }, open = reminders)
            if (reminders) state.reminders.forEach { r ->
                ReminderRow(r, state.nowMs, state.zone, { on(TasksEvent.MoveReminder(r.timerId, it)) }, { on(TasksEvent.TakeAway(r.timerId)) }, about = r.label)
            }
        }
    }
    UndoAbove(state, on, go)
    }
    if (adding) AddSheet(on, readLine) { adding = false }
    TaskSheets(state, on)
}

/** One task on its own (OneThing): its card, open, with the same sheets as the list. */
@Composable fun OneTaskScreen(state: TasksState, on: (TasksEvent) -> Unit, go: (Route) -> Unit = {}) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding().verticalScroll(if (state.loading) rememberScrollState() else scroll).padding(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.m),
    ) {
        if (state.loading) return@Column
        val row = state.focus
        if (row == null) Empty("That task is gone.")
        else TaskCard(row, open = true, detail = state.detail, on = on, onTap = null, startFilled = true, go = go)
    }
    UndoAbove(state, on, go)
    }
    TaskSheets(state, on)
}

@Composable private fun BoxScope.UndoAbove(state: TasksState, on: (TasksEvent) -> Unit, go: (Route) -> Unit) {
    state.undo?.let { u ->
        Box(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(TasksEvent.Undo) } }, onAddLine = u.project?.let { id -> { go(Route.ProjectOf(id, line = true)) } }) }
    }
}

@Composable private fun Group(title: String, rows: List<TaskRow>, state: TasksState, on: (TasksEvent) -> Unit, startFilled: Boolean, go: (Route) -> Unit) {
    if (rows.isEmpty()) return
    Text(title, Modifier.padding(top = Look.space.s), style = Look.type.label, color = Look.colors.inkMuted)
    rows.forEach { row ->
        key(row.key) {
            val id = row.taskId
            val open = id != null && state.open == id
            val card: @Composable (Modifier) -> Unit = { actions ->
                TaskCard(row, open = open, detail = state.detail, on = on,
                    onTap = { if (id != null) on(if (open) TasksEvent.CloseRow else TasksEvent.OpenRow(id)) }, startFilled = startFilled, actions = actions, go = go)
            }
            // A written next step is no task yet: there is nothing to tick or move.
            if (id == null) card(Modifier) else PullRow({ on(TasksEvent.Tick(id)) }, { on(TasksEvent.MoveTask(id, MoveTo.TOMORROW)) }, card)
        }
    }
}

@Composable private fun TimerLine(t: TimerView, on: (TasksEvent) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text(t.label, style = Look.type.title, color = Look.colors.ink)
        if (t.muted.isNotEmpty()) Text(t.muted, style = Look.type.body, color = Look.colors.inkMuted)
        Row(Modifier.padding(top = Look.space.s), horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            if (t.paused) PlainButton("Resume", { on(TasksEvent.Resume(t.id)) }) else PlainButton("Pause", { on(TasksEvent.Pause(t.id)) })
            PlainButton("Stop", { on(TasksEvent.Stop(t.id)) })
        }
    }
}

/** "What needs doing?": one typed line, read by QuickLine. Under the field, the chips show what the line will set. Add is the one filled button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun AddSheet(on: (TasksEvent) -> Unit, readLine: (String) -> List<String>, onDone: () -> Unit) {
    var line by remember { mutableStateOf("") }
    Sheet(onDone) {
        Text("What needs doing?", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        OutlinedTextField(line, { line = it }, Modifier.fillMaxWidth())
        FlowRow(Modifier.padding(top = Look.space.s), horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            readLine(line).forEach { words -> Chip(words, {}) }
        }
        MainButton("Add", onTap = {
            if (line.isNotBlank()) on(TasksEvent.Add(line.trim()))
            onDone()
        }, modifier = Modifier.padding(top = Look.space.m))
    }
}

/**
 * Smaller steps: the steps as the AI or the three fixed ones gave them, editable. Add these is the one filled button.
 * A sensitive task shows Use AI for this, which is the yes that lets the AI see it.
 */
@Composable internal fun SmallerSheet(s: SmallerView, on: (TasksEvent) -> Unit) {
    val steps = remember(s) { mutableStateOf(s.steps) }
    Sheet({ on(TasksEvent.CloseSmaller) }) {
        Text("Smaller steps", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        Text(s.title, style = Look.type.body, color = Look.colors.inkMuted)
        steps.value.forEachIndexed { i, step ->
            OutlinedTextField(step, { text -> steps.value = steps.value.toMutableList().also { it[i] = text } }, Modifier.fillMaxWidth().padding(top = Look.space.s),
                label = { Text("Step ${i + 1}") })
        }
        MainButton("Add these", onTap = { on(TasksEvent.AddSteps(s.taskId, steps.value.filter { it.isNotBlank() })); on(TasksEvent.CloseSmaller) },
            modifier = Modifier.padding(top = Look.space.m))
        if (s.sensitive) PlainButton("Use AI for this", { on(TasksEvent.UseAi(s.taskId)) })
    }
}
