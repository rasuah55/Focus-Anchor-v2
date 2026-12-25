package dev.oneapp.app.ui.posts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.routeTo
import dev.oneapp.app.ui.theme.Look

/** The best ideas as their cards, one open at a time, then "See all": what the box and a project show when I ask (A1.4). */
@Composable fun BestIdeas(state: PostIdeasState, on: (PostEvent) -> Unit, seeAll: () -> Unit) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    if (state.loading) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        state.ideas.forEach { item ->
            key(item.id) { PostIdeaCard(item, openId == item.id, { openId = item.id.takeIf { it != openId } }, on) }
        }
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(PostEvent.Undo) } }) }
        if (state.ideas.isNotEmpty()) PlainButton("See all", seeAll)
    }
}

/** [BestIdeas] of what one asking brought. */
@Composable fun BestIdeasHome(graph: AppGraph, ids: List<String>, go: (Route) -> Unit) {
    val model = viewModel<PostIdeasModel>(key = "best-ideas:${ids.joinToString()}") { PostIdeasModel(graph, only = ids) }
    val state by model.state.collectAsStateWithLifecycle()
    BestIdeas(state, { if (it is PostEvent.Open) go(routeTo(it.kind, it.id)) else model.on(it) }) { go(Route.PostIdeas) }
}
