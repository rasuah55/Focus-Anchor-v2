package dev.oneapp.app.ui.posts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.FilterPlace
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.posts.Section
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import dev.oneapp.data.action.seedPlaces
import dev.oneapp.data.query.IdeaProject
import dev.oneapp.data.query.IdeaSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How many cards the box and a project show when I ask. */
private const val BEST = 3

/** One "Based on" row: its title, then what it is and its date. */
data class SourceItem(val kind: Kind, val id: String, val title: String, val muted: String)

/** One idea as its card shows it. muted is the closed card's line; places are the lines under "Where it could go". */
data class IdeaItem(
    val id: String, val point: String, val state: PostIdeaState, val whyNow: String, val urgency: String, val muted: String,
    val missing: String? = null, val toWait: String? = null, val sources: List<SourceItem> = emptyList(), val places: List<String> = emptyList(),
)

/** What the ideas are narrowed to; null = anything. */
data class IdeaFilter(val placeId: String? = null, val format: String? = null, val projectId: String? = null, val field: String? = null) {
    val any: Boolean get() = this != IdeaFilter()
}

/** What the open ideas can be narrowed to. */
data class IdeaChoices(
    val places: List<FilterPlace> = emptyList(), val formats: List<String> = emptyList(), val projects: List<FilterPlace> = emptyList(),
    val fields: List<String> = emptyList(),
)

/** ideas = those that match the filter; any = there are ideas at all; none = what "Give me ideas" said when it found nothing. */
data class PostIdeasState(
    val loading: Boolean = true, val ideas: List<IdeaItem> = emptyList(), val any: Boolean = false, val filter: IdeaFilter = IdeaFilter(),
    val choices: IdeaChoices = IdeaChoices(), val settings: List<SettingItem> = emptyList(), val working: Boolean = false, val none: String? = null,
    val undo: UndoState? = null, val places: List<PostPlace> = emptyList(),
)

sealed interface PostEvent {
    data class Open(val kind: Kind, val id: String) : PostEvent
    data class Set(val id: String, val state: PostIdeaState) : PostEvent
    data class MakeTask(val id: String, val point: String) : PostEvent
    data class MakeProject(val id: String, val point: String) : PostEvent
    data class Narrow(val filter: IdeaFilter) : PostEvent
    data class Change(val change: Action.ChangeSetting) : PostEvent
    data object Suggest : PostEvent
    /** "Places and formats" was opened. */
    data object Places : PostEvent
    data class SavePlace(val place: Action.SetPostPlace) : PostEvent
    data class RemovePlace(val id: String) : PostEvent
    data object Undo : PostEvent
}

/** The open ideas; with [focus] that one idea in whatever state it is; with [only] the best three still open of those. */
class PostIdeasModel(private val graph: AppGraph, private val focus: String? = null, private val only: List<String>? = null) : ViewModel() {
    private class Rows(val ideas: List<PostIdea>, val sources: List<IdeaSource>, val projects: List<IdeaProject>, val places: List<PostPlace>)
    private data class View(val filter: IdeaFilter = IdeaFilter(), val working: Boolean = false, val none: String? = null)

    private val queries = graph.db.postQueries()
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }
    private val view = MutableStateFlow(View())
    private val ideas = when {
        focus != null -> queries.one(focus).map { listOfNotNull(it) }
        only != null -> queries.open().map { open -> Section.best(open.filter { it.id in only }).take(BEST) }
        else -> queries.open()
    }
    private val rows = combine(ideas, queries.sources(focus.orEmpty()), queries.projects(), queries.places(), ::Rows)
    private val settings = combine(graph.settings.flow(Settings.postsOpen), graph.settings.flow(Settings.postSubjectDays)) { open, days ->
        listOf(SettingItem(Settings.postsOpen, open), SettingItem(Settings.postSubjectDays, days))
    }

    val state: StateFlow<PostIdeasState> = combine(rows, settings, view, undoing.line) { r, s, v, u -> build(r, v).copy(settings = s, undo = u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PostIdeasState())

    fun on(event: PostEvent) {
        when (event) {
            is PostEvent.Set -> run(Action.SetPostIdea(event.id, event.state))
            is PostEvent.MakeTask -> run(Action.AddTask("Write: ${event.point}", fromKind = Kind.POST_IDEA, fromId = event.id))
            is PostEvent.MakeProject -> run(Action.AddProject(event.point.take(60).trim(), madeFromKind = Kind.POST_IDEA, madeFromId = event.id))
            is PostEvent.Narrow -> view.value = view.value.copy(filter = event.filter)
            is PostEvent.Change -> run(event.change)
            PostEvent.Suggest -> suggest()
            PostEvent.Undo -> undoing.line.value?.logId?.let { run(Action.UndoEntry(it)) }
            // The list starts as the usual places, also before the first ideas were made.
            PostEvent.Places -> { viewModelScope.launch { seedPlaces(graph.store) } }
            is PostEvent.SavePlace -> run(event.place)
            is PostEvent.RemovePlace -> run(Action.Delete(Kind.POST_PLACE, event.id))
            is PostEvent.Open -> Unit
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch { undoing.run(action) }
    }

    private fun suggest() {
        if (view.value.working) return
        view.value = view.value.copy(working = true, none = null)
        viewModelScope.launch {
            var none: String? = null
            try {
                val out = undoing.run(Action.SuggestPosts())
                if (out != null && out.ids.isEmpty()) none = out.line
            } finally {
                view.value = view.value.copy(working = false, none = none)
            }
        }
    }

    private fun build(r: Rows, v: View): PostIdeasState {
        val byId = r.places.associateBy { it.id }
        val projectsOf = r.projects.groupBy({ it.ideaId }, { it.projectId })
        val f = v.filter
        val shown = r.ideas.filter { idea ->
            (f.placeId == null || idea.fits.any { it.placeId == f.placeId }) &&
                (f.format == null || idea.fits.any { byId[it.placeId]?.format == f.format }) &&
                (f.projectId == null || f.projectId in projectsOf[idea.id].orEmpty()) &&
                (f.field == null || f.field in idea.fields)
        }
        val sources = r.sources.groupBy { it.ideaId }
        val used = r.ideas.flatMap { i -> i.fits.map { it.placeId } }.toSet()
        val inUse = r.places.filter { it.id in used }
        val ids = r.ideas.map { it.id }.toSet()
        val choices = IdeaChoices(
            places = inUse.map { FilterPlace(it.id, placeName(it)) },
            formats = inUse.map { it.format }.distinct(),
            projects = r.projects.filter { it.ideaId in ids }.map { FilterPlace(it.projectId, it.title) }.distinct(),
            fields = r.ideas.flatMap { it.fields }.distinct().sorted(),
        )
        return PostIdeasState(
            loading = false, ideas = shown.map { item(it, sources[it.id].orEmpty(), byId) }, any = r.ideas.isNotEmpty(), filter = f,
            choices = choices, working = v.working, none = v.none, places = r.places,
        )
    }

    private fun item(idea: PostIdea, sources: List<IdeaSource>, places: Map<String, PostPlace>): IdeaItem {
        val urgency = when (idea.urgency) { Urgency.NOW -> "Now"; Urgency.SOON -> "Soon"; Urgency.ANY_TIME -> "Any time" }
        // A place removed since the idea was made has no line.
        val fits = idea.fits.mapNotNull { fit -> places[fit.placeId]?.let { fit to it } }
        val best = fits.firstOrNull()?.second
        val today = graph.clock.today()
        return IdeaItem(
            idea.id, idea.point, idea.state, idea.whyNow, urgency,
            muted = listOfNotNull(best?.name, best?.format, urgency).joinToString(" · "),
            missing = idea.missing, toWait = idea.toWait,
            sources = sources.map { s ->
                val title = s.title.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                SourceItem(s.kind, s.id, title, "${s.kind.name.lowercase()} · ${date(graph.clock.dayOf(s.at), today)}")
            },
            places = fits.map { (fit, place) ->
                listOfNotNull("${place.name} ${place.format}", place.account, fit.shape.takeIf { it.isNotBlank() }).joinToString(" · ") +
                    if (fit.angle.isBlank()) "" else ": ${fit.angle}"
            },
        )
    }
}

/** A place in one line: "X · thread · balcony account". */
fun placeName(place: PostPlace): String = listOfNotNull(place.name, place.format, place.account).joinToString(" · ")

private fun date(day: LocalDate, today: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
