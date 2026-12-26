package dev.oneapp.app.ui.box

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.log.LogEvent
import dev.oneapp.app.ui.log.ProjectDeleteSheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.assistant.LineKind

/** The box: what came of my line above, the line itself at the bottom with the keyboard up. deleted = "Recently deleted", for "bring back …". */
@Composable fun BoxScreen(
    state: BoxState, on: (BoxEvent) -> Unit, ideas: @Composable (List<String>) -> Unit = {}, deleted: @Composable (String) -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(Look.colors.bg).padding(horizontal = Look.space.side)) {
        val scroll = rememberScrollState()
        // Results and checks start at the thumb; an answer starts with its first line.
        val fromBottom = state.card !is BoxCard.Answer
        LaunchedEffect(state.found, state.card) { scroll.scrollTo(0) }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll, reverseScrolling = fromBottom).padding(vertical = Look.space.s),
                verticalArrangement = Arrangement.spacedBy(Look.space.m)) { Above(state, on, deleted, ideas) }
        }
        Below(state, on)
    }
    // "delete photo book": the sheet its own page has. Nothing is gone before its "Delete".
    ProjectDeleteSheet(state.delete) {
        when (it) {
            is LogEvent.SetDeleteNotes -> on(BoxEvent.SetDeleteNotes(it.on))
            LogEvent.ConfirmDeleteProject -> on(BoxEvent.ConfirmDelete)
            LogEvent.CancelDeleteProject -> on(BoxEvent.CancelDelete)
            else -> Unit
        }
    }
}

@Composable private fun Above(
    state: BoxState, on: (BoxEvent) -> Unit, deleted: @Composable (String) -> Unit, ideas: @Composable (List<String>) -> Unit,
) {
    val card = state.card
    val empty = state.line.isBlank() && state.photos.isEmpty()
    if (!empty || card is BoxCard.Cant) FoundList(state.found, on, state.total)
    if (state.nothing) NothingFound(on)
    when {
        card != null && (empty || card is BoxCard.Cant) -> CardOf(card, state.connected, on, deleted, ideas)
        empty && state.earlier != null && !state.menu -> EarlierList(state.earlier, state.moreEarlier, on)
    }
}

/** From the top: what just happened, the things + adds, the pictures, the chips, the line. */
@Composable private fun Below(state: BoxState, on: (BoxEvent) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(BoxEvent.Undo) } }) }
        if (state.menu) Column {
            if (state.photos.isEmpty()) Adding.entries.forEach { what -> MenuLine(what.word) { on(BoxEvent.Add(what)) } }
            MenuLine("Take a photo") { on(BoxEvent.TakePhoto) }
            MenuLine("Choose photos") { on(BoxEvent.ChoosePhotos) }
        }
        if (state.photos.isNotEmpty()) Pictures(state.photos, on)
        Chips(state, on)
        Field(state, on)
    }
}

@Composable private fun MenuLine(text: String, onTap: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap)) {
        Box(Modifier.heightIn(min = Look.space.row), contentAlignment = Alignment.CenterStart) { Text(text, style = Look.type.body, color = Look.colors.ink) }
        HorizontalDivider(color = Look.colors.divider)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Pictures(photos: List<BoxPhoto>, on: (BoxEvent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        photos.forEachIndexed { i, photo ->
            val shape = RoundedCornerShape(Look.space.chipCorner)
            Box(
                Modifier.size(72.dp).clip(shape).border(1.dp, Look.colors.outline, shape).clickable(role = Role.Button) { on(BoxEvent.RemovePhoto(photo.name)) }
                    .semantics { contentDescription = "Remove photo ${i + 1}" },
                contentAlignment = Alignment.Center,
            ) {
                val picture = photo.picture
                if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Text("Photo", style = Look.type.caption, color = Look.colors.inkMuted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Chips(state: BoxState, on: (BoxEvent) -> Unit) {
    val adding = state.adding?.takeIf { state.photos.isEmpty() }
    val kind = state.kind ?: if (adding != null) LineKind.NOTE else return
    val place = state.place
    val day = state.day
    if (place != null || day != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        if (place != null) Told(place)
        if (day != null) Told(day)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
        // What I picked under + stays until I tap it away. Photos are a note, whatever I type with them.
        if (adding != null) Chip("New ${adding.word.lowercase()}  ×", { on(BoxEvent.Add(null)) }, selected = true)
        else if (state.kindsOpen) LineKind.entries.forEach { Chip(it.word(), { on(BoxEvent.Kind(it)) }, selected = it == kind) }
        else Chip(kind.word(), { if (state.photos.isEmpty()) on(BoxEvent.Kinds) }, selected = true)
        if ((adding == null || adding == Adding.NOTE) && !state.kindsOpen && (kind == LineKind.NOTE || kind == LineKind.LINK)) Chip("Sensitive", { on(BoxEvent.Sensitive) }, selected = state.sensitive)
    }
}

/** What will happen with the line; nothing to tap. */
@Composable private fun Told(text: String) = Text(
    text, Modifier.background(Look.colors.surfaceAlt, RoundedCornerShape(Look.space.chipCorner)).padding(horizontal = Look.space.m, vertical = Look.space.s),
    style = Look.type.chip, color = Look.colors.ink,
)

private fun LineKind.word() = name.lowercase().replaceFirstChar(Char::uppercase)

/** The line, with + for something new, or Save or Go once there is something. */
@Composable private fun Field(state: BoxState, on: (BoxEvent) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    var value by remember { mutableStateOf(TextFieldValue(state.line, TextRange(state.line.length))) }
    if (value.text != state.line) value = TextFieldValue(state.line, TextRange(state.line.length))
    val something = state.line.isNotBlank() || state.photos.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.sheetCorner)).background(Look.colors.surfaceAlt)
            .padding(start = Look.space.xl, end = Look.space.s, top = Look.space.xs, bottom = Look.space.xs),
        horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value, { value = it; if (it.text != state.line) on(BoxEvent.Type(it.text)) },
            Modifier.weight(1f).heightIn(min = Look.space.touch).focusRequester(focus), textStyle = Look.type.body.copy(color = Look.colors.ink),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), maxLines = 4, cursorBrush = SolidColor(Look.colors.accent),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = Look.space.touch), contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) Text(state.hint, style = Look.type.body, color = Look.colors.inkMuted)
                    inner()
                }
            },
        )
        val kept = state.kind == LineKind.NOTE || state.kind == LineKind.LINK
        // Photos can join a note also after I have typed it.
        if (!something || (kept && state.photos.isEmpty())) Plus { on(BoxEvent.Plus) }
        if (something) {
            val save = state.kind == LineKind.NOTE || state.kind == LineKind.LINK || state.kind == LineKind.TASK || state.adding != null
            if (state.busy) Text(if (save) "Save" else "Go", Modifier.padding(Look.space.m), style = Look.type.label, color = Look.colors.inkMuted)
            else MainButton(if (save) "Save" else "Go", { on(BoxEvent.Go) })
        }
    }
}

@Composable internal fun Plus(onTap: () -> Unit) {
    Box(Modifier.size(Look.space.touch).clickable(role = Role.Button, onClick = onTap).semantics { contentDescription = "Add something new" },
        contentAlignment = Alignment.Center) { Text("+", style = Look.type.display, color = Look.colors.accent) }
}

/** The box as every screen shows it, above the four places: a tap opens it. */
@Composable fun BoxBarLook(hint: String, onOpen: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.sheetCorner)).background(Look.colors.surfaceAlt).clickable(role = Role.Button, onClick = onOpen)
            .padding(start = Look.space.xl, end = Look.space.s, top = Look.space.xs, bottom = Look.space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(hint, Modifier.weight(1f).padding(vertical = Look.space.m), style = Look.type.body, color = Look.colors.inkMuted)
        Plus(onPlus)
    }
}
