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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val LEFT_OFF_WORDS = 35
private const val NEXT_WORDS = 12
private const val PURPOSE_WORDS = 20
private const val TASKS_SENT = 10
/** Any figure at all: Facts.numbers only reads those with a unit it knows. */
private val FIGURE = Regex("""\d+(?:[.,]\d+)*""")
private val NOT_MINE = setOf(NoteOrigin.ANSWER, NoteOrigin.FINDING, NoteOrigin.POST_IDEA)

/** block = "In short" as kept, its step only when the rules have none. offer = **Use AI for this** stands beside the lines. */
data class InShort(val block: Back? = null, val offer: Boolean = false)

/**
 * "In short, written by AI" under a project's lines (P2.1), from 14 days away. It is kept as status "back:<id>" and made again only
 * once the project has changed. A sensitive project is only asked about after my yes, on its own.
 */
class BackSummary(private val store: Store, private val ai: AiDesk, private val status: StatusBook, private val sensitivity: Sensitivity) {
    /** Two openings at once ask once. */
    private val one = Mutex()

    suspend fun show(projectId: String): InShort {
        val facts = away(projectId) ?: return InShort()
        val row = status.get("back:$projectId")
        val block = row?.detail?.let { runCatching { AiRequest.json.decodeFromString(Back.serializer(), it) }.getOrNull() }
        val offer = sensitivity.of(Kind.PROJECT, projectId) && !fresh(facts, row?.lastOkAt)
        return InShort(block, offer)
    }

    /** yes = I tapped **Use AI for this**. With no AI, no money or no connection nothing is kept, and the lines stand alone. */
    suspend fun ask(projectId: String, yes: Boolean = false): Unit = one.withLock {
        val facts = away(projectId) ?: return@withLock
        val sensitive = sensitivity.of(Kind.PROJECT, projectId)
        if (sensitive && !yes) return@withLock
        if (fresh(facts, status.get("back:$projectId")?.lastOkAt)) return@withLock
        val input = input(facts, sensitive)
        val answer = ai.ask(Jobs.back, input, group = projectId, sensitive = sensitive) ?: return@withLock
        val block = checked(answer, input, rulesHaveStep = summaryOf(facts).next != null)
        status.ok("back:$projectId", AiRequest.json.encodeToString(Back.serializer(), block))
    }

    /** The facts of a project that has been left alone for 14 days or more, else null. */
    private suspend fun away(projectId: String): ReturnFacts? =
        store.db.projectQueries().returnFacts(projectId)?.takeIf { summaryOf(it).tier >= Tier.MEDIUM }

    private fun summaryOf(f: ReturnFacts) = summary(f, store.clock.today(), store.clock.zone())

    private fun fresh(f: ReturnFacts, madeAt: Long?): Boolean =
        madeAt != null && madeAt >= maxOf(f.project.updatedAt, f.project.lastWorkAt, f.changes.maxOfOrNull { it.at } ?: 0L)

    /**
     * AWAY, then what I did, what it's for and what is open. Nothing from outside goes with it, and of a project that isn't sensitive,
     * no note or task that is.
     */
    private suspend fun input(f: ReturnFacts, sensitive: Boolean): String {
        val notes = f.notes.filter { it.origin !in NOT_MINE && (sensitive || !sensitivity.of(Kind.NOTE, it.id)) }
        val tasks = f.tasks.filter { sensitive || !sensitivity.of(Kind.TASK, it.id) }
        val decisions = f.decisions.filter { d -> sensitive || d.noteId?.let { sensitivity.of(Kind.NOTE, it) } != true }
        // A step taken from a sensitive note is that note's words.
        val kept = notes.map { it.id }.toSet()
        val step = f.project.nextStep?.takeIf { step -> sensitive || f.notes.none { it.id !in kept && it.text.contains(step, ignoreCase = true) } }
        val own = f.copy(project = f.project.copy(nextStep = step), notes = notes, tasks = tasks, decisions = decisions, changes = emptyList(), closes = emptyList())
        val written = step?.takeIf { summaryOf(own).next?.guess == null }
        val lines = summaryOf(own).whole + listOfNotNull(f.project.purpose?.let { "For: $it" }) +
            tasks.filter { it.state == TaskState.OPEN || it.state == TaskState.STARTED }.take(TASKS_SENT).map { "Open task: ${it.text}" }
        return buildString {
            appendLine("AWAY\n${(store.clock.now() - f.project.lastWorkAt) / DAY_MS} days")
            appendLine("FACTS")
            lines.distinct().forEach { appendLine(it) }
            written?.let { appendLine("NEXT_STEP\n$it") }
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
