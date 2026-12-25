package dev.oneapp.app.ui.projects

import dev.oneapp.app.ui.parts.SensitiveTag
import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.tasks.TasksEvent
import dev.oneapp.app.ui.tasks.TaskRow
import dev.oneapp.app.ui.tasks.TaskCard
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.Chip
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.phone.downloadName
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.parts.ShareOut
import dev.oneapp.app.ui.parts.plain
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.ProjectState

/**
 * One project's page (P2.1, P2.3, P3.1): its top, then the folded sections with their counts, then the button that adds a line here.
 * It holds only what is open; every change goes to the model as an event.
 */
@Composable fun ProjectScreen(
    state: ProjectPage, go: (Route) -> Unit = {},
    /** Suggestions, then offers: they stand between the top lines and the sections. */
    offered: @Composable () -> Unit = {},
    /** Their lines with Undo, above the box; addLine opens the sheet for where it stands. */
    said: @Composable (addLine: () -> Unit) -> Unit = {},
    /** The running timer, growth's lines, and what the sheets under More need. */
    more: MoreState = MoreState(loading = false),
    onMore: (MoreEvent) -> Unit = {},
    /** What the folded Time section holds. */
    time: @Composable () -> Unit = {},
    /** The words a typed task will set. */
    readLine: (String) -> List<String> = { emptyList() },
    /** Opened by **Add a line** on a stopped timer: the sheet for it is up. */
    addLine: Boolean = false,
    on: (ProjectEvent) -> Unit,
) {
    var sheet by rememberSaveable { mutableStateOf(if (addLine) OpenSheet.ADD_LINE else OpenSheet.NONE) }
    var target by rememberSaveable { mutableStateOf("") }
    val open = { which: OpenSheet -> sheet = which }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { onMore(MoreEvent.Download(it)) } }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        // Both have been read, so the Next card does not show first and turn into the timer after.
        if (!state.loading && !more.loading) LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m),
        ) {
            if (state.missing) {
                item { Empty("That project is gone.") }
                return@LazyColumn
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.title, Modifier.weight(1f).semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
                    PlainButton("More", { sheet = OpenSheet.MORE })
                }
            }
            state.marked?.let { m -> item(key = "sensitive") { SensitiveTag(m.from) } }
            item { Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) { Top(state, go, running(more, onMore), on, open); Reminded(Kind.PROJECT, state.id) } }
            item(key = "offered") { Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) { offered() } }
            item(key = "sections") { Sections(state, go, on, time) { which, id -> target = id; sheet = which } }
            item(key = "growth") { Growth(more, go, onMore) }
            item(key = "line") { PlainButton("Add a line", { sheet = OpenSheet.ADD_LINE }) }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(ProjectEvent.Undo) } }) }
            said { sheet = OpenSheet.ADD_LINE }
        }
    }
    Sheets(state, sheet, target, on, open, readLine)
    MoreSheets(state, more, sheet, on, onMore, open) { save.launch(downloadName(state.title, more.today)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Top(state: ProjectPage, go: (Route) -> Unit, running: (@Composable () -> Unit)?, on: (ProjectEvent) -> Unit, open: (OpenSheet) -> Unit) {
    ProjectTop(state, go, on, running) { open(OpenSheet.CHANGE_NEXT) }
    if (state.lines.isEmpty() && state.ended == null) Text("Nothing here yet. Add a line about where it stands.", style = Look.type.reading, color = Look.colors.ink)
    state.split?.let { offer ->
        Framed {
            Text(offer.question, style = Look.type.title, color = Look.colors.ink)
            Text(offer.why, style = Look.type.caption, color = Look.colors.inkMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
                PlainButton("Look at it", { open(OpenSheet.SPLIT) })
                PlainButton("Keep it here", { on(ProjectEvent.KeepBranch(offer.askId)) })
            }
        }
    }
    state.splits.forEach { s -> Line(if (s.off) "Split off: ${s.title}" else "Split from ${s.title}", { go(Route.ProjectOf(s.id)) }) }
    if (state.earlier.isNotEmpty()) {
        var before by rememberSaveable { mutableStateOf(false) }
        Section("Before", state.earlier.size, before, { before = !before }) {
            Column { state.earlier.forEach { Text(it, style = Look.type.body, color = Look.colors.inkMuted) } }
        }
    }
}

@Composable private fun Sections(state: ProjectPage, go: (Route) -> Unit, on: (ProjectEvent) -> Unit, time: @Composable () -> Unit, open: (OpenSheet, String) -> Unit) {
    var shown by rememberSaveable { mutableStateOf("") }
    var openDecision by rememberSaveable { mutableStateOf("") }
    var old by rememberSaveable { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf(false) }
    val counts = state.counts
    @Composable fun part(part: Part, title: String, count: Int?, loaded: Int, content: @Composable () -> Unit) {
        val isOpen = part.name in shown
        Section(title, count, isOpen, { shown = if (isOpen) shown.replace(part.name, "") else shown + part.name }) {
            Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
                content()
                if (count != null && loaded < count) PlainButton("Show more", { on(ProjectEvent.ShowMore(part)) })
            }
        }
    }
    @Composable fun decision(d: DecisionItem) = DecisionCard(
        d, open = openDecision == d.id, onTap = { openDecision = if (openDecision == d.id) "" else d.id }, on = on,
        onChange = { open(OpenSheet.CHANGE_DECISION, d.id) }, onReplace = { open(OpenSheet.REPLACE_DECISION, d.id) }, sensitive = state.sensitive,
        onNote = { go(Route.NoteOf(it)) },
    )
    @Composable fun task(t: TaskItem, isDone: Boolean) = TaskCard(
        TaskRow(t.id, t.id, state.id, t.text, t.muted, t.minutes, step = false, red = false), open = false, detail = null,
        on = { e -> if (e is TasksEvent.Tick) on(if (isDone) ProjectEvent.Untick(e.taskId) else ProjectEvent.TickOff(e.taskId)) },
        onTap = { go(Route.OneThing(Kind.TASK, t.id)) }, startFilled = false, done = isDone,
    )
    var held by rememberSaveable { mutableStateOf("") }
    if (held.isNotEmpty()) Sheet({ held = "" }) {
        Line(NOT_FOR, { on(ProjectEvent.NotFor(held)); held = "" }, leads = false)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        part(Part.DECISIONS, "Decisions", counts?.let { it.decisions + it.oldDecisions }, state.decisions.size) {
            val (standing, past) = state.decisions.partition { it.standing }
            standing.forEach { decision(it) }
            if (standing.isEmpty()) Said("No decisions written yet.")
            PlainButton("Add a decision", { open(OpenSheet.ADD_DECISION, "") })
            if (past.isNotEmpty()) {
                Line("Replaced and withdrawn · ${counts?.oldDecisions ?: past.size}", { old = !old }, open = old)
                if (old) past.forEach { decision(it) }
            }
        }
        part(Part.TASKS, "Tasks", counts?.let { it.openTasks + it.doneTasks }, state.tasks.size + state.doneTasks.size) {
            state.tasks.forEach { task(it, false) }
            if (state.tasks.isEmpty()) Said("No tasks here.")
            PlainButton("Add a task", { open(OpenSheet.ADD_TASK, "") })
            if (state.doneTasks.isNotEmpty()) {
                Line("Done · ${counts?.doneTasks ?: state.doneTasks.size}", { done = !done }, open = done)
                if (done) state.doneTasks.forEach { task(it, true) }
            }
        }
        part(Part.NOTES, "Notes", counts?.notes, state.notes.size) {
            state.notes.forEach { n -> Row2(n.text, n.muted) { go(Route.NoteOf(n.id)) } }
            if (state.notes.isEmpty()) Said("No notes here yet.")
        }
        part(Part.FINDINGS, "Findings", counts?.findings, state.findings.size) {
            state.findings.forEach { f ->
                Line(f.title, { go(Route.OneThing(Kind.FINDING, f.id)) }, end = f.muted.ifEmpty { null }, under = f.why.ifEmpty { null },
                    onHold = { held = f.id }, holdLabel = NOT_FOR)
            }
            if (state.findings.isEmpty()) Said("Nothing linked yet.")
        }
        part(Part.TIME, "Time", null, 0) { time() }
    }
}

@Composable private fun Said(text: String) = Text(text, style = Look.type.body, color = Look.colors.inkMuted)

private const val NOT_FOR = "Not for this project"

@Composable private fun Row2(text: String, muted: String, onTap: () -> Unit) = Line(text, onTap, end = muted.ifEmpty { null })

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Sheets(state: ProjectPage, sheet: OpenSheet, target: String, on: (ProjectEvent) -> Unit, open: (OpenSheet) -> Unit, readLine: (String) -> List<String>) {
    val close = { open(OpenSheet.NONE) }
    val project = state.project
    when (sheet) {
        OpenSheet.NONE -> Unit
        OpenSheet.ADD_LINE -> FieldSheet("Add a line", "Where it stands", "Save", onDismiss = close) { on(ProjectEvent.AddLine(it)) }
        OpenSheet.ADD_TASK -> FieldSheet("Add a task", "Task", "Add it", onDismiss = close, below = { line ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) { readLine(line).forEach { words -> Chip(words, {}) } }
        }) { on(ProjectEvent.AddTask(it)) }
        OpenSheet.CHANGE_NEXT -> FieldSheet("Next step", "Next step", "Set next step", state.next?.text.orEmpty(), onDismiss = close) { on(ProjectEvent.SetNext(it)) }
        OpenSheet.ADD_DECISION, OpenSheet.CHANGE_DECISION, OpenSheet.REPLACE_DECISION -> DecisionSheets(state, sheet, target, on, close)
        OpenSheet.PURPOSE -> PurposeSheet(project?.purpose, close) { text, reason -> on(ProjectEvent.SetPurpose(text, reason)) }
        OpenSheet.RENAME -> FieldSheet("Rename", "Name", "Rename it", state.title, onDismiss = close) { on(ProjectEvent.Rename(it)) }
        OpenSheet.FINISH -> EndSheet("Finish ${state.title}", ProjectState.FINISHED, close) { on(ProjectEvent.End(ProjectState.FINISHED, it)) }
        OpenSheet.DROP -> EndSheet("Drop ${state.title}", ProjectState.DROPPED, close) { on(ProjectEvent.End(ProjectState.DROPPED, it)) }
        OpenSheet.SPLIT -> state.split?.let { SplitSheet(it, close, on) }
        OpenSheet.SHARE -> ShareOut(plain(state), state.sensitive, close)
        else -> Unit    // More and what it opens: MoreSheets
    }
}

/** The three sheets of a decision, on the project's page and where one decision is opened alone. */
@Composable fun DecisionSheets(state: ProjectPage, sheet: OpenSheet, target: String, on: (ProjectEvent) -> Unit, close: () -> Unit) {
    when (sheet) {
        OpenSheet.ADD_DECISION -> DecisionSheet("Add a decision", "Save decision", onDismiss = close) { on(ProjectEvent.AddDecision(it)) }
        OpenSheet.CHANGE_DECISION -> state.decisions.firstOrNull { it.id == target }?.let { d ->
            ChangeDecisionSheet(d, close) { choice, rejected, reason -> on(ProjectEvent.ChangeDecision(target, choice, rejected, reason)) }
        } ?: Unit
        OpenSheet.REPLACE_DECISION -> DecisionSheet("Replace it", "Replace it", onDismiss = close) { on(ProjectEvent.ReplaceDecision(target, it)) }
        else -> Unit
    }
}
