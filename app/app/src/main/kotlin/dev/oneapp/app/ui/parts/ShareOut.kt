package dev.oneapp.app.ui.parts

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import dev.oneapp.app.ui.note.NoteState
import dev.oneapp.app.ui.projects.DecisionItem
import dev.oneapp.app.ui.projects.ProjectPage

/** A note goes out word for word as I wrote it; its photos stay here. */
fun plain(note: NoteState): String = note.text

/** A finding: headline, summary and link. */
fun plain(finding: FindingCardState): String = lines(finding.title, finding.what, finding.url)

/** A decision: what I chose, instead of what, and why. */
fun plain(decision: DecisionItem): String = lines(decision.choice, decision.rejected, decision.reason)

/** A project: its name, what it's for, where it stands and the next step I wrote. A guess never goes out. */
fun plain(page: ProjectPage): String {
    val next = page.next
    // The page's own lines, without the step (it has its own line at the end) and its guess.
    val stands = page.lines.filterNot { line ->
        line == "No next step written." || line == next?.guess ||
            (next != null && (line == next.line || (line.endsWith("…") && next.line.startsWith(line.dropLast(1)))))
    }
    val step = page.project?.nextStep?.takeIf { it.isNotBlank() }?.let { "Next: ${it.trim()}" }
    return lines(page.title, page.project?.purpose, *stands.toTypedArray(), step)
}

private fun lines(vararg parts: String?): String = parts.filterNot { it.isNullOrBlank() }.joinToString("\n")

/** Android's own share menu, with copying in it. */
fun share(context: Context, text: String) =
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

/** What a tap on Share does: the menu at once, or first a yes when the thing is sensitive. done = it is over, either way. */
@Composable fun ShareOut(text: String, sensitive: Boolean, done: () -> Unit) = ShareOut(sensitive, { share(it, text) }, done)

/** The same for something that isn't words: send hands it to Android. */
@Composable fun ShareOut(sensitive: Boolean, send: (Context) -> Unit, done: () -> Unit) {
    val context = LocalContext.current
    fun go() { done(); send(context) }
    if (!sensitive) LaunchedEffect(Unit) { go() } else Sheet(done) {
        Question("This is marked sensitive. Share it anyway?", why = null, yes = "Share", no = "Not now", onYes = ::go, onNo = done)
    }
}
