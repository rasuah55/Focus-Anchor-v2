package dev.oneapp.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.today.TimerView
import dev.oneapp.app.ui.theme.Look

/**
 * Tasks (07-screens: "Tasks: what needs doing?"). Running timer first, then the question about a task that keeps slipping,
 * then Soon, Started and Next steps. "Add a task" at the bottom opens a sheet. Opened task rows and sheets never show more than one filled button.
 */
@Composable fun TasksScreen(state: TasksState, on: (TasksEvent) -> Unit) {
    var openRow by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.m),
    ) {
        if (state.loading) return@Column
        Text("Tasks", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        state.timer?.let { TimerLine(it, on) }
        state.slipping?.let { s ->
            Question(
                s.title, s.why, yes = "Make it smaller", no = "Pick a day", third = "Let it go",
                onYes = { on(TasksEvent.Answer(s.askId, s.taskId, SlipChoice.SMALLER)) },
                onNo = { on(TasksEvent.Answer(s.askId, s.taskId, SlipChoice.DAY)) },
                onThird = { on(TasksEvent.Answer(s.askId, s.taskId, SlipChoice.LET_GO)) },
            )
        }
        if (state.empty) Empty("Nothing to do right now.")
        Group("Soon", state.soon, openRow, { openRow = if (openRow == it) null else it }, on, startFilled = state.slipping == null)
        Group("Started", state.started, openRow, { openRow = if (openRow == it) null else it }, on, startFilled = state.slipping == null)
        Group("Next steps", state.next, openRow, { openRow = if (openRow == it) null else it }, on, startFilled = state.slipping == null)
        if (state.more > 0) Text("${state.more} more", Modifier.padding(vertical = Look.space.s), style = Look.type.body, color = Look.colors.inkMuted)
        Text("Add a task", Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = { adding = true }).padding(vertical = Look.space.s), style = Look.type.body, color = Look.colors.accent)
    }
    if (adding) AddSheet(on) { adding = false }
    state.moving?.let { id -> MoveSheet(id, on) }
    state.smaller?.let { s -> SmallerSheet(s, on) }
}

@Composable private fun Group(title: String, rows: List<TaskRow>, openRow: String?, onTap: (String) -> Unit, on: (TasksEvent) -> Unit, startFilled: Boolean) {
    if (rows.isEmpty()) return
    Text(title, Modifier.padding(top = Look.space.s), style = Look.type.label, color = Look.colors.inkMuted)
    rows.forEach { row -> TaskCard(row, open = openRow == row.key, onTap = { onTap(row.key) }, on = on, startFilled = startFilled) }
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

/** "What needs doing?": one typed line, read by QuickLine. Add is the one filled button here. */
@Composable private fun AddSheet(on: (TasksEvent) -> Unit, onDone: () -> Unit) {
    var line by remember { mutableStateOf("") }
    Sheet(onDone) {
        Text("What needs doing?", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        OutlinedTextField(line, { line = it }, Modifier.fillMaxWidth(), placeholder = { Text("buy milk tomorrow 3pm 15m") })
        MainButton("Add", onTap = {
            if (line.isNotBlank()) on(TasksEvent.Add(line.trim()))
            onDone()
        }, modifier = Modifier.padding(top = Look.space.m))
    }
}

/** Move: three days, each a button that moves the task and closes the sheet. Swiping it away changes nothing. */
@Composable private fun MoveSheet(taskId: String, on: (TasksEvent) -> Unit) {
    Sheet({ on(TasksEvent.CloseMove) }) {
        Text("Move", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        PlainButton("Tomorrow", { on(TasksEvent.MoveTask(taskId, MoveTo.TOMORROW)); on(TasksEvent.CloseMove) })
        PlainButton("This weekend", { on(TasksEvent.MoveTask(taskId, MoveTo.THIS_WEEKEND)); on(TasksEvent.CloseMove) })
        PlainButton("Next week", { on(TasksEvent.MoveTask(taskId, MoveTo.NEXT_WEEK)); on(TasksEvent.CloseMove) })
    }
}

/**
 * Smaller steps: the steps as the AI or the three fixed ones gave them, editable. Add these is the one filled button.
 * A sensitive task shows Use AI for this, which is the yes that lets the AI see it.
 */
@Composable private fun SmallerSheet(s: SmallerView, on: (TasksEvent) -> Unit) {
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
