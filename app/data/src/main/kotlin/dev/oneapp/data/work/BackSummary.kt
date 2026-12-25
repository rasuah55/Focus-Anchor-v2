package dev.oneapp.data.work

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Back
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.ReturnFacts
import dev.oneapp.core.projects.Tier
import dev.oneapp.core.projects.summary
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import dev.oneapp.data.query.returnFacts
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

private const val LEFT_OFF_WORDS = 35
private const val NEXT_WORDS = 12
private const val PURPOSE_WORDS = 20
private const val TASKS_SENT = 10
/** Any figure at all: Facts.numbers only reads those with a unit it knows. */
private val FIGURE = Regex("""\d+(?:[.,]\d+)*""")
private val NOT_MINE = setOf(NoteOrigin.ANSWER, NoteOrigin.FINDING, NoteOrigin.POST_IDEA)

/** block = "In short" as kept, its step only when the rules have none. offer = **Use AI for this** stands beside the lines. */
data class InShort(val block: Back? = null, val offer: Boolean = false)

/** What status "back:<id>" holds. from = a mark of the facts it was written from. */
@Serializable private data class Kept(val from: Int, val block: Back)

/** What may go to AI about a project, and its mark. */
private class Own(val facts: ReturnFacts, val from: Int)

/**
 * "In short, written by AI" under a project's lines (P2.1), from 14 days away. It is kept as status "back:<id>" and made again only
 * once what it was written from has changed, or something changed outside. Waking a project is no such change, so the project's
 * own updatedAt says nothing. A sensitive project is only asked about after my yes, on its own.
 */
class BackSummary(private val store: Store, private val ai: AiDesk, private val status: StatusBook, private val sensitivity: Sensitivity) {
    /** Two openings at once ask once. */
    private val one = Mutex()

    suspend fun show(projectId: String): InShort {
        val facts = away(projectId) ?: return InShort()
        val sensitive = sensitivity.of(Kind.PROJECT, projectId)
        val own = own(facts, sensitive) ?: return InShort()
        val kept = kept(projectId)
        val rulesHaveStep = summaryOf(facts).next != null
        val block = kept?.block?.let { if (rulesHaveStep) it.copy(next = null) else it }
            ?.takeIf { it.leftOff.isNotBlank() || it.next != null || it.purpose != null }
        return InShort(block, offer = sensitive && kept?.from != own.from && ai.ready())
    }

    /** yes = I tapped **Use AI for this**. With no AI, no money or no connection nothing is kept, and the lines stand alone. */
    suspend fun ask(projectId: String, yes: Boolean = false): Unit = one.withLock {
        val facts = away(projectId) ?: return@withLock
        val sensitive = sensitivity.of(Kind.PROJECT, projectId)
        if (sensitive && !yes) return@withLock
        val own = own(facts, sensitive) ?: return@withLock
        if (kept(projectId)?.from == own.from) return@withLock
        val input = input(own.facts)
        // Once asked, the answer is paid for: leaving the page must not lose it, so it is waited for and kept, to be shown next time.
        withContext(NonCancellable) {
            val answer = ai.ask(Jobs.back, input, group = projectId, sensitive = sensitive) ?: return@withContext
            val block = checked(answer, input, rulesHaveStep = summaryOf(facts).next != null)
            status.ok("back:$projectId", AiRequest.json.encodeToString(Kept.serializer(), Kept(own.from, block)))
        }
    }

    private suspend fun kept(projectId: String): Kept? =
        status.get("back:$projectId")?.detail?.let { runCatching { AiRequest.json.decodeFromString(Kept.serializer(), it) }.getOrNull() }

    /** The facts of a project still going that has been left alone for 14 days or more, else null. */
    private suspend fun away(projectId: String): ReturnFacts? = store.db.projectQueries().returnFacts(projectId)?.takeIf {
        it.project.state != ProjectState.FINISHED && it.project.state != ProjectState.DROPPED && summaryOf(it).tier >= Tier.MEDIUM
    }

    private fun summaryOf(f: ReturnFacts) = summary(f, store.clock.today(), store.clock.zone())

    /**
     * What I did and wrote. Nothing from outside goes with it, and of a project that isn't sensitive, no note or task that is.
     * Null when that leaves nothing but the name: there is nothing to sum up.
     */
    private suspend fun own(f: ReturnFacts, sensitive: Boolean): Own? {
        suspend fun held(kind: Kind, id: String) = !sensitive && sensitivity.of(kind, id)
        val (heldNotes, notes) = f.notes.partition { held(Kind.NOTE, it.id) }
        val (heldTasks, tasks) = f.tasks.partition { held(Kind.TASK, it.id) }
        val decisions = f.decisions.filter { d -> d.noteId?.let { held(Kind.NOTE, it) } != true }
        // A step taken from a sensitive note or task is its words.
        val secret = heldNotes.map { it.text } + heldTasks.map { it.text }
        val step = f.project.nextStep?.takeIf { step -> secret.none { it.contains(step.trim(), ignoreCase = true) } }
        val own = f.copy(project = f.project.copy(nextStep = step), notes = notes.filter { it.origin !in NOT_MINE }, tasks = tasks,
            decisions = decisions, changes = emptyList(), closes = emptyList(), checkedAt = null)
        val p = own.project
        if (own.notes.isEmpty() && own.tasks.isEmpty() && own.decisions.isEmpty() && own.times.isEmpty() && p.purpose == null && step == null) return null
        // Words and states only: the lines themselves change as days pass.
        val from = listOf(
            p.lastWorkAt, step, p.purpose, f.changes.maxOfOrNull { it.at },
            own.notes.sortedBy { it.id }.map { it.text }, own.tasks.sortedBy { it.id }.map { "${it.text} ${it.state} ${it.dueOn}" },
            own.decisions.sortedBy { it.id }.map { "${it.choice} ${it.reason} ${it.state}" },
        ).toString().hashCode()
        return Own(own, from)
    }

    /** AWAY, then the rules' lines in full, what it's for, what is open, and the step I wrote. */
    private fun input(own: ReturnFacts): String {
        val s = summaryOf(own)
        val lines = s.whole + listOfNotNull(own.project.purpose?.let { "For: $it" }) +
            own.tasks.filter { it.state == TaskState.OPEN || it.state == TaskState.STARTED }.take(TASKS_SENT).map { "Open task: ${it.text}" }
        return buildString {
            appendLine("AWAY\n${(store.clock.now() - own.project.lastWorkAt) / DAY_MS} days")
            appendLine("FACTS")
            lines.distinct().forEach { appendLine(it) }
            s.next?.takeIf { it.guess == null }?.let { appendLine("NEXT_STEP\n${it.text}") }
        }
    }

    /** A sentence with a number that isn't in the input, or with a link, is dropped; too long a text is cut at a sentence. */
    private fun checked(answer: Back, input: String, rulesHaveStep: Boolean): Back {
        fun figures(text: String) = FIGURE.findAll(text).map { it.value.replace(",", "") }.toSet()
        val known = figures(input)
        fun clean(text: String?, words: Int): String? {
            var count = 0
            return Words.sentences(text.orEmpty())
                .filter { s -> Urls.inText(s).isEmpty() && known.containsAll(figures(s)) }
                .takeWhile { s -> val first = count == 0; count += s.split(' ').size; first || count <= words }
                .joinToString(" ").takeIf { it.isNotBlank() }
        }
        val next = if (rulesHaveStep) null else clean(answer.next, NEXT_WORDS)
        return Back(clean(answer.leftOff, LEFT_OFF_WORDS).orEmpty(), next, next != null, clean(answer.purpose, PURPOSE_WORDS))
    }
}
