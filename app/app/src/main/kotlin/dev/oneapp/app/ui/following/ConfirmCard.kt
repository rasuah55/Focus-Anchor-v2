package dev.oneapp.app.ui.following

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action

/** A sign-up waiting for my confirm: the newsletter's name, and the StopSource that "Not mine" sends. */
data class ConfirmState(val sourceId: String, val name: String)

sealed interface ConfirmEvent {
    /** Open: the host opens the confirm link on my tap, and clears it. */
    data class Open(val sourceId: String) : ConfirmEvent
    data class NotMine(val action: Action.StopSource) : ConfirmEvent
}

/** The card on Today: "Confirm your sign-up for The Browser.", Open and Not mine. Holds no logic. */
@Composable fun ConfirmCard(state: ConfirmState, on: (ConfirmEvent) -> Unit, modifier: Modifier = Modifier) {
    Card(
        title = "Confirm your sign-up for ${state.name}.", open = false, onTap = {}, modifier = modifier.padding(horizontal = Look.space.side), line = "Nothing arrives until you do.",
        below = {
            Row(Modifier.padding(top = Look.space.s), horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                PlainButton("Open", { on(ConfirmEvent.Open(state.sourceId)) })
                PlainButton("Not mine", { on(ConfirmEvent.NotMine(Action.StopSource(state.sourceId))) })
            }
        },
    )
}
