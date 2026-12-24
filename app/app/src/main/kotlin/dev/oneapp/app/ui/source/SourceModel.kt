package dev.oneapp.app.ui.source

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.text.ageWords
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One card the source brought: what it says and how old it is. */
data class BroughtCard(val id: String, val title: String, val age: String)

/** A source's page. Its address and confirm link are left out on purpose: a newsletter's can be secret. */
data class SourceState(
    val loading: Boolean = true, val gone: Boolean = false, val title: String = "",
    val age: String? = null,                                // null = never checked by itself
    val trust: String = "", val why: String? = null,
    val rule: SourceRule = SourceRule.NONE, val canStop: Boolean = false,
    val cards: Int = 0, val confirmed: Int = 0, val latest: List<BroughtCard> = emptyList(),
    val undo: UndoState? = null,
)

sealed interface SourceEvent {
    data class Judge(val rule: SourceRule) : SourceEvent
    data object Stop : SourceEvent
    data object Undo : SourceEvent
}

/** What one source is, what it brought, and what I decide about it (R4.2). */
class SourceModel(private val graph: AppGraph, private val id: String, run: suspend (Action) -> Outcome = { graph.runner.run(it) }) : ViewModel() {
    private val undoing = Undoing(viewModelScope, run)
    private val _state = MutableStateFlow(SourceState())
    val state: StateFlow<SourceState> = _state

    init {
        viewModelScope.launch {
            graph.db.invalidationTracker.createFlow("source", "finding", "finding_source").conflate().collect {
                _state.value = build().copy(undo = undoing.line.value)
            }
        }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    fun on(event: SourceEvent) {
        when (event) {
            is SourceEvent.Judge -> send(Action.JudgeSource(id, event.rule))
            SourceEvent.Stop -> send(Action.StopSource(id))
            SourceEvent.Undo -> undoing.line.value?.logId?.let { send(Action.UndoEntry(it)) }
        }
    }

    private fun send(action: Action) {
        viewModelScope.launch { undoing.run(action) }
    }

    private suspend fun build(): SourceState {
        val s = graph.store.get(Tables.source, id)?.takeIf { it.deletedAt == null } ?: return SourceState(loading = false, gone = true)
        val now = graph.clock.now()
        val zone = graph.clock.zone()
        val queries = graph.db.findingQueries()
        val tally = queries.tallyOf(id).first()
        val trust = trustWord(s)
        val why = if (s.myRule == SourceRule.TRUST) "You trust it" else s.trustWhy
        return SourceState(
            loading = false, title = s.title, age = s.lastCheckedAt?.let { "Checked " + ageWords(it, now, zone) },
            // A reason that only repeats the word above it says nothing.
            trust = trust, why = why.takeIf { it.isNotBlank() && it != trust },
            rule = s.myRule, canStop = s.picked && s.state != dev.oneapp.core.model.SourceState.STOPPED,
            cards = tally.cards, confirmed = tally.confirmed,
            latest = queries.latestFrom(id).first().map { BroughtCard(it.id, it.title, ageWords(it.publishedAt ?: it.foundAt, now, zone)) },
        )
    }

    /** My rule beats what was learned; a forum is never marked down. */
    private fun trustWord(s: Source): String = when {
        s.myRule == SourceRule.BLOCK -> "Blocked"
        s.kind == SourceKind.FORUM -> "Discussion"
        s.myRule == SourceRule.TRUST || s.trust >= 4 -> "Trusted"
        s.trust == 3 -> "Fairly trusted"
        s.trust == 2 -> "Less trusted"
        else -> "Not judged yet"
    }
}

/** A source's page as the shell places it. A source that was deleted goes back. */
@Composable fun SourcePage(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<SourceModel>(key = "source:$id") { SourceModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    SourceScreen(state, model::on, nav.go)
}
