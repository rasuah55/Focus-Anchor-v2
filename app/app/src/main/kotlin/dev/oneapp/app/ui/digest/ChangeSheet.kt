package dev.oneapp.app.ui.digest

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.TimeRow
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.settings.Settings

/** Change this digest (D3.3): the order and folding of its sections, when it is ready, how many are on top. */
@Composable fun ChangeSheet(state: ChangeState, on: (DigestEvent) -> Unit, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        Text("Change this digest", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        state.rows.forEachIndexed { i, row ->
            // The name and its switch on one row, Up and Down under it: at 200% they don't fit side by side.
            Text(row.name, style = Look.type.body, color = Look.colors.ink)
            Row(
                Modifier.fillMaxWidth().toggleable(value = row.startsOpen, role = Role.Switch) { on(DigestEvent.StartsOpen(row.key, it)) }.heightIn(min = Look.space.touch),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Starts open", Modifier.weight(1f), style = Look.type.caption, color = Look.colors.inkMuted)
                Switch(checked = row.startsOpen, onCheckedChange = null)
            }
            Row(horizontalArrangement = spacedBy(Look.space.l)) {
                if (i > 0) PlainButton("Up", { on(DigestEvent.Move(row.key, up = true)) }, Modifier.semantics { contentDescription = "Up: ${row.name}" })
                if (i < state.rows.size - 1) PlainButton("Down", { on(DigestEvent.Move(row.key, up = false)) }, Modifier.semantics { contentDescription = "Down: ${row.name}" })
            }
        }
        TimeRow("Ready at", state.readyAt) { on(DigestEvent.ReadyAt(it as String)) }
        Text("How many on top", style = Look.type.body, color = Look.colors.ink)
        val range = Settings.digestTop.range!!
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(Look.space.m)) {
            PlainButton("−", { if (state.top > range.start) on(DigestEvent.Top(state.top - 1)) }, Modifier.semantics { contentDescription = "Fewer on top" })
            Text("${state.top}", style = Look.type.label, color = Look.colors.ink)
            PlainButton("+", { if (state.top < range.endInclusive) on(DigestEvent.Top(state.top + 1)) }, Modifier.semantics { contentDescription = "More on top" })
        }
        Text("From tomorrow's digest.", style = Look.type.caption, color = Look.colors.inkMuted)
        PlainButton("Let the app decide the order", { on(DigestEvent.AppOrder) })
        SettingRows(state.settings, { on(DigestEvent.Change(it)) })
    }
}
