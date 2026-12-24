package dev.oneapp.app.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/** What was deleted and is still in the bin, each with Bring back. */
@Composable fun DeletedSection(lines: List<DeletedLine>, on: (LogEvent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Text("Recently deleted", Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
        if (lines.isEmpty()) Empty("Nothing deleted lately.")
        lines.forEach { line ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(line.name, style = Look.type.body, color = Look.colors.ink)
                    Text(line.muted, style = Look.type.caption, color = Look.colors.inkMuted)
                }
                PlainButton("Bring back", { on(LogEvent.BringBack(line.kind, line.id)) })
            }
        }
    }
}

/**
 * The sheet for deleting a project. Its notes stay unless the switch is on; a note filed under another place never goes with it.
 * Shown when [sheet] is set, from the project's own page.
 */
@Composable fun ProjectDeleteSheet(sheet: ProjectDelete?, on: (LogEvent) -> Unit) {
    if (sheet == null) return
    Sheet(onDismiss = { on(LogEvent.CancelDeleteProject) }) {
        Text("Delete ${sheet.title}?", Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        Text(if (sheet.deleteNotes) "Its ${sheet.notes} notes go too." else "Its ${sheet.notes} notes stay.", style = Look.type.body, color = Look.colors.ink)
        Row(Modifier.fillMaxWidth().heightIn(min = Look.space.touch).toggleable(value = sheet.deleteNotes, role = Role.Switch) { on(LogEvent.SetDeleteNotes(it)) },
            verticalAlignment = Alignment.CenterVertically) {
            Text("Delete the notes too", Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
            Switch(checked = sheet.deleteNotes, onCheckedChange = null)
        }
        MainButton("Delete", { on(LogEvent.ConfirmDeleteProject) })
        PlainButton("Keep it", { on(LogEvent.CancelDeleteProject) })
    }
}
