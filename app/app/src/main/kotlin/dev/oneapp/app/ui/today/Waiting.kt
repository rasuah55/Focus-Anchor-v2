package dev.oneapp.app.ui.today

import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.tasks.RemindSheet
import dev.oneapp.core.tasks.ReminderWords
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import java.time.ZoneId
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.routeTo
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.Kind

/** A reminder that rang: "This was for 14:00: Call the printer". old = more than a day ago. */
data class RungView(val timerId: String, val text: String, val targetKind: Kind? = null, val targetId: String? = null, val old: Boolean = false)

/** A work timer that has run four hours or more: asked once. */
data class StillView(val timerId: String, val title: String)

/** A check-back that is due: "Check back: Balcony garden", with Open (its thing) and Done. */
data class CheckBackView(val timerId: String, val label: String, val targetKind: Kind?, val targetId: String?)

/** A rung reminder, in a card. Done ends it, Later sets it again, Open goes to its thing; every button is plain. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun RungCard(r: RungView, nowMs: Long, zone: ZoneId, on: (TodayEvent) -> Unit, go: (Route) -> Unit) {
    var later by rememberSaveable(r.timerId) { mutableStateOf(false) }
    var picking by rememberSaveable(r.timerId) { mutableStateOf(false) }
    WaitingCard {
        Text(r.text, style = Look.type.body, color = Look.colors.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton("Done", { on(TodayEvent.Finish(r.timerId)) })
            PlainButton("Later", { later = true })
            val kind = r.targetKind
            val id = r.targetId
            if (kind != null && id != null) PlainButton("Open", { go(routeTo(kind, id)) })
        }
    }
    if (later) Sheet({ later = false }) {
        Text("Later", Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        ReminderWords.later(nowMs, zone).forEach { (words, at) -> Line(words, { later = false; on(TodayEvent.Later(r.timerId, at)) }, leads = false) }
        Line("Pick a time", { later = false; picking = true })
    }
    if (picking) RemindSheet(nowMs, zone, onPick = { day, time -> on(TodayEvent.Later(r.timerId, day.atTime(time).atZone(zone).toInstant().toEpochMilli())) }) { picking = false }
}

/** In a catch-up, the reminders that rang more than a day ago: one folded line. */
@Composable fun RangAway(rung: List<RungView>, card: @Composable (RungView) -> Unit) {
    if (rung.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    Line(ReminderWords.rangAway(rung.size), { open = !open }, open = open)
    if (open) rung.forEach { card(it) }
}

/** "Still working on Photo book?": Still on it records the answer and keeps the timer; Stop records it and stops the timer. */
@Composable fun StillWorkingCard(s: StillView, on: (TodayEvent) -> Unit) {
    WaitingCard {
        Text(s.title, style = Look.type.body, color = Look.colors.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton("Still on it", { on(TodayEvent.Asked(s.timerId)) })
            PlainButton("Stop", { on(TodayEvent.StillStop(s.timerId)) })
        }
    }
}

/** A check-back that is due: Open goes to the thing it is about; Done ends it. */
@Composable fun CheckBackCard(c: CheckBackView, on: (TodayEvent) -> Unit, go: (Route) -> Unit) {
    WaitingCard {
        Text(c.label, style = Look.type.body, color = Look.colors.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            val kind = c.targetKind
            val id = c.targetId
            if (kind != null && id != null) PlainButton("Open", { go(routeTo(kind, id)) })
            PlainButton("Done", { on(TodayEvent.Finish(c.timerId)) })
        }
    }
}

@Composable private fun WaitingCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s),
        content = { content() },
    )
}
