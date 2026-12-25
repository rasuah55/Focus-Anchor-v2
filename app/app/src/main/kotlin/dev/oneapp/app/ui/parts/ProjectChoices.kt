package dev.oneapp.app.ui.parts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState

/** A project that can be chosen. */
data class ProjectChoice(val id: String, val title: String, val asleep: Boolean = false)

/** The projects a thing can go to: the awake ones first, each half newest worked on; finished and dropped ones aren't there. */
fun projectChoices(projects: List<Project>): List<ProjectChoice> = projects
    .filter { it.state == ProjectState.ACTIVE || it.state == ProjectState.ASLEEP }
    .sortedWith(compareBy<Project> { it.state != ProjectState.ACTIVE }.thenByDescending { it.lastWorkAt })
    .map { ProjectChoice(it.id, it.title, it.state == ProjectState.ASLEEP) }

private const val SEARCH_FROM = 15

/**
 * The list to choose a project from: awake ones, then "Asleep" folded (open when nothing is awake, or while I search); from 15 on a field to
 * search in. [group] draws some of them.
 */
@Composable fun ProjectChoices(projects: List<ProjectChoice>, group: @Composable (List<ProjectChoice>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(false) }
    if (projects.size >= SEARCH_FROM) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search") })
    }
    val (asleep, awake) = projects.filter { it.title.contains(query.trim(), ignoreCase = true) }.partition { it.asleep }
    group(awake)
    if (asleep.isEmpty()) return
    val shown = open || awake.isEmpty() || query.isNotBlank()
    Line("Asleep", { open = !shown }, open = shown)
    if (shown) group(asleep)
}
