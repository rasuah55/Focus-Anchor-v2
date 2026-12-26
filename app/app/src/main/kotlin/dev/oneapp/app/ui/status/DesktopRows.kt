package dev.oneapp.app.ui.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Line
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
data class DesktopState(
    val items: List<SettingItem> = emptyList(), val ready: Boolean = false, val sending: Boolean = false, val line: String? = null,
    /** What the switch still waits for, when it is on. */
    val needs: List<Need> = emptyList(),
    /** Something was sent and the desktop has not yet said that it has it. */
    val waiting: Boolean = false,
)

enum class Need(val words: String) { REPOSITORY("the repository"), KEY("the GitHub key"), PASSPHRASE("the passphrase") }

sealed interface DesktopEvent {
    data class Change(val action: Action.ChangeSetting) : DesktopEvent
    data object SendNow : DesktopEvent
}

@Composable fun DesktopRows(state: DesktopState, on: (DesktopEvent) -> Unit, modifier: Modifier = Modifier, toKeys: () -> Unit = {}) {
    var how by rememberSaveable { mutableStateOf(false) }
    val repository = remember { FocusRequester() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        // The repository's field apart, so that a tap on "the repository" can put the cursor into it.
        val (repo, others) = state.items.partition { it.setting == Settings.desktopRepo }
        SettingRows(others, { on(DesktopEvent.Change(it)) })
        SettingRows(repo, { on(DesktopEvent.Change(it)) }, Modifier.focusRequester(repository))
        if (state.needs.isNotEmpty()) {
            val link = TextLinkStyles(SpanStyle(color = Look.colors.accent))
            Text(
                buildAnnotatedString {
                    append("Still needed: ")
                    state.needs.forEachIndexed { i, need ->
                        if (i > 0) append(if (i == state.needs.lastIndex) " and " else ", ")
                        withLink(LinkAnnotation.Clickable(need.name, link) { if (need == Need.REPOSITORY) repository.requestFocus() else toKeys() }) { append(need.words) }
                    }
                    append(".")
                },
                style = Look.type.body, color = Look.colors.ink,
            )
        }
        Line("How to set it up", { how = !how }, open = how)
        if (how) SET_UP.forEachIndexed { i, step -> Text("${i + 1}. $step", style = Look.type.body, color = Look.colors.ink) }
        // Just after a send, "Sent." and this would say the same thing twice.
        val line = if (state.waiting && (state.line == null || state.line.startsWith("Sent."))) NOT_THERE else state.line
        if (state.ready) {
            if (state.sending) Text("Sending…", style = Look.type.body, color = Look.colors.inkMuted)
            else PlainButton("Send now", { on(DesktopEvent.SendNow) })
        }
        line?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Look.type.body, color = Look.colors.ink) }
    }
}

private const val NOT_THERE = "Sent. No copy on the desktop yet."

private val SET_UP = listOf(
    "Make one private repository on GitHub with a README, and write its name here.",
    "Make a key for that repository and save it under Keys for AI and search, as GitHub copy.",
    "Make up a passphrase and save it there too.",
    "Put the program on your computer, and type the same three into it.",
)

class DesktopModel(private val graph: AppGraph) : ViewModel() {
    private val send = MutableStateFlow(Pair(false, null as String?))   // sending, the last sentence

    /** Keys can't be watched: the keys page says when it saved or removed one. */
    private val keysChanged = MutableStateFlow(0)

    val state: StateFlow<DesktopState> = combine(graph.settings.flow(Settings.desktopOn), graph.settings.flow(Settings.desktopRepo), send, keysChanged, graph.status.all()) { on, repo, (sending, line), _, statuses ->
        val needs = listOfNotNull(
            Need.REPOSITORY.takeIf { repo.isBlank() }, Need.KEY.takeIf { graph.keys.get(KeyName.GITHUB).isNullOrEmpty() },
            Need.PASSPHRASE.takeIf { graph.keys.get(KeyName.DESKTOP_PASSPHRASE).isNullOrEmpty() },
        )
        val waiting = on && statuses.any { it.id == "desktop:first" } && statuses.none { it.id == "desktop" && it.lastOkAt != null }
        DesktopState(
            listOf(SettingItem(Settings.desktopOn, on), SettingItem(Settings.desktopRepo, repo)), on && needs.isEmpty(), sending, line,
            if (on) needs else emptyList(), waiting,
        )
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
