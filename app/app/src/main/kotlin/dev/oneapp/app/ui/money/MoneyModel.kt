package dev.oneapp.app.ui.money

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.storedValue
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.ModelList
import dev.oneapp.core.ai.ModelRow
import dev.oneapp.core.model.By
import dev.oneapp.core.money.Level
import dev.oneapp.core.status.offWords
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import dev.oneapp.data.query.MoneyMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** One line of a list on the page: its text, its muted end, and the change it offers (models only). */
data class MoneyRow(
    val line: String, val muted: String? = null, val change: Action.ChangeSetting? = null,
    /** For a model: "In use" or "A spare", and the button that keeps it as a spare or takes it off. */
    val tag: String? = null, val spare: Action.ChangeSetting? = null, val spareWords: String? = null,
)

/** Everything the money page shows, ready to draw: words and rupees are made here, not in the composable. */
data class MoneyState(
    val loading: Boolean = true,
    val headline: String = "",
    val nothing: Boolean = false,
    val byJob: List<MoneyRow> = emptyList(),
    val byService: List<MoneyRow> = emptyList(),
    val byDay: List<MoneyRow> = emptyList(),
    val earlier: List<MoneyRow> = emptyList(),
    val models: List<MoneyRow> = emptyList(),
    val settings: List<SettingItem> = emptyList(),
    /** What is off while money is short. */
    val off: String? = null,
)

/** The settings the page changes, as they are stored now. */
data class MoneyPrefs(val aiOn: Boolean, val model: String, val spare: List<String>, val off: List<String>, val limit: Int, val askAbove: Int)

sealed interface MoneyEvent {
    /** A change of a setting, from a row or a Change button: the host runs it. */
    data class Change(val action: Action.ChangeSetting) : MoneyEvent
}

/** The words of each job, as the page shows them. A job not listed here is shown by its name, never guessed at. */
private val JOB_WORDS = mapOf(
    "write_card" to "Writing cards", "read_long" to "Reading long pieces", "split_issue" to "Splitting newsletters",
    "next_queries" to "Proper digs", "write_account" to "Proper digs", "group_lines" to "Grouping headlines",
    "read_note" to "Sorting notes and tasks", "split_task" to "Sorting notes and tasks", "plan_topic" to "Search plans",
    "back" to "Picking projects up", "check_fit" to "Checking opportunities", "post_ideas" to "Ideas for posts",
    "understand" to "The box and questions", "answer" to "The box and questions", "study_cards" to "Study questions",
    "search" to "Searches",
)

/** Whole rupees, with a comma from a thousand: ₹2,000. */
fun rupees(x: Double): String = "₹" + "%,d".format(Locale.ENGLISH, Math.round(x))

private fun uses(n: Int) = if (n == 1) "1 use" else "$n uses"

private fun monthName(month: String): String = YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))

/** The money page's state from the month's figures, the models on the list and the settings as they are now. */
fun moneyStateOf(m: MoneyMonth, list: List<ModelRow>, p: MoneyPrefs, level: Level = Level.NORMAL, providers: List<String> = emptyList()): MoneyState {
    val current = list.firstOrNull { it.id == p.model }
    val base = ModelList.base(m.aiRupees30, m.aiDays30)
    fun change(id: String) = Action.ChangeSetting(Settings.aiModel.key, storedValue(Settings.aiModel, id))
    fun pace(model: ModelRow) = ModelList.monthAtPace(model, current, base)?.let { "about ${rupees(it)} a month at your pace" } ?: "Cost at your pace: unknown"
    fun row(id: String, muted: String): MoneyRow {
        val kept = id in p.spare
        val spares = if (kept) p.spare - id else p.spare + id
        val spare = Action.ChangeSetting(Settings.aiSpareModels.key, storedValue(Settings.aiSpareModels, spares)).takeIf { kept || id != p.model }
        return MoneyRow(
            id, muted, if (id == p.model) null else change(id), if (id == p.model) "In use" else "A spare".takeIf { kept },
            spare, spare?.let { if (kept) "Take off spares" else "Keep as spare" },
        )
    }
    // A spare that is no longer on the list still has its row, so that it can be taken off.
    val listed = list.map { it.id }.toSet()
    val models = (if (current == null) listOf(row(p.model, "Cost at your pace: unknown")) else emptyList()) +
        list.map { row(it.id, pace(it)) } +
        p.spare.filter { it !in listed && it != p.model }.map { row(it, "Cost at your pace: unknown") }
    return MoneyState(
        loading = false,
        headline = "${rupees(m.total)} of ${rupees(p.limit.toDouble())} this month",
        nothing = m.byJob.isEmpty(),
        byJob = m.byJob.map { MoneyRow(JOB_WORDS[it.job] ?: it.job, "${rupees(it.inr)} · ${uses(it.uses)}") },
        byService = m.byService.map {
            val name = if (it.providers > 0) "AI (${it.providers} ${if (it.providers == 1) "provider" else "providers"})" else it.name.replaceFirstChar { c -> c.uppercase() }
            MoneyRow(name, "${rupees(it.inr)} · ${uses(it.uses)}")
        },
        byDay = m.byDay.map { MoneyRow("${it.day.dayOfMonth} ${it.day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}", rupees(it.inr)) },
        earlier = m.earlier.map { MoneyRow(monthName(it.month), rupees(it.inr)) },
        models = models,
        off = offWords(level),
        settings = listOf(
            SettingItem(Settings.aiOn, p.aiOn), SettingItem(Settings.aiSpareModels, p.spare), SettingItem(Settings.aiProvidersOff, p.off, providers),
            SettingItem(Settings.monthLimitInr, p.limit), SettingItem(Settings.askAboveInr, p.askAbove),
        ),
    )
}

/** The AI and money page. It reads the books and sends one change at a time; it holds no logic of its own. */
class MoneyModel(private val graph: AppGraph) : ViewModel() {
    private val month = YearMonth.from(graph.clock.today()).toString()

    private val models: Flow<Pair<List<ModelRow>, List<String>>> = flow { emit(graph.aiDesk.models() to graph.aiDesk.providerNames()) }

    private val prefs: Flow<MoneyPrefs> = combine(
        combine(graph.settings.flow(Settings.aiOn), graph.settings.flow(Settings.aiModel), graph.settings.flow(Settings.aiSpareModels),
            graph.settings.flow(Settings.aiProvidersOff), graph.settings.flow(Settings.monthLimitInr)) { on, model, spare, off, limit ->
            MoneyPrefs(on, model, spare, off, limit, 0)
        },
        graph.settings.flow(Settings.askAboveInr),
    ) { p, ask -> p.copy(askAbove = ask) }

    val state: StateFlow<MoneyState> = combine(graph.moneyPage.month(month), models, prefs) { m, (list, providers), p ->
        moneyStateOf(m, list, p, graph.moneyBook.now().level, providers)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyState())

    fun on(event: MoneyEvent) {
        when (event) {
            is MoneyEvent.Change -> viewModelScope.launch { graph.runner.run(event.action, By.ME) }
        }
    }
}
