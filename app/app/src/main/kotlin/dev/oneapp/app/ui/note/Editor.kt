package dev.oneapp.app.ui.note

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.notes.Block
import dev.oneapp.core.notes.Bold
import dev.oneapp.core.notes.Bullet
import dev.oneapp.core.notes.Checkbox
import dev.oneapp.core.notes.Heading
import dev.oneapp.core.notes.Hyperlink
import dev.oneapp.core.notes.Italic
import dev.oneapp.core.notes.Numbered
import dev.oneapp.core.notes.Para
import dev.oneapp.core.notes.Plain
import dev.oneapp.core.notes.Button
import dev.oneapp.core.notes.apply
import dev.oneapp.core.notes.blocks
import dev.oneapp.core.notes.entered

/**
 * The text of a note (N1.6). Shown as its blocks, with bold, italic, headings, lists and checkboxes; a tap on a box flips it,
 * a tap on the text edits it as plain text, with the cursor at the end of the line tapped. Leaving the editor is Done.
 * onEdit's line is null where the tap has no place, such as TalkBack's.
 */
@Composable fun NoteText(
    text: String, editing: Boolean, onEdit: (Int?) -> Unit, onType: (String) -> Unit, onDone: () -> Unit, onToggle: (Int) -> Unit,
    draft: TextFieldValue = TextFieldValue(text), onDraft: (TextFieldValue) -> Unit = {},
) {
    if (editing) return NoteEditor(draft, onDraft, onType, onDone)
    // Where each line ends, and where the finger last went down.
    val bottoms = remember { HashMap<Int, Float>() }
    val pressed = remember { floatArrayOf(NOWHERE) }
    Column(Modifier.fillMaxWidth().pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) pressed[0] = event.changes.first().position.y
            }
        }
    }.clickable(onClickLabel = "Edit") {
        val y = pressed[0]
        pressed[0] = NOWHERE
        onEdit(if (y < 0) null else bottoms.entries.filter { it.value >= y }.minByOrNull { it.key }?.key)
    }.heightIn(min = Look.space.touch), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        blocks(text).forEach { block ->
            Box(Modifier.fillMaxWidth().onPlaced { bottoms[block.line] = it.positionInParent().y + it.size.height }) { BlockText(block, onToggle) }
        }
    }
}

private const val NOWHERE = -1f

/** Plain text being edited. Enter goes on with a list. */
@Composable private fun NoteEditor(value: TextFieldValue, onValue: (TextFieldValue) -> Unit, onType: (String) -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // Back, another screen or leaving the app: the focus may never be "lost", and the text is saved all the same.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onDone() }
    DisposableEffect(Unit) { onDispose { onDone() } }
    BasicTextField(value, { typed ->
        val next = typed.selection.takeIf { it.collapsed }?.let { entered(value.text, typed.text, it.start) }
            ?.let { (text, cursor) -> TextFieldValue(text, TextRange(cursor)) } ?: typed
        onValue(next)
        onType(next.text)
    }, Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { f ->
        if (f.isFocused) focused = true else if (focused) onDone()
    }, textStyle = Look.type.reading.copy(color = Look.colors.ink), cursorBrush = SolidColor(Look.colors.accent))
}

/** The formatting buttons, above the keyboard while I write. Each changes only the marks it adds or removes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun FormatRow(value: TextFieldValue, onValue: (TextFieldValue) -> Unit, onType: (String) -> Unit) {
    fun change(button: Button) {
        val (next, range) = apply(value.text, value.selection.min, value.selection.max, button)
        onValue(TextFieldValue(next, TextRange(range.first, range.last + 1)))
        onType(next)
    }
    FlowRow(Modifier.fillMaxWidth().background(Look.colors.bg).padding(horizontal = Look.space.side), horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
        PlainButton("Bold", { change(Button.BOLD) })
        PlainButton("Italic", { change(Button.ITALIC) })
        PlainButton("Heading", { change(Button.HEADING) })
        PlainButton("List", { change(Button.LIST) })
        PlainButton("Checkbox", { change(Button.CHECKBOX) })
    }
}

@Composable private fun BlockText(block: Block, onToggle: (Int) -> Unit) {
    val uris = LocalUriHandler.current
    // A link nothing on the phone can open does nothing.
    val words = block.annotated(Look.colors.accent) { url -> runCatching { uris.openUri(url) } }
    when (block) {
        is Checkbox -> Row(Modifier.fillMaxWidth().toggleable(value = block.done, role = Role.Checkbox) { onToggle(block.line) }.heightIn(min = Look.space.touch).padding(vertical = Look.space.xs),
            horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Text(if (block.done) "☑" else "☐", Modifier.clearAndSetSemantics {}, style = Look.type.reading, color = Look.colors.ink)
            Text(words, style = Look.type.reading, color = Look.colors.ink)
        }
        is Heading -> Text(words, style = Look.type.title, color = Look.colors.ink)
        is Bullet -> Text(buildAnnotatedString { append("•  "); append(words) }, style = Look.type.reading, color = Look.colors.ink)
        is Numbered -> Text(buildAnnotatedString { append("${block.number}.  "); append(words) }, style = Look.type.reading, color = Look.colors.ink)
        is Para -> Text(words, style = Look.type.reading, color = Look.colors.ink)
    }
}

/** The words of a block with its bold, italic and link marks. */
private fun Block.annotated(accent: Color, open: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    spans.forEach { span ->
        when (span) {
            is Plain -> append(span.text)
            is Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(span.text) }
            is Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(span.text) }
            is Hyperlink -> withLink(LinkAnnotation.Clickable(span.url, TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))) { open(span.url) }) { append(span.text) }
        }
    }
}
