package dev.oneapp.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/**
 * The Next card: one thing to do, with its project and length, the reason it is here, and Start and Something else.
 * The chips come in after the first Something else. startFilled = false when a question sits above it (one filled button per screen).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun NextCard(state: NextCardState, on: (NextEvent) -> Unit, startFilled: Boolean = true) {
    if (state.loading) return
    val card = state.card
    if (card == null) {
        if (!state.closing) return
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Text("That's all that fits. Rest is fine too.", style = Look.type.reading, color = Look.colors.ink)
            // A chip that left nothing over has to be there to be untapped.
            if (state.chosen.isNotEmpty()) Chips(state, on)
        }
        return
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s),
    ) {
        Text(card.text, style = Look.type.title, color = Look.colors.ink)
        val meta = listOfNotNull(card.project, card.minutes?.let { if (it == 60) "1 hour" else "$it min" }).joinToString(" · ")
        if (meta.isNotEmpty()) Text(meta, style = Look.type.body, color = Look.colors.ink)
        Text(card.reason, style = Look.type.caption, color = Look.colors.inkMuted)
        // At 200% the two don't fit side by side: the second goes under the first instead of being cut off.
        FlowRow(Modifier.padding(top = Look.space.s), horizontalArrangement = Arrangement.spacedBy(Look.space.m), itemVerticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (startFilled) MainButton("Start", onTap = { on(NextEvent.Start) }) else PlainButton("Start", { on(NextEvent.Start) })
            PlainButton("Something else", { on(NextEvent.SomethingElse) })
        }
        if (state.chipsShown) Chips(state, on)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Chips(state: NextCardState, on: (NextEvent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        ChipKind.entries.forEach { chip -> Chip(chip.label, { on(NextEvent.ToggleChip(chip)) }, selected = chip in state.chosen) }
    }
}
