package dev.oneapp.app.ui.following

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.openIntent
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.tasks.DayPickerDialog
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
            FlowRow(Modifier.padding(top = Look.space.s), Arrangement.spacedBy(Look.space.s)) {
                q.answers.forEachIndexed { i, answer -> Chip(answer, { on(PlanEvent.Answer(i)) }, selected = i == 0) }
            }
        }
        Column(Modifier.padding(top = Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            LookForLine(state.lookFor) { i, text -> on(PlanEvent.LookFor(i, text)) }
            PlainLine("Where", state.where)
            if (state.needsKey) {
                val context = LocalContext.current
                Line(WEB_NEEDS_KEY, { context.startActivity(openIntent(context, Route.LogStatus("search"))) })
            }
            ChoiceLine("How often", state.howOften) { on(PlanEvent.Choose(PlanField.HOW_OFTEN, it)) }
            ChoiceLine("How deep", state.howDeep) { on(PlanEvent.Choose(PlanField.HOW_DEEP, it)) }
            var picking by rememberSaveable { mutableStateOf(false) }
            ChoiceLine("For how long", state.forHowLong) { if (it == 2) picking = true else on(PlanEvent.Choose(PlanField.FOR_HOW_LONG, it)) }
            if (picking) DayPickerDialog(onPick = { on(PlanEvent.Until(it)); picking = false }, onDismiss = { picking = false })
            if (state.say) SayLine(state.said) { on(PlanEvent.Say(it)) }
        }
        state.problem?.let { Text(it, Modifier.padding(top = Look.space.l), style = Look.type.body, color = Look.colors.ink) }
        Row(Modifier.padding(top = Look.space.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            MainButton(state.follow, { on(PlanEvent.Follow) })
            PlainButton("Not now", { on(PlanEvent.NotNow) })
        }
    }
}

/** "I'll look for": the sentences the plan looks for, one chip each. Tap one to rewrite it; Done keeps it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun LookForLine(lookFor: List<String>, onChange: (Int, String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(-1) }
    var text by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text("I'll look for", style = Look.type.caption, color = Look.colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            lookFor.forEachIndexed { i, sentence -> Chip(sentence, { editing = i; text = sentence }, selected = i == editing) }
        }
        if (editing in lookFor.indices) OutlinedTextField(
            value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onChange(editing, text); editing = -1 }),
        )
    }
}

/** One sentence that changes a topic I follow, and what it answers. */
@Composable private fun SayLine(said: String?, onSay: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text("Say what to change", style = Look.type.caption, color = Look.colors.inkMuted)
        OutlinedTextField(
            value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth().testTag("say"),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSay(text); text = "" }),
        )
        said?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    }
}

/** A line that says one thing and has no choice in it. */
@Composable private fun PlainLine(label: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text(label, style = Look.type.caption, color = Look.colors.inkMuted)
        Text(text, style = Look.type.body, color = Look.colors.ink)
    }
}

/** A line with the choice in use, filled in. Tap it to see the others; tap one to change. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ChoiceLine(label: String, choice: Choice, onChoose: (Int) -> Unit) {
    var open by rememberSaveable(label) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        Text(label, style = Look.type.caption, color = Look.colors.inkMuted)
        Chip(choice.now, { open = !open })
        if (open) FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            choice.options.forEachIndexed { i, option ->
                Chip(option, { open = false; onChoose(i) }, selected = i == choice.chosen)
            }
        }
    }
}
