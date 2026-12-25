package dev.oneapp.app.ui.status

import android.content.Intent
import android.os.Build
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.model.Kind
import dev.oneapp.core.action.Action
import dev.oneapp.app.ui.money.moneyItems
import dev.oneapp.app.ui.money.keysItems
import dev.oneapp.app.ui.money.MoneyState
import dev.oneapp.app.ui.money.MoneyEvent
import dev.oneapp.app.ui.money.KeysState
import dev.oneapp.app.ui.money.KeysEvent
import dev.oneapp.app.ui.log.WaitingSection
import dev.oneapp.app.ui.log.LogState
import dev.oneapp.app.ui.log.LogSection
import dev.oneapp.app.ui.log.LogEvent
import dev.oneapp.app.ui.log.DeletedSection
import androidx.compose.foundation.lazy.LazyListScope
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
import dev.oneapp.app.ui.parts.Quiet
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

/** The names of the groups whose rows aren't only settings. */
private const val MONEY = "AI and money"
private const val BACKUP = "Backup and desktop"
private const val KEYS = "Services and keys"

/** The settings that have rows of their own in "Backup and desktop". */
private val OWN_ROWS = setOf<Setting<*>>(Settings.backupFolder, Settings.desktopOn, Settings.desktopRepo)

/** What other areas put into Log and status: each block's state and where its taps go. No log = no diary blocks. */
class Blocks(
    val log: LogState? = null, val onLog: (LogEvent) -> Unit = {},
    val money: MoneyState = MoneyState(),
    val keys: KeysState = KeysState(), val onKeys: (KeysEvent) -> Unit = {},
    val backup: BackupState = BackupState(), val onBackup: (BackupEvent) -> Unit = {},
    val desktop: DesktopState = DesktopState(), val onDesktop: (DesktopEvent) -> Unit = {},
)

/**
 * Log and status: what isn't running, the rest folded under "Everything is running.", how it's going, the settings in six groups,
 * Fine tuning with my profile and likes, Make a report, then what waits for a yes, the diary and what was deleted. It holds no logic: only which group is open is remembered here. startGroup opens a group from a route.
 */
@Composable fun StatusScreen(state: StatusState, on: (StatusEvent) -> Unit, go: (Route) -> Unit, startGroup: String? = null, blocks: Blocks = Blocks()) {
    var openGroup by rememberSaveable { mutableStateOf(startGroup?.let { PARTS[it] ?: it }) }
    var jump by rememberSaveable { mutableStateOf(openGroup) }
    var openRunning by rememberSaveable { mutableStateOf(false) }
    var openGoing by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val list = rememberLazyListState()
    // Nothing until it can all be drawn: a list that draws part first loses the place I was at.
    val ready = !state.loading && blocks.log?.loading != true
    val onLog: (LogEvent) -> Unit = { if (it is LogEvent.OpenTask) go(Route.OneThing(Kind.TASK, it.taskId)) else blocks.onLog(it) }
    // A health line, or the line on Today, brings its group to the top: it may be far below.
    LaunchedEffect(jump, ready) {
        if (!ready) return@LaunchedEffect
        val at = state.groups.indexOfFirst { it.name == jump }
        if (at >= 0) {
            list.animateScrollToItem(BEFORE_GROUPS + (if (state.noKey) 1 else 0) + state.open.size + at)
            jump = null
        }
    }
    val show: (String) -> Unit = { openGroup = it; jump = it }
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), if (ready) list else rememberLazyListState(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("Log and status", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            if (ready) {
                items(state.open) { line -> Line(line.text, { show(line.group) }) }
                item {
                    Section(if (state.allRunning) "Everything is running." else "The rest is running.", null, openRunning, { openRunning = !openRunning }) {
                        state.folded.forEach { line -> Line(line.text, { show(line.group) }) }
                    }
                }
                if (state.noKey) item { Quiet("What a key adds") { show(KEYS) } }
                item {
                    Section("How it's going", null, openGoing, { openGoing = !openGoing }) {
                        state.going.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
                    }
                }
                item { Text("Settings", Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted) }
                state.groups.forEach { group ->
                    item(key = group.name) {
                        Line(group.name, { openGroup = if (openGroup == group.name) null else group.name }, open = openGroup == group.name)
                    }
                    if (openGroup == group.name) groupRows(group, state, on, go, blocks, show)
                }
                item { Line("Fine tuning", { go(Route.FineTuning) }) }
                item { Line("My profile", { go(Route.Profile) }) }
                item { Line("What it thinks I like", { go(Route.Likes) }) }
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
                blocks.log?.let { log ->
                    item { WaitingSection(log.waiting, onLog) }
                    item { LogSection(log, onLog) }
                    item { DeletedSection(log.deleted, onLog) }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(Look.space.side)) {
            val undo = state.undo
            if (undo != null) UndoLine(undo.line, undo.logId?.let { { on(StatusEvent.Undo) } })
            else blocks.log?.said?.let { UndoLine(it, null) }
        }
    }
}

/** The rows of an open group. Money and keys bring their pages; backup and desktop their own rows above the last setting. */
private fun LazyListScope.groupRows(group: SettingGroup, state: StatusState, on: (StatusEvent) -> Unit, go: (Route) -> Unit, blocks: Blocks, open: (String) -> Unit) {
    val change: (Action.ChangeSetting) -> Unit = { on(StatusEvent.Change(it)) }
    val toKeys = { open(KEYS) }
    if (group.name == MONEY && !blocks.money.loading) return moneyItems(blocks.money) { change((it as MoneyEvent.Change).action) }
    item(key = "rows:${group.name}") {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            if (group.name == BACKUP) {
                BackupRows(blocks.backup, blocks.onBackup, go)
                DesktopRows(blocks.desktop, blocks.onDesktop, toKeys = toKeys)
            }
            SettingRows(group.items.filter { it.setting !in OWN_ROWS }, change)
            if (group.name == PHONE) PhoneRows(state, on, go)
        }
    }
    if (group.name == KEYS) keysItems(blocks.keys, blocks.onKeys)
}

/** The button for quick settings, and the first-start steps I skipped. */
@Composable private fun PhoneRows(state: StatusState, on: (StatusEvent) -> Unit, go: (Route) -> Unit) {
    if (state.addTile) {
        Text("A button for new notes in quick settings", style = Look.type.body, color = Look.colors.ink)
        PlainButton("Add it", { on(StatusEvent.AddTile) })
    }
    state.skipped.forEach { step ->
        Text(FirstStartModel.page(step, Build.MANUFACTURER.lowercase()).title, style = Look.type.body, color = Look.colors.ink)
        PlainButton("Set it up", { go(Route.FirstStart(step.page)) })
    }
}
