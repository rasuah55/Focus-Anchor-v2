package dev.oneapp.app.ui.projects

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
import androidx.compose.material3.HorizontalDivider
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
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.digest.Listing

/**
 * The Projects list (P1.1): the working projects first, then the folded Asleep, Finished and Dropped, then More.
 * The example for a list screen: it gets a state and sends events, and holds no logic. Only what is open or typed is remembered here.
 */
@Composable fun ProjectsScreen(state: ProjectsState, on: (ProjectsEvent) -> Unit) {
    var asleepOpen by rememberSaveable { mutableStateOf(false) }
    var finishedOpen by rememberSaveable { mutableStateOf(false) }
    var droppedOpen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var newOpen by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }

    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (!state.loading) {
                if (state.total == 0) {
                    item { Text("Projects", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
                    item { Empty("No projects yet.", button = "Start one", onButton = { newOpen = true }) }
                } else {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (state.working.count > 0) "Working on" else "Projects", Modifier.weight(1f).semantics { heading() },
                                style = Look.type.label, color = Look.colors.inkMuted)
                            PlainButton("New project", { newOpen = true })
                        }
                    }
                    if (state.total >= FILTER_FROM) item { FilterRow(state.filter, Listing.PROJECTS, FilterPlaces(), { on(ProjectsEvent.SetFilter(it)) }, state.today, state.filterUse) }
                    if (state.nothingMatches) item { Empty("Nothing matches these filters.") }
                    items(state.working.items, key = { "w:${it.id}" }) { ProjectRowItem(it) { on(ProjectsEvent.Open(it.id)) } }
                    group("Asleep", state.asleep, asleepOpen, { asleepOpen = !asleepOpen }, on)
                    group("Finished", state.finished, finishedOpen, { finishedOpen = !finishedOpen }, on)
                    group("Dropped", state.dropped, droppedOpen, { droppedOpen = !droppedOpen }, on)
                }
                item { Line("More", { moreOpen = !moreOpen }, open = moreOpen) }
                if (moreOpen) item { SettingRows(state.settings, { on(ProjectsEvent.Change(it)) }) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(ProjectsEvent.Undo) } }) }
        }
    }

    if (newOpen) Sheet(onDismiss = { newOpen = false }) {
        OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") })
        MainButton("Start project", { on(ProjectsEvent.Start(name)); name = ""; newOpen = false }, Modifier.padding(top = Look.space.l))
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
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {}.heightIn(min = Look.space.row).padding(vertical = Look.space.s),
        verticalArrangement = Arrangement.spacedBy(Look.space.xs),
    ) {
        Text(p.title, style = Look.type.title, color = Look.colors.ink)
        Text(p.line, style = Look.type.body, color = Look.colors.inkMuted)
        Text(p.muted, style = Look.type.caption, color = Look.colors.inkMuted)
        HorizontalDivider(Modifier.padding(top = Look.space.s), color = Look.colors.divider)
    }
}

private const val FILTER_FROM = 15
