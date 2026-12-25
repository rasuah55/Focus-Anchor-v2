package dev.oneapp.app.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Tag
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.data.work.InShort

/**
 * The top of a project's page (P2.1, P2.3): the lines of the tier in their order. Where the next step stands it has its buttons,
 * and each open problem has its own. The tasks that look finished follow.
 */
@Composable fun ProjectTop(
    state: ProjectPage, go: (Route) -> Unit, on: (ProjectEvent) -> Unit,
    /** The timer of this project that is going: it stands where the Next card stood. */
    running: (@Composable () -> Unit)? = null,
    onChange: () -> Unit,
) {
    if (running != null && state.next?.let { n -> state.lines.none { stands(it, n.line) } } != false) running()
    state.ended?.let { ended ->
        Framed {
            Text(ended, style = Look.type.title, color = Look.colors.ink)
            state.project?.endReason?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
            PlainButton("Open it again", { on(ProjectEvent.Reopen) })
        }
        return
    }
    var opened by rememberSaveable { mutableStateOf("") }
    var before = ""
    state.lines.forEach { line ->
        val changes = before.startsWith("Changed since:")
        before = line
        val next = state.next
        val problem = state.problems.firstOrNull { stands(line, "Open problem: ${it.part}") }
        when {
            next != null && stands(line, next.line) -> if (running != null) running() else NextStepCard(next, on, onChange)
            next?.guess != null && line == next.guess -> Unit
            problem != null -> Framed {
                Said(line, state.whole[line])
                PlainButton("Solved", { on(ProjectEvent.Solved(problem)) })
            }
            MORE.matches(line) && (if (changes) state.moreChanges.isNotEmpty() else state.moreProblems.isNotEmpty()) -> {
                val which = if (changes) "changes" else "problems"
                when {
                    which !in opened -> PlainButton(line, { opened += which })
                    changes -> state.moreChanges.forEach { Said(it, null) }
                    else -> state.moreProblems.forEach { p ->
                        Framed {
                            Said("Open problem: ${p.part}", null)
                            PlainButton("Solved", { on(ProjectEvent.Solved(p)) })
                        }
                    }
                }
            }
            line == NO_STEP -> {
                Text(line, style = Look.type.body, color = Look.colors.ink)
                state.newestNote?.let { id -> PlainButton("Read your last note", { go(Route.NoteOf(id)) }) }
            }
            line.startsWith("Last here") -> Text(line, style = Look.type.caption, color = Look.colors.inkMuted)
            else -> Said(line, state.whole[line])
        }
    }
    InShortPart(state.inShort) { on(ProjectEvent.UseAi) }
    state.repo.forEach { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
    if (state.checking) Text("Checking what changed outside…", style = Look.type.caption, color = Look.colors.inkMuted)
    state.unchecked?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
    state.looksFinished.forEach { t ->
        Framed {
            Text("Looks finished: ${t.text}", style = Look.type.body, color = Look.colors.ink)
            PlainButton("Tick it off", { on(ProjectEvent.TickOff(t.id)) })
        }
    }
}

/** A line of the top. One that was cut opens on a tap, and closes on the next. */
@Composable private fun Said(line: String, whole: String?) = key(line) {
    var open by rememberSaveable { mutableStateOf(false) }
    val tap = if (whole == null) Modifier else Modifier.clickable(onClickLabel = if (open) "Close" else "Open") { open = !open }.heightIn(min = Look.space.touch)
    Text(if (open && whole != null) whole else line, tap, style = Look.type.body, color = Look.colors.ink)
}

/** "In short" as AI wrote it, or the button that lets it for a sensitive project. */
@Composable private fun InShortPart(inShort: InShort, onUseAi: () -> Unit) {
    inShort.block?.let { block ->
        Framed {
            Text("In short", style = Look.type.title, color = Look.colors.ink)
            Tag("Written by AI")
            listOfNotNull(block.leftOff.takeIf { it.isNotBlank() }, block.purpose).forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
            block.next?.let {
                Text("Maybe next: $it", style = Look.type.body, color = Look.colors.ink)
                Text("a guess", style = Look.type.caption, color = Look.colors.inkMuted)
            }
        }
    }
    if (inShort.offer) PlainButton("Use AI for this", onUseAi)
}

private const val NO_STEP = "No next step written."
private val MORE = Regex("\\d+ more")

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
