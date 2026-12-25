package dev.oneapp.app.ui.growth

import dev.oneapp.app.ui.parts.underRule
import dev.oneapp.app.ui.parts.Choice
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** One subject's questions, one at a time, and its settings under More. Holds no logic: it sends events. */
@Composable fun StudyScreen(state: StudyScreenState, on: (StudyEvent) -> Unit) {
    var moreOpen by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text(state.title, Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            when {
                state.noSources -> item(key = "none") { Empty("Questions appear once there's something to ask about.") }
                state.question != null -> item(key = "question") { QuestionBlock(state.question, on) }
                state.finished -> item(key = "done") { Empty("That's all for today.") }
            }
            item(key = "on") {
                Row(Modifier.fillMaxWidth().underRule().toggleable(value = state.on, role = Role.Switch) { on(StudyEvent.SetOn(it)) }.heightIn(min = Look.space.row), verticalAlignment = Alignment.CenterVertically) {
                    Text("On", Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                    Switch(checked = state.on, onCheckedChange = null)
                }
            }
            item(key = "per-day") {
                Row(Modifier.fillMaxWidth().underRule().heightIn(min = Look.space.row), horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
                    Text("Questions a day", Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                    PlainButton("−", { on(StudyEvent.SetPerDay((state.perDay - 1).coerceAtLeast(1))) }, Modifier.semantics { contentDescription = "Less: Questions a day" })
                    Text("${state.perDay}", style = Look.type.label, color = Look.colors.ink)
                    PlainButton("+", { on(StudyEvent.SetPerDay((state.perDay + 1).coerceAtMost(MOST_A_DAY))) }, Modifier.semantics { contentDescription = "More: Questions a day" })
                }
            }
            item(key = "remind") { Column(Modifier.underRule()) { RemindRow(state.remindAt) { on(StudyEvent.Remind(it)) } } }
            item(key = "more") { Line("More", { moreOpen = !moreOpen }, open = moreOpen) }
            if (moreOpen) item(key = "settings") { SettingRows(state.settings, { on(StudyEvent.Change(it)) }) }
            item(key = "delete") { PlainButton("Delete", { on(StudyEvent.Delete) }) }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(StudyEvent.Undo) } }) }
        }
    }
}

/** The question, its four choices with a circle each, then the verdict, the explanation and where it came from. Hard and Easy only after a right answer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun QuestionBlock(q: StudyQuestion, on: (StudyEvent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Text(q.text, style = Look.type.reading, color = Look.colors.ink)
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            q.choices.forEachIndexed { i, choice ->
                Row(
                    Modifier.fillMaxWidth().underRule().selectable(selected = i == q.chosen, enabled = q.chosen == null, role = Role.RadioButton) { on(StudyEvent.Choose(i)) }
                        .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
                    horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Choice(picked = i == q.chosen, right = q.chosen != null && choice == q.answer)
                    Text(choice, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                }
            }
        }
        if (q.right != null) {
            Text(if (q.right == true) "Right." else "The answer: ${q.answer}.", style = Look.type.title, color = Look.colors.ink)
            q.explain?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
            q.from?.let { from ->
                val route = q.fromRoute
                if (route != null) Line(from, { on(StudyEvent.Open(route)) }) else Age(from)
            }
            if (q.right == true) {
                Row(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                    Chip("Hard", { on(StudyEvent.Hard) })
                    Chip("Easy", { on(StudyEvent.Easy) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
                MainButton("Next", { on(StudyEvent.Next) })
                PlainButton("Not this one", { on(StudyEvent.NotThis) }, Modifier.align(Alignment.CenterVertically))
            }
        }
    }
}

private const val MOST_A_DAY = 10
