package dev.oneapp.app.ui.status

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.firststart.FirstStartModel
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/** Name of the group that the Phone line (and its skipped steps) sits in. */
private const val PHONE = "Phone"

/** Items above the first group when nothing is late: the title, the folded lines, "How it's going" and "Settings". */
private const val BEFORE_GROUPS = 4

/** The group that each part named by Today's line (Notice.part) sits in. Any other part is taken as a group's own name. */
private val PARTS = mapOf(
    "money" to "AI and money", "ai" to "AI and money", "backup" to "Backup and desktop", "desktop" to "Backup and desktop", "search" to "Services and keys",
)

/**
 * Log and status: what isn't running, the rest folded under "Everything is running.", how it's going, the settings in six groups,
 * and Make a report. It holds no logic: only which group is open is remembered here. startGroup opens a group from a route.
 */
@Composable fun StatusScreen(state: StatusState, on: (StatusEvent) -> Unit, go: (Route) -> Unit, startGroup: String? = null) {
    var openGroup by rememberSaveable { mutableStateOf(startGroup?.let { PARTS[it] ?: it }) }
    var jump by rememberSaveable { mutableStateOf(openGroup) }
    var openRunning by rememberSaveable { mutableStateOf(false) }
    var openGoing by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val list = rememberLazyListState()
    // A health line, or the line on Today, brings its group to the top: it may be far below.
    LaunchedEffect(jump, state.loading) {
        val at = state.groups.indexOfFirst { it.name == jump }
        if (at >= 0) {
            list.animateScrollToItem(BEFORE_GROUPS + state.open.size + at)
            jump = null
        }
    }
    val show: (String) -> Unit = { openGroup = it; jump = it }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Log and status", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            if (!state.loading) {
                items(state.open) { line -> Line(line.text, { show(line.group) }) }
                item {
                    Section(if (state.allRunning) "Everything is running." else "The rest is running.", null, openRunning, { openRunning = !openRunning }) {
                        state.folded.forEach { line -> Line(line.text, { show(line.group) }) }
                    }
                }
                item {
                    Section("How it's going", null, openGoing, { openGoing = !openGoing }) {
                        state.going.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
                    }
                }
                item { Text("Settings", Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
                state.groups.forEach { group ->
                    item(key = group.name) {
                        Line(group.name, { openGroup = if (openGroup == group.name) null else group.name })
                    }
                    if (openGroup == group.name) item(key = "rows:${group.name}") {
                        Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
                            SettingRows(group.items, { on(StatusEvent.Change(it)) })
                            if (group.name == PHONE && state.addTile) {
                                Text("A button for new notes in quick settings", style = Look.type.body, color = Look.colors.ink)
                                PlainButton("Add it", { on(StatusEvent.AddTile) })
                            }
                            if (group.name == PHONE) state.skipped.forEach { step ->
                                Text(FirstStartModel.page(step, Build.MANUFACTURER.lowercase()).title, style = Look.type.body, color = Look.colors.ink)
                                PlainButton("Set it up", { go(Route.FirstStart(step.page)) })
                            }
                        }
                    }
                }
                item { Line("Fine tuning", { go(Route.FineTuning) }) }
                item {
                    PlainButton("Make a report", { on(StatusEvent.MakeReport) })
                }
                state.report?.let { text ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
                            PlainButton("Copy", { clipboard.setText(AnnotatedString(text)) })
                            PlainButton("Share", {
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                            })
                            Text(text, Modifier.fillMaxWidth(), style = Look.type.body, color = Look.colors.ink)
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(StatusEvent.Undo) } }) }
        }
    }
}
