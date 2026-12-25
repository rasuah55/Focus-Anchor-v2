package dev.oneapp.app.ui.opps

import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.parts.RemindAsk
import dev.oneapp.app.ui.parts.CheckBackAsk
import dev.oneapp.core.model.Kind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import dev.oneapp.app.ui.parts.CalendarOut
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.PUT_IN_CALENDAR
import dev.oneapp.app.ui.parts.calendarThere
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.OppState

/** The reasons under "Why not?", in the order shown. */
val NOT_FOR_ME_REASONS: List<String> = listOf("Wrong subject", "Can't go", "Pays too little", "Not my level", "Just not for me")

/**
 * One opportunity. Closed: title, pay or place, close date, what I qualify for. Open: what it is, what's asked, what's needed, the buttons for its
 * state and my own lines. "Not for me" asks why first. The card changes nothing itself: each tap is an OppEvent.
 */
@Composable fun OppCard(
    item: OppItem, open: Boolean, onTap: () -> Unit, on: (OppEvent) -> Unit, modifier: Modifier = Modifier,
    onDontShow: (() -> Unit)? = null,     // where findings are listed: "Don't show this again", which is Not for me without the question why
) {
    var asking by rememberSaveable(item.id) { mutableStateOf(false) }
    var more by rememberSaveable(item.id) { mutableStateOf(false) }
    var calendar by rememberSaveable(item.id) { mutableStateOf(false) }
    var reminding by rememberSaveable(item.id) { mutableStateOf(false) }
    var checking by rememberSaveable(item.id) { mutableStateOf(false) }
    val canPut = item.calendar != null && calendarThere()
    Card(item.title, open, onTap, modifier = modifier, line = item.line, muted = item.muted, urgent = item.urgent, inside = {
        Reminded(Kind.FINDING, item.id)
        item.what?.let { Body(it) }
        item.facts.forEach { Body(it) }
        if (item.quotes.isNotEmpty()) Column { item.quotes.forEach { q -> Line("${q.words}\n${q.site}", { on(OppEvent.OpenPage(q.url)) }) } }
        if (item.asked.isNotEmpty()) {
            Heading("What's asked")
            item.asked.forEach { asked ->
                Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
                    Body(asked.line)
                    asked.why?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
                }
            }
        }
        if (item.needed.isNotEmpty()) {
            Heading("What's needed")
            Column { item.needed.forEach { Body(it) } }
        }
        item.missing?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
        Buttons(item, on, onMore = { more = true }) { asking = true }
        item.mine.forEach { Body(it) }
        AddLine(item.id, on)
    })
    if (more) {
        Sheet(onDismiss = { more = false }) {
            Line("Remind me", { more = false; reminding = true })
            Line("Check back", { more = false; checking = true })
            Line("Make it a project", { more = false; on(OppEvent.MakeProject(item.id, item.title)) }, leads = false)
            Line("Make it a goal", { more = false; on(OppEvent.MakeGoal(item.id, item.title)) }, leads = false)
            // Following is of the site it is from; without an address there is none.
            item.url?.let { url -> Line("Follow this", { more = false; on(OppEvent.Follow(url)) }, leads = false) }
            if (canPut) Line(PUT_IN_CALENDAR, { more = false; calendar = true }, leads = false)
            if (onDontShow != null && item.state != OppState.NOT_FOR_ME) Line("Don't show this again", { more = false; onDontShow() }, leads = false)
        }
    }
    if (reminding) RemindAsk(Kind.FINDING, item.id, item.title) { reminding = false }
    if (checking) CheckBackAsk(Kind.FINDING, item.id, item.title) { checking = false }
    item.calendar?.takeIf { calendar }?.let { CalendarOut(it) { calendar = false } }
    if (asking) {
        Sheet(onDismiss = { asking = false }) {
            Text("Why not?", style = Look.type.title, color = Look.colors.ink)
            NOT_FOR_ME_REASONS.forEach { reason ->
                PlainButton(reason, { asking = false; on(OppEvent.Set(item.id, OppState.NOT_FOR_ME, reason)) })
            }
        }
    }
}

@Composable private fun Body(text: String) = Text(text, style = Look.type.body, color = Look.colors.ink)

@Composable private fun Heading(text: String) = Text(text, style = Look.type.label, color = Look.colors.inkMuted)

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Buttons(item: OppItem, on: (OppEvent) -> Unit, onMore: () -> Unit, onNotForMe: () -> Unit) {
    fun set(state: OppState) = on(OppEvent.Set(item.id, state))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        when (item.state) {
            OppState.NEW -> {
                MainButton("Interested", { set(OppState.INTERESTED) })
                PlainButton("Not for me", onNotForMe)
            }
            OppState.INTERESTED -> {
                MainButton("I'm on it", { set(OppState.IN_PROGRESS) })
                PlainButton("Not for me", onNotForMe)
            }
            OppState.IN_PROGRESS -> {
                MainButton("Done", { set(OppState.DONE) })
                PlainButton("Not for me", onNotForMe)
            }
            OppState.DONE, OppState.CLOSED, OppState.NOT_FOR_ME -> {
                if (item.wasOn) MainButton("Done", { set(OppState.DONE) })
                PlainButton("Bring it back", { set(OppState.NEW) })
            }
        }
        item.url?.let { url -> PlainButton("Open the page", { on(OppEvent.OpenPage(url)) }) }
        PlainButton("More", onMore)
    }
}

/** "Add a line" turns into a field; the keyboard's Done saves it. */
@Composable private fun AddLine(id: String, on: (OppEvent) -> Unit) {
    var adding by rememberSaveable(id) { mutableStateOf(false) }
    var draft by rememberSaveable(id) { mutableStateOf("") }
    if (!adding) {
        PlainButton("Add a line", { adding = true })
    } else {
        OutlinedTextField(
            value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Add a line", style = Look.type.body, color = Look.colors.inkMuted) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (draft.isNotBlank()) { on(OppEvent.AddLine(id, draft.trim())); draft = ""; adding = false }
            }),
        )
    }
}
