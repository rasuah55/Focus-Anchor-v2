package dev.oneapp.app.ui.finetuning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.core.action.Action
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything Fine tuning shows: every FINE setting in Settings.all order, and the line of the last change. */
data class FineTuningState(val loading: Boolean = true, val items: List<SettingItem> = emptyList(), val undo: FineUndo? = null)
data class FineUndo(val line: String, val logId: String?)

sealed interface FineTuningEvent {
    data class Change(val action: Action.ChangeSetting) : FineTuningEvent
    data object Undo : FineTuningEvent
}

/** Follows each FINE setting from the settings book, and runs each change as an action. It never writes by itself. */
class FineTuningModel(private val graph: AppGraph) : ViewModel() {
    private val undo = MutableStateFlow<FineUndo?>(null)
    private var fading: Job? = null

    private val fine: Flow<List<SettingItem>> = combine(Settings.all.filter { it.where == Where.FINE }.map { valueOf(it) }) { it.toList() }

    val state: StateFlow<FineTuningState> = combine(fine, undo) { items, u -> FineTuningState(false, items, u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FineTuningState())

    fun on(event: FineTuningEvent) {
        when (event) {
            is FineTuningEvent.Change -> run(event.action)
            FineTuningEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    private fun valueOf(s: Setting<*>): Flow<SettingItem> = typed(s)

    private fun <T> typed(s: Setting<T>): Flow<SettingItem> = graph.settings.flow(s).map { SettingItem(s, it as Any) }

    private fun run(action: Action) {
        viewModelScope.launch {
            val line = try { graph.runner.run(action).let { FineUndo(it.line, it.logId) } } catch (e: CantDo) { FineUndo(e.message!!, null) }
            undo.value = line
            fading?.cancel()
            fading = launch { delay(6_000); undo.value = null }
        }
    }
}
