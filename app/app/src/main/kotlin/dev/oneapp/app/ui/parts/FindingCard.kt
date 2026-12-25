package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import dev.oneapp.app.ui.theme.Look

/**
 * One finding on the digest or in a topic. Closed: title, what happened, a muted line, tags, a deadline and a waiting link.
 * Open: the body with its fact numbers, sources (best first), and the buttons. More opens a sheet with the rest.
 * The card holds no logic: it sorts its sources, and says every tap as a FindingEvent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun FindingCard(state: FindingCardState, open: Boolean, on: (FindingEvent) -> Unit, modifier: Modifier = Modifier) {
    val sorted = remember(state.sources) { sortedSources(state.sources) }
    val digging = state.digAsk != null || state.digRunning != null
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var wrongOpen by rememberSaveable { mutableStateOf(false) }
    var wrongText by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var allSources by rememberSaveable { mutableStateOf(false) }
    var beforeShown by rememberSaveable { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var whyShown by rememberSaveable { mutableStateOf<String?>(null) }
    var factShown by remember(state.id) { mutableStateOf<BodyPiece?>(null) }
    val muted = listOfNotNull(
        state.muted.takeIf { it.isNotBlank() }, if (sorted.size > 1) "${sorted.size} sources" else null, state.deadline.takeIf { !state.deadlineSoon },
    ).joinToString(" · ")

    Card(
        title = state.title, open = open, onTap = { on(FindingEvent.Tap) }, modifier = modifier,
        line = state.what.takeIf { it.isNotBlank() }, muted = muted.takeIf { it.isNotBlank() },
        urgent = state.deadline.takeIf { state.deadlineSoon },
        below = {
            if (!open && (state.tags.isNotEmpty() || state.waiting != null)) {
                if (state.tags.isNotEmpty()) FlowRow(horizontalArrangement = spacedBy(Look.space.s)) { state.tags.forEach { WhyTag(it, whyShown) { w -> whyShown = w } } }
                state.waiting?.let { w ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(w.text, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                        PlainButton("Link it", { on(FindingEvent.LinkIt) })
                    }
                }
                Spacer(Modifier.height(Look.space.s))
            }
        },
        inside = {
            state.whyMe?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
            state.unclear?.let { Text("Still unclear: $it", style = Look.type.body, color = Look.colors.inkMuted) }
            if (state.body.isNotEmpty()) Text(bodyText(state.body, sorted) { factShown = it }, style = Look.type.reading, color = Look.colors.ink)
            state.worthTime?.let { Text("Worth your time: $it", style = Look.type.body, color = Look.colors.ink) }
            state.minutes?.let { Text(it, style = Look.type.caption, color = Look.colors.inkMuted) }
            state.going?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
            if (sorted.isNotEmpty()) {
                Text("Sources", style = Look.type.label, color = Look.colors.inkMuted)
                Column(verticalArrangement = spacedBy(Look.space.xs)) {
                    (if (allSources) sorted else sorted.take(2)).forEach { SourceRow(it, whyShown, { w -> whyShown = w }) { on(FindingEvent.SourcePage(it.position)) } }
                    if (!allSources && sorted.size > 2) PlainButton("${sorted.size - 2} more", { allSources = true })
                }
            }
            FlowRow(horizontalArrangement = spacedBy(Look.space.s), verticalArrangement = spacedBy(Look.space.xs)) {
                if (state.byAi) WhyTag(CardTag("Written by AI"), whyShown) { w -> whyShown = w }
                state.checkWhy?.let { WhyTag(CardTag("Check this one", it), whyShown) { w -> whyShown = w } }
                state.tags.forEach { WhyTag(it, whyShown) { w -> whyShown = w } }
            }
            state.rewritten?.let { r ->
                Line("Written again on ${r.on}", { beforeShown = !beforeShown }, open = beforeShown)
                if (beforeShown) Text(r.before, style = Look.type.body, color = Look.colors.inkMuted)
            }
            state.waiting?.let { w ->
                Column(verticalArrangement = spacedBy(Look.space.xs)) {
                    Text(w.why?.let { "${w.text}: $it" } ?: w.text, style = Look.type.body, color = Look.colors.ink)
                    Row(horizontalArrangement = spacedBy(Look.space.l)) {
                        PlainButton("Link it", { on(FindingEvent.LinkIt) })
                        PlainButton("Not this one", { on(FindingEvent.NotThisOne) })
                    }
                }
            }
            if (state.found.isNotEmpty()) {
                Text("Already found", style = Look.type.label, color = Look.colors.inkMuted)
                state.found.forEachIndexed { i, title ->
                    if (i < state.foundAt.size) Line(title, { on(FindingEvent.OpenFound(i)) }) else Text(title, style = Look.type.body, color = Look.colors.ink)
                }
            }
            state.digRunning?.let { Text(it, style = Look.type.body, color = Look.colors.inkMuted) }
            state.digAsk?.let { ask ->
                Text(ask, style = Look.type.body, color = Look.colors.ink)
                Row(horizontalArrangement = spacedBy(Look.space.m)) { MainButton("Dig", { on(FindingEvent.DigNow) }); PlainButton("Not now", { on(FindingEvent.DigNotNow) }) }
            }
            FlowRow(horizontalArrangement = spacedBy(Look.space.l), verticalArrangement = spacedBy(Look.space.xs)) {
                if (state.url != null) {
                    // While the dig's cost is asked, "Dig" is the one filled button.
                    if (!state.online) Text("Needs a connection", style = Look.type.label, color = Look.colors.inkMuted)
                    else if (state.digAsk == null) MainButton("Open the page", { on(FindingEvent.OpenPage) })
                    else PlainButton("Open the page", { on(FindingEvent.OpenPage) })
                }
                PlainButton(if (state.saved) "Saved" else "Save", { on(FindingEvent.Save) })
                if (state.waiting == null && !digging) PlainButton("Dig deeper", { on(FindingEvent.DigDeeper) })
                PlainButton("More", { moreOpen = true })
            }
            FlowRow(horizontalArrangement = spacedBy(Look.space.l)) {
                state.original?.let { PlainButton(it, { on(FindingEvent.ShowOriginal) }) }
                if (state.reading) Text("Reading it…", style = Look.type.label, color = Look.colors.inkMuted)
                else if (state.readForMe && state.online) PlainButton("Read it for me", { on(FindingEvent.ReadForMe) })
                // With an address, "Needs a connection" already stands where "Open the page" was.
                else if (state.readForMe && state.url == null) Text("Needs a connection", style = Look.type.label, color = Look.colors.inkMuted)
                if (state.channel) PlainButton("Whole issue", { on(FindingEvent.WholeIssue) })
            }
            if (state.lines.isNotEmpty()) {
                state.lines.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
            }
            if (adding) {
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Add a line", style = Look.type.body, color = Look.colors.inkMuted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (draft.isNotBlank()) { on(FindingEvent.AddLine(draft.trim())); draft = ""; adding = false }
                    }),
                )
            }
        },
    )

    factShown?.let { piece ->
        Sheet(onDismiss = { factShown = null }) {
            Text("“${piece.quote}”", style = Look.type.reading, color = Look.colors.ink)
            if (state.online) PlainButton("Open the page", { factShown = null; on(FindingEvent.OpenSource(piece.fact!!)) })
            else Text("Needs a connection", style = Look.type.label, color = Look.colors.inkMuted)
        }
    }

    if (sharing) ShareOut(plain(state), state.sensitive) { sharing = false }

    if (moreOpen) Sheet(onDismiss = { moreOpen = false; wrongOpen = false }) {
        if (state.waiting != null && !digging) MoreLine("Dig deeper") { moreOpen = false; on(FindingEvent.DigDeeper) }
        state.linked.forEach { (id, name) ->
            MoreLine(if (state.linked.size == 1) "Not for this project" else "Not for $name") { moreOpen = false; on(FindingEvent.NotFor(id)) }
        }
        MoreLine("Link to a project", leads = true) { moreOpen = false; on(FindingEvent.LinkToProject) }
        MoreLine("Add a line", leads = true) { moreOpen = false; adding = true }
        MoreLine("Make it a task") { moreOpen = false; on(FindingEvent.MakeTask) }
        MoreLine("Remind me", leads = true) { moreOpen = false; on(FindingEvent.RemindMe) }
        MoreLine("Check back", leads = true) { moreOpen = false; on(FindingEvent.CheckBack) }
        MoreLine("Follow this") { moreOpen = false; on(FindingEvent.FollowThis) }
        MoreLine("Share", leads = true) { moreOpen = false; sharing = true }
        MoreLine("More like this") { moreOpen = false; on(FindingEvent.MoreLikeThis) }
        MoreLine("Less of this") { moreOpen = false; on(FindingEvent.LessOfThis) }
        MoreLine("Something's wrong with this", leads = true) { wrongOpen = true }
        if (wrongOpen) {
            OutlinedTextField(
                value = wrongText, onValueChange = { wrongText = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("What's wrong? (you can leave this empty)", style = Look.type.body, color = Look.colors.inkMuted) },
            )
            PlainButton("Write it again", { moreOpen = false; wrongOpen = false; on(FindingEvent.WriteAgain(wrongText.trim())); wrongText = "" })
        }
        if (state.cameBack) MoreLine("Don't bring this back") { moreOpen = false; on(FindingEvent.DontBringBack) }
        else MoreLine("Don't show this again") { moreOpen = false; on(FindingEvent.DontShowAgain) }
    }
}

/** **Link to a project**, from More: any number of projects, then **Link it**. projects = id and name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun LinkSheet(projects: List<Pair<String, String>>, onDismiss: () -> Unit, asleep: List<Pair<String, String>> = emptyList(), onLink: (List<String>) -> Unit) = Sheet(onDismiss) {
    var chosen by rememberSaveable { mutableStateOf(listOf<String>()) }
    Text("Link to a project", style = Look.type.title, color = Look.colors.ink)
    if (projects.isEmpty() && asleep.isEmpty()) Text("No projects yet.", style = Look.type.body, color = Look.colors.inkMuted)
    val all = projects.map { ProjectChoice(it.first, it.second) } + asleep.map { ProjectChoice(it.first, it.second, asleep = true) }
    ProjectChoices(all) { some ->
        FlowRow(horizontalArrangement = spacedBy(Look.space.s)) {
            some.forEach { (id, name) -> Chip(name, { chosen = if (id in chosen) chosen - id else chosen + id }, selected = id in chosen) }
        }
    }
    if (chosen.isNotEmpty()) MainButton("Link it", { onLink(chosen); onDismiss() })
}

/** One choice in the More sheet; its tap is its own action, the caller closes the sheet first. */
@Composable private fun MoreLine(text: String, leads: Boolean = false, onTap: () -> Unit) = Line(text, onTap, leads = leads)

/** The body as one text. Each fact is a superscript number: its place among the sorted sources. "a guess" follows a guess. */
@Composable private fun bodyText(body: List<BodyPiece>, sorted: List<SourceLine>, onFact: (BodyPiece) -> Unit): AnnotatedString {
    val accent = Look.colors.accent
    val muted = Look.colors.inkMuted
    return buildAnnotatedString {
        body.forEach { piece ->
            append(piece.text)
            piece.fact?.let { position ->
                val place = sorted.indexOfFirst { it.position == position }.let { if (it < 0) position + 1 else it + 1 }
                val number = SpanStyle(fontSize = 12.sp, baselineShift = BaselineShift.Superscript, color = accent)
                if (piece.quote == null) withStyle(number) { append("$place") }
                else withLink(LinkAnnotation.Clickable("fact", TextLinkStyles(number)) { onFact(piece) }) { append("$place") }
            }
            if (piece.guess) withStyle(SpanStyle(fontSize = 15.sp, color = muted)) { append(" a guess") }
            append(" ")
        }
    }
}

/** One source: "site · why · age", and its tags. A less trusted one sits on the page's surface colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SourceRow(s: SourceLine, whyShown: String?, onWhy: (String?) -> Unit, onSource: () -> Unit) {
    val back = if (s.lessTrusted) Modifier.background(Look.colors.surfaceAlt, RoundedCornerShape(Look.space.chipCorner)) else Modifier
    Column(back.fillMaxWidth(), verticalArrangement = spacedBy(Look.space.xs)) {
        val accent = Look.colors.accent
        val line = buildAnnotatedString {
            withStyle(SpanStyle(color = accent)) { append(s.site) }
            append(" · ${s.why} · ${s.age}")
        }
        Box(Modifier.fillMaxWidth().heightIn(min = Look.space.touch).clickable(role = Role.Button, onClickLabel = "About this source", onClick = onSource), contentAlignment = Alignment.CenterStart) {
            Text(line, style = Look.type.caption, color = Look.colors.inkMuted)
        }
        if (s.tags.isNotEmpty()) FlowRow(horizontalArrangement = spacedBy(Look.space.s)) { s.tags.forEach { WhyTag(it, whyShown, onWhy) } }
    }
}

/** A tag that, tapped, says its why in one sentence under it. Its tap area is 48 dp tall. */
@Composable private fun WhyTag(tag: CardTag, whyShown: String?, onWhy: (String?) -> Unit) {
    val why = tag.why
    val tap = if (why == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = "Why", onClick = { onWhy(if (whyShown == why) null else why) })
    Column(verticalArrangement = spacedBy(Look.space.xs)) {
        Box(Modifier.heightIn(min = Look.space.touch).then(tap), contentAlignment = Alignment.CenterStart) { Tag(tag.text) }
        if (why != null && whyShown == why) Text(why, style = Look.type.caption, color = Look.colors.inkMuted)
    }
}
