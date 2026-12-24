package dev.oneapp.app.ui.growth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/**
 * The goals, habits and study folded on Projects, under the list. Each part draws nothing until there is something to show.
 * go opens a route; the models come from the graph.
 */
@Composable fun GrowthSection(graph: AppGraph, go: (Route) -> Unit) {
    val goals = viewModel<GoalsModel>(key = "growth:goals") { GoalsModel(graph) }
    val goalState by goals.state.collectAsStateWithLifecycle()
    val habits = viewModel<HabitsModel>(key = "growth:habits") { HabitsModel(graph) }
    val habitState by habits.state.collectAsStateWithLifecycle()
    val subjects = viewModel<SubjectsModel>(key = "growth:study") { SubjectsModel(graph) }
    val subjectState by subjects.state.collectAsStateWithLifecycle()
    GrowthParts(goalState, habitState, subjectState, go, goals::on, habits::on)
}

/** The three parts as they are now. */
@Composable internal fun GrowthParts(
    goals: GoalsState, habits: HabitsState, subjects: SubjectsState, go: (Route) -> Unit,
    onGoals: (GoalsEvent) -> Unit, onHabits: (HabitsEvent) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        GoalsSection(goals, go, onGoals)
        HabitsSection(habits, onHabits)
        StudySection(subjects, go)
    }
}

@Composable private fun GoalsSection(state: GoalsState, go: (Route) -> Unit, on: (GoalsEvent) -> Unit) {
    if (state.loading || (state.goals.isEmpty() && state.putAway.isEmpty())) return
    var open by rememberSaveable { mutableStateOf(false) }
    var putAwayOpen by rememberSaveable { mutableStateOf(false) }
    var addOpen by rememberSaveable { mutableStateOf(false) }

    Section("Goals", state.goals.size + state.putAway.size, open, { open = !open }) {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            state.goals.forEach { g -> Line(g.title, { go(Route.GoalOf(g.id)) }, end = g.line) }
            PlainButton("New goal", { addOpen = true })
            if (state.putAway.isNotEmpty()) {
                Line("Put away · ${state.putAway.size}", { putAwayOpen = !putAwayOpen }, open = putAwayOpen)
                if (putAwayOpen) state.putAway.forEach { g -> Line(g.title, { go(Route.GoalOf(g.id)) }, end = g.line) }
            }
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(GoalsEvent.Undo) } }) }
        }
    }

    if (addOpen) Sheet(onDismiss = { addOpen = false }) {
        var title by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(title, { title = it }, label = { Text("Goal") }, modifier = Modifier.fillMaxWidth())
        MainButton("Add goal", { on(GoalsEvent.Add(title.trim())); addOpen = false }, Modifier.padding(top = Look.space.m))
    }
}

/** Folded "Habits", with a way to every habit (not only today's) in the sheet. */
@Composable private fun HabitsSection(state: HabitsState, on: (HabitsEvent) -> Unit) {
    if (state.loading || state.habits.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }

    Section("Habits", state.habits.size, open, { open = !open }) {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            Line("All habits", { sheetOpen = true }, end = "${state.habits.size}")
            if (state.due.isNotEmpty()) Text("Due today: ${state.due.size}", Modifier.padding(vertical = Look.space.xs), style = Look.type.caption, color = Look.colors.inkMuted)
        }
    }
    if (sheetOpen) HabitsSheet(state, on, onDismiss = { sheetOpen = false })
}

/** Folded "Study", with a line to every subject. */
@Composable private fun StudySection(state: SubjectsState, go: (Route) -> Unit) {
    if (state.loading || state.subjects.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }

    Section("Study", state.subjects.size, open, { open = !open }) {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            state.subjects.forEach { s -> Line(s.title, { go(Route.Study(s.id)) }, end = s.line) }
        }
    }
}
