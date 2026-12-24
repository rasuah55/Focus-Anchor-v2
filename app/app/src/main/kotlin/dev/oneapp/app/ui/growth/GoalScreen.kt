package dev.oneapp.app.ui.growth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.GoalState

/** A goal: its milestones, what is under it, and More. Holds no logic: it sends events. */
@Composable fun GoalScreen(state: GoalScreenState, on: (GoalEvent) -> Unit) {
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var changeOpen by rememberSaveable { mutableStateOf(false) }
    var milestoneOpen by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text(state.title, Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            state.why?.let { why -> item { Text(why, style = Look.type.reading, color = Look.colors.inkMuted) } }
            state.targetLine?.let { target -> item { Age(target) } }
            state.progress?.let { progress -> item { Text(progress, style = Look.type.label, color = Look.colors.ink) } }
            if (state.askReached) item {
                Question(
                    text = "You got there. Keep it on the list, or put it away?", why = "", yes = "Keep it", no = "Put it away",
                    onYes = { on(GoalEvent.KeepIt) }, onNo = { on(GoalEvent.MarkReached) },
                )
            }
            if (state.milestones.isEmpty()) item { Empty("Add a first milestone.") }
            items(state.milestones, key = { "m:${it.id}" }) { m -> MilestoneRow(m) { on(GoalEvent.Tick(m.id, !m.done)) } }
            item(key = "add-milestone") { PlainButton("Add a milestone", { milestoneOpen = true }) }
            underGroup("Projects", state.projects)
            underGroup("Topics", state.topics)
            underGroup("Habits", state.habits)
            underGroup("Opportunities", state.opportunities)
            item(key = "more") { Line("More", { moreOpen = !moreOpen }, open = moreOpen) }
            if (moreOpen) {
                item(key = "look") { Line("Look for opportunities", { on(GoalEvent.LookForOpportunities) }) }
                item(key = "change") { Line("Change", { changeOpen = true }) }
                if (state.state == GoalState.ACTIVE) {
                    item(key = "reached") { Line("Mark as reached", { on(GoalEvent.MarkReached) }) }
                    item(key = "let-go") { Line("Let it go", { on(GoalEvent.LetGo) }) }
                }
                item(key = "delete") { Line("Delete", { on(GoalEvent.Delete) }) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(GoalEvent.Undo) } }) }
        }
    }

    if (milestoneOpen) Sheet(onDismiss = { milestoneOpen = false }) {
        var title by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(title, { title = it }, label = { Text("Milestone") }, modifier = Modifier.fillMaxWidth())
        MainButton("Add milestone", { on(GoalEvent.AddMilestone(title.trim())); milestoneOpen = false }, Modifier.padding(top = Look.space.m))
    }
    if (changeOpen) Sheet(onDismiss = { changeOpen = false }) {
        var title by rememberSaveable { mutableStateOf(state.title) }
        var why by rememberSaveable { mutableStateOf(state.why.orEmpty()) }
        var target by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(title, { title = it }, label = { Text("Goal") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(why, { why = it }, label = { Text("Why") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(target, { target = it }, label = { Text("Target day, yyyy-mm-dd, or empty") }, modifier = Modifier.fillMaxWidth())
        MainButton("Save", { on(GoalEvent.Change(title.trim(), why.trim(), target.trim())); changeOpen = false }, Modifier.padding(top = Look.space.m))
    }
}

@Composable private fun MilestoneRow(m: MilestoneItem, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Checkbox, onClick = onTap).heightIn(min = Look.space.row).padding(vertical = Look.space.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.s),
    ) {
        Checkbox(checked = m.done, onCheckedChange = null)
        Text(m.title, style = Look.type.body, color = if (m.done) Look.colors.inkMuted else Look.colors.ink)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.underGroup(title: String, rows: List<UnderItem>) {
    if (rows.isEmpty()) return
    item(key = "under:$title") { Text(title, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
    items(rows, key = { "under:$title:${it.id}" }) { Line(it.title, {}) }
}
