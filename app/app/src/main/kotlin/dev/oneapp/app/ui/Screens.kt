package dev.oneapp.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.theme.Look
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.notes.NotesEvent
import dev.oneapp.app.ui.notes.NotesModel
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
import dev.oneapp.app.ui.tasks.TasksModel
import dev.oneapp.app.ui.tasks.OneTaskScreen
import dev.oneapp.app.ui.tasks.TasksScreen
import dev.oneapp.app.ui.today.TodayModel
import dev.oneapp.app.ui.today.TodayScreen
import dev.oneapp.core.model.Kind

/**
 * What each route shows: one paragraph per route. A package that makes a screen replaces its paragraph here.
 * A screen that shows one thing gets a model of its own: viewModel(key = "project:${route.id}") { ProjectModel(graph, route.id) }.
 */
@Composable fun Screen(route: Route, graph: AppGraph, nav: Nav) {
    when (route) {
        Route.Today -> TodayHome(graph, nav)

        Route.Projects -> ProjectsHome(graph, nav)

        Route.Following -> Later()

        Route.Notes -> NotesHome(graph, nav)

        Route.Tasks -> TasksHome(graph)

        is Route.DigestOf -> Later()

        Route.Digests -> Later()

        is Route.ProjectOf -> Later()

        is Route.GoalOf -> Later()

        is Route.TopicOf -> Later()

        is Route.SourceOf -> Later()

        is Route.Findings -> Later()

        Route.Opportunities -> Later()

        is Route.NoteOf -> NoteOf(graph, route.id)

        is Route.OneThing -> OneThing(graph, route.kind, route.id)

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

/** Today: where things stand, what is next, the digest. The Next card is not placed yet; its package puts it in the slot. */
@Composable private fun TodayHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<TodayModel>(key = "today") { TodayModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    TodayScreen(state, model::on, nav.go)
}

/** Tasks: what needs doing, one short list across all projects. */
@Composable private fun TasksHome(graph: AppGraph) {
    val model = viewModel<TasksModel>(key = "tasks") { TasksModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    TasksScreen(state, model::on, model::chipsFor)
}

/** One task on its own, opened from a card or a notice: its card, open, and its sheets. */
@Composable private fun OneTaskHome(graph: AppGraph, id: String) {
    val model = viewModel<TasksModel>(key = "task:$id") { TasksModel(graph, focus = id) }
    val state by model.state.collectAsStateWithLifecycle()
    OneTaskScreen(state, model::on)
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
@Composable private fun OneThing(graph: AppGraph, kind: Kind, id: String) {
    when (kind) {
        Kind.NOTE -> Later()
        Kind.PHOTO -> Later()
        Kind.PAGE -> Later()
        Kind.PROJECT -> Later()
        Kind.DECISION -> Later()
        Kind.TASK -> OneTaskHome(graph, id)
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
