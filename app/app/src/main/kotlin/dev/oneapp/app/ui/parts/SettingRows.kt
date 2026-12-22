package dev.oneapp.app.ui.parts

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.settings.Setting
import kotlin.math.roundToInt

/** A setting as a screen shows it: which one, and the value it has now (its default until it is changed). */
class SettingItem(val setting: Setting<*>, val value: Any)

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
            default is Boolean -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.label, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                Switch(checked = item.value as Boolean, onCheckedChange = { change(it) })
            }
            default is Int || default is Double -> {
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(Look.space.m)) {
                    PlainButton("−", { change(nudge(s, item.value, -1)) })
                    Text(item.value.toString(), style = Look.type.label, color = Look.colors.ink)
                    PlainButton("+", { change(nudge(s, item.value, 1)) })
                }
            }
            default is String && TIME.matches(default) -> TimeRow(s.label, item.value as String, ::change)
            s.key.startsWith("alone.") -> {
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                FlowRow(horizontalArrangement = spacedBy(Look.space.s), verticalArrangement = spacedBy(Look.space.s)) {
                    ALONE.filter { s.key !in TWO_CHOICES || it.first != "ask" }.forEach { (value, words) ->
                        Chip(words, { change(value) }, selected = item.value == value)
                    }
                }
            }
            default is List<*> -> {
                Text(s.label, style = Look.type.body, color = Look.colors.ink)
                FlowRow(horizontalArrangement = spacedBy(Look.space.s), verticalArrangement = spacedBy(Look.space.s)) {
                    @Suppress("UNCHECKED_CAST") val words = item.value as List<String>
                    words.forEach { w -> Chip(w, { change(moveLater(words, w)) }) }
                }
            }
            else -> TextRow(s.label, s.key, item.value as String, ::change)
        }
        if (item.value != default) PlainButton("Back to normal", { change(default!!) })
    }
}

/** A time such as 08:00: its value is a button that opens a clock and a Save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TimeRow(label: String, value: String, change: (Any) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
        PlainButton(value, { open = true })
    }
    if (open) Sheet(onDismiss = { open = false }) {
        val state = rememberTimePickerState(initialHour = value.substring(0, 2).toInt(), initialMinute = value.substring(3, 5).toInt(), is24Hour = true)
        TimePicker(state = state)
        PlainButton("Save", { open = false; change("%02d:%02d".format(state.hour, state.minute)) })
    }
}

/** Free text: changed when the keyboard's Done is pressed. */
@Composable private fun TextRow(label: String, key: String, value: String, change: (Any) -> Unit) {
    var text by rememberSaveable(key, value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        keyboardActions = KeyboardActions(onDone = { change(text) }),
    )
}

/** Stepped by a twentieth of the range, or by one for a short range; never outside the range. */
private fun nudge(s: Setting<*>, value: Any, direction: Int): Any {
    val r = s.range ?: return value
    val step = if (r.endInclusive - r.start <= 20) 1.0 else (r.endInclusive - r.start) / 20
    return when (value) {
        is Int -> (value + direction * step).roundToInt().coerceIn(r.start.toInt(), r.endInclusive.toInt())
        is Double -> (Math.round((value + direction * step) * 100) / 100.0).coerceIn(r.start, r.endInclusive)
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

private val TIME = Regex("""\d\d:\d\d""")
private val TWO_CHOICES = setOf("alone.rhythm", "alone.fileNotes")
private val ALONE = listOf("alone" to "Alone", "ask" to "Ask first", "off" to "Off")
