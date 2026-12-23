package dev.oneapp.app.ui.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/**
 * One task in the short list: a box and its text, the reason and the length. Tap the text to open it in place: Start, Move and Make it smaller.
 * A written next step has no box; it offers Make it a task instead. start = the filled one, only when nothing else on the screen is filled.
 */
@Composable fun TaskCard(row: TaskRow, open: Boolean, onTap: () -> Unit, on: (TasksEvent) -> Unit, startFilled: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (row.step) {
                PlainButton("Make it a task", { on(TasksEvent.MakeTask(row.text, row.projectId)) })
            } else {
                Checkbox(checked = false, onCheckedChange = { row.taskId?.let { on(TasksEvent.Tick(it)) } })
            }
            Column(
                Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Open", onClick = onTap)
                    .semantics(mergeDescendants = true) { stateDescription = if (open) "Open" else "Closed" },
                verticalArrangement = Arrangement.spacedBy(Look.space.xs),
            ) {
                Text(row.text, style = Look.type.body, color = Look.colors.ink)
                Text(row.reason, style = Look.type.caption, color = if (row.red) Look.colors.deadline else Look.colors.inkMuted)
            }
            row.minutes?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
        }
        if (open && row.taskId != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
                val id = row.taskId
                if (startFilled) MainButton("Start", { on(TasksEvent.Start(id)) }) else PlainButton("Start", { on(TasksEvent.Start(id)) })
                PlainButton("Move", { on(TasksEvent.OpenMove(id)) })
                PlainButton("Make it smaller", { on(TasksEvent.OpenSmaller(id)) })
            }
        }
    }
}
