package dev.oneapp.app.ui.status

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.theme.Look

/** Name of the group that the Phone line (and its skipped steps) sits in. */
private const val PHONE = "Phone"

/**
 * Log and status: what isn't running, the rest folded under "Everything is running.", how it's going, the settings in six groups,
 * and Make a report. It holds no logic: only which group is open is remembered here. startGroup opens a group from a route.
 */
@Composable fun StatusScreen(state: StatusState, on: (StatusEvent) -> Unit, go: (Route) -> Unit, startGroup: String? = null) {
    var openGroup by rememberSaveable { mutableStateOf(startGroup) }
    var openRunning by rememberSaveable { mutableStateOf(false) }
    var openGoing by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Log and status", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            if (!state.loading) {
                items(state.open) { line -> Line(line.text, { openGroup = line.group }) }
                item {
                    Section(if (state.allRunning) "Everything is running." else "The rest is running.", state.folded.size, openRunning, { openRunning = !openRunning }) {
                        state.folded.forEach { line -> Line(line.text, { openGroup = line.group }) }
                    }
                }
                item {
                    Section("How it's going", null, openGoing, { openGoing = !openGoing }) {
                        state.going.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
                    }
                }
                state.groups.forEach { group ->
                    item(key = group.name) {
                        Line(group.name, { openGroup = if (openGroup == group.name) null else group.name })
                    }
                    if (openGroup == group.name) item(key = "rows:${group.name}") {
                        SettingRows(group.items, { on(StatusEvent.Change(it)) })
                        if (group.name == PHONE) state.skipped.forEach { page ->
                            Text("Skipped: $page", style = Look.type.body, color = Look.colors.ink)
                            PlainButton("Set it up", { go(Route.FirstStart(page)) })
                        }
                    }
                }
                item { Line("Fine tuning", { go(Route.FineTuning) }) }
                item {
                    PlainButton("Make a report", { on(StatusEvent.MakeReport) })
                }
                state.report?.let { text ->
                    item {
                        PlainButton("Copy", { clipboard.setText(AnnotatedString(text)) })
                        PlainButton("Share", {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                        })
                        Text(text, Modifier.fillMaxWidth().padding(top = Look.space.s), style = Look.type.body, color = Look.colors.ink)
                    }
                }
                state.note?.let { note -> item { Text(note, style = Look.type.body, color = Look.colors.inkMuted) } }
            }
        }
    }
}
