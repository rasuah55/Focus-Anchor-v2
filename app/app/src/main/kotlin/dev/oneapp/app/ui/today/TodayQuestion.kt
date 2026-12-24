package dev.oneapp.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.projects.SuggestionGroups
import dev.oneapp.app.ui.projects.SuggestionsEvent
import dev.oneapp.app.ui.projects.SuggestionsState
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.Kind

/** The one question of Today (S1.5): one of a kind with its own buttons, or several worded as one. */
@Composable internal fun QuestionCard(
    q: QuestionView, filled: Boolean, on: (TodayEvent) -> Unit, go: (Route) -> Unit,
    links: SuggestionsState, onLinks: (SuggestionsEvent) -> Unit,
) {
    when {
        q.links -> Column(Modifier.testTag("question").fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
            Text(q.title, Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
            SuggestionGroups(links, go, filled, onLinks)
        }
        q.items.isNotEmpty() -> Several(q, filled, on, go)
        else -> Question(
            q.title, q.why, yes = q.answers.yes, no = q.answers.no, third = q.answers.third, yesFilled = filled,
            onYes = { yes(q, on, go) }, onNo = { no(q, on, go) }, onThird = { on(TodayEvent.Answer(q.id, true)) },
        )
    }
}

/** A slipping task's first two buttons lead to the task, where its steps and days are chosen. */
private fun yes(q: QuestionView, on: (TodayEvent) -> Unit, go: (Route) -> Unit) {
    if (q.answers.third != null) { on(TodayEvent.Answer(q.id, false)); open(q, go) }
    else on(if (q.ids.size > 1) TodayEvent.AnswerAll(q.ids, true) else TodayEvent.Answer(q.id, true))
}

private fun no(q: QuestionView, on: (TodayEvent) -> Unit, go: (Route) -> Unit) {
    on(if (q.ids.size > 1) TodayEvent.AnswerAll(q.ids, false) else TodayEvent.Answer(q.id, false))
    if (q.answers.third != null) open(q, go)
}

private fun open(q: QuestionView, go: (Route) -> Unit) { q.taskId?.let { go(Route.OneThing(Kind.TASK, it)) } }

/** "Three questions are waiting for a yes": a list that opens, each with its own buttons, and Yes to all. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Several(q: QuestionView, filled: Boolean, on: (TodayEvent) -> Unit, go: (Route) -> Unit) {
    var open by rememberSaveable(q.title) { mutableStateOf(false) }
    Column(
        Modifier.testTag("question").fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s),
    ) {
        Line(q.title, { open = !open }, open = open)
        if (!open) return@Column
        q.items.forEach { item ->
            Text(item.title, style = Look.type.body, color = Look.colors.ink)
            Text(item.why, style = Look.type.caption, color = Look.colors.inkMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
                PlainButton(item.answers.yes, { yes(item, on, go) })
                PlainButton(item.answers.no, { no(item, on, go) })
                item.answers.third?.let { PlainButton(it, { on(TodayEvent.Answer(item.id, true)) }) }
            }
        }
        if (q.yesToAll) {
            val all = { on(TodayEvent.AnswerAll(q.ids, true)) }
            if (filled) MainButton("Yes to all", all) else PlainButton("Yes to all", all)
        }
    }
}
