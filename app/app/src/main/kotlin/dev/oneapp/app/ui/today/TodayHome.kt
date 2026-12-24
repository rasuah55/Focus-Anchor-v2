package dev.oneapp.app.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.following.SignUp
import dev.oneapp.app.ui.growth.HabitsEvent
import dev.oneapp.app.ui.growth.HabitsModel
import dev.oneapp.app.ui.growth.TodayHabits
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.projects.SuggestionsEvent
import dev.oneapp.app.ui.projects.SuggestionsModel
import dev.oneapp.app.ui.tasks.NextCard
import dev.oneapp.app.ui.tasks.NextModel

/** Today with every part's model, as the app shows it. It stays blank until what takes room has loaded, so nothing jumps. */
@Composable fun TodayPlaced(graph: AppGraph, go: (Route) -> Unit) {
    val model = viewModel<TodayModel>(key = "today") { TodayModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    val next = viewModel<NextModel>(key = "today-next") { NextModel(graph) }
    val nextState by next.state.collectAsStateWithLifecycle()
    val links = viewModel<SuggestionsModel>(key = "links:today") { SuggestionsModel(graph, null) }
    val linkState by links.state.collectAsStateWithLifecycle()
    val habits = viewModel<HabitsModel>(key = "habits:today") { HabitsModel(graph) }
    val habitState by habits.state.collectAsStateWithLifecycle()
    var ready by remember { mutableStateOf(false) }
    if (!state.loading && !nextState.loading && !habitState.loading && (state.question?.links != true || linkState.rows.isNotEmpty())) ready = true
    TodayScreen(
        if (ready) state else state.copy(loading = true), model::on, go,
        links = linkState, onLinks = links::on,
        signUp = { SignUp(graph) },
        habits = { TodayHabits(habitState.due, habits::on) },
        said = {
            linkState.undo?.let { u -> UndoLine(u.line, u.logId?.let { { links.on(SuggestionsEvent.Undo) } }) }
            habitState.undo?.let { u -> UndoLine(u.line, u.logId?.let { { habits.on(HabitsEvent.Undo) } }) }
        },
        next = { startFilled -> NextCard(nextState, next::on, startFilled) },
    )
}
