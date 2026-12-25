package dev.oneapp.app.ui.box

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.theme.Look

/** What the box found, under the name of its kind. */
@Composable internal fun FoundList(groups: List<FoundGroup>, on: (BoxEvent) -> Unit, total: Int = 0) {
    val shown = groups.filter { it.name != GO_TO }.sumOf { it.rows.size } // a screen's row is not a match
    if (shown > 0 && total > FOUND_AT_FIRST) Text("$shown of $total", style = Look.type.caption, color = Look.colors.inkMuted)
    groups.forEach { group ->
        Heading(group.name)
        Column { group.rows.forEach { Found(it, on) } }
    }
    if (shown > 0 && total > shown) PlainButton("Show more", { on(BoxEvent.MoreFound) })
}

private const val FOUND_AT_FIRST = 50
internal const val GO_TO = "Go to"

@Composable private fun Heading(text: String) = Text(text, Modifier.padding(top = Look.space.s).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)

/** Title, one line of it and its age; a tap opens it. */
@Composable private fun Found(row: FoundRow, on: (BoxEvent) -> Unit) {
    val route = row.open
    Column(Modifier.fillMaxWidth().then(if (route == null) Modifier else Modifier.clickable(role = Role.Button) { on(BoxEvent.Open(route)) })
        .semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth().heightIn(min = Look.space.row).padding(vertical = Look.space.s),
            horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.title, style = Look.type.body, color = Look.colors.ink)
                if (row.line != null) Text(row.line, style = Look.type.caption, color = Look.colors.inkMuted)
            }
            if (row.age != null) Text(row.age, style = Look.type.caption, color = Look.colors.inkMuted)
            if (route != null) Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.accent)
        }
        HorizontalDivider(color = Look.colors.divider)
    }
}

@Composable internal fun NothingFound(on: (BoxEvent) -> Unit) {
    Column {
        Text("Nothing of yours matches.", style = Look.type.reading, color = Look.colors.ink)
        PlainButton("Save as a note", { on(BoxEvent.SaveAsNote) })
    }
}

/** Ten earlier answers, newest nearest the thumb, under their name. */
@Composable internal fun EarlierList(answers: List<Earlier>, more: Boolean, on: (BoxEvent) -> Unit) {
    if (answers.isEmpty()) {
        Text("Answers you get will be kept here.", style = Look.type.reading, color = Look.colors.ink)
        return
    }
    Heading("Earlier answers")
    Column {
        if (more) Line("All answers", { on(BoxEvent.AllAnswers) })
        answers.asReversed().forEach { Line(it.question, { on(BoxEvent.ShowAnswer(it.turnId)) }, end = it.age) }
    }
}

@Composable private fun Sheet(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s)) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun CardOf(
    card: BoxCard, connected: Boolean, on: (BoxEvent) -> Unit, deleted: @Composable (String) -> Unit, ideas: @Composable (List<String>) -> Unit,
) {
    when (card) {
        is BoxCard.Done -> {
            Sheet {
            card.results.forEach { done ->
                Text(done.line, style = Look.type.reading, color = Look.colors.ink)
                Text(done.said, style = Look.type.caption, color = Look.colors.inkMuted)
                done.logId?.let { id -> PlainButton("Undo", { on(BoxEvent.UndoResult(id)) }) }
            }
            card.say.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
            }
            if (card.ideas.isNotEmpty()) ideas(card.ideas)
        }
        is BoxCard.Check -> Question(card.question, card.say.joinToString("\n").ifEmpty { null }, card.yes, card.no, { on(BoxEvent.Yes(true)) }, { on(BoxEvent.Yes(false)) })
        is BoxCard.AskSensitive -> Question("This uses something you marked as sensitive. Go ahead?", card.line, "Go ahead", "Leave it",
            { on(BoxEvent.Allow(true)) }, { on(BoxEvent.Allow(false)) })
        is BoxCard.Which -> Sheet {
            Text(card.asked.question, style = Look.type.title, color = Look.colors.ink)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.s)) {
                card.asked.choices.forEach { Chip(it.title, { on(BoxEvent.Pick(it)) }) }
            }
        }
        is BoxCard.Cant -> Sheet {
            Text(card.message, style = Look.type.reading, color = Look.colors.ink)
            if (card.saveLine != null) PlainButton("Save as a note", { on(BoxEvent.SaveAsNote) })
        }
        is BoxCard.Answer -> AnswerCardView(card, connected, on)
        is BoxCard.Deleted -> deleted(card.words)
        is BoxCard.Listed -> Sheet {
            Heading(card.title)
            if (card.rows.isEmpty()) Empty(card.empty) else Column { card.rows.forEach { Found(it, on) } }
        }
        is BoxCard.Help -> Sheet {
            card.groups.forEach { group ->
                Heading(group.title)
                Column { group.examples.forEach { example -> Line(example, { on(BoxEvent.Type(example)) }) } }
            }
        }
        is BoxCard.Less -> Sheet {
            Text("Shall I show less?", style = Look.type.title, color = Look.colors.ink)
            card.choices.forEach { choice ->
                val done = choice.done
                if (done == null) Column {
                    PlainButton(choice.label, { on(BoxEvent.Relieve(choice.relief)) })
                    choice.note?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
                } else {
                    Text(done.line, style = Look.type.reading, color = Look.colors.ink)
                    done.logId?.let { id -> PlainButton("Undo", { on(BoxEvent.UndoResult(id)) }) }
                }
            }
        }
    }
}

/** The question, the answer, where it comes from, and what I can do with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun AnswerCardView(card: BoxCard.Answer, connected: Boolean, on: (BoxEvent) -> Unit) {
    Sheet {
        Text(card.question, style = Look.type.caption, color = Look.colors.inkMuted)
        Text(bold(card.answer), style = Look.type.reading, color = Look.colors.ink)
        Rows("From", card.from, on)
        Rows("Also yours", card.alsoYours, on)
        Rows("Already found", card.known, on)
        val more = card.findMore
        if (more != null) {
            if (!connected) Text("Needs a connection", style = Look.type.label, color = Look.colors.inkMuted)
            else Row(horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalAlignment = Alignment.CenterVertically) {
                PlainButton("Look on the web", { on(BoxEvent.LookUp(more)) })
                Text("about ₹3", style = Look.type.caption, color = Look.colors.inkMuted)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
            PlainButton("Save as a note", { on(BoxEvent.SaveAnswer(card.turnId)) })
            PlainButton("Delete", { on(BoxEvent.DeleteAnswer(card.turnId)) })
            if (card.follows) PlainButton("New question", { on(BoxEvent.NewQuestion) })
        }
    }
}

@Composable private fun Rows(title: String, rows: List<FoundRow>, on: (BoxEvent) -> Unit) {
    if (rows.isEmpty()) return
    Heading(title)
    Column { rows.forEach { Found(it, on) } }
}

/** "**…**" marks the best sentence of a passage. */
private fun bold(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { i, part -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part) }
}
