package dev.oneapp.app.ui.posts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look

/**
 * The open ideas, one card open at a time, with Filter and More over them. A part of a screen: no scrolling and no side padding of its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun PostIdeasList(state: PostIdeasState, on: (PostEvent) -> Unit, modifier: Modifier = Modifier) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    var places by rememberSaveable { mutableStateOf(false) }
    if (state.loading) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            if (state.any) PlainButton("Filter", { filtering = true })
            if (state.filter.any) PlainButton("Clear filters", { on(PostEvent.Narrow(IdeaFilter())) })
            PlainButton("More", { more = true })
        }
        when {
            state.working -> Text("Looking through what you did.", style = Look.type.body, color = Look.colors.inkMuted)
            !state.any -> {
                state.none?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
                Empty("Ideas for posts will show up here.", button = "Give me ideas", onButton = { on(PostEvent.Suggest) })
            }
            state.ideas.isEmpty() -> Text("No ideas match.", style = Look.type.body, color = Look.colors.ink)
            else -> state.ideas.forEach { item ->
                key(item.id) { PostIdeaCard(item, openId == item.id, { openId = item.id.takeIf { it != openId } }, on) }
            }
        }
        // With ideas already waiting, what "Give me ideas" found nothing for is said under them.
        if (state.any && !state.working) state.none?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(PostEvent.Undo) } }) }
    }
    if (filtering) FilterSheet(state, on) { filtering = false }
    if (more) Sheet(onDismiss = { more = false }) {
        if (state.any) Line("Give me ideas", { more = false; on(PostEvent.Suggest) }, leads = false)
        Line("Places and formats", { more = false; places = true; on(PostEvent.Places) })
        SettingRows(state.settings, { on(PostEvent.Change(it)) })
    }
    if (places) PlacesSheet(state, on) { places = false }
}

/** Place, Format, Project, Field: a tap picks one, a tap on the picked one takes it off. */
@Composable private fun FilterSheet(state: PostIdeasState, on: (PostEvent) -> Unit, close: () -> Unit) {
    val f = state.filter
    val c = state.choices
    fun narrow(to: IdeaFilter) {
        close()
        on(PostEvent.Narrow(to))
    }
    Sheet(onDismiss = close) {
        Choices("Place", c.places.map { it.id to it.name }, f.placeId) { narrow(f.copy(placeId = it)) }
        Choices("Format", c.formats.map { it to it }, f.format) { narrow(f.copy(format = it)) }
        Choices("Project", c.projects.map { it.id to it.name }, f.projectId) { narrow(f.copy(projectId = it)) }
        Choices("Field", c.fields.map { it to it }, f.field) { narrow(f.copy(field = it)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Choices(title: String, all: List<Pair<String, String>>, chosen: String?, pick: (String?) -> Unit) {
    if (all.isEmpty()) return
    Text(title, style = Look.type.label, color = Look.colors.inkMuted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
        all.forEach { (value, words) -> Chip(words, { pick(value.takeIf { it != chosen }) }, selected = value == chosen) }
    }
}
