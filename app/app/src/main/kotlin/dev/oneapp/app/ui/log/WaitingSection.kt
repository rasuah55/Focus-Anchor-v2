package dev.oneapp.app.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Answers
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/** The questions that wait for a yes: the shown groups, then the rest behind "N more". Nothing shows when none wait. */
@Composable fun WaitingSection(state: WaitingState, on: (LogEvent) -> Unit) {
    if (state.shown.isEmpty()) return
    var more by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Text("Waiting for a yes", Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
        state.shown.forEach { Group(it, on) }
        if (state.folded.isNotEmpty()) {
            Line("${state.folded.size} more", { more = !more }, open = more)
            if (more) state.folded.forEach { Group(it, on) }
        }
    }
}

/** One question: its words with Yes and No. Several of a kind: a list that opens, each with its own Yes and No, and Yes to all (never for a delete). */
@Composable private fun Group(group: WaitingGroupView, on: (LogEvent) -> Unit) {
    if (group.items.size == 1) {
        val item = group.items[0]
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Text(group.headline, style = Look.type.body, color = Look.colors.ink)
            item.why?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
            Buttons(group, item, on)
        }
        return
    }
    var open by rememberSaveable(group.headline) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        Line(group.headline, { open = !open }, open = open)
        if (open) group.items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                Text(item.title, style = Look.type.body, color = Look.colors.ink)
                item.why?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
                Buttons(group, item, on)
            }
        }
        if (open && group.yesToAll) MainButton("Yes to all", { on(LogEvent.Answer(group.items.map { it.id }, yes = true)) })
    }
}

/** The item's own words. A slipping task has three: the first two answer no and go on at the task, the third lets it go. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Buttons(group: WaitingGroupView, item: WaitingItem, on: (LogEvent) -> Unit) {
    val words = item.answers ?: Answers(group.yes, group.no)
    fun answer(yes: Boolean) = on(LogEvent.Answer(listOf(item.id), yes))
    fun atTheTask() {
        answer(false)
        item.taskId?.let { on(LogEvent.OpenTask(it)) }
    }
    val slipping = words.third != null
    FlowRow {
        PlainButton(words.yes, { if (slipping) atTheTask() else answer(true) })
        PlainButton(words.no, { if (slipping) atTheTask() else answer(false) })
        words.third?.let { PlainButton(it, { answer(true) }) }
    }
}
