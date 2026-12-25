package dev.oneapp.app.ui.money

import dev.oneapp.app.ui.parts.underRule
import dev.oneapp.app.ui.parts.Line
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action

/** The AI and money page, as a part: it fills the screen it is put in, pads its own sides, and holds no logic. */
@Composable fun MoneyScreen(state: MoneyState, on: (MoneyEvent) -> Unit) {
    if (state.loading) return
    Box(Modifier.fillMaxSize().background(Look.colors.bg).safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Look.space.side, vertical = Look.space.xl), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            item { Text("AI and money", Modifier.semantics { heading() }, style = Look.type.display, color = Look.colors.ink) }
            moneyItems(state, on)
        }
    }
}

/** The page without its title, for a list that holds it: this page, and the group of Log and status. */
fun LazyListScope.moneyItems(state: MoneyState, on: (MoneyEvent) -> Unit) {
    item { Text(state.headline, style = Look.type.title, color = Look.colors.ink) }
    if (state.nothing) item { Empty("Nothing spent this month.") }
    if (state.byJob.isNotEmpty()) item { Group("By job", state.byJob) }
    if (state.byService.isNotEmpty()) item { Group("By service", state.byService) }
    if (state.byDay.isNotEmpty()) item { Group("By day", state.byDay) }
    if (state.earlier.isNotEmpty()) item { Group("Earlier months", state.earlier) }
    item { Group("Model", state.models, onChange = { on(MoneyEvent.Change(it)) }) }
    item { SettingRows(state.settings, { on(MoneyEvent.Change(it)) }, Modifier.padding(top = Look.space.l)) }
}

/** One kind of line under its word, each with a rule; the amount at the end of its line. More than three fold behind "5 more". */
@Composable private fun Group(title: String, rows: List<MoneyRow>, onChange: ((Action.ChangeSetting) -> Unit)? = null) {
    var all by rememberSaveable(title) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = Look.space.l)) {
        Text(title, Modifier.semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)
        (if (all) rows else rows.take(SHOWN)).forEach { row ->
            // A model says a sentence about what it would cost, too long for the end of its line.
            if (onChange == null) Line(row.line, null, end = row.muted)
            else Row(Modifier.fillMaxWidth().underRule().heightIn(min = Look.space.row).padding(vertical = Look.space.s), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(row.line, style = Look.type.body, color = Look.colors.ink)
                    row.muted?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
                }
                if (row.change != null) PlainButton("Change", { onChange(row.change) })
            }
        }
        if (rows.size > SHOWN) Line("${rows.size - SHOWN} more", { all = !all }, open = all)
    }
}

private const val SHOWN = 3
