package dev.oneapp.app.ui.likes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Likes
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Taste
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the screen shows, with the words made here. */
data class LikesState(val loading: Boolean = true, val groups: List<LikesGroup> = emptyList(), val undo: LikesUndo? = null)
data class LikesGroup(val title: String, val rows: List<LikesRow>)
data class LikesRow(val id: String, val name: String, val words: String, val setByMe: Boolean)
data class LikesUndo(val line: String, val logId: String?)

sealed interface LikesEvent {
    /** weight = one of the five steps, or null for "Let the app decide". */
    data class Set(val id: String, val weight: Double?) : LikesEvent
    data object Undo : LikesEvent
}

/** What it thinks I like, by topic, source and kind. Each tap runs a SetTaste action; the model never writes by itself. */
class LikesModel(private val graph: AppGraph) : ViewModel() {
    private val undo = MutableStateFlow<LikesUndo?>(null)
    private var fading: Job? = null

    val state: StateFlow<LikesState> = combine(graph.db.appQueries().tastes(), undo) { rows, u -> LikesState(false, groups(rows), u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LikesState())

    fun on(event: LikesEvent) {
        when (event) {
            is LikesEvent.Set -> run(Action.SetTaste(event.id, event.weight))
            LikesEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            val line = try { graph.runner.run(action).let { LikesUndo(it.line, it.logId) } } catch (e: CantDo) { LikesUndo(e.message!!, null) }
            undo.value = line
            fading?.cancel()
            fading = launch { delay(6_000); undo.value = null }
        }
    }

    private fun groups(rows: List<Taste>): List<LikesGroup> = GROUPS.mapNotNull { (prefix, title) ->
        val items = rows.filter { it.id.startsWith(prefix) }
        if (items.isEmpty()) null else LikesGroup(title, items.map { row ->
            LikesRow(row.id, nameOf(row), listOfNotNull(Likes.words(row.weight), if (row.by == By.ME) "set by you" else null).joinToString(" · "), row.by == By.ME)
        })
    }

    private fun nameOf(row: Taste): String = if (row.id.startsWith(KIND)) KIND_NAMES[row.id.removePrefix(KIND)] ?: row.label else row.label

    private companion object {
        const val KIND = "kind:"
        val GROUPS = listOf("topic:" to "Topics", "source:" to "Sources", KIND to "Kinds")
        /** The kinds of finding, as I read them. */
        val KIND_NAMES = mapOf(
            "NEWS" to "News", "RELEASE" to "New releases", "PAPER" to "Papers", "REPO" to "Code projects", "APP" to "Apps",
            "PHONE" to "Phones", "DISCUSSION" to "Discussions", "VIDEO" to "Videos", "EPISODE" to "Podcast episodes",
            "ISSUE_ITEM" to "Newsletter items", "OPPORTUNITY" to "Opportunities", "SHIFT" to "Big changes", "ACCOUNT" to "Write-ups",
            "ANSWER" to "Answers",
        )
    }
}
