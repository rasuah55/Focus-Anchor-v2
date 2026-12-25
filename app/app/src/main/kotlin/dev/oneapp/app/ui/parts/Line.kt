package dev.oneapp.app.ui.parts

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.theme.Look

/**
 * One row with a thin rule under it: a text, a muted end such as "7 more", and an arrow. open = null when it leads somewhere instead of folding;
 * leads = false when a tap does it at once: then there is no arrow. under = a muted second line. onTap = null: a row that only says something.
 */
@Composable fun Line(text: String, onTap: (() -> Unit)?, modifier: Modifier = Modifier, end: String? = null, open: Boolean? = null, leads: Boolean = true, under: String? = null, onHold: (() -> Unit)? = null, holdLabel: String? = null) {
    Row(
        modifier.fillMaxWidth().underRule().then(
            when {
                onTap == null -> Modifier
                onHold == null -> Modifier.clickable(role = Role.Button, onClick = onTap)
                else -> Modifier.combinedClickable(role = Role.Button, onLongClickLabel = holdLabel, onLongClick = onHold, onClick = onTap)
            },
        ).semantics(mergeDescendants = true) { if (open != null) stateDescription = if (open) "Open" else "Closed" }
            .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
        horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = Look.type.body, color = Look.colors.ink)
            if (under != null) Text(under, style = Look.type.caption, color = Look.colors.inkMuted)
        }
        if (end != null) Text(end, Modifier.widthIn(max = Look.space.xxl * 3), style = Look.type.caption, color = Look.colors.inkMuted)
        if (open != null || leads && onTap != null) Text(if (open == true) "⌃" else if (open == false) "⌄" else "›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
    }
}

/** The thin rule under a row. */
@Composable fun Modifier.underRule(): Modifier {
    val rule = Look.colors.divider
    return drawBehind { drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
}

/** A line with its cards folded under it. count = everything inside, also what isn't loaded yet. */
@Composable fun Section(title: String, count: Int?, open: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Line(title, onTap, end = count?.toString(), open = open)
        if (open) content()
    }
}
