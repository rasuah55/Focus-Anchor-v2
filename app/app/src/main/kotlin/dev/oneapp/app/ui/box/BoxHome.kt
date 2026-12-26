package dev.oneapp.app.ui.box

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.posts.BestIdeasHome
import dev.oneapp.app.ui.following.PlanModel
import dev.oneapp.app.ui.following.PlanSheet
import dev.oneapp.app.ui.log.DeletedLine
import dev.oneapp.app.ui.log.DeletedSection
import dev.oneapp.app.ui.log.LogModel
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.Kind
import dev.oneapp.core.text.Words
import java.io.File
import java.util.UUID

/** The box in the shell: on a project or a topic it says where it adds. */
@Composable fun BoxBar(graph: AppGraph, here: Pair<Kind, String>?, go: (Route) -> Unit) {
    val place by produceState<String?>(null, here) { value = here?.let { placeTitle(graph, it) } }
    BoxBarLook(hintFor(place), { go(Route.BoxScreen("")) }, { go(Route.BoxScreen("", photos = true)) })
}

/** The box's screen. What I have half typed, and the photos beside it, are still there when Android has closed the app meanwhile. */
@Composable fun BoxHome(graph: AppGraph, nav: Nav, route: Route.BoxScreen, under: Pair<Kind, String>?) {
    var line by rememberSaveable { mutableStateOf(route.line) }
    var photos by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var camera by rememberSaveable { mutableStateOf<String?>(null) }
    var menuAsked by rememberSaveable { mutableStateOf(route.photos) }
    val model = viewModel<BoxModel>(key = "box:$under") { BoxModel(graph, under, line, photos, menu = menuAsked) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.line, state.photos) { line = state.line; photos = state.photos.map { it.name } }
    var asked by rememberSaveable { mutableStateOf(route.line) }
    // A line it was opened with goes into an empty field, also when this model was here before. What I had half typed stays.
    LaunchedEffect(Unit) {
        if (asked.isNotEmpty() && model.state.value.line.isBlank()) model.on(BoxEvent.Type(asked))
        asked = ""
    }
    // Opened by the + beside the box: the things to add are up, also when this model was here before.
    LaunchedEffect(Unit) {
        if (menuAsked && !model.state.value.menu) model.on(BoxEvent.Plus)
        menuAsked = false
    }
    // Opened by "New note": the line is a note. What I had half typed stays what it was.
    var noteAsked by rememberSaveable { mutableStateOf(route.note) }
    LaunchedEffect(Unit) {
        if (noteAsked && model.state.value.line.isBlank()) model.on(BoxEvent.Add(Adding.NOTE))
        noteAsked = false
    }
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { model.add(it) }
    val taking = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = camera?.let(Uri::parse)
        camera = null
        if (taken && uri != null) model.add(listOf(uri))
    }
    val activity = LocalActivity.current
    DisposableEffect(model) { onDispose { if (activity?.isChangingConfigurations != true) model.on(BoxEvent.Leave) } }
    BoxScreen(state, { event ->
        when (event) {
            BoxEvent.ChoosePhotos -> picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            BoxEvent.TakePhoto -> {
                val uri = cameraFile(context)
                camera = uri.toString()
                try { taking.launch(uri) } catch (e: ActivityNotFoundException) { model.cameraMissing() }
            }
            is BoxEvent.Open -> nav.go(event.route)
            else -> model.on(event)
        }
    }, ideas = { ids -> BestIdeasHome(graph, ids, nav.go) }) { words -> Deleted(graph, words) }
    Planned(graph, state, model::on)
    val to = state.go
    LaunchedEffect(to) {
        if (to != null) {
            model.on(BoxEvent.Went)
            nav.go(to)
        }
    }
}

/** A new file the camera app may write to, in the app's cache. */
private fun cameraFile(context: Context): Uri {
    val file = File(context.cacheDir, "camera/${UUID.randomUUID()}.jpg").apply { parentFile?.mkdirs() }
    return FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
}

/** A search for something to follow shows its plan at once. */
@Composable private fun Planned(graph: AppGraph, state: BoxState, on: (BoxEvent) -> Unit) {
    val topic = state.plan ?: return
    val plan = viewModel<PlanModel>(key = "box-plan:${topic.id}:${state.plans}") { PlanModel(graph, "", planned = topic) }
    val planState by plan.state.collectAsStateWithLifecycle()
    LaunchedEffect(planState.closed) { if (planState.closed) on(BoxEvent.PlanClosed(planState.undo?.let { UndoState(it.line, it.logId) })) }
    if (!planState.closed) PlanSheet(planState, plan::on)
}

/** "Recently deleted", narrowed to the words after "bring back". */
@Composable private fun Deleted(graph: AppGraph, words: String) {
    val model = viewModel<LogModel>(key = "box-deleted") { LogModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    if (!state.loading) DeletedSection(askedFor(state.deleted, words), model::on)
}

/** The rows that hold every word, by their name or by what they are: "my projects" is every deleted project. */
internal fun askedFor(lines: List<DeletedLine>, words: String): List<DeletedLine> {
    val asked = Words.plain(words).split(' ').filter { it.isNotBlank() && it !in Words.STOP }.map(Words::stem)
    return lines.filter { line -> Words.plain("${line.name} ${line.kind.name.replace('_', ' ')}").let { row -> asked.all { it in row } } }
}

/** One earlier answer on its own, opened from a search or the log. */
@Composable fun AnswerHome(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<BoxModel>(key = "answer:$id") { BoxModel(graph, null, one = id) }
    val state by model.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Look.colors.bg).padding(horizontal = Look.space.side)) {
        val card = state.card as? BoxCard.Answer
        if (card != null) Box(Modifier.verticalScroll(rememberScrollState()).padding(vertical = Look.space.xl)) {
            AnswerCardView(card, state.connected) { if (it is BoxEvent.Open) nav.go(it.route) else model.on(it) }
        }
        state.undo?.let { u -> Box(Modifier.align(Alignment.BottomCenter)) { UndoLine(u.line, u.logId?.let { { model.on(BoxEvent.Undo) } }) } }
    }
}
