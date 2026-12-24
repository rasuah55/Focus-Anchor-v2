package dev.oneapp.app.ui.growth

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
import dev.oneapp.app.ui.parts.TimeRow
import dev.oneapp.app.ui.theme.Look

/** "Remind me": off, or on with its time. on("") turns it off. */
@Composable internal fun RemindRow(at: String?, on: (String) -> Unit) {
    val set = !at.isNullOrEmpty()
    Row(
        Modifier.fillMaxWidth().toggleable(value = set, role = Role.Switch) { on(if (it) FIRST_TIME else "") }.heightIn(min = Look.space.touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Remind me", Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
        Switch(checked = set, onCheckedChange = null)
    }
    if (at != null && set) TimeRow("At", at) { on(it as String) }
}

/** The time a reminder starts with when it is switched on. */
private const val FIRST_TIME = "09:00"
