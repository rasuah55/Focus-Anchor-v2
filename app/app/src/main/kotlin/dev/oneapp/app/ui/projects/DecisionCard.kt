package dev.oneapp.app.ui.projects

import dev.oneapp.app.ui.parts.Reminded
import dev.oneapp.app.ui.parts.CheckBackAsk
import dev.oneapp.core.model.Kind
import dev.oneapp.app.ui.parts.Line
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.ShareOut
import dev.oneapp.app.ui.parts.plain
import dev.oneapp.app.ui.theme.Look

/**
 * One decision (P2.2): its choice, what it was instead of, why, its date and what changed outside since. Replace keeps the old one;
 * Withdraw and Delete sit behind More. sensitive = the project is never checked outside.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun DecisionCard(
    item: DecisionItem, open: Boolean, onTap: () -> Unit, on: (ProjectEvent) -> Unit, onChange: () -> Unit, onReplace: () -> Unit, sensitive: Boolean = false, onNote: (String) -> Unit = {},
) {
    var more by rememberSaveable { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var checking by rememberSaveable { mutableStateOf(false) }
    Card(
        title = item.choice, open = open, onTap = onTap,
        line = listOfNotNull(item.rejected, item.reason).takeIf { !open && it.isNotEmpty() }?.joinToString("\n"),
        muted = item.date,
        inside = {
            listOfNotNull(item.rejected, item.reason).forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
            Reminded(Kind.DECISION, item.id)
            item.since.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
            item.note?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
            item.from?.let { from -> item.noteId?.let { note -> Line(from, { onNote(note) }) } }
            if (sensitive) Text("Not checked outside, because this is sensitive.", style = Look.type.caption, color = Look.colors.inkMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l), itemVerticalAlignment = Alignment.CenterVertically) {
                if (item.standing) {
                    PlainButton("Change", onChange)
                    PlainButton("Replace", onReplace)
                }
                if (!more) PlainButton("More", { more = true }) else {
                    if (item.standing) PlainButton("Withdraw", { on(ProjectEvent.WithdrawDecision(item.id)) })
                    PlainButton("Delete", { on(ProjectEvent.DeleteDecision(item.id)) })
                    PlainButton("Share", { sharing = true })
                    PlainButton("Check back", { checking = true })
                }
            }
        },
    )
    if (checking) CheckBackAsk(Kind.DECISION, item.id, item.choice) { checking = false }
    if (sharing) ShareOut(plain(item), sensitive) { sharing = false }
}
