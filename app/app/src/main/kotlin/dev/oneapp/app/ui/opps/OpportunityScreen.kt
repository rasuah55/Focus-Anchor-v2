package dev.oneapp.app.ui.opps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** One opportunity on its own, as a notification or a search result opens it: its card, open. */
@Composable fun OpportunityScreen(item: OppItem, undo: OppUndo?, on: (OppEvent) -> Unit) {
    // It starts open; closed, Back goes on to where I came from.
    var open by rememberSaveable(item.id) { mutableStateOf(true) }
    val uri = LocalUriHandler.current
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side, vertical = Look.space.xl)) {
            OppCard(item, open, { open = !open }, { e -> if (e is OppEvent.OpenPage) runCatching { uri.openUri(e.url) }; on(e) })
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(OppEvent.Undo) } }) }
        }
    }
}
