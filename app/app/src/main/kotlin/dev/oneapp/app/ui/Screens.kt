package dev.oneapp.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.theme.Look
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.notes.NotesEvent
import dev.oneapp.app.ui.notes.NotesModel
import dev.oneapp.app.ui.projects.DecisionAlone
import dev.oneapp.app.ui.projects.ProjectModel
import dev.oneapp.app.ui.projects.ProjectScreen
import dev.oneapp.app.ui.projects.ProjectsEvent
import dev.oneapp.app.ui.projects.ProjectsModel
import dev.oneapp.app.ui.projects.ProjectsScreen
import dev.oneapp.app.ui.finetuning.FineTuningModel
import dev.oneapp.app.ui.finetuning.FineTuningScreen
import dev.oneapp.app.ui.likes.LikesModel
import dev.oneapp.app.ui.likes.LikesScreen
import dev.oneapp.app.ui.notes.NotesScreen
import dev.oneapp.app.ui.note.NoteModel
import dev.oneapp.app.ui.note.NoteScreen
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables

/**
 * What each route shows: one paragraph per route. A package that makes a screen replaces its paragraph here.
 * A screen that shows one thing gets a model of its own: viewModel(key = "project:${route.id}") { ProjectModel(graph, route.id) }.
 */
@Composable fun Screen(route: Route, graph: AppGraph, nav: Nav) {
    when (route) {
        Route.Today -> Later()

        Route.Projects -> ProjectsHome(graph, nav)

        Route.Following -> Later()

        Route.Notes -> NotesHome(graph, nav)

        Route.Tasks -> Later()

        is Route.DigestOf -> Later()

        Route.Digests -> Later()

        is Route.ProjectOf -> ProjectHome(graph, nav, route.id)

        is Route.GoalOf -> Later()

        is Route.TopicOf -> Later()

        is Route.SourceOf -> Later()

        is Route.Findings -> Later()

        Route.Opportunities -> Later()

        is Route.NoteOf -> NoteOf(graph, route.id)

        is Route.OneThing -> if (route.kind == Kind.DECISION) DecisionHome(graph, route.id) else OneThing(route.kind)

        is Route.LogStatus -> Later()

        Route.Profile -> Later()

        Route.Likes -> LikesHome(graph)

        Route.FineTuning -> FineTuningHome(graph)

        is Route.Study -> Later()

        is Route.BoxScreen -> Later()

        is Route.FirstStart -> FirstStart(route.step)

        Route.Restore -> Later()

        Route.Import -> Later()
    }
}

/** The starter's example screen, until its package puts the real Notes here. */
@Composable private fun NotesHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<NotesModel> { NotesModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    NotesScreen(state) { if (it is NotesEvent.Open) nav.go(Route.NoteOf(it.id)) else model.on(it) }
}

/** The Projects list. Opening a project goes to its page; everything else goes to the model. */
@Composable private fun ProjectsHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<ProjectsModel> { ProjectsModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    ProjectsScreen(state) { event ->
        when (event) {
            is ProjectsEvent.Open -> nav.go(Route.ProjectOf(event.id))
            ProjectsEvent.Import -> nav.go(Route.Import)
            else -> model.on(event)
        }
    }
}

/** One project's page: where I was, the next step, and its sections. Opening a sleeping one wakes it. */
@Composable private fun ProjectHome(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<ProjectModel>(key = "project:$id") { ProjectModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    ProjectScreen(state, nav.go, model::on)
}

/** One decision on its own. Its project is not woken by this: I opened the decision, not the project. */
@Composable private fun DecisionHome(graph: AppGraph, id: String) {
    val projectId by produceState<String?>(null, id) { value = graph.store.get(Tables.decision, id)?.projectId.orEmpty() }
    val pid = projectId ?: return
    val model = viewModel<ProjectModel>(key = "decision:$id") { ProjectModel(graph, pid, wake = false) }
    val state by model.state.collectAsStateWithLifecycle()
    DecisionAlone(state, id, model::on)
}

/** A note: its text, where it's filed, and the sheets over it. After a delete it stays, with Undo. */
@Composable private fun NoteOf(graph: AppGraph, id: String) {
    val model = viewModel<NoteModel>(key = "note:$id") { NoteModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    NoteScreen(state, model::on)
}

/** Fine tuning: every setting that sits in the folded list at the end of Log and status. */
@Composable private fun FineTuningHome(graph: AppGraph) {
    val model = viewModel<FineTuningModel>(key = "fine-tuning") { FineTuningModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    FineTuningScreen(state, model::on)
}

/** What it thinks I like: topics, sources and kinds, each with a choice of weight. */
@Composable private fun LikesHome(graph: AppGraph) {
    val model = viewModel<LikesModel>(key = "likes") { LikesModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    LikesScreen(state, model::on)
}

/** The first start, one question per page. Unbuilt until its package lands here. */
@Suppress("UNUSED_PARAMETER")
@Composable fun FirstStart(step: String? = null) = Later()

/** Anything without a screen of its own, opened as one card. One line per kind; later packages replace their line. */
@Composable private fun OneThing(kind: Kind) {
    when (kind) {
        Kind.NOTE -> Later()
        Kind.PHOTO -> Later()
        Kind.PAGE -> Later()
        Kind.PROJECT -> Later()
        Kind.DECISION -> Later()
        Kind.TASK -> Later()
        Kind.TIMER -> Later()
        Kind.TIME_ENTRY -> Later()
        Kind.GOAL -> Later()
        Kind.MILESTONE -> Later()
        Kind.HABIT -> Later()
        Kind.STUDY_SUBJECT -> Later()
        Kind.STUDY_CARD -> Later()
        Kind.TOPIC -> Later()
        Kind.SOURCE -> Later()
        Kind.FINDING -> Later()
        Kind.DIGEST -> Later()
        Kind.POST_IDEA -> Later()
        Kind.POST_PLACE -> Later()
        Kind.PROFILE_FACT -> Later()
        Kind.CHAT_TURN -> Later()
        Kind.ASK -> Later()
        Kind.SETTING -> Later()
        Kind.LOG -> Later()
    }
}

@Composable private fun Later() = Empty("This comes later.", Modifier.padding(horizontal = Look.space.side))
