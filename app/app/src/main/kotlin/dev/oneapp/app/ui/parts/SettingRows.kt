package dev.oneapp.app.ui.parts

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings

/** A setting as a screen shows it: which one, and the value it has now (its default until it is changed). */
class SettingItem(val setting: Setting<*>, val value: Any, val options: List<String>? = null)

/** The value as it is stored: the setting's own writer. Never toString(): text is stored in quotes. */
@Suppress("UNCHECKED_CAST")
fun storedValue(setting: Setting<*>, value: Any): String = (setting as Setting<Any>).write(value)

/** Rows for a list of settings. Each change is an action; the screen that holds the rows runs it. */
@Composable fun SettingRows(items: List<SettingItem>, on: (Action.ChangeSetting) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        items.forEach { item ->
            SettingRow(item, on)
            HorizontalDivider(color = Look.colors.divider)
        }
    }
}

/** One row: its label, the control for its type, and Back to normal when it is not the default. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SettingRow(item: SettingItem, on: (Action.ChangeSetting) -> Unit) {
    val s = item.setting
    val default = s.default
    fun change(v: Any) = on(Action.ChangeSetting(s.key, storedValue(s, v)))
    Column(Modifier.fillMaxWidth().padding(vertical = Look.space.m), verticalArrangement = spacedBy(Look.space.s)) {
        when {
            default is Boolean -> Row(Modifier.fillMaxWidth().toggleable(value = item.value as Boolean, role = Role.Switch) { change(it) }.heightIn(min = Look.space.touch), verticalAlignment = Alignment.CenterVertically) {
                Text(s.label, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                Switch(checked = item.value as Boolean, onCheckedChange = null)
            }
            default is Int || default is Double -> {
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(Look.space.m)) {
                    PlainButton("−", { change(nudge(s, item.value, -1)) }, Modifier.semantics { contentDescription = "Less: ${s.label}" })
                    if (s.range != null && default is Int) NumberTyped(s, item.value as Int, ::change)
                    else Text(shown(s, item.value), style = Look.type.label, color = Look.colors.ink)
                    PlainButton("+", { change(nudge(s, item.value, 1)) }, Modifier.semantics { contentDescription = "More: ${s.label}" })
                }
            }
            default is String && TIME.matches(default) -> TimeRow(s.label, item.value as String, ::change)
            s.key.startsWith("alone.") -> {
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                FlowRow(horizontalArrangement = spacedBy(Look.space.s)) {
                    ALONE.filter { s.key !in TWO_CHOICES || it.first != "ask" }.forEach { (value, words) ->
                        Chip(words, { change(value) }, selected = item.value == value)
                    }
                }
            }
            default is List<*> && item.options != null -> {
                // A list of known things, each ticked or not.
                @Suppress("UNCHECKED_CAST") val ticked = item.value as List<String>
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                val known = (item.options + ticked).distinct()
                if (known.isEmpty()) Text("None known yet. They show once the AI has been used.", style = Look.type.caption, color = Look.colors.inkMuted)
                known.forEach { name ->
                    Row(Modifier.fillMaxWidth().toggleable(value = name in ticked, role = Role.Checkbox) { change(if (it) ticked + name else ticked - name) }.heightIn(min = Look.space.touch), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                        Checkbox(checked = name in ticked, onCheckedChange = null)
                    }
                }
            }
            s.key == Settings.searchServices.key -> {
                @Suppress("UNCHECKED_CAST") val order = item.value as List<String>
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                order.forEachIndexed { i, key ->
                    val name = if (key == "deepseek") "DeepSeek" else key.replaceFirstChar(Char::uppercase)
                    fun moved(to: Int) = order.toMutableList().also { it.add(to, it.removeAt(i)) }
                    Row(Modifier.fillMaxWidth().heightIn(min = Look.space.touch), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. $name", Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                        if (i > 0) PlainButton("Up", { change(moved(i - 1)) }, Modifier.semantics { contentDescription = "Up: $name" })
                        if (i < order.lastIndex) PlainButton("Down", { change(moved(i + 1)) }, Modifier.semantics { contentDescription = "Down: $name" })
                    }
                }
                Text("One without a key is passed over.", style = Look.type.caption, color = Look.colors.inkMuted)
            }
            default is List<*> -> {
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                FlowRow(horizontalArrangement = spacedBy(Look.space.s)) {
                    @Suppress("UNCHECKED_CAST") val words = item.value as List<String>
                    words.forEach { w -> Chip(BLOCKS[w].takeIf { s.key == "today.blocks" } ?: w, { change(moveLater(words, w)) }) }
                }
            }
            else -> TextRow(s, item.value as String, ::change)
        }
        if (item.value != default) PlainButton("Back to normal", { change(default!!) })
    }
}

/** A time such as 08:00: its value is a button that opens two fields to type in and a Save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun TimeRow(label: String, value: String, change: (Any) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
        PlainButton(value, { open = true })
    }
    if (open) Sheet(onDismiss = { open = false }) {
        val state = rememberTimePickerState(initialHour = value.substring(0, 2).toInt(), initialMinute = value.substring(3, 5).toInt(), is24Hour = true)
        Text(label, Modifier.padding(vertical = Look.space.m), style = Look.type.title, color = Look.colors.ink)
        TimeInput(state = state)
        PlainButton("Save", { open = false; change("%02d:%02d".format(state.hour, state.minute)) })
    }
}

/** A whole number: a tap on it opens a field to type another. One outside the range is not saved, and the range is said. */
@Composable private fun NumberTyped(s: Setting<*>, value: Int, change: (Any) -> Unit) {
    var open by rememberSaveable(s.key) { mutableStateOf(false) }
    PlainButton(shown(s, value), { open = true }, Modifier.semantics { contentDescription = "Type another number than $value: ${s.label}" })
    if (!open) return
    val from = s.range!!.start.toInt()
    val to = s.range!!.endInclusive.toInt()
    Sheet(onDismiss = { open = false }) {
        var typed by rememberSaveable(s.key) { mutableStateOf("") }
        val number = typed.trim().toIntOrNull()
        val save = { if (number != null && number in from..to) { open = false; change(number) } }
        Text(s.label, Modifier.padding(vertical = Look.space.m), style = Look.type.title, color = Look.colors.ink)
        OutlinedTextField(
            value = typed, onValueChange = { typed = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Now $value") }, supportingText = { Text("From $from to $to") }, isError = typed.isNotBlank() && (number == null || number !in from..to),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), keyboardActions = KeyboardActions(onDone = { save() }),
        )
        PlainButton("Save", save)
    }
}

/**
 * Free text: saved by the keyboard's Done, when I leave the field, and when the row goes away.
 * What [Settings.refusal] turns down is not saved; why is said under the field once I am done with it.
 */
@Composable private fun TextRow(setting: Setting<*>, value: String, change: (Any) -> Unit) {
    var text by rememberSaveable(setting.key, value) { mutableStateOf(value) }
    var sent by remember(value) { mutableStateOf(value) }
    var left by remember(value) { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val problem = if (left) Settings.refusal(setting, storedValue(setting, text.trim())) else null
    val save = {
        val typed = text.trim()
        if (typed != sent) {
            left = true
            if (Settings.refusal(setting, storedValue(setting, typed)) == null) { sent = typed; change(typed) }
        }
    }
    val latest by rememberUpdatedState(save)
    DisposableEffect(Unit) { onDispose { latest() } }
    // At large text a long label takes two lines, and the field only makes room above itself for one.
    val room = with(LocalDensity.current) { 16.sp.toDp() } - 16.dp
    OutlinedTextField(
        value = text, onValueChange = { text = it; left = false }, singleLine = true, label = { Text(setting.label) },
        modifier = Modifier.padding(top = room.coerceAtLeast(0.dp)).fillMaxWidth().onFocusChanged { if (focused && !it.isFocused) latest(); focused = it.isFocused },
        isError = problem != null, supportingText = problem?.let { { Text(it) } },
        keyboardActions = KeyboardActions(onDone = { latest() }),
    )
}

/** What a number shows as: a share (a setting whose range lies within 0 to 1) is a percent, "40%", never "0.4". */
fun shown(s: Setting<*>, value: Any): String {
    val r = s.range
    val isShare = r != null && r.start >= 0.0 && r.endInclusive <= 1.0
    return if (isShare && value is Number) "${Math.round(value.toDouble() * 100)}%" else value.toString()
}

/** One tap of minus or plus: a round step that suits the range; never outside the range. */
private fun nudge(s: Setting<*>, value: Any, direction: Int): Any {
    val r = s.range ?: return value
    val span = r.endInclusive - r.start
    return when (value) {
        is Int -> (value + direction * INT_STEPS.first { it >= span / 50 || it == INT_STEPS.last() }).coerceIn(r.start.toInt(), r.endInclusive.toInt())
        is Double -> {
            val step = when { span <= 0.5 -> 0.01; span <= 5 -> 0.05; span <= 20 -> 0.5; else -> 1.0 }
            (Math.round((value + direction * step) * 100) / 100.0).coerceIn(r.start, r.endInclusive)
        }
        else -> value
    }
}

/** A movable chip: tapped, it moves one place later; the last one goes to the front. */
private fun moveLater(words: List<String>, word: String): List<String> {
    val i = words.indexOf(word)
    if (i < 0 || words.size < 2) return words
    val j = (i + 1) % words.size
    return words.toMutableList().also { it[i] = words[j]; it[j] = word }
}

private val INT_STEPS = listOf(1, 5, 10, 50, 100, 500)
private val TIME = Regex("""\d\d:\d\d""")
private val BLOCKS = mapOf("next" to "Next", "digest" to "Digest", "resume" to "Pick up again")
private val TWO_CHOICES = setOf("alone.rhythm", "alone.fileNotes")
private val ALONE = listOf("alone" to "Alone", "ask" to "Ask first", "off" to "Off")
