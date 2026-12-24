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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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

/**
 * The text of a note (N1.6). Shown as its blocks, with bold, italic, headings, lists and checkboxes; a tap on a box flips it,
 * a tap on the text edits it as plain text. Leaving the editor is Done.
 */
@Composable fun NoteText(text: String, editing: Boolean, onEdit: () -> Unit, onType: (String) -> Unit, onDone: () -> Unit, onToggle: (Int) -> Unit) {
    if (editing) NoteEditor(text, onType, onDone)
    else Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onEdit).heightIn(min = Look.space.touch), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        blocks(text).forEach { block -> BlockText(block, onToggle) }
    }
}

/** Plain text with the formatting buttons above the keyboard. Each button changes only the marks it adds or removes. */
@Composable private fun NoteEditor(text: String, onType: (String) -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf(TextFieldValue(text)) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // Back, another screen or leaving the app: the focus may never be "lost", and the text is saved all the same.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onDone() }
    DisposableEffect(Unit) { onDispose { onDone() } }
    fun change(button: Button) {
        val (next, range) = apply(value.text, value.selection.min, value.selection.max, button)
        value = TextFieldValue(next, TextRange(range.first, range.last + 1))
        onType(next)
    }
    Column(Modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
        BasicTextField(value, { value = it; onType(it.text) }, Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { f ->
            if (f.isFocused) focused = true else if (focused) onDone()
        }, textStyle = Look.type.reading.copy(color = Look.colors.ink), cursorBrush = SolidColor(Look.colors.accent))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            PlainButton("Bold", { change(Button.BOLD) })
            PlainButton("Italic", { change(Button.ITALIC) })
            PlainButton("Heading", { change(Button.HEADING) })
            PlainButton("List", { change(Button.LIST) })
            PlainButton("Checkbox", { change(Button.CHECKBOX) })
        }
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
