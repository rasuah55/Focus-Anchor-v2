package dev.oneapp.app.ui.following

import dev.oneapp.app.ui.parts.PlainButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.AppClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.Choice as FeedChoice
import dev.oneapp.core.feeds.Found
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.dayOf
import dev.oneapp.core.projects.ago
import dev.oneapp.core.today
import java.time.temporal.ChronoUnit

/** The add-a-source sheet. message = what the app has to say instead of a choice, if anything. */
data class AddSourceState(
    val field: String = "", val message: String? = null, val choices: List<ChoiceLine> = emptyList(), val asTopic: TopicOffer? = null,
    val looking: Boolean = false,
)

/** One feed I can follow: its title, "YouTube channel · Last post 3 days ago", and the address FollowSource gets. */
data class ChoiceLine(val address: String, val title: String, val muted: String)

/** "Follow it as a topic" for a Reddit name: the sentence PlanTopic gets. */
data class TopicOffer(val label: String, val sentence: String)

sealed interface AddSourceEvent {
    data class Typed(val text: String) : AddSourceEvent
    /** Search key pressed: look at the field. */
    data object Look : AddSourceEvent
    data class Follow(val action: Action.FollowSource) : AddSourceEvent
    data class AsTopic(val action: Action.PlanTopic) : AddSourceEvent
    data object Close : AddSourceEvent
    /** **Add many**: the host opens the list. */
    data object Many : AddSourceEvent
}

private val SPOTIFY_SHOW = Regex("""(?i)open\.spotify\.com/(intl-[^/]+/)?(show|episode)/""")
private val REDDIT_NAME = Regex("""(?i)(?:^|reddit\.com/)r/([A-Za-z0-9_]+)""")

/** The sheet's words from what the finder found for what I typed. Up to 5 choices; a Reddit name gets the topic offer. */
fun addSourceState(typed: String, found: Found, clock: AppClock): AddSourceState {
    val today = clock.today()
    val choices = found.choices.take(MAX_CHOICES).map { c ->
        ChoiceLine(c.address, c.title, listOfNotNull(kindWords(c), c.lastAt?.let { "Last post ${ago(ChronoUnit.DAYS.between(clock.dayOf(it), today))}" }).joinToString(" · "))
    }
    val name = REDDIT_NAME.find(typed.trim())?.groupValues?.get(1)
    val show = found.name?.takeIf { SPOTIFY_SHOW.containsMatchIn(typed) }
    val offer = when {
        found.choices.isNotEmpty() -> null
        name != null -> TopicOffer("Follow it as a topic", "what people say on r/$name")
        // A show with no open feed: web searches can still cover it.
        show != null -> TopicOffer("Follow it as a topic", "what people say about the podcast $show")
        else -> null
    }
    return AddSourceState(field = typed, message = found.message, choices = choices, asTopic = offer)
}

private fun kindWords(c: FeedChoice): String = when {
    "bsky.app" in c.address -> "Bluesky account"
    c.kind == SourceKind.YOUTUBE -> "YouTube channel"
    c.kind == SourceKind.PODCAST -> "Podcast"
    c.kind == SourceKind.FORUM -> "Forum"
    else -> "Blog"
}

private const val MAX_CHOICES = 5

/** The add-a-source sheet: one field, the message or up to five rows, and the topic offer. Holds no logic. */
@Composable fun AddSourceSheet(state: AddSourceState, on: (AddSourceEvent) -> Unit) {
    Sheet(onDismiss = { on(AddSourceEvent.Close) }) {
        Text("Add a source", Modifier.padding(top = Look.space.s).semantics { heading() }, style = Look.type.display, color = Look.colors.ink)
        Row(Modifier.fillMaxWidth().padding(top = Look.space.l), horizontalArrangement = Arrangement.spacedBy(Look.space.s), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.field, onValueChange = { on(AddSourceEvent.Typed(it)) }, modifier = Modifier.weight(1f),
                label = { Text("A link or a name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { on(AddSourceEvent.Look) }),
            )
            PlainButton("Look", { on(AddSourceEvent.Look) })
        }
        if (state.looking) Text("Looking…", Modifier.padding(top = Look.space.l), style = Look.type.body, color = Look.colors.inkMuted)
        state.message?.let { Text(it, Modifier.padding(top = Look.space.l), style = Look.type.body, color = Look.colors.ink) }
        if (state.choices.isNotEmpty()) Column(Modifier.padding(top = Look.space.m), verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            state.choices.forEach { c -> ChoiceRow(c) { on(AddSourceEvent.Follow(Action.FollowSource(c.address))) } }
        }
        state.asTopic?.let { t ->
            MainButton(t.label, { on(AddSourceEvent.AsTopic(Action.PlanTopic(t.sentence))) }, Modifier.padding(top = Look.space.l))
        }
        PlainButton("Add many", { on(AddSourceEvent.Many) })
    }
}

/** One choice: its title, and under it the kind and the last post. The whole row is one tap. */
@Composable private fun ChoiceRow(c: ChoiceLine, onTap: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {}
            .heightIn(min = Look.space.row).padding(vertical = Look.space.s),
    ) {
        Text(c.title, style = Look.type.body, color = Look.colors.ink)
        Age(c.muted)
    }
}
