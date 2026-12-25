package dev.oneapp.app.ui.following

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.core.action.Action
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What was just done in "Sources you picked" or under "Newsletters", and the log entry that takes it back. */
data class FollowingUndo(val line: String, val logId: String?)

/** The block with what lies over and under it. add = the open sheet; planFor = the sentence whose plan sheet is open. */
data class SourcesScreen(
    val block: SourcesState = SourcesState(), val add: AddSourceState? = null, val undo: FollowingUndo? = null, val planFor: String? = null, val plans: Int = 0,
    /** The sources have been read once. */
    val loaded: Boolean = false,
)

/** topicId = what is added here goes under this topic. */
class SourcesModel(private val graph: AppGraph, private val topicId: String? = null) : ViewModel() {
    private val ui = MutableStateFlow(SourcesScreen())
    private var looking: Job? = null
    private var fading: Job? = null

    val state: StateFlow<SourcesScreen> = combine(graph.db.channelQueries().picked(), ui) { rows, u ->
        u.copy(block = SourcesState(sourceLines(rows, graph.clock), u.block.open), loaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SourcesScreen())

    fun on(event: SourcesEvent) {
        when (event) {
            SourcesEvent.Toggle -> ui.update { it.copy(block = it.block.copy(open = !it.block.open)) }
            SourcesEvent.Add -> ui.update { it.copy(add = AddSourceState()) }
            is SourcesEvent.Open -> Unit // the host moves there
        }
    }

    fun on(event: AddSourceEvent) {
        when (event) {
            is AddSourceEvent.Typed -> { looking?.cancel(); ui.update { it.copy(add = AddSourceState(field = event.text)) } }
            AddSourceEvent.Look -> look()
            is AddSourceEvent.Follow -> follow(event.action.copy(topicId = topicId))
            AddSourceEvent.Many -> { looking?.cancel(); ui.update { it.copy(add = null) } } // the host moves there
            is AddSourceEvent.AsTopic -> { looking?.cancel(); ui.update { it.copy(add = null, planFor = event.action.sentence, plans = it.plans + 1) } }
            AddSourceEvent.Close -> { looking?.cancel(); ui.update { it.copy(add = null) } }
        }
    }

    /** The plan sheet closed, with the line of what it did. */
    fun planned(done: PlanUndo?) {
        ui.update { it.copy(planFor = null) }
        if (done != null) say(FollowingUndo(done.line, done.logId))
    }

    fun undo() {
        val id = ui.value.undo?.logId ?: return
        viewModelScope.launch { say(FollowingUndo(graph.runner.run(Action.UndoEntry(id)).line, null)) }
    }

    private fun look() {
        val typed = ui.value.add?.field?.takeIf { it.isNotBlank() } ?: return
        looking?.cancel()
        ui.update { it.copy(add = it.add?.copy(looking = true)) }
        looking = viewModelScope.launch {
            val found = addSourceState(typed, graph.sourceFinder.find(typed), graph.clock)
            ui.update { if (it.add?.field == typed) it.copy(add = found) else it }
        }
    }

    private fun follow(action: Action.FollowSource) {
        viewModelScope.launch {
            try {
                val out = graph.runner.run(action)
                ui.update { it.copy(add = null) }
                say(FollowingUndo(out.line, out.logId))
                graph.readNew()
            } catch (e: CantDo) {
                ui.update { it.copy(add = it.add?.copy(message = e.message)) }
            }
        }
    }

    private fun say(line: FollowingUndo) {
        ui.update { it.copy(undo = line) }
        fading?.cancel()
        fading = viewModelScope.launch { delay(6_000); ui.update { it.copy(undo = null) } }
    }
}

/** "Sources you picked" as Following places it in its list: the block and the line of what was just done. */
@Composable fun SourcesPart(model: SourcesModel, state: SourcesScreen, go: (Route) -> Unit) {
    Column {
        SourcesBlock(state.block, { if (it is SourcesEvent.Open) go(Route.SourceOf(it.id)) else model.on(it) }, Modifier)
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { model.undo() } }) }
    }
}

/** What lies over the block: the add-a-source sheet, and the plan sheet for a Reddit name. */
@Composable fun SourcesSheets(graph: AppGraph, model: SourcesModel, state: SourcesScreen, go: (Route) -> Unit) {
    state.add?.let { add -> AddSourceSheet(add) { model.on(it); if (it == AddSourceEvent.Many) go(Route.AddMany) } }
    state.planFor?.let { sentence ->
        val plan = viewModel<PlanModel>(key = "source-plan:${state.plans}") { PlanModel(graph, sentence) }
        val planState by plan.state.collectAsStateWithLifecycle()
        LaunchedEffect(planState.closed) { if (planState.closed) model.planned(planState.undo) }
        if (!planState.closed) PlanSheet(planState, plan::on)
    }
}
