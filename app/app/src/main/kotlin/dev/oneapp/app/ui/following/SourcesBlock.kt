package dev.oneapp.app.ui.following

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.AppClock
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.model.SourceState
import dev.oneapp.core.dayOf
import dev.oneapp.core.today
import java.time.format.DateTimeFormatter
import java.util.Locale
import dev.oneapp.data.query.PickedSourceRow

/** One source I picked, as the block shows it: its name and its Age line. */
data class SourceLine(val id: String, val title: String, val age: String)

/** The "Sources you picked" block. open = unfolded. */
data class SourcesState(val lines: List<SourceLine> = emptyList(), val open: Boolean = true)

sealed interface SourcesEvent {
    data object Toggle : SourcesEvent
    /** Opens the add-a-source sheet. */
    data object Add : SourcesEvent
    /** A source tapped: its own screen. */
    data class Open(val id: String) : SourcesEvent
}

/** The query rows as the block shows them. */
fun sourceLines(rows: List<PickedSourceRow>, clock: AppClock): List<SourceLine> =
    rows.map { SourceLine(it.id, it.title, if (it.state == SourceState.BROKEN) noAnswer(it.answeredAt, clock) else checkedAge(it.checkedAt, clock)) }

/** "No answer since 3 December.", with the year when it isn't this one. since = when it last answered. */
fun noAnswer(since: Long, clock: AppClock): String {
    val day = clock.dayOf(since)
    val date = DateTimeFormatter.ofPattern(if (day.year == clock.today().year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH)
    return "No answer since ${day.format(date)}."
}

/** "Checked this morning", "Checked yesterday", "Checked on Friday"; "Not checked yet" when it never was. */
fun checkedAge(checkedAt: Long?, clock: AppClock): String =
    if (checkedAt == null) "Not checked yet" else "Checked " + ageWords(checkedAt, clock.now(), clock.zone())

/** The sources I picked, unfolded, with the one line "Add a source". Holds no logic. */
@Composable fun SourcesBlock(state: SourcesState, on: (SourcesEvent) -> Unit, modifier: Modifier = Modifier.padding(horizontal = Look.space.side)) {
    Section("Sources you picked", state.lines.size, state.open, { on(SourcesEvent.Toggle) }, modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            if (state.lines.isEmpty()) {
                Empty("Nothing yet. Add a link, or a name.")
                // Plain: this block shares its screen with a question, and only one button there is filled.
                PlainButton("Add a source", { on(SourcesEvent.Add) })
            } else {
                state.lines.forEach { line -> SourceRow(line) { on(SourcesEvent.Open(line.id)) } }
                PlainButton("Add a source", { on(SourcesEvent.Add) })
            }
        }
    }
}

/** A source with its Age line under the name, and an arrow: the whole row is one tap. */
@Composable private fun SourceRow(line: SourceLine, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {}
            .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
        horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(line.title, style = Look.type.body, color = Look.colors.ink)
            Age(line.age)
        }
        Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
    }
}
