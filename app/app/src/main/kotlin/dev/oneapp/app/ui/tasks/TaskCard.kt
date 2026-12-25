package dev.oneapp.app.ui.tasks

import dev.oneapp.app.ui.parts.underRule
import dev.oneapp.app.ui.parts.Tick
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.oneapp.app.ui.parts.CalendarOut
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.PUT_IN_CALENDAR
import dev.oneapp.app.ui.parts.calendarThere
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.routeTo
import dev.oneapp.core.model.Kind
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import dev.oneapp.app.ui.theme.Look

/**
 * One task in a list: a box and its text, the reason and the length. Tap the text to open it in place. A written next step has no box:
 * it shows "Make it a task" under its text. start = the filled Start, only when nothing else on the screen is filled.
 */
@Composable fun TaskCard(
    row: TaskRow, open: Boolean, detail: TaskDetail?, on: (TasksEvent) -> Unit, onTap: (() -> Unit)?, startFilled: Boolean,
    actions: Modifier = Modifier,   // what a screen reader offers on the row, besides opening it
    go: (Route) -> Unit = {},
    done: Boolean = false,   // a finished one on a project's page: the box is ticked, and a tap on it opens it anew
) {
    // Back closes the open row first. A task opened on its own has nothing to close (onTap = null).
    BackHandler(enabled = open && onTap != null) { onTap?.invoke() }
    // Opened, the row is a card like every other one (07-screens, Card; drawings/task-open.png).
    val card = if (open) Modifier.clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l) else Modifier
    val rule = if (open) Modifier else Modifier.underRule()
    Column(Modifier.fillMaxWidth().then(rule).padding(vertical = Look.space.s).then(card), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (!row.step) {
                Tick(done, Modifier.semantics { contentDescription = "Done: ${row.text}" }) { row.taskId?.let { on(TasksEvent.Tick(it)) } }
            }
            Column(
                Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Open", enabled = onTap != null, onClick = { onTap?.invoke() })
                    .semantics(mergeDescendants = true) { stateDescription = if (open) "Open" else "Closed" }.then(actions),
                verticalArrangement = Arrangement.spacedBy(Look.space.xs),
            ) {
                Text(row.text, style = if (open) Look.type.title else Look.type.body, color = Look.colors.ink)
                if (row.reason.isNotEmpty()) Text(row.reason, style = Look.type.caption, color = if (row.red) Look.colors.deadline else Look.colors.inkMuted)
            }
            row.minutes?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
        }
        // Under the words and outside the row, so that the length stays beside the words.
        if (row.step) PlainButton("Make it a task", { on(TasksEvent.MakeTask(row.text, row.projectId)) })
        if (open && row.taskId != null && detail?.taskId == row.taskId) OpenTask(detail, on, startFilled, go)
    }
}

/**
 * The opened task, in place (drawings/task-open.png): its six chips, which change one field each; its sub-steps with their own boxes;
 * Start, Move and Make it smaller; then More: Edit, Check back, Remind me, Let it go and Delete. Delete moves it to the bin.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun OpenTask(d: TaskDetail, on: (TasksEvent) -> Unit, startFilled: Boolean, go: (Route) -> Unit = {}) {
    var moreOpen by rememberSaveable(d.taskId) { mutableStateOf(false) }
    var calendar by rememberSaveable(d.taskId) { mutableStateOf(false) }
    val canPut = d.calendar != null && calendarThere()
    d.calendar?.takeIf { calendar }?.let { CalendarOut(it) { calendar = false } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            d.chips.forEach { c -> Chip(c.label, { on(TasksEvent.OpenSheet(TaskSheet.Field(d.taskId, c.field))) }) }
        }
        Reminded(Kind.TASK, d.taskId)
        listOfNotNull(d.from, d.project).forEach { link ->
            Text(link.text, Modifier.fillMaxWidth().clickable(role = Role.Button) { go(routeTo(link.kind, link.id)) }.heightIn(min = Look.space.touch)
                .wrapContentHeight(Alignment.CenterVertically), style = Look.type.caption, color = Look.colors.inkMuted)
        }
        d.steps.forEach { step ->
            Row(Modifier.fillMaxWidth().underRule().padding(vertical = Look.space.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                Tick(step.done, Modifier.semantics { contentDescription = "Done: ${step.text}" }) { if (!step.done) on(TasksEvent.Tick(step.id)) }
                Text(step.text, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            if (startFilled) MainButton("Start", { on(TasksEvent.Start(d.taskId)) }) else PlainButton("Start", { on(TasksEvent.Start(d.taskId)) })
            PlainButton("Move", { on(TasksEvent.OpenSheet(TaskSheet.Move(d.taskId))) })
            if (d.isStep) Text("That's already a small step.", style = Look.type.caption, color = Look.colors.inkMuted)
            else PlainButton("Make it smaller", { on(TasksEvent.OpenSmaller(d.taskId)) })
            PlainButton(if (moreOpen) "Less" else "More", { moreOpen = !moreOpen })
        }
        if (moreOpen) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                PlainButton("Edit", { on(TasksEvent.OpenSheet(TaskSheet.Field(d.taskId, TaskField.TEXT))) })
                PlainButton("Check back", { on(TasksEvent.OpenSheet(TaskSheet.CheckBack(d.taskId))) })
                PlainButton("Remind me", { on(TasksEvent.OpenSheet(TaskSheet.Remind(d.taskId))) })
                if (canPut) PlainButton(PUT_IN_CALENDAR, { calendar = true })
                PlainButton("Let it go", { on(TasksEvent.LetGo(d.taskId)) })
                PlainButton("Delete", { on(TasksEvent.Delete(d.taskId)) })
            }
        }
    }
}
