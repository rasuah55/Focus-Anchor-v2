package dev.oneapp.app.ui.following

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Section
import dev.oneapp.app.ui.parts.UndoLine
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.mail.Way

/** The mailbox's address and its refused line, and the newsletters that came in. address = null until it is set up. */
data class NewsletterState(
    val address: String? = null, val refused: String? = null, val lines: List<NewsletterLine> = emptyList(), val open: Boolean = true,
    /** What the last Stop did. unsubscribe = the request couldn't be sent, so the button to send it shows. */
    val done: FollowingUndo? = null, val unsubscribe: Boolean = false,
)

/** One newsletter: its name, its Age line, and the StopSource it sends when I tap Stop. */
data class NewsletterLine(val id: String, val title: String, val age: String, val stop: Action.StopSource)

sealed interface NewsletterEvent {
    data object Toggle : NewsletterEvent
    /** A newsletter tapped: its page, with its issues. */
    data class Open(val id: String) : NewsletterEvent
    data object Setup : NewsletterEvent
    /** Copy the address; the host puts it on the clipboard. */
    data class Copy(val address: String) : NewsletterEvent
    data class Stop(val action: Action.StopSource) : NewsletterEvent
    data object Undo : NewsletterEvent
    data object Unsubscribe : NewsletterEvent
}

/** The Newsletters block on Following: the address with Copy, or Set up the mailbox; then what came in. Holds no logic. */
@Composable fun NewsletterBlock(state: NewsletterState, on: (NewsletterEvent) -> Unit, modifier: Modifier = Modifier.padding(horizontal = Look.space.side)) {
    Section("Newsletters", state.lines.size, state.open, { on(NewsletterEvent.Toggle) }, modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(Look.space.s)) {
            val address = state.address
            if (address == null) {
                Empty("Set up a mailbox for newsletters, and they arrive here.")
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                    Text(address, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
                    PlainButton("Copy", { on(NewsletterEvent.Copy(address)) })
                }
            }
            state.refused?.let { Text(it, style = Look.type.body, color = Look.colors.ink) }
            // Also after a refusal: it is where a new password is typed.
            if (address == null || state.refused != null) PlainButton("Set up the mailbox", { on(NewsletterEvent.Setup) })
            state.lines.forEach { line ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
                    Column(Modifier.weight(1f).clickable(role = Role.Button) { on(NewsletterEvent.Open(line.id)) }.semantics(mergeDescendants = true) {}.heightIn(min = Look.space.touch)) {
                        Text(line.title, style = Look.type.body, color = Look.colors.ink)
                        Age(line.age)
                    }
                    PlainButton("Stop", { on(NewsletterEvent.Stop(line.stop)) })
                }
            }
            state.done?.let { u -> UndoLine(u.line, u.logId?.let { { on(NewsletterEvent.Undo) } }) }
            if (state.unsubscribe) PlainButton("Unsubscribe", { on(NewsletterEvent.Unsubscribe) })
        }
    }
}

/** What the app says after a Stop, with what the unsubscribe did. connected = false: the post couldn't be sent. */
fun stopLine(name: String, way: Way, connected: Boolean): String = when {
    !connected && way !is Way.None -> "Stopped. Tap Unsubscribe once you're connected."
    way is Way.OneClick -> "Stopped $name. Unsubscribe request sent."
    way is Way.Browser -> "Stopped $name. Finish on the page that opened."
    else -> "Stopped $name. It has no unsubscribe link."
}

/** Whether the mailbox is read when the app opens: never read, or last read over 10 minutes ago. */
fun mailReadDue(lastReadAt: Long?, now: Long): Boolean = lastReadAt == null || now - lastReadAt > READ_GAP_MS

private const val READ_GAP_MS = 10 * 60_000L
