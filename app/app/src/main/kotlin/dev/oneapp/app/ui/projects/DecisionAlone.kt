package dev.oneapp.app.ui.projects

import dev.oneapp.app.ui.Route
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** One decision opened on its own, from a search or the log: its card, already open, under its project's name. */
@Composable fun DecisionAlone(state: ProjectPage, decisionId: String, on: (ProjectEvent) -> Unit, go: (Route) -> Unit = {}) {
    var sheet by rememberSaveable { mutableStateOf(OpenSheet.NONE) }
    val item = state.decisions.firstOrNull { it.id == decisionId }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        if (item != null) {
            Text(state.title, style = Look.type.display, color = Look.colors.ink)
            DecisionCard(item, open = true, onTap = {}, on = on, onChange = { sheet = OpenSheet.CHANGE_DECISION },
                onReplace = { sheet = OpenSheet.REPLACE_DECISION }, sensitive = state.sensitive, onNote = { go(Route.NoteOf(it)) })
        } else if (!state.loading) Empty("That decision is gone.")
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(ProjectEvent.Undo) } }) }
    }
    DecisionSheets(state, sheet, decisionId, on) { sheet = OpenSheet.NONE }
}
