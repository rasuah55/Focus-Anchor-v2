package dev.oneapp.app.ui.growth

import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.parts.CheckBackAsk
import dev.oneapp.core.model.Kind
import dev.oneapp.app.ui.parts.underRule
import dev.oneapp.app.ui.parts.Tick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.contentDescription
import dev.oneapp.app.ui.tasks.DayPickerDialog
import dev.oneapp.core.model.Kind
import java.time.format.DateTimeFormatter
import java.util.Locale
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
    var milestoneId by rememberSaveable { mutableStateOf<String?>(null) }   // the milestone whose words were tapped
    var heldId by rememberSaveable { mutableStateOf<String?>(null) }        // the row under the goal that was held
    var allFinds by rememberSaveable { mutableStateOf(false) }
    val rows = state.projects + state.topics + state.habits + state.opportunities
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
            items(state.milestones, key = { "m:${it.id}" }) { m -> MilestoneRow(m, { on(GoalEvent.Tick(m.id, !m.done)) }) { milestoneId = m.id } }
            item(key = "add-milestone") { PlainButton("Add a milestone", { milestoneOpen = true }) }
            items(state.searches, key = { "search:${it.id}" }) { t -> Line("Looking for it: ${t.title}", { on(GoalEvent.Open(t.kind, t.id)) }) }
            items(if (allFinds) state.finds else state.finds.take(SHOWN_FINDS), key = { "find:${it.id}" }) { f -> Line(f.title, { on(GoalEvent.Open(f.kind, f.id)) }, under = f.under) }
            if (!allFinds && state.finds.size > SHOWN_FINDS) item(key = "more-finds") { PlainButton("${state.finds.size - SHOWN_FINDS} more", { allFinds = true }) }
            listOf("Projects" to state.projects, "Topics" to state.topics, "Habits" to state.habits, "Opportunities" to state.opportunities)
                .forEach { (title, group) -> underGroup(title, group, moreOpen, on) { heldId = it } }
            item(key = "put") { PlainButton("Put something under it", { putOpen = true }) }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(GoalEvent.Undo) } }) }
        }
    }

    if (checking) CheckBackAsk(Kind.GOAL, state.id, state.title) { checking = false }
    state.calendar?.takeIf { calendar }?.let { CalendarOut(it) { calendar = false } }

    if (putOpen) Sheet(onDismiss = { putOpen = false }) {
        var find by rememberSaveable { mutableStateOf("") }
        if (state.choices.isEmpty()) Empty("Nothing to put under it yet.")
        if (state.choices.size >= FIELD_FROM) OutlinedTextField(find, { find = it }, label = { Text("Search") }, modifier = Modifier.fillMaxWidth())
        state.choices.filter { it.title.contains(find.trim(), ignoreCase = true) }.forEach { c ->
            val kind = if (c.kind == Kind.FINDING) "Opportunity" else c.kind.name.lowercase().replaceFirstChar { it.uppercase() }
            Line(c.title, { on(GoalEvent.PutUnder(c.kind, c.id)); putOpen = false }, end = kind, leads = false)
        }
    }
    state.milestones.firstOrNull { it.id == milestoneId }?.let { m ->
        Sheet(onDismiss = { milestoneId = null }) {
            var changing by rememberSaveable(m.id) { mutableStateOf(false) }
            var title by rememberSaveable(m.id) { mutableStateOf(m.title) }
            if (changing) {
                OutlinedTextField(title, { title = it }, label = { Text("Milestone") }, modifier = Modifier.fillMaxWidth())
                MainButton("Save", { on(GoalEvent.RenameMilestone(m.id, title.trim())); milestoneId = null }, Modifier.padding(top = Look.space.m))
            } else {
                Text(m.title, Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
                Line("Change", { changing = true }, leads = false)
                Line("Delete", { on(GoalEvent.DeleteMilestone(m.id)); milestoneId = null }, leads = false)
            }
        }
    }
    rows.firstOrNull { it.id == heldId }?.let { row ->
        Sheet(onDismiss = { heldId = null }) {
            Text(row.title, Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
            Line(TAKE_OUT, { on(GoalEvent.TakeOut(row.kind, row.id)); heldId = null }, leads = false)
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
        var target by rememberSaveable { mutableStateOf(state.targetOn) }
        OutlinedTextField(title, { title = it }, label = { Text("Goal") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(why, { why = it }, label = { Text("Why") }, modifier = Modifier.fillMaxWidth())
        var picking by rememberSaveable { mutableStateOf(false) }
        val day = runCatching { LocalDate.parse(target) }.getOrNull()
        Line("Target day", { picking = true }, end = day?.format(TARGET_DAY) ?: "No day")
        MainButton("Save", { on(GoalEvent.Change(title.trim(), why.trim(), target)); changeOpen = false }, Modifier.padding(top = Look.space.m))
        if (picking) DayPickerDialog(onPick = { target = it.toString() }, onDismiss = { picking = false }, start = day, onNone = { target = "" })
    }
}

/** The box ticks; the words open Change and Delete. */
@Composable private fun MilestoneRow(m: MilestoneItem, onTick: () -> Unit, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().underRule().heightIn(min = Look.space.row), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(Look.space.touch).toggleable(value = m.done, role = Role.Checkbox, onValueChange = { onTick() })
                .semantics { contentDescription = "Done: ${m.title}" },
            contentAlignment = Alignment.CenterStart,
        ) { Tick(m.done) }
        Text(
            m.title, Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen).heightIn(min = Look.space.touch).wrapContentHeight().padding(vertical = Look.space.s),
            style = Look.type.body, color = Look.colors.ink,
        )
    }
}

/** A group under the goal. A held row, or every row while More is open, can be taken out. */
private fun androidx.compose.foundation.lazy.LazyListScope.underGroup(title: String, rows: List<UnderItem>, more: Boolean, on: (GoalEvent) -> Unit, onHold: (String) -> Unit) {
    if (rows.isEmpty()) return
    item(key = "under:$title") { Text(title, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
    items(rows, key = { "under:$title:${it.id}" }) { row ->
        Column {
            Line(row.title, { on(GoalEvent.Open(row.kind, row.id)) }, under = row.under, onHold = { onHold(row.id) }, holdLabel = TAKE_OUT)
            if (more) PlainButton(TAKE_OUT, { on(GoalEvent.TakeOut(row.kind, row.id)) })
        }
    }
}

private const val TAKE_OUT = "Take it out"
private const val SHOWN_FINDS = 3
private const val FIELD_FROM = 15
private val TARGET_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
