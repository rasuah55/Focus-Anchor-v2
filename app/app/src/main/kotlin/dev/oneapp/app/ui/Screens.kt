package dev.oneapp.app.ui

import kotlinx.coroutines.launch
import dev.oneapp.core.today
import dev.oneapp.app.ui.digest.catchUpName
import dev.oneapp.app.ui.digest.catchUpState
import dev.oneapp.app.ui.digest.CatchUpState
import dev.oneapp.app.ui.digest.CatchUpPage
import androidx.compose.runtime.rememberCoroutineScope
import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.source.SourcePage
import dev.oneapp.app.ui.tasks.TimeSection
import dev.oneapp.app.ui.tasks.TimeModel
import dev.oneapp.app.ui.projects.MoreModel
import dev.oneapp.app.ui.projects.MoreExtras
import dev.oneapp.app.ui.projects.MoreEvent
import dev.oneapp.app.ui.today.TodayPlaced
import dev.oneapp.app.ui.theme.Look
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.box.AnswerHome
import dev.oneapp.app.ui.box.BoxHome
import dev.oneapp.app.ui.notes.NotesEvent
import dev.oneapp.app.ui.notes.NotesModel
import dev.oneapp.app.ui.posts.PostIdeasState
import dev.oneapp.app.ui.opps.OppUndo
import dev.oneapp.app.ui.opps.OppEvent
import dev.oneapp.app.ui.note.NoteUndo
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.notes.NotesChip
import dev.oneapp.app.ui.opps.OpportunitiesModel
import dev.oneapp.app.ui.opps.OpportunitiesScreen
import dev.oneapp.app.ui.opps.OpportunityScreen
import dev.oneapp.app.ui.opps.ProfileModel
import dev.oneapp.app.ui.opps.ProfileScreen
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.posts.PostEvent
import dev.oneapp.app.ui.posts.PostIdeaScreen
import dev.oneapp.app.ui.posts.PostIdeasModel
import dev.oneapp.app.ui.projects.DecisionAlone
import dev.oneapp.app.ui.projects.OffersEvent
import dev.oneapp.app.ui.projects.OffersModel
import dev.oneapp.app.ui.projects.OffersPart
import dev.oneapp.app.ui.projects.SuggestionsEvent
import dev.oneapp.app.ui.projects.SuggestionsModel
import dev.oneapp.app.ui.projects.SuggestionsPart
import dev.oneapp.app.ui.projects.ProjectModel
import dev.oneapp.app.ui.projects.ProjectScreen
import dev.oneapp.app.ui.projects.ProjectsEvent
import dev.oneapp.app.ui.projects.ProjectsModel
import dev.oneapp.app.ui.projects.ProjectsScreen
import dev.oneapp.app.ui.digest.DigestModel
import dev.oneapp.app.ui.digest.DigestScreen
import dev.oneapp.app.ui.digest.DigestsModel
import dev.oneapp.app.ui.digest.DigestsScreen
import dev.oneapp.app.ui.digest.FindingOneScreen
import dev.oneapp.app.ui.digest.FindingsModel
import dev.oneapp.app.ui.digest.FindingsScreen
import dev.oneapp.app.ui.finetuning.FineTuningModel
import dev.oneapp.app.ui.following.AddManyHome
import dev.oneapp.app.ui.source.QuietSourcesHome
import dev.oneapp.app.ui.following.IssueOf
import dev.oneapp.app.ui.finetuning.FineTuningScreen
import dev.oneapp.app.ui.following.Following
import dev.oneapp.app.ui.likes.LikesModel
import dev.oneapp.app.ui.likes.LikesScreen
import dev.oneapp.app.ui.growth.GoalModel
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.action.Action
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.following.PlanSheet
import dev.oneapp.app.ui.following.PlanModel
import dev.oneapp.app.ui.growth.GoalEvent
import dev.oneapp.app.ui.growth.GoalScreen
import dev.oneapp.app.ui.growth.GrowthSection
import dev.oneapp.app.ui.growth.StudyEvent
import dev.oneapp.app.ui.growth.StudyModel
import dev.oneapp.app.ui.growth.StudyScreen
import dev.oneapp.app.ui.bringin.ImportEvent
import dev.oneapp.app.ui.bringin.ImportModel
import dev.oneapp.app.ui.bringin.ImportScreen
import dev.oneapp.app.ui.bringin.ImportState
import dev.oneapp.app.ui.restore.RestoreEvent
import dev.oneapp.app.ui.restore.RestoreModel
import dev.oneapp.app.ui.restore.RestoreScreen
import dev.oneapp.app.ui.status.StatusModel
import dev.oneapp.app.ui.status.StatusScreen
import dev.oneapp.app.ui.status.statusBlocks
import dev.oneapp.app.ui.firststart.FirstStartModel
import dev.oneapp.app.ui.firststart.FirstStartScreen
import dev.oneapp.app.ui.notes.NotesScreen
import dev.oneapp.app.ui.note.NoteModel
import dev.oneapp.app.ui.note.NoteScreen
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.tasks.TasksModel
import dev.oneapp.app.ui.tasks.OneTaskScreen
import dev.oneapp.app.ui.tasks.TasksScreen
import dev.oneapp.app.ui.topic.Topic
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables

/**
 * What each route shows: one paragraph per route. A package that makes a screen replaces its paragraph here.
 * A screen that shows one thing gets a model of its own: viewModel(key = "project:${route.id}") { ProjectModel(graph, route.id) }.
 */
@Composable fun Screen(route: Route, graph: AppGraph, nav: Nav, under: Pair<Kind, String>? = null) {
    when (route) {
        Route.Today -> TodayHome(graph, nav)

        Route.Projects -> ProjectsHome(graph, nav)

        Route.Following -> Following(graph, nav.go)

        Route.Notes -> NotesHome(graph, nav)
        Route.PostIdeas -> NotesPage(graph, nav, viewModel<NotesModel>(key = "notes-places") { NotesModel(graph, NotesChip.IDEAS) })

        Route.Tasks -> TasksHome(graph, nav)

        is Route.DigestOf -> DigestHome(graph, nav, route.day)

        Route.Digests -> DigestsHome(graph, nav)

        is Route.ProjectOf -> ProjectHome(graph, nav, route.id, route.line)

        is Route.GoalOf -> GoalOf(graph, nav, route.id)

        is Route.TopicOf -> Topic(graph, nav, route.id)

        is Route.SourceOf -> SourcePage(graph, nav, route)

        Route.AddMany -> AddManyHome(graph, nav)

        is Route.Findings -> FindingsHome(graph, nav, route)

        Route.Opportunities -> OpportunitiesHome(graph, nav)

        is Route.NoteOf -> NoteOf(graph, nav, route.id)

        is Route.OneThing -> OneThing(graph, route, nav)

        // The line about quiet sources opens them by name, not the whole log.
        is Route.LogStatus -> if (route.part == "sources") QuietSourcesHome(graph, nav) else StatusHome(graph, route.part, nav)

        Route.Profile -> ProfileHome(graph)

        Route.Likes -> LikesHome(graph)

        Route.FineTuning -> FineTuningHome(graph)

        is Route.Study -> StudyOf(graph, nav, route.subjectId)

        is Route.BoxScreen -> BoxHome(graph, nav, route, under)

        is Route.FirstStart -> FirstStartHome(graph, route.step, nav)

        Route.Restore -> RestoreHome(graph, nav)

        Route.Import -> ImportHome(graph, nav)
    }
}

/** One day's digest. */
@Composable private fun DigestHome(graph: AppGraph, nav: Nav, day: String) {
    if (day.startsWith("back-")) return CatchUpHome(graph, nav, day)
    val model = viewModel<DigestModel>(key = "digest:$day") { DigestModel(graph, day) }
    val state by model.state.collectAsStateWithLifecycle()
    DigestScreen(state, model::on, nav.go)
}

/** An older catch-up, by its digest's id. */
@Composable private fun CatchUpHome(graph: AppGraph, nav: Nav, id: String) {
    val state by produceState<CatchUpState?>(null, id) { value = graph.store.get(Tables.digest, id)?.let { catchUpState(graph, it) } }
    val scope = rememberCoroutineScope()
    CatchUpPage(catchUpName(id.removePrefix("back-"), graph.clock.today()), state, { scope.launch { graph.digestOpens.opened(id) } }, nav.go)
}

/** Older digests; what I unfolded is kept with the screen. */
@Composable private fun DigestsHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<DigestsModel>(key = "digests") { DigestsModel(graph, createSavedStateHandle()) }
    val state by model.state.collectAsStateWithLifecycle()
    DigestsScreen(state, model::on, nav.go)
}

/** Notes: every note by month. */
@Composable private fun NotesHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<NotesModel>(key = "notes") { NotesModel(graph) }
    NotesPage(graph, nav, model)
}

/** The list; under "Ideas for posts" the open ideas stand above the notes kept from them. */
@Composable private fun NotesPage(graph: AppGraph, nav: Nav, model: NotesModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val ideas = if (state.chip == NotesChip.IDEAS) viewModel<PostIdeasModel>(key = "notes-ideas") { PostIdeasModel(graph) } else null
    val ideaState = ideas?.state?.collectAsStateWithLifecycle()?.value ?: PostIdeasState()
    NotesScreen(state, ideaState, onIdeas = { if (it is PostEvent.Open) nav.go(routeTo(it.kind, it.id)) else ideas?.on(it) }) {
        when (it) {
            is NotesEvent.Open -> nav.go(Route.NoteOf(it.id))
            NotesEvent.Import -> nav.go(Route.Import)
            NotesEvent.New -> nav.go(Route.BoxScreen("", note = true))
            else -> model.on(it)
        }
    }
}

/** Today: where things stand, what is next, the digest. */
@Composable private fun TodayHome(graph: AppGraph, nav: Nav) = TodayPlaced(graph, nav.go)

/** Tasks: what needs doing, one short list across all projects. */
@Composable private fun TasksHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<TasksModel>(key = "tasks") { TasksModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    TasksScreen(state, model::on, model::chipsFor, nav.go)
}

/** One task on its own, opened from a card or a notice: its card, open, and its sheets. */
@Composable private fun OneTaskHome(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<TasksModel>(key = "task:$id") { TasksModel(graph, focus = id) }
    val state by model.state.collectAsStateWithLifecycle()
    OneTaskScreen(state, model::on, nav.go)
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

/** One project's page: where I was, the next step, and its sections. Opening a sleeping one wakes it. */
@Composable private fun ProjectHome(graph: AppGraph, nav: Nav, id: String, line: Boolean) {
    val model = viewModel<ProjectModel>(key = "project:$id") { ProjectModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    val links = viewModel<SuggestionsModel>(key = "links:$id") { SuggestionsModel(graph, id) }
    val linkState by links.state.collectAsStateWithLifecycle()
    val offers = viewModel<OffersModel>(key = "offers:$id") { OffersModel(graph, id) }
    val offerState by offers.state.collectAsStateWithLifecycle()
    val more = viewModel<MoreModel>(key = "more:$id") { MoreModel(graph, id) }
    val moreState by more.state.collectAsStateWithLifecycle()
    val time = viewModel<TimeModel>(key = "time:$id") { TimeModel(graph, id) }
    val timeState by time.state.collectAsStateWithLifecycle()
    ProjectScreen(
        state, nav.go,
        offered = {
            SuggestionsPart(linkState, nav.go, links::on)
            OffersPart(state.title, offerState, nav.go, offers::on)
        },
        said = { addLine ->
            linkState.undo?.let { u -> UndoLine(u.line, u.logId?.let { { links.on(SuggestionsEvent.Undo) } }) }
            offerState.undo?.let { u -> UndoLine(u.line, u.logId?.let { { offers.on(OffersEvent.Undo) } }) }
            moreState.undo?.let { u -> UndoLine(u.line, u.logId?.let { { more.on(MoreEvent.Undo) } }, onAddLine = u.project?.let { addLine }) }
        },
        more = moreState, onMore = more::on,
        time = { TimeSection(timeState, time::on, titled = false) },
        readLine = model::chipsFor, addLine = line,
        on = model::on,
    )
    MoreExtras(graph, id, state.title, moreState, nav.go, more::on)
    offerState.plan?.let { topic ->
        val plan = viewModel<PlanModel>(key = "watch-plan:$id:${offerState.plans}") { PlanModel(graph, "", planned = topic) }
        val planState by plan.state.collectAsStateWithLifecycle()
        LaunchedEffect(planState.closed) { if (planState.closed) offers.on(OffersEvent.PlanClosed(planState.undo?.let { UndoState(it.line, it.logId) })) }
        if (!planState.closed) PlanSheet(planState, plan::on)
    }
}

/** One decision on its own. Its project is not woken by this: I opened the decision, not the project. */
@Composable private fun DecisionHome(graph: AppGraph, nav: Nav, id: String) {
    val projectId by produceState<String?>(null, id) { value = graph.store.get(Tables.decision, id)?.projectId.orEmpty() }
    val pid = projectId ?: return
    val model = viewModel<ProjectModel>(key = "decision:$id") { ProjectModel(graph, pid, wake = false) }
    val state by model.state.collectAsStateWithLifecycle()
    DecisionAlone(state, id, model::on, nav.go)
}

/** A note: its text, where it's filed, and the sheets over it. After a delete it stays, with Undo. */
@Composable private fun NoteOf(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<NoteModel>(key = "note:$id") { NoteModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    NoteScreen(state) {
        when (it) {
            is NoteEvent.OpenIdea -> nav.go(routeTo(Kind.POST_IDEA, it.id))
            // The sheet it was tapped on closes behind me.
            is NoteEvent.OpenPlace -> { model.on(NoteEvent.ShowFiling(false)); nav.go(routeTo(it.place.kind, it.place.id)) }
            else -> model.on(it)
        }
    }
    val asked = state.plan ?: return
    val sentence = asked.sentence ?: return
    val plan = viewModel<PlanModel>(key = "note-plan:$id:${state.plans}") {
        PlanModel(graph, sentence) {
            when {
                !asked.opportunities -> Action.PlanTopic(it, forKind = Kind.NOTE, forId = id)
                // Words I gave for a sensitive note stand for themselves; the note stays out of the search.
                asked.ownWords -> Action.PlanTopic(it, TopicKind.OPPORTUNITY)
                else -> Action.PlanTopic(it, TopicKind.OPPORTUNITY, forKind = Kind.NOTE, forId = id)
            }
        }
    }
    val planState by plan.state.collectAsStateWithLifecycle()
    LaunchedEffect(planState.closed) { if (planState.closed) model.on(NoteEvent.PlanClosed(planState.undo?.let { NoteUndo(it.line, it.logId) })) }
    if (!planState.closed) PlanSheet(planState, plan::on)
}

/** A goal: its milestones and what is under it. Once it is deleted the screen goes back. */
@Composable private fun GoalOf(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<GoalModel>(key = "goal:$id") { GoalModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    GoalScreen(state) { if (it is GoalEvent.Open) nav.go(routeTo(it.kind, it.id)) else model.on(it) }
    if (state.planning) {
        val plan = viewModel<PlanModel>(key = "goal-plan:$id:${state.plans}") {
            PlanModel(graph, state.title) { Action.PlanTopic(it, TopicKind.OPPORTUNITY, forKind = Kind.GOAL, forId = id) }
        }
        val planState by plan.state.collectAsStateWithLifecycle()
        LaunchedEffect(planState.closed) { if (planState.closed) model.on(GoalEvent.PlanClosed(planState.undo?.let { UndoState(it.line, it.logId) })) }
        if (!planState.closed) PlanSheet(planState, plan::on)
    }
}

/** A study subject: its questions, one at a time, and its settings. Once it is deleted the screen goes back. */
@Composable private fun StudyOf(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<StudyModel>(key = "study:$id") { StudyModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    StudyScreen(state) { if (it is StudyEvent.Open) nav.go(it.route) else model.on(it) }
}

/** Log and status: what isn't running, the settings in their groups, Make a report. part = the group a tap opened it at. */
@Composable private fun StatusHome(graph: AppGraph, part: String?, nav: Nav) {
    val model = viewModel<StatusModel>(key = "log-status") { StatusModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    StatusScreen(state, model::on, nav.go, startGroup = part, blocks = statusBlocks(graph))
}

/** Fine tuning: every setting that sits in the folded list at the end of Log and status. */
@Composable private fun FineTuningHome(graph: AppGraph) {
    val model = viewModel<FineTuningModel>(key = "fine-tuning") { FineTuningModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    FineTuningScreen(state, model::on)
}

/** My profile: the lines I gave the app, and the ones not filled in. */
@Composable private fun ProfileHome(graph: AppGraph) {
    val model = viewModel<ProfileModel>(key = "profile") { ProfileModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    ProfileScreen(state, model::on)
}

/** The list of opportunities: chips, the filter, then the groups. */
@Composable private fun OpportunitiesHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<OpportunitiesModel>(key = "opportunities") { OpportunitiesModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    OpportunitiesScreen(state) { if (it == OppEvent.Profile) nav.go(Route.Profile) else model.on(it) }
    val words = state.planning ?: return
    val plan = viewModel<PlanModel>(key = "opps-plan:${state.plans}") { PlanModel(graph, words) { Action.PlanTopic(it, TopicKind.OPPORTUNITY) } }
    val planState by plan.state.collectAsStateWithLifecycle()
    LaunchedEffect(planState.closed) { if (planState.closed) model.on(OppEvent.PlanClosed(planState.undo?.let { OppUndo(it.line, it.logId) })) }
    if (!planState.closed) PlanSheet(planState, plan::on)
}

/** The findings of a topic, an area or a section of the digest. */
@Composable private fun FindingsHome(graph: AppGraph, nav: Nav, route: Route.Findings) {
    val model = viewModel<FindingsModel>(key = "findings:${route.topicId}:${route.section}") { FindingsModel(graph, route.topicId, route.section) }
    val state by model.state.collectAsStateWithLifecycle()
    FindingsScreen(state, model::on, nav.go)
}

/** A finding on its own, already open. One that is an opportunity has the opportunity's card. */
@Composable private fun FindingOne(graph: AppGraph, id: String, nav: Nav) {
    val model = viewModel<FindingsModel>(key = "finding:$id") { FindingsModel(graph, one = id) }
    val state by model.state.collectAsStateWithLifecycle()
    if (state.opportunity) OpportunityOne(graph, id) else FindingOneScreen(state, model::on, nav.go)
}

/** An opportunity's card, already open. */
@Composable private fun OpportunityOne(graph: AppGraph, id: String) {
    val model = viewModel<OpportunitiesModel>(key = "opportunity:$id") { OpportunitiesModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    val item = state.all.firstOrNull { it.id == id }
    if (item != null) OpportunityScreen(item, state.undo, model::on) else if (!state.loading) Deleted()
}

/** What it thinks I like: topics, sources and kinds, each with a choice of weight. */
@Composable private fun LikesHome(graph: AppGraph) {
    val model = viewModel<LikesModel>(key = "likes") { LikesModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    LikesScreen(state, model::on)
}

/** The first start, one page at a time. step = the page Set it up opened; without it, the next page not answered yet. */
@Composable private fun FirstStartHome(graph: AppGraph, step: String?, nav: Nav) {
    val maker = Build.MANUFACTURER.lowercase()
    val model = viewModel<FirstStartModel>(key = "first-start:${step.orEmpty()}") { FirstStartModel(graph, step, maker) }
    val state by model.state.collectAsStateWithLifecycle()
    // The first start ends on Today; a page opened by Set it up goes back to where it was opened from.
    LaunchedEffect(model) { model.over.collect { if (step == null) nav.go(Route.Today) else nav.back() } }
    FirstStartScreen(state, model::on, nav.go)
}

/** One idea for a post on its own: its card, already open. */
@Composable private fun PostIdeaHome(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<PostIdeasModel>(key = "post-idea:$id") { PostIdeasModel(graph, focus = id) }
    val state by model.state.collectAsStateWithLifecycle()
    PostIdeaScreen(state) { if (it is PostEvent.Open) nav.go(routeTo(it.kind, it.id)) else model.on(it) }
}

/** The timer's task, else its project, else the note or topic it is about; Today when it belongs to nothing or that is gone. */
internal suspend fun timerOpens(graph: AppGraph, id: String): Route {
    val timer = graph.store.get(Tables.timer, id)?.takeIf { it.deletedAt == null } ?: return Route.Today
    val target = timer.targetId
    if (timer.targetKind == Kind.TASK && target != null && graph.store.get(Tables.task, target)?.let { it.deletedAt == null } == true) {
        return Route.OneThing(Kind.TASK, target)
    }
    timer.projectId?.let { pid -> if (graph.store.get(Tables.project, pid)?.let { it.deletedAt == null } == true) return Route.ProjectOf(pid) }
    return when {
        target == null -> Route.Today
        timer.targetKind == Kind.NOTE && graph.store.get(Tables.note, target)?.let { it.deletedAt == null } == true -> Route.NoteOf(target)
        timer.targetKind == Kind.TOPIC && graph.store.get(Tables.topic, target)?.let { it.deletedAt == null } == true -> Route.TopicOf(target)
        timer.targetKind == Kind.DECISION && graph.store.get(Tables.decision, target)?.let { it.deletedAt == null } == true -> Route.OneThing(Kind.DECISION, target)
        timer.targetKind == Kind.GOAL && graph.store.get(Tables.goal, target)?.let { it.deletedAt == null } == true -> Route.GoalOf(target)
        timer.targetKind == Kind.FINDING && graph.store.get(Tables.finding, target)?.let { it.deletedAt == null } == true -> Route.OneThing(Kind.FINDING, target)
        else -> Route.Today
    }
}

/** What has no page of its own opens the page it stands on ([standsOn]); what has one card of its own shows it. */
@Composable private fun OneThing(graph: AppGraph, route: Route.OneThing, nav: Nav) {
    // Looked up once, so that deleting on the card itself leaves the card with its own words and Undo.
    val stands by produceState<Stands?>(null, route) { value = standsOn(graph, route.kind, route.id) }
    when (val s = stands) {
        null -> Unit
        Stands.Gone -> Deleted()
        is Stands.On -> GoOn(nav, s.route)
        is Stands.Issue -> IssueOf(graph, route.id) { GoOn(nav, s.otherwise) }
        Stands.Places -> NotesPage(graph, nav, viewModel<NotesModel>(key = "notes-places") { NotesModel(graph, NotesChip.IDEAS) })
        Stands.Card -> OwnCard(graph, route, nav)
    }
}

/** On to the page it stands on. This step is not kept, so Back doesn't come here again. */
@Composable private fun GoOn(nav: Nav, to: Route) = LaunchedEffect(to) {
    nav.back()
    nav.go(to)
}

@Composable private fun OwnCard(graph: AppGraph, route: Route.OneThing, nav: Nav) {
    when (route.kind) {
        Kind.DECISION -> DecisionHome(graph, nav, route.id)
        Kind.TASK -> OneTaskHome(graph, nav, route.id)
        Kind.FINDING -> FindingOne(graph, route.id, nav)
        Kind.POST_IDEA -> PostIdeaHome(graph, nav, route.id)
        Kind.CHAT_TURN -> AnswerHome(graph, nav, route.id)
        else -> Unit
    }
}

/** Bring back a copy: from the first start's "I have a copy", or from Log and status. */
@Composable private fun RestoreHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<RestoreModel>(key = "restore") { RestoreModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    RestoreScreen(state, model::on, onToday = { model.on(RestoreEvent.Cancel); nav.go(Route.Today) })
}

/** Bring things in. A backup zip goes on to Bring back a copy, which gets the picked file. */
@Composable private fun ImportHome(graph: AppGraph, nav: Nav) {
    val model = viewModel<ImportModel>(key = "import") { ImportModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    val restore = viewModel<RestoreModel>(key = "restore") { RestoreModel(graph) }
    LaunchedEffect(state) {
        val copy = (state as? ImportState.Backup)?.uri ?: return@LaunchedEffect
        restore.on(RestoreEvent.Zip(copy))
        model.on(ImportEvent.Done)
        nav.go(Route.Restore)
    }
    ImportScreen(state) {
        if (it == ImportEvent.Many) nav.go(Route.AddMany)
        model.on(it)
        if (it == ImportEvent.Done) nav.back()
    }
}

@Composable private fun Deleted() = Empty("This was deleted.", Modifier.padding(horizontal = Look.space.side))
