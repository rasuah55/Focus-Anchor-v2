package dev.oneapp.app.ui.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The desktop's rows under "Backup and desktop". ready = switched on, a repository and both keys, so Send now can say something;
 * line = the sentence of the last Send now. Never a key: only whether there is one.
 */
data class DesktopState(val items: List<SettingItem> = emptyList(), val ready: Boolean = false, val sending: Boolean = false, val line: String? = null)

sealed interface DesktopEvent {
    data class Change(val action: Action.ChangeSetting) : DesktopEvent
    data object SendNow : DesktopEvent
}

@Composable fun DesktopRows(state: DesktopState, on: (DesktopEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        SettingRows(state.items, { on(DesktopEvent.Change(it)) })
        if (state.ready) {
            if (state.sending) Text("Sending…", style = Look.type.body, color = Look.colors.inkMuted)
            else PlainButton("Send now", { on(DesktopEvent.SendNow) })
            state.line?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Look.type.body, color = Look.colors.ink) }
        }
    }
}

class DesktopModel(private val graph: AppGraph) : ViewModel() {
    private val send = MutableStateFlow(Pair(false, null as String?))   // sending, the last sentence

    /** Keys can't be watched: the keys page says when it saved or removed one. */
    private val keysChanged = MutableStateFlow(0)

    val state: StateFlow<DesktopState> = combine(graph.settings.flow(Settings.desktopOn), graph.settings.flow(Settings.desktopRepo), send, keysChanged) { on, repo, (sending, line), _ ->
        val keys = !graph.keys.get(KeyName.GITHUB).isNullOrEmpty() && !graph.keys.get(KeyName.DESKTOP_PASSPHRASE).isNullOrEmpty()
        DesktopState(listOf(SettingItem(Settings.desktopOn, on), SettingItem(Settings.desktopRepo, repo)), on && repo.isNotBlank() && keys, sending, line)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DesktopState())

    /** A key or a setting of the copy changed elsewhere on the page: an old sentence says nothing about it. */
    fun refresh() {
        send.value = send.value.first to null
        keysChanged.value++
    }

    fun on(event: DesktopEvent) {
        when (event) {
            is DesktopEvent.Change -> viewModelScope.launch {
                // A sentence about the old repository says nothing about the new one.
                send.value = send.value.first to null
                try { graph.runner.run(event.action) } catch (e: CantDo) { send.value = false to e.message }
            }
            DesktopEvent.SendNow -> if (!send.value.first) {
                send.value = true to null
                viewModelScope.launch {
                    val line = try {
                        graph.runner.run(Action.SendToDesktop).line
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "That didn't work. Nothing was lost."
                    }
                    send.value = false to line.ifEmpty { null }
                }
            }
        }
    }
}
