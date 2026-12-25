package dev.oneapp.app.ui.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.FilterPlace
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.model.Status
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.ProjectRow
import dev.oneapp.data.query.ProjectSection
import dev.oneapp.data.query.filtered
import dev.oneapp.data.query.sections
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** One project as the list shows it: its name, one line (next step, else last thing done, else "Nothing yet.") and when it was last worked on. */
data class ProjectItem(val id: String, val title: String, val line: String, val muted: String)

/** One section of the list: how many projects it holds, and the rows up to the limit. */
data class ProjectGroup(val count: Int, val items: List<ProjectItem>)

/** Everything the Projects list shows, ready to draw. */
data class ProjectsState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val total: Int = 0,
    val filter: Filter = Filter(),
    val filterUse: Map<FilterKey, Int> = emptyMap(),
    val places: FilterPlaces = FilterPlaces(),
    val working: ProjectGroup = ProjectGroup(0, emptyList()),
    val asleep: ProjectGroup = ProjectGroup(0, emptyList()),
    val finished: ProjectGroup = ProjectGroup(0, emptyList()),
    val dropped: ProjectGroup = ProjectGroup(0, emptyList()),
    val settings: List<SettingItem> = emptyList(),
    val undo: ProjectsUndo? = null,
) {
    /** The filters are set and leave no project at all. */
    val nothingMatches: Boolean get() = filter.any && total > 0 && working.count + asleep.count + finished.count + dropped.count == 0
}

data class ProjectsUndo(val line: String, val logId: String?)

sealed interface ProjectsEvent {
    data class SetFilter(val filter: Filter) : ProjectsEvent
    data class Start(val name: String) : ProjectsEvent
    data class Open(val id: String) : ProjectsEvent
    data object Import : ProjectsEvent
    data object ShowMore : ProjectsEvent
    data class Change(val action: Action.ChangeSetting) : ProjectsEvent
    data object Undo : ProjectsEvent
    data class NewGoal(val title: String) : ProjectsEvent
    data class NewHabit(val title: String, val times: Int, val windowDays: Int, val remindAt: String) : ProjectsEvent
}

/**
 * The Projects list: its rows from the database, narrowed by the filter, and the settings under More. It runs each change as an action and
 * writes the filter's use into the status book ("filter:<key>", with the days it was used), so the chips in view follow what I use. It never writes by itself.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProjectsModel(private val graph: AppGraph) : ViewModel() {
    private val filter = MutableStateFlow(Filter())
    private val limit = MutableStateFlow(PAGE)
    private val undo = MutableStateFlow<ProjectsUndo?>(null)
    private var fading: Job? = null

    private val rows: Flow<List<ProjectRow>> = combine(filter, limit) { f, l -> f to l }.flatMapLatest { (f, l) ->
        graph.db.projectQueries().filtered(f, graph.clock.today(), graph.clock.zone(), l)
    }

    private val settings: Flow<List<SettingItem>> = combine(Settings.all.filter { it.where == Where.PROJECTS }.map { typed(it) }) { it.toList() }

    private val use: Flow<Map<FilterKey, Int>> = graph.status.all().map { useOf(it, graph.clock.today()) }

    private val places: Flow<FilterPlaces> = graph.db.projectQueries().linkedTopics().map { topics -> FilterPlaces(topics = topics.map { FilterPlace(it.id, it.name) }) }

    val state: StateFlow<ProjectsState> = combine(rows, graph.db.projectQueries().total(), filter, use) { rows, total, f, u ->
        val now = graph.clock.now()
        val zone = graph.clock.zone()
        val sections = rows.sections()
        ProjectsState(
            loading = false, today = graph.clock.today(), total = total, filter = f, filterUse = u,
            working = sections.working.group(now, zone), asleep = sections.asleep.group(now, zone),
            finished = sections.finished.group(now, zone), dropped = sections.dropped.group(now, zone),
        )
    }.combine(settings) { s, items -> s.copy(settings = items) }
        .combine(places) { s, p -> s.copy(places = p) }
        .combine(undo) { s, u -> s.copy(undo = u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProjectsState())

    fun on(event: ProjectsEvent) {
        when (event) {
            is ProjectsEvent.SetFilter -> setFilter(event.filter)
            is ProjectsEvent.Start -> run(Action.AddProject(event.name))
            is ProjectsEvent.Open, ProjectsEvent.Import -> Unit     // other screens; the list changes nothing
            ProjectsEvent.ShowMore -> limit.value += PAGE
            is ProjectsEvent.Change -> run(event.action)
            ProjectsEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it)) }
            is ProjectsEvent.NewGoal -> run(Action.AddGoal(event.title))
            is ProjectsEvent.NewHabit -> run(Action.AddHabit(event.title, event.times, event.windowDays, event.remindAt))
        }
    }

    /** Each key that becomes set is used once today. The rows follow the new filter at once. */
    private fun setFilter(new: Filter) {
        val old = filter.value
        filter.value = new
        limit.value = PAGE
        val started = keysSet(new) - keysSet(old)
        if (started.isEmpty()) return
        viewModelScope.launch {
            val today = graph.clock.today()
            started.forEach { key ->
                val id = "filter:${key.name.lowercase()}"
                val days = daysIn(graph.status.get(id), today) + today
                graph.status.ok(id, days.joinToString(","))
            }
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            val line = try { graph.runner.run(action).let { ProjectsUndo(it.line, it.logId) } } catch (e: CantDo) { ProjectsUndo(e.message!!, null) }
            undo.value = line
            fading?.cancel()
            fading = launch { delay(6_000); undo.value = null }
        }
    }

    private fun typed(s: Setting<*>): Flow<SettingItem> = typedFlow(s)

    private fun <T> typedFlow(s: Setting<T>): Flow<SettingItem> = graph.settings.flow(s).map { SettingItem(s, it as Any) }

    private fun ProjectSection.group(now: Long, zone: ZoneId) = ProjectGroup(count, rows.map { item(it, now, zone) })

    private fun item(r: ProjectRow, now: Long, zone: ZoneId) = ProjectItem(
        id = r.id, title = r.title, line = r.nextStep ?: r.lastDone ?: "Nothing yet.",
        // ageWords says "on Friday" for a week or less; the sentence already says "on".
        muted = "Last worked on " + ageWords(r.lastWorkAt, now, zone).removePrefix("on "),
    )

    internal companion object {
        private const val PAGE = 50

        /** The filter keys that are set in a filter. */
        fun keysSet(f: Filter): Set<FilterKey> = buildSet {
            if (f.topicId != null) add(FilterKey.TOPIC)
            if (f.projectId != null) add(FilterKey.PROJECT)
            if (f.kinds.isNotEmpty()) add(FilterKey.KIND)
            if (f.sourceId != null) add(FilterKey.SOURCE)
            if (f.from != null || f.to != null) add(FilterKey.DATE)
            if (f.deadline != null) add(FilterKey.DEADLINE)
            if (f.opened != null) add(FilterKey.OPENED)
            if (f.label != null) add(FilterKey.LABEL)
        }

        /** The days of the last 30 a filter was used on, as its status keeps them: ISO dates with commas between. */
        fun daysIn(status: Status?, today: LocalDate): Set<LocalDate> = status?.detail.orEmpty().split(',')
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .filter { it > today.minusDays(30) && it <= today }.toSet()

        /** Days used in the last 30, per key, from the statuses "filter:<key>". */
        fun useOf(statuses: List<Status>, today: LocalDate): Map<FilterKey, Int> = FilterKey.entries
            .associateWith { key -> daysIn(statuses.firstOrNull { it.id == "filter:${key.name.lowercase()}" }, today).size }
            .filterValues { it > 0 }
    }
}
