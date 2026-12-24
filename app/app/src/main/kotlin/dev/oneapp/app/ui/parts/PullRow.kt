package dev.oneapp.app.ui.parts

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import dev.oneapp.app.ui.theme.Look
import kotlin.math.roundToInt

/** How much of the row's width a pull must pass. */
private const val PAST = 0.4f

/**
 * A task's row that moves with one pull (K2.3): to the right is Done, to the left Tomorrow, only past two fifths of its width.
 * Its own drag, not SwipeToDismissBox: that one also lets a short quick flick through. content puts [actions] on what a screen reader reads.
 */
@Composable fun PullRow(onDone: () -> Unit, onTomorrow: () -> Unit, content: @Composable (actions: Modifier) -> Unit) {
    var pulled by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    val drag = rememberDraggableState { pulled += it }
    val actions = Modifier.semantics {
        customActions = listOf(CustomAccessibilityAction("Done") { onDone(); true }, CustomAccessibilityAction("Tomorrow") { onTomorrow(); true })
    }
    Box(
        Modifier.fillMaxWidth().onSizeChanged { width = it.width }.draggable(drag, Orientation.Horizontal, onDragStopped = {
            if (pulled > width * PAST) onDone() else if (pulled < -width * PAST) onTomorrow()
            animate(pulled, 0f) { value, _ -> pulled = value }
        }),
    ) {
        if (pulled != 0f) Box(Modifier.matchParentSize().padding(horizontal = Look.space.s), contentAlignment = if (pulled > 0) Alignment.CenterStart else Alignment.CenterEnd) {
            Text(if (pulled > 0) "Done" else "Tomorrow", style = Look.type.label, color = Look.colors.accent)
        }
        Box(Modifier.offset { IntOffset(pulled.roundToInt(), 0) }.background(Look.colors.bg)) { content(actions) }
    }
}
