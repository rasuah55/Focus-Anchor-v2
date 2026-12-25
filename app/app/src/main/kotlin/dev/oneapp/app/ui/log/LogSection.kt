package dev.oneapp.app.ui.log

import dev.oneapp.app.ui.parts.underRule
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/** The diary: search, who did it, the days with their lines and Undo, and older ones on request. A part: it pads nothing of its own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun LogSection(state: LogState, on: (LogEvent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        OutlinedTextField(value = state.search, onValueChange = { on(LogEvent.Search(it)) }, singleLine = true,
            label = { Text("Search the log") }, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            LogFilter.values().forEach { f -> Chip(f.label, { on(LogEvent.Filter(f)) }, selected = state.filter == f) }
        }
        if (!state.loading && state.days.isEmpty()) Empty("What the app does will be listed here.")
        state.days.forEach { day ->
            Text(day.title, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
            day.lines.forEach { line -> DiaryRowView(line, on) }
        }
        if (state.more) PlainButton("Show older", { on(LogEvent.ShowOlder) })
    }
}

/** One entry: its words and who, at the left; Undo at the right on the same row; a thin rule. */
@Composable private fun DiaryRowView(line: DiaryLine, on: (LogEvent) -> Unit) {
    Row(Modifier.fillMaxWidth().underRule().heightIn(min = Look.space.row).padding(vertical = Look.space.s), horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            Text(line.text, style = Look.type.body, color = Look.colors.ink)
            line.why?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
            line.by?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
            if (!line.canUndo && line.never) Text("That can't be taken back.", style = Look.type.caption, color = Look.colors.inkMuted)
            else if (!line.canUndo && line.done) Text("Undone", style = Look.type.caption, color = Look.colors.inkMuted)
        }
        if (line.canUndo) PlainButton(if (line.group) "Undo all" else "Undo", { on(LogEvent.UndoLine(line.ids)) })
    }
}
