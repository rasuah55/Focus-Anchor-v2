package dev.oneapp.app.ui.projects

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.growth.HabitForm
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Listing
import kotlinx.coroutines.delay

/**
 * The Projects list (P1.1): the working projects first, then the folded Asleep, Finished and Dropped, then More.
 * The example for a list screen: it gets a state and sends events, and holds no logic. Only what is open or typed is remembered here.
 */
@Composable fun ProjectsScreen(state: ProjectsState, goals: @Composable () -> Unit = {}, on: (ProjectsEvent) -> Unit) {
    var asleepOpen by rememberSaveable { mutableStateOf(false) }
    var finishedOpen by rememberSaveable { mutableStateOf(false) }
    var droppedOpen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var newOpen by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var goalOpen by rememberSaveable { mutableStateOf(false) }
    var habitOpen by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()

    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), if (state.loading) rememberLazyListState() else list, contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (state.loading) {
                item { Waiting() }
            } else {
                if (state.total == 0) {
                    item { Text("Projects", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
                    item { NoProjects(onStart = { newOpen = true }, onBring = { on(ProjectsEvent.Import) }) }
                } else {
                    // A filter that is set keeps its row, or it could never be cleared once there are fewer projects.
                    if (state.total >= FILTER_FROM || state.filter.any) item {
                        FilterRow(state.filter, Listing.PROJECTS, state.places, { on(ProjectsEvent.SetFilter(it)) }, state.today, state.filterUse)
                    }
                    if (state.nothingMatches) item { Empty("Nothing matches these filters.") }
                    if (state.working.count > 0) item {
                        Text("Working on", Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
                    }
                    items(state.working.items, key = { "w:${it.id}" }) { ProjectRowItem(it) { on(ProjectsEvent.Open(it.id)) } }
                    if (state.working.items.size < state.working.count) item(key = "more:working") { PlainButton("Show more", { on(ProjectsEvent.ShowMore) }) }
                    item(key = "new") { PlainButton("New project", { newOpen = true }) }
                    group("Asleep", state.asleep, asleepOpen, { asleepOpen = !asleepOpen }, on)
                    group("Finished", state.finished, finishedOpen, { finishedOpen = !finishedOpen }, on)
                    group("Dropped", state.dropped, droppedOpen, { droppedOpen = !droppedOpen }, on)
                }
                item(key = "goals") { goals() }
                item { Line("More", { moreOpen = !moreOpen }, open = moreOpen) }
                if (moreOpen) item(key = "add") {
                    Column {
                        Line("New goal", { goalOpen = true })
                        Line("New habit", { habitOpen = true })
                    }
                }
                if (moreOpen) item { SettingRows(state.settings, { on(ProjectsEvent.Change(it)) }) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(ProjectsEvent.Undo) } }) }
        }
    }

    if (goalOpen) FieldSheet("New goal", "Goal", "Add goal", onDismiss = { goalOpen = false }) { on(ProjectsEvent.NewGoal(it.trim())) }
    if (habitOpen) HabitForm(null, onDismiss = { habitOpen = false }) { title, times, windowDays, remindAt ->
        on(ProjectsEvent.NewHabit(title, times, windowDays, remindAt))
        habitOpen = false
    }

    if (newOpen) Sheet(onDismiss = { newOpen = false }) {
        OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") })
        MainButton("Start project", { on(ProjectsEvent.Start(name)); name = ""; newOpen = false }, Modifier.padding(top = Look.space.l))
    }
}

/** The empty list has two ways in, side by side; the shared Empty has room for one. They wrap when the text is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun NoProjects(onStart: () -> Unit, onBring: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = Look.space.section), verticalArrangement = Arrangement.spacedBy(Look.space.l)) {
        Text("No projects yet.", style = Look.type.reading, color = Look.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l), itemVerticalAlignment = Alignment.CenterVertically) {
            MainButton("Start one", onStart)
            PlainButton("Bring in my list", onBring)
        }
    }
}

/** Grey lines where the projects will be, only when reading them takes more than a moment. */
@Composable internal fun Waiting() {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(WAIT_MS); late = true }
    if (late) Column(Modifier.fillMaxWidth().testTag("waiting"), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        repeat(3) { Box(Modifier.fillMaxWidth().height(Look.space.row).background(Look.colors.surfaceAlt)) }
    }
}

/** A folded section: its line says the name and how many it holds. Its rows show when open, and Show more when more are waiting. */
private fun androidx.compose.foundation.lazy.LazyListScope.group(
    title: String, group: ProjectGroup, open: Boolean, toggle: () -> Unit, on: (ProjectsEvent) -> Unit,
) {
    if (group.count == 0) return
    item(key = "g:$title") { Line("$title · ${group.count}", toggle, open = open) }
    if (open) {
        items(group.items, key = { "$title:${it.id}" }) { ProjectRowItem(it) { on(ProjectsEvent.Open(it.id)) } }
        if (group.items.size < group.count) item(key = "more:$title") { PlainButton("Show more", { on(ProjectsEvent.ShowMore) }) }
    }
}

/** One project: its name, its line and its age. A tap opens the project. The whole row reads as one button. */
@Composable private fun ProjectRowItem(p: ProjectItem, onTap: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth().heightIn(min = Look.space.row).padding(vertical = Look.space.s), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                Text(p.title, style = Look.type.title, color = Look.colors.ink)
                Text(p.line, style = Look.type.body, color = Look.colors.inkMuted)
                Text(p.muted, style = Look.type.caption, color = Look.colors.inkMuted)
            }
            Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
        }
        HorizontalDivider(color = Look.colors.divider)
    }
}

private const val FILTER_FROM = 15
private const val WAIT_MS = 200L
