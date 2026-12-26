package dev.oneapp.app.ui.status

import android.app.ActivityManager
import android.os.Build
import android.os.PowerManager
import dev.oneapp.app.ui.money.MoneyModel
import dev.oneapp.app.ui.money.KeysModel
import dev.oneapp.app.ui.log.LogModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.Step
import dev.oneapp.app.phone.TILE
import dev.oneapp.app.phone.TILE_THERE
import dev.oneapp.app.phone.addTile
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Status
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.report.ReportFacts
import dev.oneapp.core.report.report
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.status.HealthFacts
import dev.oneapp.core.status.HealthLine
import dev.oneapp.core.status.going
import dev.oneapp.core.status.health
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.goingFacts
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A settings group of Log and status: its name, and its rows. */
data class SettingGroup(val name: String, val items: List<SettingItem>)

/**
 * Everything Log and status shows. open = the late lines and the money line; folded = the good ones.
 * allRunning = nothing late, so the folded part says "Everything is running.", otherwise "The rest is running.".
 */
data class StatusState(
    val loading: Boolean = true,
    val open: List<HealthLine> = emptyList(),
    val folded: List<HealthLine> = emptyList(),
    val allRunning: Boolean = false,
    val going: List<String> = emptyList(),
    val groups: List<SettingGroup> = emptyList(),
    val skipped: List<Step> = emptyList(),
    val report: String? = null,
    val undo: StatusUndo? = null,
    /** The button for new notes isn't in quick settings yet. */
    val addTile: Boolean = false,
    /** There is no AI key yet: one quiet line leads to where it is typed. */
    val noKey: Boolean = false,
)

/** What was just changed, and the log entry that takes it back (null: nothing to take back). */
data class StatusUndo(val line: String, val logId: String?)

sealed interface StatusEvent {
    data object MakeReport : StatusEvent
    data class Change(val action: Action.ChangeSetting) : StatusEvent
    data object Undo : StatusEvent
    data object AddTile : StatusEvent
}

/** The settings of each group, by the names of 07-screens.md. "Phone" has no setting of its own: its rows are the skipped steps. */
private val GROUPS: List<Pair<String, List<Setting<*>>>> = listOf(
    "Keys for AI and search" to listOf(Settings.searchServices),
    "Digest and notifications" to listOf(Settings.digestReadyAt, Settings.notifyDeadlines, Settings.notifyDigest, Settings.notifyBigNews, Settings.notifyTimers, Settings.quietFrom, Settings.quietUntil),
    "What it may do alone" to listOf(Settings.aloneFile, Settings.aloneRhythm, Settings.aloneLearn, Settings.aloneSleep, Settings.alonePause, Settings.aloneTasks, Settings.aloneFromNotes),
    "AI and money" to listOf(Settings.monthLimitInr, Settings.askAboveInr, Settings.aiOn, Settings.aiModel, Settings.aiSpareModels, Settings.aiProvidersOff),
    "Backup and desktop" to listOf(Settings.backupFolder, Settings.desktopOn, Settings.desktopRepo, Settings.wifiOnly),
    "Phone" to emptyList(),
)

/** The group of Settings that holds the setting with this key; null when none does. */
internal fun settingsGroup(key: String): String? = GROUPS.firstOrNull { (_, settings) -> settings.any { it.key == key } }?.first

/**
 * Reads the status rows and settings again whenever one of them changes, with the money and the newest digest, and runs each change as an action.
 * It never writes by itself: a report is made from what is read, and "Set it up" is for the screen's host to open.
 */
class StatusModel(private val graph: AppGraph) : ViewModel() {
    private val undo = MutableStateFlow<StatusUndo?>(null)
    private val report = MutableStateFlow<String?>(null)
    private var fading: Job? = null

    /** Keys can't be watched: the page says when it saved or removed one. */
    private val keysChanged = MutableStateFlow(0)

    private val settings: Flow<Unit> = combine(GROUPS.flatMap { it.second }.map { graph.settings.flow(it) }) { }
    private val built = combine(graph.status.all(), settings, keysChanged) { statuses, _, _ -> statuses }.map { build(it) }

    val state: StateFlow<StatusState> = combine(built, report, undo) { s, r, u -> s.copy(report = r, undo = u) }
        // Stops as soon as the page is left, so that everything is worked out again when it is opened: not all of it can be watched.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), StatusState())

    fun refresh() { keysChanged.value++ }

    fun on(event: StatusEvent) {
        when (event) {
            StatusEvent.AddTile -> addTile(graph)
            StatusEvent.MakeReport -> viewModelScope.launch { report.value = makeReport() }
            is StatusEvent.Change -> run(event.action)
            StatusEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            undo.value = try { graph.runner.run(action).let { StatusUndo(it.line, it.logId) } } catch (e: CantDo) { StatusUndo(e.message!!, null) }
            fading?.cancel()
            fading = launch { delay(6_000); undo.value = null }
        }
    }

    private suspend fun build(statuses: List<Status>): StatusState {
        val now = graph.clock.now()
        val today = graph.clock.today()
        val facts = healthFacts(statuses, now)
        val lines = health(facts, now, graph.clock.zone())
        val going = going(graph.db.appQueries().goingFacts(graph.clock), today)
        val groups = GROUPS.map { (name, settings) -> SettingGroup(name, settings.map { s -> SettingItem(s, graph.settings.get(s) as Any) }) }
        // The battery question comes back whenever the phone may stop me, so that the Phone line always leads to something to do.
        val skipped = Step.entries.filter { step ->
            (step == Step.BATTERY && !facts.phoneBackground) || statuses.any { it.id == "first:${step.page}" && it.detail == "skipped" }
        }
        return StatusState(
            loading = false,
            open = lines.filter { !it.good || it.id == "money" },
            folded = lines.filter { it.good && it.id != "money" },
            allRunning = lines.all { it.good },
            going = going, groups = groups, skipped = skipped,
            noKey = !facts.aiKey,
            addTile = statuses.none { it.id == TILE && it.detail == TILE_THERE },
        )
    }

    private suspend fun healthFacts(statuses: List<Status>, now: Long): HealthFacts {
        val byId = statuses.associateBy { it.id }
        val searches = statuses.filter { it.id.startsWith("search:") }
        val money = graph.moneyBook.now()
        return HealthFacts(
            searchOkAt = searches.mapNotNull { it.lastOkAt }.maxOrNull(),
            searchFailing = searches.any { !it.ok },
            digestAt = graph.db.appQueries().newestDigest().first()?.builtAt,
            backupFolder = graph.settings.get(Settings.backupFolder).isNotBlank(),
            backupOkAt = byId["backup"]?.lastOkAt,
            desktopOn = graph.settings.get(Settings.desktopOn),
            desktopOkAt = byId["desktop"]?.lastOkAt,
            desktopLateDays = graph.settings.get(Settings.desktopLateDays),
            aiOn = graph.settings.get(Settings.aiOn),
            aiOkAt = byId["ai"]?.lastOkAt,
            aiFailing = byId["ai"]?.ok == false,
            moneyInr = money.spent.roundToInt(),
            limitInr = money.limit.roundToInt(),
            level = money.level,
            mailOn = graph.keys.get(KeyName.MAIL_ADDRESS) != null,
            mailOkAt = byId["mail"]?.lastOkAt,
            phoneBackground = phoneCanWorkInBackground(),
            aiKey = !graph.keys.get(KeyName.OPENROUTER).isNullOrBlank(),
        )
    }

    /** Read live, each time: the battery setting and the phone's background limits. */
    private fun phoneCanWorkInBackground(): Boolean {
        val power = graph.context.getSystemService(PowerManager::class.java)
        val activity = graph.context.getSystemService(ActivityManager::class.java)
        return power.isIgnoringBatteryOptimizations(graph.context.packageName) &&
            !(Build.VERSION.SDK_INT >= 28 && activity.isBackgroundRestricted)
    }

    private suspend fun makeReport(): String {
        val info = graph.context.packageManager.getPackageInfo(graph.context.packageName, 0)
        return report(
            ReportFacts(
                madeAt = graph.clock.now(), appVersion = info.versionName.orEmpty(), appCode = info.longVersionCode.toInt(),
                dataVersion = graph.db.openHelper.readableDatabase.version, phone = "${Build.MANUFACTURER} ${Build.MODEL}", android = Build.VERSION.RELEASE,
                model = graph.settings.get(Settings.aiModel), statuses = graph.status.all().first(),
            ),
            graph.clock.zone(),
        )
    }
}

/** The blocks the other areas bring to Log and status, each with its own model. */
@Composable fun statusBlocks(graph: AppGraph): Blocks {
    val status = viewModel<StatusModel>(key = "log-status") { StatusModel(graph) }
    val log = viewModel<LogModel>(key = "log-status:log") { LogModel(graph) }
    val money = viewModel<MoneyModel>(key = "log-status:money") { MoneyModel(graph) }
    val keys = viewModel<KeysModel>(key = "log-status:keys") { KeysModel(graph) }
    val desktop = viewModel<DesktopModel>(key = "log-status:desktop") { DesktopModel(graph) }
    val backup = viewModel<BackupModel>(key = "log-status:backup") { BackupModel(graph) }
    val logState by log.state.collectAsStateWithLifecycle()
    val moneyState by money.state.collectAsStateWithLifecycle()
    val keysState by keys.state.collectAsStateWithLifecycle()
    val desktopState by desktop.state.collectAsStateWithLifecycle()
    val backupState by backup.state.collectAsStateWithLifecycle()
    return Blocks(
        logState, log::on, moneyState,
        keysState, { keys.on(it); desktop.refresh(); status.refresh() },
        backupState, backup::on,
        desktopState, desktop::on,
    )
}
