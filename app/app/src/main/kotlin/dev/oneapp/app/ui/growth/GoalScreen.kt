package dev.oneapp.app.ui.growth

import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.parts.CheckBackAsk
import dev.oneapp.core.model.Kind
import dev.oneapp.app.ui.parts.underRule
import dev.oneapp.app.ui.parts.Tick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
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
import dev.oneapp.app.ui.parts.CalendarOut
import dev.oneapp.app.ui.parts.PUT_IN_CALENDAR
import dev.oneapp.app.ui.parts.calendarThere
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.GoalState
import java.time.LocalDate

/** A goal: its milestones, what is under it, and More. Holds no logic: it sends events. */
@Composable fun GoalScreen(state: GoalScreenState, on: (GoalEvent) -> Unit) {
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var changeOpen by rememberSaveable { mutableStateOf(false) }
    var milestoneOpen by rememberSaveable { mutableStateOf(false) }
    var putOpen by rememberSaveable { mutableStateOf(false) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var checking by rememberSaveable { mutableStateOf(false) }
    val canPut = state.calendar != null && calendarThere()

    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item(key = "title") {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                        Text(state.title, Modifier.weight(1f).semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
                        PlainButton("More", { moreOpen = !moreOpen }, Modifier.semantics { stateDescription = if (moreOpen) "Open" else "Closed" })
                    }
                    Reminded(Kind.GOAL, state.id)
                }
            }
            if (moreOpen) {
                item(key = "look") { Line("Look for opportunities", { on(GoalEvent.LookForOpportunities) }) }
                item(key = "change") { Line("Change", { changeOpen = true }) }
                item(key = "check-back") { Line("Check back", { checking = true }) }
                if (canPut) item(key = "calendar") { Line(PUT_IN_CALENDAR, { calendar = true }, leads = false) }
                if (state.state == GoalState.ACTIVE) {
                    item(key = "reached") { Line("Mark as reached", { on(GoalEvent.MarkReached) }, leads = false) }
                    item(key = "let-go") { Line("Let it go", { on(GoalEvent.LetGo) }, leads = false) }
                }
                item(key = "delete") { Line("Delete", { on(GoalEvent.Delete) }, leads = false) }
            }
            state.why?.let { why -> item { Text(why, style = Look.type.body, color = Look.colors.ink) } }
            listOfNotNull(state.targetLine, state.progress).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { facts -> item { Age(facts) } }
            if (state.askReached) item {
                Question(
                    text = "You got there. Keep it on the list, or put it away?", why = "", yes = "Keep it", no = "Put it away",
                    onYes = { on(GoalEvent.KeepIt) }, onNo = { on(GoalEvent.MarkReached) },
                )
            }
            if (state.milestones.isEmpty()) item { Empty("Add a first milestone.") }
            items(state.milestones, key = { "m:${it.id}" }) { m -> MilestoneRow(m) { on(GoalEvent.Tick(m.id, !m.done)) } }
            item(key = "add-milestone") { PlainButton("Add a milestone", { milestoneOpen = true }) }
            underGroup("Projects", state.projects, on)
            underGroup("Topics", state.topics, on)
            underGroup("Habits", state.habits, on)
            underGroup("Opportunities", state.opportunities, on)
            item(key = "put") { PlainButton("Put something under it", { putOpen = true }) }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(GoalEvent.Undo) } }) }
        }
    }

    if (checking) CheckBackAsk(Kind.GOAL, state.id, state.title) { checking = false }
    state.calendar?.takeIf { calendar }?.let { CalendarOut(it) { calendar = false } }

    if (putOpen) Sheet(onDismiss = { putOpen = false }) {
        if (state.choices.isEmpty()) Empty("Nothing to put under it yet.")
        state.choices.forEach { c -> Line(c.title, { on(GoalEvent.PutUnder(c.kind, c.id)); putOpen = false }, end = c.kind.name.lowercase().replaceFirstChar { it.uppercase() }, leads = false) }
    }
    if (milestoneOpen) Sheet(onDismiss = { milestoneOpen = false }) {
        var title by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(title, { title = it }, label = { Text("Milestone") }, modifier = Modifier.fillMaxWidth())
        MainButton("Add milestone", { on(GoalEvent.AddMilestone(title.trim())); milestoneOpen = false }, Modifier.padding(top = Look.space.m))
    }
    if (changeOpen) Sheet(onDismiss = { changeOpen = false }) {
        var title by rememberSaveable { mutableStateOf(state.title) }
        var why by rememberSaveable { mutableStateOf(state.why.orEmpty()) }
        var target by rememberSaveable { mutableStateOf(state.targetOn) }
        OutlinedTextField(title, { title = it }, label = { Text("Goal") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(why, { why = it }, label = { Text("Why") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(target, { target = it }, label = { Text("Target day, yyyy-mm-dd, or empty") }, modifier = Modifier.fillMaxWidth())
        val day = target.trim()
        val bad = day.isNotEmpty() && runCatching { LocalDate.parse(day) }.isFailure
        if (bad) Age("That's not a day.")
        MainButton("Save", { if (!bad) { on(GoalEvent.Change(title.trim(), why.trim(), day)); changeOpen = false } }, Modifier.padding(top = Look.space.m))
    }
}

@Composable private fun MilestoneRow(m: MilestoneItem, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().underRule().toggleable(value = m.done, role = Role.Checkbox, onValueChange = { onTap() }).heightIn(min = Look.space.row).padding(vertical = Look.space.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m),
    ) {
        Tick(m.done)
        Text(m.title, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.underGroup(title: String, rows: List<UnderItem>, on: (GoalEvent) -> Unit) {
    if (rows.isEmpty()) return
    item(key = "under:$title") { Text(title, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
    items(rows, key = { "under:$title:${it.id}" }) { Line(it.title, { on(GoalEvent.Open(it.kind, it.id)) }) }
}
