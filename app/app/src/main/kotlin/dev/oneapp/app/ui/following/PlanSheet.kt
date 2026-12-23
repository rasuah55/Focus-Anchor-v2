package dev.oneapp.app.ui.following

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/** The plan sheet from "Follow something new": the title, one question if one waits, five lines and the two buttons. Holds no logic. */
@Composable fun PlanSheet(state: PlanState, on: (PlanEvent) -> Unit) {
    if (state.closed) return
    Sheet(onDismiss = { on(PlanEvent.NotNow) }) {
        Text(state.title, Modifier.padding(top = Look.space.s).semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        state.question?.let { q ->
            Text(q.text, Modifier.padding(top = Look.space.l), style = Look.type.body, color = Look.colors.ink)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
                q.answers.forEachIndexed { i, answer -> Chip(answer, { on(PlanEvent.Answer(i)) }, selected = i == 0) }
            }
        }
        Column(Modifier.padding(top = Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            LookForLine(state.lookFor)
            PlainLine("Where", state.where)
            ChoiceLine("How often", state.howOften) { on(PlanEvent.Choose(PlanField.HOW_OFTEN, it)) }
            ChoiceLine("How deep", state.howDeep) { on(PlanEvent.Choose(PlanField.HOW_DEEP, it)) }
            ChoiceLine("For how long", state.forHowLong) { on(PlanEvent.Choose(PlanField.FOR_HOW_LONG, it)) }
        }
        Row(Modifier.padding(top = Look.space.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            MainButton("Follow this", { on(PlanEvent.Follow) })
            PlainButton("Not now", { on(PlanEvent.NotNow) })
        }
    }
}

/** "I'll look for": the sentences the plan looks for, one chip each. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun LookForLine(lookFor: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text("I'll look for", style = Look.type.caption, color = Look.colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            lookFor.forEach { Chip(it, {}) }
        }
    }
}

/** A line that says one thing and has no choice in it. */
@Composable private fun PlainLine(label: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text(label, style = Look.type.caption, color = Look.colors.inkMuted)
        Chip(text, {})
    }
}

/** A line with the choice in use, filled in. Tap it to see the others; tap one to change. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ChoiceLine(label: String, choice: Choice, onChoose: (Int) -> Unit) {
    var open by rememberSaveable(label) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text(label, style = Look.type.caption, color = Look.colors.inkMuted)
        Chip(choice.now, { open = !open })
        if (open) FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            choice.options.forEachIndexed { i, option ->
                Chip(option, { open = false; onChoose(i) }, selected = i == choice.chosen)
            }
        }
    }
}
