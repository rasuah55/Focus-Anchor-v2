package dev.oneapp.app.ui.opps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.opps.ProfileKeys
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.ProfileLine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One line of my profile: its key, label, the value I gave it (null = not filled in) and what the app uses it for. */
data class ProfileLineItem(val key: String, val label: String, val value: String?, val usedFor: String, val choices: List<String> = emptyList())

/** What the screen shows: the filled lines, then the ones not filled in. */
data class ProfileState(val loading: Boolean = true, val filled: List<ProfileLineItem> = emptyList(), val notFilled: List<ProfileLineItem> = emptyList(),
    val undo: ProfileUndo? = null)

data class ProfileUndo(val line: String, val logId: String?)

sealed interface ProfileEvent {
    data class Save(val key: String, val value: String) : ProfileEvent
    data class Remove(val key: String) : ProfileEvent
    data object Undo : ProfileEvent
}

/** My profile lines, from the profile rows. Saving and removing go through SetProfile; the model holds no words of its own beyond the labels. */
class ProfileModel(private val graph: AppGraph) : ViewModel() {
    private val undo = MutableStateFlow<ProfileUndo?>(null)
    private var fading: Job? = null

    val state: StateFlow<ProfileState> = combine(graph.db.opportunityQueries().profile(), undo) { rows, u -> build(rows, u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileState())

    fun on(event: ProfileEvent) {
        when (event) {
            is ProfileEvent.Save -> run(Action.SetProfile(event.key, ProfileKeys.label(event.key).orEmpty(), event.value))
            is ProfileEvent.Remove -> run(Action.SetProfile(event.key, ProfileKeys.label(event.key).orEmpty(), ""))
            ProfileEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            val result = try {
                graph.runner.run(action).let { ProfileUndo(it.line, it.logId) }
            } catch (e: CantDo) {
                ProfileUndo(e.message!!, null)
            }
            undo.value = result
            fading?.cancel()
            fading = launch { delay(UNDO_SECONDS * 1_000); undo.value = null }
        }
    }

    private fun build(rows: List<ProfileLine>, undo: ProfileUndo?): ProfileState {
        val byKey = rows.associateBy { it.key }
        val items = ProfileKeys.all.map { ProfileLineItem(it.key, it.label, byKey[it.key]?.value, USED[it.key].orEmpty(), CHOICES[it.key].orEmpty()) }
        return ProfileState(false, items.filter { it.value != null }, items.filter { it.value == null }, undo)
    }

    private companion object {
        const val UNDO_SECONDS = 6L
        val CHOICES: Map<String, List<String>> = mapOf(
            "education" to ProfileKeys.educationLevels, "ageBand" to ProfileKeys.ageBands, "remote" to ProfileKeys.remoteChoices,
        )
        val USED: Map<String, String> = mapOf(
            "city" to "Used for: the places I look for work and events in.",
            "country" to "Used for: where I search, and the residency check.",
            "citizenship" to "Used for: residency checks on opportunities.",
            "languages" to "Used for: whether an opportunity's language fits.",
            "education" to "Used for: degree checks on opportunities.",
            "years" to "Used for: experience checks on opportunities.",
            "ageBand" to "Used for: age checks on opportunities.",
            "field" to "Used for: how well an opportunity fits me.",
            "skills" to "Used for: how well an opportunity fits me.",
            "wants" to "Used for: how well an opportunity fits me.",
            "workKinds" to "Used for: how well an opportunity fits me.",
            "hours" to "Used for: how much time an opportunity may take.",
            "money" to "Used for: fee checks on opportunities.",
            "remote" to "Used for: whether an online or local opportunity fits.",
        )
    }
}
