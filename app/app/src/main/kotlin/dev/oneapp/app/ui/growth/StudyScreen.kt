package dev.oneapp.app.ui.growth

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
            item(key = "on") { Line("On", { on(StudyEvent.SetOn(!state.on)) }, end = if (state.on) "On" else "Off", leads = false) }
            item(key = "per-day") { Line("Questions a day", { on(StudyEvent.SetPerDay(state.perDay % 10 + 1)) }, end = "${state.perDay}", leads = false) }
            item(key = "remind") { RemindRow(state.remindAt) { on(StudyEvent.Remind(it)) } }
            item(key = "more") { Line("More", { moreOpen = !moreOpen }, open = moreOpen) }
            if (moreOpen) item(key = "settings") { SettingRows(state.settings, { on(StudyEvent.Change(it)) }) }
            item(key = "delete") { PlainButton("Delete", { on(StudyEvent.Delete) }) }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(StudyEvent.Undo) } }) }
        }
    }
}

/** The question: four choices, then the verdict, the explanation and where it came from. Hard and Easy only after a right answer. */
@Composable private fun QuestionBlock(q: StudyQuestion, on: (StudyEvent) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s),
    ) {
        Text(q.text, style = Look.type.title, color = Look.colors.ink)
        q.choices.forEachIndexed { i, choice ->
            if (q.chosen == null) Line(choice, { on(StudyEvent.Choose(i)) }, leads = false)
            else Text(choice, style = Look.type.body, color = if (i == q.chosen) Look.colors.ink else Look.colors.inkMuted)
        }
        if (q.right != null) {
            Text(if (q.right == true) "Right." else "The answer: ${q.answer}.", style = Look.type.label, color = Look.colors.ink)
        }
        if (q.right != null) {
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
            MainButton("Next", { on(StudyEvent.Next) })
            PlainButton("Not this one", { on(StudyEvent.NotThis) })
        }
    }
}
