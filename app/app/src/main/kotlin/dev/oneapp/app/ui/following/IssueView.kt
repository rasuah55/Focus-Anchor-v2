package dev.oneapp.app.ui.following

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.theme.Look

/** A newsletter issue as its page shows it: subject, sender, date, then its parts in order. */
data class IssueState(val subject: String, val sender: String, val date: String, val parts: List<IssuePiece>)

sealed interface IssuePiece {
    data class Heading(val text: String) : IssuePiece
    /** Words with the links inside them. */
    data class Paragraph(val text: String, val links: List<InLink> = emptyList()) : IssuePiece
    data class LinkLine(val text: String, val url: String) : IssuePiece
    /** A picture, loaded only when I tap: alt is its words, image what came, note why nothing did. */
    data class PictureSlot(val alt: String, val url: String, val image: ImageBitmap? = null, val note: String? = null) : IssuePiece
}

/** A link inside a paragraph: which letters, and where it leads. */
data class InLink(val start: Int, val end: Int, val url: String)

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
                is IssuePiece.Paragraph -> Text(linked(part, Look.colors.accent) { on(IssueEvent.OpenLink(it)) }, style = Look.type.reading, color = Look.colors.ink)
                is IssuePiece.LinkLine -> PlainButton(part.text, { on(IssueEvent.OpenLink(part.url)) })
                is IssuePiece.PictureSlot -> if (part.image != null) {
                    Image(part.image, part.alt.ifBlank { "Picture" }, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                } else {
                    part.note?.let { Age(it) }
                    PlainButton("Show picture", { on(IssueEvent.ShowPicture(i)) })
                }
            }
        }
    }
}

private fun linked(p: IssuePiece.Paragraph, accent: Color, open: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    append(p.text)
    val style = TextLinkStyles(SpanStyle(color = accent))
    p.links.forEach { l -> addLink(LinkAnnotation.Clickable(l.url, style) { open(l.url) }, l.start, l.end) }
}
