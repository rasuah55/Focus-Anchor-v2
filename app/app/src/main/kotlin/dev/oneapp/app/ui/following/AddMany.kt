package dev.oneapp.app.ui.following

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.CantRead
import dev.oneapp.core.feeds.FollowList
import dev.oneapp.core.feeds.FollowLists
import dev.oneapp.core.feeds.Listed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

/** One thing the list named, as a row. chosen = it will be followed. */
data class ManyLine(val title: String, val muted: String?, val chosen: Boolean = true)

sealed interface ManyState {
    data class Start(val text: String = "", val problem: String? = null) : ManyState
    data object Looking : ManyState
    data class Found(val lines: List<ManyLine>, val bad: List<String>, val already: Int, val badOpen: Boolean = false) : ManyState
    data object Following : ManyState
    /** bad = what couldn't be followed after all. */
    data class Done(val line: String, val logId: String?, val bad: List<String> = emptyList()) : ManyState
}

sealed interface ManyEvent {
    data class Typed(val text: String) : ManyEvent
    data object Look : ManyEvent
    data class File(val uri: Uri) : ManyEvent
    data class Choose(val at: Int) : ManyEvent
    data object ShowBad : ManyEvent
    data object Follow : ManyEvent
    data object Undo : ManyEvent
}

/** **Add many** (I7.1): a pasted list or a file, shown before anything is followed. */
class AddManyModel(private val graph: AppGraph, private val open: (Uri) -> InputStream? = { graph.context.contentResolver.openInputStream(it) }) : ViewModel() {
    private val _state = MutableStateFlow<ManyState>(ManyState.Start())
    val state: StateFlow<ManyState> = _state
    private var found: List<Listed> = emptyList()
    private var job: Job? = null

    fun on(event: ManyEvent) {
        when (event) {
            is ManyEvent.Typed -> _state.value = ManyState.Start(event.text)
            ManyEvent.Look -> {
                val text = (state.value as? ManyState.Start)?.text?.takeIf { it.isNotBlank() } ?: return
                look(text) { FollowLists.lines(text) }
            }
            is ManyEvent.File -> look("") {
                withContext(Dispatchers.IO) {
                    try {
                        (open(event.uri) ?: throw CantRead(FollowLists.UNREADABLE)).use { FollowLists.file(it) }
                    } catch (e: IOException) {
                        throw CantRead(FollowLists.UNREADABLE)
                    } catch (e: SecurityException) {
                        throw CantRead(FollowLists.UNREADABLE)
                    }
                }
            }
            is ManyEvent.Choose -> found { s -> s.copy(lines = s.lines.mapIndexed { i, l -> if (i == event.at) l.copy(chosen = !l.chosen) else l }) }
            ManyEvent.ShowBad -> found { it.copy(badOpen = !it.badOpen) }
            ManyEvent.Follow -> follow()
            ManyEvent.Undo -> {
                val done = state.value as? ManyState.Done ?: return
                val id = done.logId ?: return
                job = viewModelScope.launch { _state.value = ManyState.Done(graph.runner.run(Action.UndoEntry(id)).line, null) }
            }
        }
    }

    private fun found(change: (ManyState.Found) -> ManyState.Found) = _state.update { if (it is ManyState.Found) change(it) else it }

    private fun look(typed: String, read: suspend () -> FollowList) {
        if (job?.isActive == true) return
        _state.value = ManyState.Looking
        job = viewModelScope.launch {
            _state.value = try {
                val checked = graph.manySources.check(read())
                found = checked.found
                ManyState.Found(found.map { line(it) }, checked.bad, checked.already)
            } catch (e: CantRead) {
                ManyState.Start(typed, e.message)
            }
        }
    }

    private fun line(e: Listed): ManyLine {
        val title = e.title ?: e.line
        return ManyLine(title, e.address.takeIf { it != title })
    }

    private fun follow() {
        val s = state.value as? ManyState.Found ?: return
        val chosen = found.filterIndexed { i, _ -> s.lines.getOrNull(i)?.chosen == true }
        if (chosen.isEmpty() || job?.isActive == true) return
        _state.value = ManyState.Following
        job = viewModelScope.launch {
            val done = graph.manySources.follow(chosen)
            _state.value = ManyState.Done(done.line, done.logId, done.missed)
            if (done.ids.isNotEmpty()) graph.readNew()
        }
    }
}

private val ANY = arrayOf("*/*")

@Composable fun AddManyScreen(state: ManyState, on: (ManyEvent) -> Unit, done: () -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { on(ManyEvent.File(it)) } }
    LazyColumn(
        Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.m),
    ) {
        item { Text("Add many", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
        when (state) {
            is ManyState.Start -> {
                state.problem?.let { item { Words(it) } }
                item {
                    OutlinedTextField(
                        value = state.text, onValueChange = { on(ManyEvent.Typed(it)) }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("One address or name a line") }, minLines = 5,
                    )
                }
                item { MainButton("Look", { on(ManyEvent.Look) }) }
                item { PlainButton("Choose a file", { pick.launch(ANY) }) }
                item { Muted("A list from any feed reader (OPML), or YouTube's subscriptions.csv from Google Takeout, also in its zip.") }
            }
            ManyState.Looking -> item { Words("Looking…") }
            is ManyState.Found -> {
                item { Words("${state.lines.size} found") }
                if (state.bad.isNotEmpty()) item { Line("${state.bad.size} I couldn't read", { on(ManyEvent.ShowBad) }, open = state.badOpen) }
                if (state.badOpen) state.bad.forEach { item { Muted(it) } }
                if (state.already > 0) item { Words("${state.already} you follow already") }
                itemsIndexed(state.lines) { i, line -> Choice(line) { on(ManyEvent.Choose(i)) } }
                val chosen = state.lines.count { it.chosen }
                if (chosen > 0) item {
                    MainButton(if (chosen == state.lines.size && chosen > 1) "Follow all $chosen" else "Follow $chosen", { on(ManyEvent.Follow) })
                }
            }
            ManyState.Following -> item { Words("Following them.") }
            is ManyState.Done -> {
                item { Words(state.line) }
                if (state.bad.isNotEmpty()) {
                    item { Words("${state.bad.size} I couldn't read") }
                    state.bad.forEach { item { Muted(it) } }
                }
                item { MainButton("Done", done) }
                if (state.logId != null) item { PlainButton("Undo", { on(ManyEvent.Undo) }) }
            }
        }
    }
}

@Composable private fun Choice(line: ManyLine, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(line.chosen, role = Role.Checkbox) { onTap() }.heightIn(min = Look.space.row).padding(vertical = Look.space.s),
    horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically,
) {
    Checkbox(line.chosen, null)
    Column(Modifier.weight(1f)) {
        Text(line.title, style = Look.type.body, color = Look.colors.ink)
        line.muted?.let { Muted(it) }
    }
}

@Composable private fun Words(text: String) = Text(text, style = Look.type.reading, color = Look.colors.ink)

@Composable private fun Muted(text: String) = Text(text, style = Look.type.caption, color = Look.colors.inkMuted)

@Composable fun AddManyHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<AddManyModel>(key = "add-many") { AddManyModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    AddManyScreen(state, model::on) { nav.back() }
}
