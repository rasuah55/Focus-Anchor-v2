package dev.oneapp.app.ui.growth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.theme.Look

/** The habits due today, each with a box like a task's; a tap ticks today. Draws nothing when none is due, so Today shows no line then. */
@Composable fun TodayHabits(due: List<HabitLine>, on: (HabitsEvent) -> Unit) {
    if (due.isEmpty()) return
    Column {
        due.forEach { h ->
            Row(
                Modifier.fillMaxWidth().toggleable(value = h.doneToday, role = Role.Checkbox) { on(HabitsEvent.Tick(h.id, h.dots.last().day, it)) }
                    .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m),
            ) {
                Checkbox(checked = h.doneToday, onCheckedChange = null)
                Column(Modifier.weight(1f)) {
                    Text(h.title, style = Look.type.body, color = Look.colors.ink)
                    Age(h.line)
                }
            }
        }
    }
}
