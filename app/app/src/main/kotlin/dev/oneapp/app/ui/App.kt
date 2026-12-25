package dev.oneapp.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.oneapp.app.AppGraph
import dev.oneapp.core.model.Tables
import dev.oneapp.core.today

/** Where I am and how I got here, with what each screen on the way remembers: its place in a list, a half-typed line. */
class Where(private val saved: MutableState<String>, val pages: SaveableStateHolder) {
    val trail: Trail get() = Trail.of(saved.value)

    /** What leaves the way forgets what it remembered. */
    fun show(next: Trail) {
        (trail.routes - next.routes.toSet()).forEach { pages.removeState(it.toText()) }
        saved.value = next.toText()
    }
}

/**
 * Comes back to where I was (K2.5): kept across a rotation and a closed app. On a new day it opens on Today;
 * what was deleted meanwhile is left out, so the screen before it shows.
 */
@Composable fun whereIWas(graph: AppGraph): Where {
    val pages = rememberSaveableStateHolder()
    val saved = rememberSaveable { mutableStateOf(Trail().toText()) }
    val day = rememberSaveable { mutableStateOf(graph.clock.today().toString()) }   // the day I was last here
    val where = remember { Where(saved, pages) }
    fun startAfreshOnANewDay() {
        val today = graph.clock.today().toString()
        if (day.value == today) return
        day.value = today
        where.show(Trail())
    }
    remember { startAfreshOnANewDay(); true }   // before the first frame: yesterday's screen is never opened
    var returns by remember { mutableIntStateOf(0) }
    LifecycleStartEffect(Unit) {
        startAfreshOnANewDay()
        returns++
        onStopOrDispose { day.value = graph.clock.today().toString() }
    }
    LaunchedEffect(returns) {
        // Only what was open when I came back: what a notification asks for opens its own thing.
        val gone = where.trail.routes.filter { route -> route.thing()?.let { (kind, id) -> graph.store.get(Tables.of(kind), id) == null } == true }
        if (gone.isNotEmpty()) where.show(Trail((where.trail.routes - gone.toSet()).ifEmpty { listOf(Route.Today) }))
    }
    return where
}
