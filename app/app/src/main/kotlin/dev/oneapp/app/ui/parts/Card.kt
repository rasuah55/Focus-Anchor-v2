package dev.oneapp.app.ui.parts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.theme.Look

/**
 * The one card for everything: a finding, an opportunity, a task, a note, an idea for a post.
 * Closed it shows title, line and a muted line (source, age, why it's here), with a close deadline at its end in its own colour. A tap opens it where it is and shows what is inside.
 * [open] = null: the card leads to a screen of its own. [tag] is a small mark under the muted line.
 * [onLong] = a long press chooses the card; [chosen] frames it and says so.
 */
@Composable fun Card(title: String, open: Boolean?, onTap: () -> Unit, modifier: Modifier = Modifier, line: String? = null, muted: String? = null, urgent: String? = null, tag: String? = null, end: (@Composable () -> Unit)? = null, onLong: (() -> Unit)? = null, chosen: Boolean = false, below: @Composable ColumnScope.() -> Unit = {}, inside: @Composable ColumnScope.() -> Unit = {}) {
    // Back closes the open card first; with several open, the last one.
    BackHandler(enabled = open == true, onBack = onTap)
    val shape = RoundedCornerShape(Look.space.cardCorner)
    val label = if (open == true) "Close" else "Open"
    val tap = if (onLong == null) Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onTap)
    else Modifier.combinedClickable(role = Role.Button, onClickLabel = label, onLongClickLabel = "Choose", onLongClick = onLong, onClick = onTap)
    val frame = if (chosen) Modifier.border(2.dp, Look.colors.accent, shape) else Modifier
    Column(modifier.fillMaxWidth().clip(shape).background(Look.colors.surface).then(frame)) {
        // end = something small beside the words, such as a picture; a tap on it is a tap on the card.
        Row(
            Modifier.fillMaxWidth().then(tap)
                .semantics(mergeDescendants = true) { if (chosen) stateDescription = "Chosen" else if (open != null) stateDescription = if (open) "Open" else "Closed" }
                .heightIn(min = Look.space.row).padding(Look.space.l),
            horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            Text(title, style = Look.type.title, color = Look.colors.ink, maxLines = if (open == true) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, style = Look.type.body, color = Look.colors.ink, maxLines = if (open == true) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (muted != null || urgent != null) {
                val soon = Look.colors.deadline
                Text(buildAnnotatedString {
                    if (muted != null) append(muted)
                    if (muted != null && urgent != null) append(" · ")
                    if (urgent != null) withStyle(SpanStyle(color = soon)) { append(urgent) }
                }, style = Look.type.caption, color = Look.colors.inkMuted)
            }
            if (tag != null) Tag(tag)
            }
            end?.invoke()
        }
        // Outside the tap area above, so a button in here is its own tap and reads on its own (used by FindingCard's closed extras).
        Column(Modifier.fillMaxWidth().padding(start = Look.space.l, end = Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.m), content = below)
        AnimatedVisibility(open == true, enter = if (Look.motion) expandVertically(tween(300, easing = EmphasizedIn)) else EnterTransition.None, exit = if (Look.motion) shrinkVertically(tween(250, easing = EmphasizedOut)) else ExitTransition.None) {
            Column(Modifier.fillMaxWidth().padding(start = Look.space.l, end = Look.space.l, bottom = Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.m), content = inside)
        }
    }
}

private val EmphasizedIn = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val EmphasizedOut = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
