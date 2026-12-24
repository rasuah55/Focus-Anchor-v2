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
import dev.oneapp.app.ui.growth.GoalModel
import dev.oneapp.app.ui.growth.GoalScreen
import dev.oneapp.app.ui.growth.GrowthSection
import dev.oneapp.app.ui.growth.StudyEvent
import dev.oneapp.app.ui.growth.StudyModel
import dev.oneapp.app.ui.growth.StudyScreen
import androidx.compose.runtime.LaunchedEffect
import dev.oneapp.app.ui.notes.NotesScreen
import dev.oneapp.app.ui.note.NoteModel
import dev.oneapp.app.ui.note.NoteScreen
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.core.model.Kind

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

        is Route.ProjectOf -> Later()

        is Route.GoalOf -> GoalOf(graph, nav, route.id)

        is Route.TopicOf -> Later()

        is Route.SourceOf -> Later()

        is Route.Findings -> Later()

        Route.Opportunities -> Later()

        is Route.NoteOf -> NoteOf(graph, route.id)

        is Route.OneThing -> OneThing(route.kind)

        is Route.LogStatus -> Later()

        Route.Profile -> Later()

        Route.Likes -> LikesHome(graph)

        Route.FineTuning -> FineTuningHome(graph)

        is Route.Study -> StudyOf(graph, nav, route.subjectId)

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
    ProjectsScreen(state, goals = { GrowthSection(graph, nav.go) }) { event ->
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

/** A goal: its milestones and what is under it. Once it is deleted the screen goes back. */
@Composable private fun GoalOf(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<GoalModel>(key = "goal:$id") { GoalModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    GoalScreen(state, model::on)
}

/** A study subject: its questions, one at a time, and its settings. Once it is deleted the screen goes back. */
@Composable private fun StudyOf(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<StudyModel>(key = "study:$id") { StudyModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    StudyScreen(state) { if (it is StudyEvent.Open) nav.go(it.route) else model.on(it) }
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
