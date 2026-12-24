package dev.oneapp.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.core.model.Kind
import dev.oneapp.app.ui.parts.Notice
import dev.oneapp.app.ui.routeTo
import dev.oneapp.app.ui.theme.Look

/**
 * Today (07-screens, "Today: what matters right now?"). Top to bottom: the first line, the one notice, a running timer, a question,
 * then the blocks in the order of today.blocks. The Next card is not drawn here: next is its slot, given startFilled = true
 * when no question and no timer sit above it, so the one filled button is its own.
 */
@Composable fun TodayScreen(state: TodayState, on: (TodayEvent) -> Unit, go: (Route) -> Unit, next: @Composable (startFilled: Boolean) -> Unit = {}) {
    var openCard by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    val hold = { sheet = true }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding().verticalScroll(if (state.loading) rememberScrollState() else scroll).padding(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.m),
    ) {
        if (state.loading) return@Column
        FirstLine(state.title, hold) { go(Route.LogStatus()) }
        if (!state.catchUp) state.notice?.let { n -> Notice(n.text, { go(Route.LogStatus(n.part)) }) }
        if (state.firstDay) FirstDay(state, go, on)
        state.timers.forEach { TimerCard(it, on) }
        state.question?.let { QuestionCard(it, filled = questionFilled(state), on, go) }
        state.rung.forEach { RungCard(it, on) }
        state.stillWorking?.let { StillWorkingCard(it, on) }
        state.checkBacks.forEach { CheckBackCard(it, on, go) }
        if (state.catchUp) {
            state.digest?.let { d -> CatchUp(d, openCard, { key -> openCard = if (openCard == key) null else key }, go) }
        } else {
            state.blocks.forEach { block ->
                when (block) {
                    "next" -> NextBlock(state, go, hold, next)
                    "digest" -> state.digest?.let { DigestBlock(it, openCard, { id -> openCard = if (openCard == id) null else id }, go, hold) }
                    "resume" -> state.resume?.let { r ->
                        BlockName("Pick up again", hold)
                        Card(r.title, open = null, onTap = { go(Route.ProjectOf(r.id)) }, line = r.leftOff?.let { "Left off: $it" }, muted = r.nextStep?.let { "Next: $it" })
                    }
                }
            }
        }
    }
    state.undo?.let { u ->
        Box(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) { UndoLine(u.line, u.logId?.let { { on(TodayEvent.Undo) } }) }
    }
    }
    if (sheet) BlocksSheet(state, on) { sheet = false }
}

/** The first day's button is the filled one; under a running timer nothing is. */
private fun questionFilled(state: TodayState): Boolean = state.timers.isEmpty() && !state.addSomething && state.lookNow?.online != true

/** Two or three buttons (S1.5). A slipping task's first two lead to the task, where its steps and days are chosen. */
@Composable private fun QuestionCard(q: QuestionView, filled: Boolean, on: (TodayEvent) -> Unit, go: (Route) -> Unit) {
    fun open() { q.taskId?.let { go(Route.OneThing(Kind.TASK, it)) } }
    val slipping = q.answers.third != null
    Question(
        q.title, q.why, yes = q.answers.yes, no = q.answers.no, third = q.answers.third, yesFilled = filled,
        onYes = { on(TodayEvent.Answer(q.id, !slipping)); if (slipping) open() },
        onNo = { on(TodayEvent.Answer(q.id, false)); if (slipping) open() },
        onThird = { on(TodayEvent.Answer(q.id, true)) },
    )
}

/** A block's name. Holding it, like holding the first line, opens the sheet that moves and hides blocks. */
@Composable private fun BlockName(text: String, onHold: () -> Unit) {
    Text(text, Modifier.combinedClickable(onClick = { }, onLongClickLabel = "Change what's shown", onLongClick = onHold),
        style = Look.type.label, color = Look.colors.inkMuted)
}

/** The first line: the standing line in the display type, with a muted arrow at its end that opens Log and status. */
@Composable private fun FirstLine(text: String, onHold: () -> Unit, onTap: () -> Unit) {
    Text(
        buildAnnotatedString { append(text); append(" "); withStyle(SpanStyle(color = Look.colors.inkMuted)) { append("›") } },
        Modifier.fillMaxWidth().semantics { heading() }.combinedClickable(role = Role.Button, onClickLabel = "Open Log and status", onClick = onTap,
            onLongClickLabel = "Change what's shown", onLongClick = onHold),
        style = Look.type.display, color = Look.colors.ink,
    )
}

/** The first day: the one button that starts the app. Look now is there once a topic is active. */
@Composable private fun FirstDay(state: TodayState, go: (Route) -> Unit, on: (TodayEvent) -> Unit) {
    if (state.addSomething) MainButton("Add something to follow", onTap = { go(Route.Following) })
    state.lookNow?.let { look -> MainButton(look.label, onTap = { on(TodayEvent.LookNow) }) }
}

/** The running timer takes the place of Next: what I'm doing, the time left under it, and Pause or Resume and Stop (both plain). */
@Composable internal fun TimerCard(t: TimerView, on: (TodayEvent) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.xs),
    ) {
        Text(t.label, style = Look.type.title, color = Look.colors.ink)
        if (t.muted.isNotEmpty()) Text(t.muted, style = Look.type.body, color = Look.colors.inkMuted)
        Row(Modifier.padding(top = Look.space.s), horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            if (t.paused) PlainButton("Resume", { on(TodayEvent.Resume(t.id)) }) else PlainButton("Pause", { on(TodayEvent.Pause(t.id)) })
            PlainButton("Stop", { on(TodayEvent.Stop(t.id)) })
        }
    }
}

/** Under Next, muted: All tasks. The Next card's slot sits above it, and is empty while a timer runs. */
@Composable private fun NextBlock(state: TodayState, go: (Route) -> Unit, onHold: () -> Unit, next: @Composable (startFilled: Boolean) -> Unit) {
    if (state.firstDay) return   // the first day has its one button, and no list yet
    if (state.timers.isEmpty()) next(state.question == null)
    Text(
        "All tasks", Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onClick = { go(Route.Tasks) },
            onLongClickLabel = "Change what's shown", onLongClick = onHold).padding(vertical = Look.space.s),
        style = Look.type.body, color = Look.colors.inkMuted,
    )
}

/** Today's digest: a heading that holds the block sheet on a long press, then the top cards and one line per section. */
@Composable private fun DigestBlock(d: DigestView, openCard: String?, onCard: (String) -> Unit, go: (Route) -> Unit, onHold: () -> Unit) {
    BlockName("Today's digest", onHold)
    if (d.stale) Text("Today's will be ready in a few minutes.", style = Look.type.caption, color = Look.colors.inkMuted)
    if (d.quiet) Text("A quiet day. Nothing new worth your time.", style = Look.type.reading, color = Look.colors.ink)
    d.top.forEach { e -> EntryCard(e, open = openCard == "${d.day}:${e.id}", onTap = { onCard("${d.day}:${e.id}") }, go = go) }
    d.parts.forEach { p -> Line(p.title, { go(Route.DigestOf(d.day)) }, end = p.count.toString()) }
    Line("Open the digest", { go(Route.DigestOf(d.day)) })
}

/** After days away: the catch-up in place of blocks 1 to 4, and its last line. */
@Composable private fun CatchUp(d: DigestView, openCard: String?, onCard: (String) -> Unit, go: (Route) -> Unit) {
    d.top.forEach { e -> EntryCard(e, open = openCard == "${d.day}:${e.id}", onTap = { onCard("${d.day}:${e.id}") }, go = go) }
    d.parts.forEach { p -> Line(p.title, { go(Route.DigestOf(d.day)) }, end = p.count.toString()) }
    Text("That's all. Today's digest will be here tomorrow morning.", style = Look.type.reading, color = Look.colors.ink)
}

/** A digest card: the line, why it is here; opened in place, where its one button leads to the thing. */
@Composable private fun EntryCard(e: EntryView, open: Boolean, onTap: () -> Unit, go: (Route) -> Unit) {
    Card(e.line, open, onTap, muted = e.why, inside = { PlainButton("Open", { go(routeTo(e.kind, e.id)) }) })
}

/** Blocks on Today: up and down, and a switch that shows or hides each. Swiping it away changes nothing. */
@Composable private fun BlocksSheet(state: TodayState, on: (TodayEvent) -> Unit, onDismiss: () -> Unit) {
    val rows = state.blocks.filter { it in BLOCK_NAMES } + TODAY_BLOCKS.filter { it !in state.blocks }
    Sheet(onDismiss) {
        Text("Blocks on Today", Modifier.padding(vertical = Look.space.m).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        rows.forEachIndexed { i, key ->
            // The name and its switch on one row, Up and Down under it: at 200% they don't fit side by side.
            Row(
                Modifier.fillMaxWidth().toggleable(value = key in state.blocks, role = Role.Switch) { on(TodayEvent.SetBlocks(visible(rows, state.blocks.toggled(key)))) }
                    .heightIn(min = Look.space.touch),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.s),
            ) {
                Text(BLOCK_NAMES.getValue(key), Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                Switch(checked = key in state.blocks, onCheckedChange = null)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
                if (i > 0) PlainButton("Up", { on(TodayEvent.SetBlocks(visible(rows.swap(i, i - 1), state.blocks))) })
                if (i < rows.size - 1) PlainButton("Down", { on(TodayEvent.SetBlocks(visible(rows.swap(i, i + 1), state.blocks))) })
            }
        }
    }
}

private fun List<String>.toggled(key: String): List<String> = if (key in this) this - key else this + key

private val BLOCK_NAMES = mapOf("next" to "Next", "digest" to "Today's digest", "resume" to "Pick up again")

private fun List<String>.swap(a: Int, b: Int): List<String> = toMutableList().also { it[a] = this[b]; it[b] = this[a] }

/** The order to save: the rows in their order, kept to the blocks that are shown. */
private fun visible(rows: List<String>, shown: List<String>): List<String> = rows.filter { it in shown }
