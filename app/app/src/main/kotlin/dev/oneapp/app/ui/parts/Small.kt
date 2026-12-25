package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.theme.Look

/** What an empty place says: one sentence, one button at most. */
@Composable fun Empty(text: String, modifier: Modifier = Modifier, button: String? = null, onButton: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(vertical = Look.space.section), verticalArrangement = Arrangement.spacedBy(Look.space.l)) {
        Text(text, style = Look.type.reading, color = Look.colors.ink)
        if (button != null) MainButton(button, onButton)
    }
}

/** The likelier answer: filled with the accent. At most one on a screen or sheet. */
@Composable fun MainButton(text: String, onTap: () -> Unit, modifier: Modifier = Modifier) = Button(onTap, modifier.testTag("filled").defaultMinSize(minHeight = Look.space.touch)) { Text(text, style = Look.type.label) }
/** Any other choice. Its words start on the text's left edge; the room after them keeps two of these apart. */
@Composable fun PlainButton(text: String, onTap: () -> Unit, modifier: Modifier = Modifier) = TextButton(
    onTap, modifier.defaultMinSize(minWidth = Look.space.touch, minHeight = Look.space.touch), contentPadding = PaddingValues(top = Look.space.s, bottom = Look.space.s, end = Look.space.m),
    // No pill: its round end cut into the first letters of two lines at large text.
    shape = RoundedCornerShape(Look.space.s),
) { Text(text, style = Look.type.label, color = Look.colors.accent) }

/** A small muted mark, such as "Not sure", "Discussion" or "Written by AI". */
@Composable fun Tag(text: String, modifier: Modifier = Modifier) = Text(text, modifier.background(Look.colors.surfaceAlt, RoundedCornerShape(Look.space.chipCorner)).padding(horizontal = Look.space.s, vertical = Look.space.xs), style = Look.type.caption, color = Look.colors.inkMuted)

/** "Checked this morning". */
@Composable fun Age(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Look.type.caption, color = Look.colors.inkMuted)

/** What was just done, with the way back. Sits above the box; the model takes it away after 6 seconds or with the next one. */
@Composable fun UndoLine(line: String, onUndo: (() -> Unit)?, modifier: Modifier = Modifier, onAddLine: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().background(Look.colors.surfaceAlt, RoundedCornerShape(Look.space.cardCorner)).padding(horizontal = Look.space.l, vertical = Look.space.xs).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
        Text(line, Modifier.weight(1f).padding(vertical = Look.space.m), style = Look.type.body, color = Look.colors.ink)
        if (onAddLine != null) PlainButton("Add a line", onAddLine)
        if (onUndo != null) PlainButton("Undo", onUndo)
    }
}

/** One muted line that leads somewhere, such as "All tasks". */
@Composable fun Quiet(text: String, onTap: () -> Unit) = Text(
    text, Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = Look.space.touch).wrapContentHeight().padding(vertical = Look.space.s),
    style = Look.type.body, color = Look.colors.inkMuted,
)

/** The tag "Sensitive": a tap says what that means, and why when it comes from elsewhere. */
/** from = the name of what a thing gets this from (C3.2); null when I tagged the thing itself. */
@Composable fun SensitiveTag(from: String?) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Box(Modifier.heightIn(min = Look.space.touch).widthIn(min = Look.space.touch).clickable(role = Role.Button) { open = !open }, Alignment.CenterStart) {
            Tag("Sensitive")
        }
        if (open) {
            Text("Sent to AI only alone, and kept out of notifications.", style = Look.type.body, color = Look.colors.ink)
            from?.let { Text("Sensitive, because $it is.", style = Look.type.body, color = Look.colors.ink) }
        }
    }
}
