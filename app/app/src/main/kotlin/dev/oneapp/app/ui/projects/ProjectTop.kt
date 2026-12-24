package dev.oneapp.app.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/**
 * The top of a project's page (P2.1, P2.3): the lines of the tier in their order. Where the next step stands it has its buttons,
 * and each open problem has its own. The tasks that look finished follow.
 */
@Composable fun ProjectTop(state: ProjectPage, go: (Route) -> Unit, on: (ProjectEvent) -> Unit, onChange: () -> Unit) {
    state.ended?.let { ended ->
        Framed {
            Text(ended, style = Look.type.title, color = Look.colors.ink)
            state.project?.endReason?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
            PlainButton("Open it again", { on(ProjectEvent.Reopen) })
        }
        return
    }
    state.lines.forEach { line ->
        val next = state.next
        val problem = state.problems.firstOrNull { stands(line, "Open problem: ${it.part}") }
        when {
            next != null && stands(line, next.line) -> NextStepCard(next, on, onChange)
            next?.guess != null && line == next.guess -> Unit
            problem != null -> Framed {
                Text(line, style = Look.type.body, color = Look.colors.ink)
                PlainButton("Solved", { on(ProjectEvent.Solved(problem)) })
            }
            line == NO_STEP -> {
                Text(line, style = Look.type.body, color = Look.colors.ink)
                state.newestNote?.let { id -> PlainButton("Read your last note", { go(Route.NoteOf(id)) }) }
            }
            line.startsWith("Last here") -> Text(line, style = Look.type.caption, color = Look.colors.inkMuted)
            else -> Text(line, style = Look.type.body, color = Look.colors.ink)
        }
    }
    if (state.checking) Text("Checking what changed outside…", style = Look.type.caption, color = Look.colors.inkMuted)
    state.unchecked?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
    state.looksFinished.forEach { t ->
        Framed {
            Text("Looks finished: ${t.text}", style = Look.type.body, color = Look.colors.ink)
            PlainButton("Tick it off", { on(ProjectEvent.TickOff(t.id)) })
        }
    }
}

private const val NO_STEP = "No next step written."

/** Whether this top line is that one; a long one is cut at a word and ends in "…". */
private fun stands(line: String, full: String) = line == full || (line.endsWith("…") && full.startsWith(line.dropLast(1)))

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun NextStepCard(next: NextLine, on: (ProjectEvent) -> Unit, onChange: () -> Unit) = Framed {
    Text(next.line, style = Look.type.title, color = Look.colors.ink)
    next.guess?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.s), itemVerticalAlignment = Alignment.CenterVertically) {
        MainButton("Start", { on(ProjectEvent.Start) })
        if (next.guess == null) PlainButton("Change", onChange) else {
            PlainButton("Yes, that's it", { on(ProjectEvent.SetNext(next.text)) })
            PlainButton("Not this", { on(ProjectEvent.NotThis) })
        }
    }
}

@Composable fun Framed(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(Look.colors.surface, RoundedCornerShape(Look.space.cardCorner)).padding(Look.space.l),
    verticalArrangement = Arrangement.spacedBy(Look.space.s), content = content,
)
