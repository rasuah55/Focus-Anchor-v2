package dev.oneapp.app.ui.following

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/** A newsletter issue as its page shows it: subject, sender, date, then its parts in order. */
data class IssueState(val subject: String, val sender: String, val date: String, val parts: List<IssuePiece>)

sealed interface IssuePiece {
    data class Heading(val text: String) : IssuePiece
    data class Paragraph(val text: String) : IssuePiece
    data class LinkLine(val text: String, val url: String) : IssuePiece
    /** A picture not loaded yet: alt is its words; shown = I tapped Show picture. */
    data class PictureSlot(val alt: String, val shown: Boolean) : IssuePiece
}

sealed interface IssueEvent {
    /** The picture at this index in the parts. Pictures load only when tapped. */
    data class ShowPicture(val index: Int) : IssueEvent
    /** A link, on my tap only. */
    data class OpenLink(val url: String) : IssueEvent
}

/** The issue page. Scrolls, so nothing is cut off at 200%. Holds no logic. */
@Composable fun IssueView(state: IssueState, on: (IssueEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Text(state.subject, Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        Age("${state.sender} · ${state.date}")
        state.parts.forEachIndexed { i, part ->
            when (part) {
                is IssuePiece.Heading -> Text(part.text, Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
                is IssuePiece.Paragraph -> Text(part.text, style = Look.type.reading, color = Look.colors.ink)
                is IssuePiece.LinkLine -> PlainButton(part.text, { on(IssueEvent.OpenLink(part.url)) })
                is IssuePiece.PictureSlot -> if (part.shown) Age(part.alt) else PlainButton("Show picture", { on(IssueEvent.ShowPicture(i)) })
            }
        }
    }
}
