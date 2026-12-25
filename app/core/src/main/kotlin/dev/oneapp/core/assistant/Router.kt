package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.kindsOf
import dev.oneapp.core.search.isKeyWords
import dev.oneapp.core.search.spotOf
import dev.oneapp.core.text.DateReader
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
    /** Reminders still waiting, apart from the running timers. */
    val reminders: List<Named> = emptyList(),
)

/**
 * What a line means. query = the words to search or answer; ask = one short question back; choices = the things a name could mean;
 * needsAi = the rules can't place it.
 */
data class Routed(
    val kind: LineKind, val actions: List<Action> = emptyList(), val query: String? = null, val ask: String? = null,
    val choices: List<Named> = emptyList(), val needsAi: Boolean = false,
    /** A line about my day, the app itself or a place in it: answered by rules, nothing is written. */
    val about: About? = null,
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

// Verbs that start a task in the box only: inside a note or a paste, most of them say something else.
private val BOX_VERB = Regex("""^(?:get|pick up|collect|drop off|return|post|wash|water|charge|scan|sign|check in)\s+(?!(?:of|off|office|well)\b)\S""", RegexOption.IGNORE_CASE)
private val TELLS = Regex("""\b(?:is|are|am|was|were|has|had|been|did|got|went|came|met|saw|felt|showed|yesterday|ago)\b""", RegexOption.IGNORE_CASE)
private val TIMED = Regex("""^cancel\b.*\b(?:timer|reminder|alarm)s?\b""", RegexOption.IGNORE_CASE)
private val FOLLOW_UP = Regex("""^(follow up|track|keep up)\s+(.+)$""", RegexOption.IGNORE_CASE)
private val UNTIL = Regex("""\s+(?:until|till)\s+.*$""", RegexOption.IGNORE_CASE)
private val PAST = Regex("""\b\p{L}{3,}ed\b""")
private val NOT_A_TASK_START = setOf("i", "we", "he", "she", "they", "it", "the", "a", "an", "this", "that", "my")
private const val SHORT_WORDS = 6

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
    // The name of a screen or a setting is a search: its row is on top of what is found.
    if (spotOf(t) != null || isKeyWords(t)) return asKind(LineKind.SEARCH, t, ctx)
    val kind = when {
        isFollowingUp(t, ctx) -> LineKind.TASK
        // "Track 3 is the best on this album" tells something: nothing to follow.
        FOLLOW_START.containsMatchIn(t) && !(FOLLOW_UP.containsMatchIn(t) && TELLS.containsMatchIn(t)) -> LineKind.FOLLOW
        SEARCH_START.containsMatchIn(t) -> LineKind.SEARCH
        isQuestion(t) -> LineKind.QUESTION
        isTask(t) -> LineKind.TASK
        COMMAND_START.containsMatchIn(t) -> return Routed(LineKind.COMMAND, needsAi = true)
        isDated(t, ctx) -> LineKind.TASK
        else -> LineKind.NOTE
    }
    return asKind(kind, t, ctx)
}

private fun isQuestion(t: String): Boolean =
    t.endsWith("?") || t.endsWith("？") || t.trimEnd('。').endsWith("ですか") || QUESTION_START.containsMatchIn(t)

private fun words(t: String) = t.split(Regex("""\s+"""))

private fun isTask(t: String): Boolean =
    words(t).size <= TASK_WORDS && !TIMED.containsMatchIn(t) &&
        (kindsOf(t).any { it.first == UpdateKind.TASK } || (BOX_VERB.containsMatchIn(t) && !TELLS.containsMatchIn(t)))

/** "follow up with Asha", "track my expenses", or a day in it: something to do, not a topic to follow. */
private fun isFollowingUp(t: String, ctx: RouteContext): Boolean {
    val m = FOLLOW_UP.find(t) ?: return false
    val verb = m.groupValues[1].lowercase()
    val rest = m.groupValues[2].replace(UNTIL, "")
    val mine = rest.startsWith("my ", ignoreCase = true) ||
        (verb == "follow up" && (rest.startsWith("with ", ignoreCase = true) || rest.startsWith("on ", ignoreCase = true)))
    return mine || DateReader.find(rest, ctx.now).isNotEmpty()
}

/**
 * A short line with a day still to come, or a time, that tells nothing that happened: "dentist friday 3pm". "today" alone is not enough,
 * since "lovely walk today" is a note.
 */
private fun isDated(t: String, ctx: RouteContext): Boolean {
    val all = words(t)
    if (all.size > SHORT_WORDS || all.first().lowercase() in NOT_A_TASK_START || TELLS.containsMatchIn(t) || PAST.containsMatchIn(t)) return false
    val today = ctx.now.toLocalDate()
    val hit = DateReader.find(t, ctx.now).firstOrNull() ?: return false
    return (hit.day.isAfter(today) || hit.time != null) && (hit.range.first > 0 || hit.range.last < t.lastIndex)
}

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

internal fun task(t: String, ctx: RouteContext): Action.AddTask {
    val body = t.replace(TASK_MARK, "").ifBlank { t }
    val projects = ctx.things.filter { it.kind == Kind.PROJECT }.map { ProjectName(it.id, it.title, it.names) }
    val q = QuickLine.parse(body, ctx.now, projects)
    // Steps after a colon have nowhere to go yet, so the words stay whole rather than lose them.
    val text = if (q.steps.isEmpty()) q.text else body
    // On a project's page it goes into that project, unless the line names another.
    val project = q.projectId ?: ctx.here?.takeIf { it.first == Kind.PROJECT }?.second
    return Action.AddTask(text, projectId = project, doOn = q.doOn, dueOn = q.dueOn, dueAt = q.dueAt, minutes = q.minutes, repeat = q.repeat)
}
