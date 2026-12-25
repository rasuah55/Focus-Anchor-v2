package dev.oneapp.app.ui.bringin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.theme.Look

private val ZIP_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
private val ANY_TYPE = arrayOf("*/*")

/** The buttons that open Android's own picker. */
private class Pickers(val any: () -> Unit, val anchor: () -> Unit, val zips: () -> Unit)

/** Bring things in (B3.4) and my notes from FocusAnchor and Keep (N4.1). Only the state is drawn here. */
@Composable fun ImportScreen(state: ImportState, on: (ImportEvent) -> Unit) {
    val any = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { on(ImportEvent.AnyFile(it)) } }
    val anchor = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { on(ImportEvent.Anchor(it)) } }
    val zips = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) on(ImportEvent.Zips(uris))
    }
    val pick = Pickers({ any.launch(ANY_TYPE) }, { anchor.launch(ANY_TYPE) }, { zips.launch(ZIP_TYPES) })
    val notes = state is ImportState.Chosen || state is ImportState.Running || state is ImportState.Ask ||
        state is ImportState.Report || state is ImportState.Stopped
    LazyColumn(
        Modifier.fillMaxSize().background(Look.colors.bg),
        contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl),
        verticalArrangement = Arrangement.spacedBy(Look.space.l),
    ) {
        item { Text(if (notes) "Bring in my notes" else "Bring things in", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
        when (state) {
            is ImportState.Start -> start(state, pick, on)
            is ImportState.Chosen -> chosen(state, pick, on)
            ImportState.Reading -> item { Words("Reading the file.") }
            ImportState.Running -> item { Words(RUNNING) }
            is ImportState.Ask -> ask(state, on)
            is ImportState.Report -> report(state, on)
            ImportState.Stopped -> {
                item { Words("Couldn't bring them all in. What came in is saved.") }
                item { MainButton("Try again", { on(ImportEvent.Again) }) }
                item { PlainButton("Done", { on(ImportEvent.Done) }) }
            }
            is ImportState.Listed -> listed(state, on)
            is ImportState.Backup -> Unit
        }
    }
}

private const val RUNNING = "Bringing them in. You can leave this screen."

private fun LazyListScope.start(state: ImportState.Start, pick: Pickers, on: (ImportEvent) -> Unit) {
    state.problem?.let { item { Words(it) } }
    item { MainButton("Choose a file", pick.any) }
    item { PlainButton("FocusAnchor's file", pick.anchor) }
    item { PlainButton("Google Takeout zip", pick.zips) }
    // Feeds and channels to follow, from a list of any kind.
    item { PlainButton("Add many", { on(ImportEvent.Many) }) }
}

private fun LazyListScope.chosen(state: ImportState.Chosen, pick: Pickers, on: (ImportEvent) -> Unit) {
    state.problem?.let { item { Words(it) } }
    state.anchor?.let { item { Words(it) } }
    items(state.zips) { Words(it) }
    item { PlainButton("FocusAnchor's file", pick.anchor) }
    item { PlainButton("Google Takeout zip", pick.zips) }
    item { MainButton("Bring them in", { on(ImportEvent.BringIn) }) }
    item { PlainButton("Cancel", { on(ImportEvent.Cancel) }) }
}

private fun LazyListScope.ask(state: ImportState.Ask, on: (ImportEvent) -> Unit) {
    val there = listOfNotNull(state.projects.takeIf { it > 0 }?.let { count(it, "project") }, state.tasks.takeIf { it > 0 }?.let { count(it, "task") })
    val one = state.projects + state.tasks == 1
    val question = "There ${if (one) "is" else "are"} also ${there.joinToString(" and ")} in this file. Bring ${if (one) "it" else "them"} in?"
    item { Words(RUNNING) }
    item {
        Question(question, null, "Bring them in", "Leave them", onYes = { on(ImportEvent.BringRest) }, onNo = { on(ImportEvent.LeaveRest) })
    }
}

private fun LazyListScope.report(state: ImportState.Report, on: (ImportEvent) -> Unit) {
    val onlyWrong = state.wrong.isNotEmpty() && state.notes == 0 && state.missed.isEmpty()
    if (state.wrong.isNotEmpty()) {
        item { Words("That isn't a FocusAnchor backup or a Keep export.") }
        items(state.wrong) { Muted(it) }
    }
    if (!onlyWrong) item { Words(summary(state)) }
    items(state.missed) { Words(it) }
    if (state.thrown == 1) item { Words("One you had thrown away in Keep is in Deleted.") }
    if (state.thrown > 1) item { Words("${state.thrown} you had thrown away in Keep are in Deleted.") }
    if (state.keep) item { Words("Reminders don't come along from Keep. Set the ones you still need with Remind me on the note.") }
    item { MainButton("Done", { on(ImportEvent.Done) }) }
}

private fun summary(state: ImportState.Report): String {
    val photos = if (state.photos > 0) " and ${count(state.photos, "photo")}" else ""
    val came = if (state.notes == 0 && state.photos == 0) "No notes came in." else "${count(state.notes, "note")}$photos came in."
    return if (state.missed.isEmpty()) came else "$came ${state.missed.size} didn't:"
}

private fun LazyListScope.listed(state: ImportState.Listed, on: (ImportEvent) -> Unit) {
    items(state.lines) { Words(it) }
    if (state.newTopics.isNotEmpty()) item { MainButton("Follow all of these", { on(ImportEvent.Follow) }) }
    item { PlainButton("Done", { on(ImportEvent.Done) }) }
    if (state.logId != null) item { PlainButton("Undo", { on(ImportEvent.Undo) }) }
}

private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

@Composable private fun Words(text: String) = Text(text, style = Look.type.reading, color = Look.colors.ink)

@Composable private fun Muted(text: String) = Text(text, style = Look.type.caption, color = Look.colors.inkMuted)
