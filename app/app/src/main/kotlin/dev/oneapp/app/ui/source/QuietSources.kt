package dev.oneapp.app.ui.source

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.following.noAnswer
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** One source that stays broken. quiet = "No answer since 3 December." */
data class QuietLine(val id: String, val title: String, val quiet: String)

data class QuietState(val loading: Boolean = true, val lines: List<QuietLine> = emptyList(), val undo: UndoState? = null)

sealed interface QuietEvent {
    data class Stop(val id: String) : QuietEvent
    data object Undo : QuietEvent
}

/** What the line "… sources have been quiet for a week" opens (R1.3). Having looked at it, the line waits 30 days. */
class QuietSourcesModel(private val graph: AppGraph) : ViewModel() {
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }
    private val _state = MutableStateFlow(QuietState())
    val state: StateFlow<QuietState> = _state

    init {
        viewModelScope.launch { graph.status.ok("sources:left") }
        viewModelScope.launch {
            combine(graph.db.channelQueries().quiet(), undoing.line) { rows, undo ->
                QuietState(false, rows.map { QuietLine(it.id, it.title, noAnswer(it.lastOkAt ?: it.createdAt, graph.clock)) }, undo)
            }.collect { _state.value = it }
        }
    }

    fun on(event: QuietEvent) {
        val action = when (event) {
            is QuietEvent.Stop -> Action.StopSource(event.id)
            QuietEvent.Undo -> undoing.line.value?.logId?.let { Action.UndoEntry(it) }
        } ?: return
        viewModelScope.launch { undoing.run(action) }
    }
}

@Composable fun QuietSourcesScreen(state: QuietState, on: (QuietEvent) -> Unit, go: (Route) -> Unit) {
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
            verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (state.loading) return@LazyColumn
            item { Text("Quiet sources", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            if (state.lines.isEmpty()) item { Empty("Every source answers.") }
            items(state.lines, key = { it.id }) { line ->
                Column(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { go(Route.SourceOf(line.id)) }.semantics(mergeDescendants = true) {}
                            .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
                    ) {
                        Text(line.title, style = Look.type.body, color = Look.colors.ink)
                        Age(line.quiet)
                    }
                    PlainButton("Stop", { on(QuietEvent.Stop(line.id)) })
                    HorizontalDivider(color = Look.colors.divider)
                }
            }
        }
        state.undo?.let { u ->
            Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(QuietEvent.Undo) } }) }
        }
    }
}

@Composable fun QuietSourcesHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<QuietSourcesModel>(key = "quiet-sources") { QuietSourcesModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    QuietSourcesScreen(state, model::on, nav.go)
}
