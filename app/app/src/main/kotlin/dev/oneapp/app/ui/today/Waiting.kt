package dev.oneapp.app.ui.today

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

/** A reminder that rang: "This was for 14:00: Call the printer", with Done. */
data class RungView(val timerId: String, val text: String)

/** A work timer that has run four hours or more: asked once. */
data class StillView(val timerId: String, val title: String)

/** A check-back that is due: "Check back: Balcony garden", with Open (its thing) and Done. */
data class CheckBackView(val timerId: String, val label: String, val targetKind: Kind?, val targetId: String?)

/** A rung reminder, in a card. Done ends it; every button is plain, so nothing on the screen is filled. */
@Composable fun RungCard(r: RungView, on: (TodayEvent) -> Unit) {
    WaitingCard {
        Text(r.text, style = Look.type.body, color = Look.colors.ink)
        PlainButton("Done", { on(TodayEvent.Finish(r.timerId)) })
    }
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
