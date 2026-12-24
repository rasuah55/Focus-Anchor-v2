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
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/** OFFLINE: the link could be followed, but not now. */
enum class FollowOffer { READY, OFFLINE }

/** Everything the share sheet shows. trouble = something couldn't be saved, and why; lost = the same, found when closing. */
data class ShareState(
    val loading: Boolean = true, val closed: Boolean = false, val trouble: String? = null, val lost: String? = null,
    val filed: String? = null, val about: String? = null, val notices: List<String> = emptyList(), val line: String = "",
    val chips: List<PlaceChip> = emptyList(), val chosen: Set<PlaceChip> = emptySet(), val sensitive: Boolean = false,
    val follow: FollowOffer? = null, val followWhy: String? = null, val followed: String? = null, val filing: FilingState? = null,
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
    /** Swiped away, Back, the time ran out, or the app was left. */
    data object Close : ShareEvent
}

/** The sheet after sharing. Swiping it away keeps the note and the line. */
@Composable fun ShareSheet(state: ShareState, on: (ShareEvent) -> Unit) {
    if (state.loading || state.closed) return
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
        val title = state.trouble ?: state.followed ?: "Saved"
        Text(title, Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        if (state.trouble != null || state.followed != null) return@Column
        state.filed?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        state.notices.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
        state.about?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted, maxLines = 3) }
        OutlinedTextField(state.line, { on(ShareEvent.Line(it)) }, Modifier.fillMaxWidth(), placeholder = { Text("Add a line about it") })
        Places(state, on)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Places(state: ShareState, on: (ShareEvent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        state.chips.forEach { place -> Chip(place.title, { on(ShareEvent.Place(place)) }, selected = place in state.chosen) }
        Chip("Somewhere else", { on(ShareEvent.Somewhere) })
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
