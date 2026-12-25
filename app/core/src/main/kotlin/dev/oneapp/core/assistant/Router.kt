package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.kindsOf
import dev.oneapp.core.tasks.ProjectName
import dev.oneapp.core.tasks.QuickLine
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import java.time.LocalDateTime
import java.time.ZoneId

/** What a typed line is taken to be; the chip in the box shows it and a tap changes it. */
enum class LineKind { NOTE, LINK, TASK, SEARCH, QUESTION, FOLLOW, COMMAND }

/** Something of mine that a line can name. A running timer is one too, so that "stop the timer" can find it. */
data class Named(val kind: Kind, val id: String, val title: String, val names: List<String> = emptyList())

/** What the rules may know: what is on screen, my things, the time, and the entry "undo" would take back. */
data class RouteContext(
    val here: Pair<Kind, String>?, val things: List<Named>, val now: LocalDateTime, val zone: ZoneId, val lastLogId: String?, val countdownMinutes: Int,
)

/**
 * What a line means. query = the words to search or answer; ask = one short question back; choices = the things a name could mean;
 * needsAi = the rules can't place it.
 */
data class Routed(
    val kind: LineKind, val actions: List<Action> = emptyList(), val query: String? = null, val ask: String? = null,
    val choices: List<Named> = emptyList(), val needsAi: Boolean = false,
)

/** Longer than this, or more than one line, is a paste: a note or a link, never a command. */
const val LINE_LIMIT = 200

private const val TASK_WORDS = 12
private const val WORDING_WORDS = 2
private val NOT_A_WORD = Regex("""[^\p{L}\p{M}\p{N}]+""")
private val DIGIT = Regex("""\p{N}""")
private val FOLLOW_LINK = Regex("""^follow\s+(\S+)$""", RegexOption.IGNORE_CASE)
private val TASK_MARK = Regex("""^(?:todo\s*:|to do\s*:|-\s*\[ ])\s*""", RegexOption.IGNORE_CASE)

private fun startsWith(vararg phrases: String) =
    Regex("^(?:${phrases.joinToString("|") { Regex.escape(it) }})(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE)

private val FOLLOW_START = startsWith("follow", "keep up with", "track", "i want to follow", "news about", "anything on", "find me")
private val SEARCH_START = startsWith("find", "search", "show me", "look for", "where is", "notes about", "notes on")
private val QUESTION_START = startsWith("what", "when", "where", "why", "how", "who", "which", "did", "does", "do i", "is", "are", "can i", "should i", "have i", "क्या")
private val COMMAND_START = startsWith("please", "can you", "could you", "help me", "move", "put", "change", "set", "rename", "remove", "mark", "link",
    "unlink", "stop", "pause", "resume", "wake", "drop", "delete", "add", "merge", "tidy", "clear")

/** The key a chosen kind is kept under: the first two plain words, digits as "#". */
fun wording(line: String): String =
    Words.plain(line).split(NOT_A_WORD).filter { it.isNotEmpty() }.take(WORDING_WORDS).joinToString(" ").replace(DIGIT, "#")

/** A paste is text to keep, whatever it says. */
fun isPaste(line: String): Boolean = line.trim().let { it.length > LINE_LIMIT || '\n' in it }

private fun onlyLink(line: String): String? {
    val t = line.trim()
    return Urls.inText(t).singleOrNull()?.takeIf { it == t || it == t.trimEnd('.') }
}

/** What a typed line means, by rules alone; the first rule that matches wins. [chosen] = the kinds I picked before, by [wording]. */
fun route(line: String, ctx: RouteContext, chosen: Map<String, LineKind>): Routed {
    val t = line.trim()
    val paste = isPaste(t)
    chosen[wording(t)]?.let { if (!paste || it != LineKind.COMMAND) return asKind(it, t, ctx) }
    val link = onlyLink(t)
    if (paste) return asKind(if (link != null) LineKind.LINK else LineKind.NOTE, t, ctx)
    if (link != null) return asKind(LineKind.LINK, t, ctx)
    if (Urls.inText(t).isNotEmpty()) {
        // "follow <link>" is the one command a link may carry.
        val feed = FOLLOW_LINK.find(t)?.groupValues?.get(1)?.let { onlyLink(it) }
        return if (feed != null) Routed(LineKind.COMMAND, listOf(Action.FollowSource(feed))) else asKind(LineKind.NOTE, t, ctx)
    }
    command(t, ctx)?.let { return it }
    val kind = when {
        FOLLOW_START.containsMatchIn(t) -> LineKind.FOLLOW
        SEARCH_START.containsMatchIn(t) -> LineKind.SEARCH
        isQuestion(t) -> LineKind.QUESTION
        isTask(t) -> LineKind.TASK
        COMMAND_START.containsMatchIn(t) -> return Routed(LineKind.COMMAND, needsAi = true)
        else -> LineKind.NOTE
    }
    return asKind(kind, t, ctx)
}

private fun isQuestion(t: String): Boolean =
    t.endsWith("?") || t.endsWith("？") || t.trimEnd('。').endsWith("ですか") || QUESTION_START.containsMatchIn(t)

private fun isTask(t: String): Boolean =
    t.split(Regex("""\s+""")).size <= TASK_WORDS && kindsOf(t).any { it.first == UpdateKind.TASK }

/** The line as the kind given: by the rules above, or by my tap on the chip. */
private fun asKind(kind: LineKind, t: String, ctx: RouteContext): Routed {
    val here = ctx.here
    val link = onlyLink(t)
    return when (kind) {
        LineKind.NOTE, LineKind.LINK -> Routed(kind, listOf(Action.AddNote(
            t, url = if (kind == LineKind.LINK) link ?: Urls.inText(t).firstOrNull() else null,
            projectId = here?.takeIf { it.first == Kind.PROJECT }?.second, topicId = here?.takeIf { it.first == Kind.TOPIC }?.second,
        )))
        LineKind.TASK -> Routed(kind, listOf(task(t, ctx)))
        LineKind.SEARCH, LineKind.QUESTION -> Routed(kind, query = t)
        LineKind.FOLLOW -> Routed(kind, listOf(if (link != null) Action.FollowSource(link) else Action.PlanTopic(t)))
        LineKind.COMMAND -> command(t, ctx) ?: Routed(kind, needsAi = true)
    }
}

private fun task(t: String, ctx: RouteContext): Action.AddTask {
    val body = t.replace(TASK_MARK, "").ifBlank { t }
    val projects = ctx.things.filter { it.kind == Kind.PROJECT }.map { ProjectName(it.id, it.title, it.names) }
    val q = QuickLine.parse(body, ctx.now, projects)
    // Steps after a colon have nowhere to go yet, so the words stay whole rather than lose them.
    val text = if (q.steps.isEmpty()) q.text else body
    // On a project's page it goes into that project, unless the line names another.
    val project = q.projectId ?: ctx.here?.takeIf { it.first == Kind.PROJECT }?.second
    return Action.AddTask(text, projectId = project, doOn = q.doOn, dueOn = q.dueOn, dueAt = q.dueAt, minutes = q.minutes, repeat = q.repeat)
}
