package dev.oneapp.app.ui.restore

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.theme.Look

private val ZIP_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

/** Bring back a copy (N3.2): pick a folder or a zip, see what it holds, bring it back. Only the state is drawn here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun RestoreScreen(state: RestoreState, on: (RestoreEvent) -> Unit, onToday: () -> Unit = {}) {
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { on(RestoreEvent.Folder(it)) } }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { on(RestoreEvent.Zip(it)) } }
    // While it is brought back, back does nothing: "Keep the app open."
    BackHandler(enabled = state.working) {}
    Column(
        Modifier.fillMaxSize().background(Look.colors.bg).verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.l), horizontalAlignment = Alignment.Start,
    ) {
        Text("Bring back a copy", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        state.note?.let { Words(it) }
        // What was found, on a card with what can be done about it.
        state.copy?.let { found ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
                Text(found, style = Look.type.body, color = Look.colors.ink)
                if (!state.working && state.done == null && !state.asking) FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
                    MainButton("Bring it back", { on(RestoreEvent.BringBack) })
                    PlainButton("Cancel", { on(RestoreEvent.Cancel) }, Modifier.align(Alignment.CenterVertically))
                }
            }
        }
        when {
            state.working -> Words("Bringing it back. Keep the app open.")
            state.done != null -> {
                if (state.done.isNotEmpty()) {
                    Text("Missing", style = Look.type.label, color = Look.colors.inkMuted)
                    state.done.forEach { Words(it) }
                }
                Words("Still to do: type the keys, pick the backup folder, allow notifications.")
                MainButton("Go to Today", onToday)
            }
            state.asking -> Question(
                "This replaces everything here with the copy.", "What's here now is kept in a file first.", "Replace it", "Leave it",
                onYes = { on(RestoreEvent.Replace) }, onNo = { on(RestoreEvent.Leave) },
            )
            state.copy != null -> {}   // its buttons are on the card
            else -> {
                state.problem?.let { Words(it) }
                MainButton("Pick a folder", { folder.launch(null) })
                PlainButton("Pick a zip", { zip.launch(ZIP_TYPES) })
            }
        }
    }
}

@Composable private fun Words(text: String) = Text(text, style = Look.type.reading, color = Look.colors.ink)
