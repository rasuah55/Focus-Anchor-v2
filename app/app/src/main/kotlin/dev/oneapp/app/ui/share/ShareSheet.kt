package dev.oneapp.app.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.note.FilingSheet
import dev.oneapp.app.ui.note.FilingState
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.PlaceChip
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.notify.Words
import dev.oneapp.app.ui.theme.Look

/** OFFLINE: the link could be followed, but not now. */
enum class FollowOffer { READY, OFFLINE }

/** Everything the share sheet shows. trouble = something couldn't be saved, and why; lost = the same, found when closing. */
data class ShareState(
    val loading: Boolean = true, val closed: Boolean = false, val trouble: String? = null, val lost: String? = null,
    val filed: String? = null, val about: String? = null, val notices: List<String> = emptyList(), val line: String = "",
    val chips: List<PlaceChip> = emptyList(), val chosen: Set<PlaceChip> = emptySet(), val sensitive: Boolean = false,
    val follow: FollowOffer? = null, val followWhy: String? = null, val followed: String? = null, val filing: FilingState? = null,
    /** "4 January": the link was saved then, and no second note was made. */
    val savedOn: String? = null, val undone: Boolean = false,
    /** Set on closing by "Open it": the note to show. */
    val opened: String? = null,
    val made: MadeTask? = null,
    /** What "Look into it" said. */
    val looked: String? = null,
    /** Filed under something sensitive. */
    val inSensitive: Boolean = false,
    val mode: ShareMode = ShareMode.SHARED,
    /** The empty window of "New note" or "New task", with nothing saved yet. */
    val fresh: Boolean = false,
    /** A copy is being brought back: what I send is saved once it's in. */
    val waiting: Boolean = false,
)

sealed interface ShareEvent {
    data class Line(val text: String) : ShareEvent
    /** Any finger on the sheet: it no longer closes by itself. */
    data object Touched : ShareEvent
    data class Place(val place: PlaceChip) : ShareEvent
    data object Somewhere : ShareEvent
    /** Something done in "Where does this belong?". */
    data class Filing(val event: NoteEvent) : ShareEvent
    data class Sensitive(val on: Boolean) : ShareEvent
    data object Follow : ShareEvent
    data object Undo : ShareEvent
    data object OpenIt : ShareEvent
    data object MakeTask : ShareEvent
    /** A day for the task made here. */
    data class Day(val day: String) : ShareEvent
    data object LookUp : ShareEvent
    data object Save : ShareEvent
    /** What I had copied, read when I tapped Paste. */
    data class Paste(val text: String) : ShareEvent
    /** Swiped away, Back, the time ran out, or the app was left. */
    data object Close : ShareEvent
}

/** The sheet after sharing. Swiping it away keeps the note and the line. */
@Composable fun ShareSheet(state: ShareState, on: (ShareEvent) -> Unit) {
    if (state.closed || state.loading && !state.waiting) return
    Sheet(onDismiss = { on(ShareEvent.Close) }) { ShareContent(state, on) }
    state.filing?.let { filing -> FilingSheet(filing) { on(ShareEvent.Filing(it)) } }
}

/** The sheet's words and fields, without the sheet around them (so a picture can show them). */
@Composable fun ShareContent(state: ShareState, on: (ShareEvent) -> Unit) {
    val touches = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            on(ShareEvent.Touched)
        }
    }
    Column(touches.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        if (state.waiting) Text(Words.WAITS, style = Look.type.body, color = Look.colors.ink)
        if (state.loading) return@Column
        if (state.fresh) {
            NewForm(state, on)
            return@Column
        }
        val task = state.mode == ShareMode.NEW_TASK
        val old = state.savedOn?.let { "You saved this on $it." }
        val ended = state.trouble ?: state.followed ?: "Taken back.".takeIf { state.undone }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
            Text(ended ?: old ?: if (task) "It's a task." else "Saved", Modifier.weight(1f).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
            if (ended == null && old == null && !task) PlainButton("Undo", { on(ShareEvent.Undo) })
        }
        if (ended != null) return@Column
        if (task) {
            state.made?.let { DayChips(it, on) }
            return@Column
        }
        if (old != null) {
            PlainButton("Open it", { on(ShareEvent.OpenIt) })
            LineField(state, on)
            return@Column
        }
        state.filed?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        state.notices.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
        state.about?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted, maxLines = 3) }
        LineField(state, on)
        Places(state, on)
        Then(state, on)
        Follow(state, on)
        Column {
            Row(Modifier.fillMaxWidth().toggleable(state.sensitive, role = Role.Switch) { on(ShareEvent.Sensitive(it)) }.heightIn(min = Look.space.row),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Sensitive", style = Look.type.body, color = Look.colors.ink)
                Switch(state.sensitive, null)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Look.colors.divider))
        }
    }
}

@Composable private fun LineField(state: ShareState, on: (ShareEvent) -> Unit) =
    OutlinedTextField(state.line, { on(ShareEvent.Line(it)) }, Modifier.fillMaxWidth(), placeholder = { Text("Add a line about it") })

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Places(state: ShareState, on: (ShareEvent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
        state.chips.forEach { place -> Chip(place.title, { on(ShareEvent.Place(place)) }, selected = place in state.chosen) }
        Chip("Somewhere else", { on(ShareEvent.Somewhere) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DayChips(made: MadeTask, on: (ShareEvent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
        made.days.forEach { day -> Chip(day.label, { on(ShareEvent.Day(day.day)) }, selected = day.day == made.chosen) }
    }
}

/** The empty window (K1.3), ready to type into. Paste shows while there is text to paste; it is read only on the tap. */
@Composable private fun NewForm(state: ShareState, on: (ShareEvent) -> Unit) {
    val task = state.mode == ShareMode.NEW_TASK
    val focus = remember { FocusRequester() }
    val focused = LocalWindowInfo.current.isWindowFocused
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    // The keyboard comes, and what is copied can be asked about, only once this window has the focus.
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        focus.requestFocus()
        keyboard?.show()
        copied = clipboard.hasText()
    }
    Text(state.trouble ?: if (task) "New task" else "New note", Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
    OutlinedTextField(state.line, { on(ShareEvent.Line(it)) }, Modifier.fillMaxWidth().focusRequester(focus),
        placeholder = { Text(if (task) "What do you want to do?" else "What do you want to keep?") })
    Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l), verticalAlignment = Alignment.CenterVertically) {
        MainButton("Save", { on(ShareEvent.Save) })
        if (copied) PlainButton("Paste", { clipboard.getText()?.let { on(ShareEvent.Paste(it.text)) } })
    }
}

/** What to do with it (K1.2): a task, or a quick look. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Then(state: ShareState, on: (ShareEvent) -> Unit) {
    // A photo without words has no line to make anything of.
    if (state.about == null && state.line.isBlank()) return
    val look = !state.sensitive && !state.inSensitive && state.looked == null
    state.made?.let { made ->
        Text("It's a task.", style = Look.type.body, color = Look.colors.ink)
        DayChips(made, on)
    }
    state.looked?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    if (state.made != null && !look) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
        if (state.made == null) Chip("Make it a task", { on(ShareEvent.MakeTask) })
        if (look) Chip("Look into it", { on(ShareEvent.LookUp) })
    }
}

@Composable private fun Follow(state: ShareState, on: (ShareEvent) -> Unit) {
    state.followWhy?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
    when (state.follow) {
        FollowOffer.READY -> PlainButton("Follow it instead", { on(ShareEvent.Follow) })
        FollowOffer.OFFLINE -> Text("Needs a connection", style = Look.type.label, color = Look.colors.inkMuted)
        null -> Unit
    }
}
