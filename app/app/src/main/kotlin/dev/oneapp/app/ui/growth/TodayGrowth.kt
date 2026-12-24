package dev.oneapp.app.ui.growth

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Line

/** The habits due today, one line each; a tap ticks today. Draws nothing when none is due, so Today shows no line then. */
@Composable fun TodayHabits(due: List<HabitLine>, on: (HabitsEvent) -> Unit) {
    if (due.isEmpty()) return
    Column {
        due.forEach { h ->
            Line(h.title, { on(HabitsEvent.Tick(h.id, h.dots.last().day, true)) })
            Age(h.line)
        }
    }
}
