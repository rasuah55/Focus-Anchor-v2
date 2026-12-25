package dev.oneapp.app.ui.projects

import dev.oneapp.app.ui.parts.Tick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState

/** Which sheet of the project page is open. Each one asks one question or groups a few settings. */
enum class OpenSheet {
    NONE, MORE, ADD_LINE, ADD_TASK, CHANGE_NEXT, ADD_DECISION, CHANGE_DECISION, REPLACE_DECISION,
    PURPOSE, RENAME, SETTINGS, FINISH, DROP, SPLIT, SHARE, NEW_GOAL, NEW_HABIT, NEW_SUBJECT, CHECK_BACK, REMIND,
}

/** One field and one button. An empty answer is not kept; [missing] says so. */
@Composable fun FieldSheet(
    title: String, label: String, button: String, initial: String = "", missing: String? = null, onDismiss: () -> Unit,
    /** What stands under the field, from what is typed. */
    below: @Composable (String) -> Unit = {}, onSave: (String) -> Unit,
) = Sheet(onDismiss) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var tried by rememberSaveable { mutableStateOf(false) }
    Text(title, style = Look.type.title, color = Look.colors.ink)
    Field(text, label) { text = it }
    below(text)
    if (tried && text.isBlank() && missing != null) Text(missing, style = Look.type.caption, color = Look.colors.inkMuted)
    MainButton(button, { tried = true; if (text.isNotBlank()) { onSave(text); onDismiss() } }, Modifier.padding(top = Look.space.l))
}

/** "What did you choose?" and nothing else. */
@Composable fun DecisionSheet(title: String, button: String, initial: String = "", onDismiss: () -> Unit, onSave: (String) -> Unit) =
    FieldSheet(title, "What did you choose?", button, initial, "Write what you chose.", onDismiss, onSave = onSave)

/** **Change**: the choice, what it was picked over and why. The last two may stay empty. */
@Composable fun ChangeDecisionSheet(item: DecisionItem, onDismiss: () -> Unit, onSave: (String, List<String>?, String) -> Unit) = Sheet(onDismiss) {
    var choice by rememberSaveable { mutableStateOf(item.choice) }
    var instead by rememberSaveable { mutableStateOf(item.instead) }
    var why by rememberSaveable { mutableStateOf(item.why) }
    var tried by rememberSaveable { mutableStateOf(false) }
    Text("Change the decision", style = Look.type.title, color = Look.colors.ink)
    Field(choice, "What you chose") { choice = it }
    Field(instead, "Instead of") { instead = it }
    Field(why, "Because") { why = it }
    if (tried && choice.isBlank()) Text("Write what you chose.", style = Look.type.caption, color = Look.colors.inkMuted)
    MainButton("Change it", {
        tried = true
        if (choice.isNotBlank()) {
            // Left as it was, a list of several stays a list.
            onSave(choice, if (instead == item.instead) null else listOfNotNull(instead.trim().ifEmpty { null }), why)
            onDismiss()
        }
    }, Modifier.padding(top = Look.space.l))
}

@Composable private fun Field(value: String, label: String, onChange: (String) -> Unit) =
    OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) })

@Composable private fun TickRow(text: String, ticked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = Look.space.row).toggleable(ticked, role = Role.Checkbox, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m),
) {
    Tick(ticked)
    Text(text, style = Look.type.body, color = Look.colors.ink)
}

/** Finish or drop a project: what came out of it is optional. Keep it open changes nothing. */
@Composable fun EndSheet(title: String, state: ProjectState, onDismiss: () -> Unit, onEnd: (String?) -> Unit) = Sheet(onDismiss) {
    var reason by rememberSaveable { mutableStateOf("") }
    Text(title, style = Look.type.title, color = Look.colors.ink)
    Field(reason, "What came out of it?") { reason = it }
    MainButton(if (state == ProjectState.FINISHED) "Finish it" else "Drop it", { onEnd(reason); onDismiss() }, Modifier.padding(top = Look.space.l))
    PlainButton("Keep it open", onDismiss)
}

/** What the project is for. With a purpose already there, "Why did it change?" is asked too, and is optional. */
@Composable fun PurposeSheet(current: String?, onDismiss: () -> Unit, onSave: (String, String?) -> Unit) = Sheet(onDismiss) {
    var text by rememberSaveable { mutableStateOf(current.orEmpty()) }
    var reason by rememberSaveable { mutableStateOf("") }
    Field(text, "What it's for") { text = it }
    if (current != null) Field(reason, "Why did it change?") { reason = it }
    MainButton("Save", { onSave(text, reason); onDismiss() }, Modifier.padding(top = Look.space.l))
}

/** The side branch as a project of its own: its name, and the notes and open tasks that move, all ticked. */
@Composable fun SplitSheet(offer: SplitOffer, onDismiss: () -> Unit, onSplit: (ProjectEvent.Split) -> Unit) = Sheet(onDismiss) {
    var name by rememberSaveable { mutableStateOf(offer.name) }
    val left = remember { mutableStateListOf<String>() }
    Field(name, "Name") { name = it }
    (offer.notes + offer.tasks).forEach { (id, text) -> TickRow(text, id !in left) { on -> if (on) left.remove(id) else left.add(id) } }
    MainButton("Make it a project", {
        onSplit(ProjectEvent.Split(name, offer.notes.map { it.first } - left.toSet(), offer.tasks.map { it.first } - left.toSet()))
        onDismiss()
    }, Modifier.padding(top = Look.space.l))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SettingsSheet(
    project: Project, onDismiss: () -> Unit, onSave: (ProjectEvent.Settings) -> Unit,
    /** The goals to choose from, id and title; goal = the one the project is under. Without a goal to choose there is no line. */
    goals: List<Pair<String, String>> = emptyList(), goal: String? = null, onGoal: (String?) -> Unit = {},
) = Sheet(onDismiss) {
    var chosen by rememberSaveable { mutableStateOf(goal) }
    var names by rememberSaveable { mutableStateOf(project.names.joinToString(", ")) }
    var field by rememberSaveable { mutableStateOf(project.field.orEmpty()) }
    var repo by rememberSaveable { mutableStateOf(project.repoUrl.orEmpty()) }
    var autoTasks by rememberSaveable { mutableStateOf(project.autoTasks) }
    var sensitive by rememberSaveable { mutableStateOf(project.sensitive) }
    Text("Settings of this project", style = Look.type.title, color = Look.colors.ink)
    Field(names, "Other names") { names = it }
    Field(field, "Field") { field = it }
    Field(repo, "Repository link") { repo = it }
    if (goals.isNotEmpty()) {
        Text("Goal", style = Look.type.label, color = Look.colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
            Chip("None", { chosen = null }, selected = chosen == null)
            goals.forEach { (id, title) -> Chip(title, { chosen = id }, selected = chosen == id) }
        }
    }
    TickRow("Add tasks by itself", autoTasks) { autoTasks = it }
    TickRow("Sensitive", sensitive) { sensitive = it }
    MainButton("Save", { onSave(ProjectEvent.Settings(names, field, repo, autoTasks, sensitive)); if (chosen != goal) onGoal(chosen); onDismiss() }, Modifier.padding(top = Look.space.l))
}
