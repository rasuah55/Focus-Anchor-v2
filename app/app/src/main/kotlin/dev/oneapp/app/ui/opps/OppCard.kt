package dev.oneapp.app.ui.opps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.OppState

/** The reasons under "Why not?", in the order shown. */
val NOT_FOR_ME_REASONS: List<String> = listOf("Wrong subject", "Can't go", "Pays too little", "Not my level", "Just not for me")

/**
 * One opportunity. Closed: title, what it is, pay or place, and the close date in its own colour. Open: what I qualify for, and the buttons for its state.
 * "Not for me" asks why first. The card changes nothing itself: each tap is an OppEvent.
 */
@Composable fun OppCard(item: OppItem, open: Boolean, onTap: () -> Unit, on: (OppEvent) -> Unit) {
    var asking by rememberSaveable(item.id) { mutableStateOf(false) }
    Card(item.title, open, onTap, line = item.line, muted = item.muted, urgent = item.urgent, inside = {
        item.what?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        item.qualify?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            when (item.state) {
                OppState.NEW -> {
                    MainButton("Interested", { on(OppEvent.Set(item.id, OppState.INTERESTED)) })
                    PlainButton("Not for me", { asking = true })
                }
                OppState.INTERESTED -> {
                    MainButton("I'm on it", { on(OppEvent.Set(item.id, OppState.IN_PROGRESS)) })
                    PlainButton("Not for me", { asking = true })
                }
                OppState.IN_PROGRESS -> MainButton("Done", { on(OppEvent.Set(item.id, OppState.DONE)) })
                OppState.DONE, OppState.CLOSED, OppState.NOT_FOR_ME -> PlainButton("Bring it back", { on(OppEvent.Set(item.id, OppState.NEW)) })
            }
            item.url?.let { url -> PlainButton("Open the page", { on(OppEvent.OpenPage(url)) }) }
        }
        if (asking) {
            Sheet(onDismiss = { asking = false }) {
                Text("Why not?", style = Look.type.title, color = Look.colors.ink)
                NOT_FOR_ME_REASONS.forEach { reason ->
                    PlainButton(reason, { asking = false; on(OppEvent.Set(item.id, OppState.NOT_FOR_ME, reason)) })
                }
            }
        }
    })
}
