package dev.oneapp.core.notes

import dev.oneapp.core.ai.FoundDecision
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.UpdateKind
import dev.oneapp.core.text.Words
import kotlin.math.sqrt

/** What a one-line update says, by rules alone: no AI, no network. Phrases match whole words in any case. */

private const val LETTER = "[\\p{L}\\p{N}]"
private val WORD = Regex("[\\p{L}\\p{N}']+")

/** Splits at , ; . " but ", line ends and the Devanagari and CJK full stops, but never inside 1,200, 2.5 or a web address. */
private val SPLIT = Regex("(?<!\\d),|,(?!\\d)|\\.(?!\\S)|[;\n\u0964\u3002]|\\s+but\\s+", RegexOption.IGNORE_CASE)

private fun alternatives(phrases: List<String>): String = phrases.joinToString("|", "(?:", ")") { Regex.escape(it) }

private fun wholeWord(phrases: List<String>) = Regex("(?<!$LETTER)${alternatives(phrases)}(?!$LETTER)", RegexOption.IGNORE_CASE)

private fun startsWith(phrases: List<String>) = Regex("^${alternatives(phrases)}(?!$LETTER)", RegexOption.IGNORE_CASE)

private val DECISION_PHRASES = listOf("decided", "going with", "went with", "chose", "choosing", "settled on", "will use", "switching to", "not using", "dropping", "instead of")
private val PROBLEM_PHRASES = listOf("stuck", "blocked", "can't", "cannot", "doesn't work", "not working", "broken", "fails", "failed", "problem", "waiting for", "unclear how")
private val NEXT_PHRASES = listOf("next", "next step", "next time", "then I'll")
private val TASK_PHRASES = listOf("todo", "to do", "need to", "needs", "must", "have to", "should", "remember to", "don't forget", "- [ ]")
private val DOING_WORDS = listOf(
    "buy", "call", "email", "write", "send", "book", "fix", "check", "finish", "read", "ask", "order", "pay", "print", "measure", "draft", "review", "update",
    "clean", "plan", "find", "make", "test", "submit", "apply", "register", "renew", "cancel", "upload", "install", "prepare",
)
private val PROGRESS_WORDS = listOf("finished", "done", "completed", "fixed", "wrote", "made", "built", "sent", "published", "started", "tested", "tried", "got",
    "shipped", "launched", "released", "solved", "figured out", "works now", "finally works")

private val DECISION_RULE = wholeWord(DECISION_PHRASES)
private val PROBLEM_RULE = wholeWord(PROBLEM_PHRASES)
private val NEXT_RULE = startsWith(NEXT_PHRASES)
private val TASK_RULE = startsWith(TASK_PHRASES)
private val PROGRESS_RULE = wholeWord(PROGRESS_WORDS)

/** "Fixed the broken export" says it is fixed, whatever was wrong: a done verb first, then what it was done to. */
private val DID_IT = Regex(
    "^(?:(?:i|we|i've|we've|just|finally|also|today)\\s+)*(?:shipped|launched|released|published|solved|fixed|figured\\s+out)\\s+(?=(?:the|a|an|my|our|it|that|this)(?!$LETTER))",
    RegexOption.IGNORE_CASE,
)

/** Right before a word that says something is done, these say it isn't, or not yet. */
private val NOT_YET = Regex(
    "(?<!$LETTER)(?:(?:not|never|no|nothing|without|until|unless|yet to|still to|[a-z]+n't|havent|hasnt|isnt|wasnt|didnt)(?:\\s+[\\p{L}']+){0,2}|be)\\s*$",
    RegexOption.IGNORE_CASE,
)
private val SENTENCE_END = Regex("(?<=[?!\uFF1F])")

/** Whether [part] says [words] happened: not asked, not denied, not still to come. */
private fun says(part: String, words: Regex): Boolean = SENTENCE_END.split(part.replace('\u2019', '\'')).map { it.trim() }.any { s ->
    !s.endsWith('?') && !s.endsWith('\uFF1F') && words.findAll(s).any { !NOT_YET.containsMatchIn(s.substring(0, it.range.first)) }
}

/** Whether a line says one of [words] was done, in a part of it that isn't about something being wrong. */
fun saysDone(line: String, words: Regex): Boolean = SPLIT.split(line).map { it.trim() }.any { says(it, words) && kindOf(it) != UpdateKind.PROBLEM }

/** Words a task and a progress line share by their verb: "finished the intro" and "Write the intro" both leave "intro". */
private val DROP: Set<String> = (PROGRESS_WORDS.filter { ' ' !in it } + DOING_WORDS).flatMap { Words.all(it) }.toSet()

private const val MATCH = 0.6
private const val TASK_MAX_WORDS = 12

/** Each part of a line (split at , ; . "but") with the kind its first matching rule gives. Parts without a kind are left out. */
fun kindsOf(line: String): List<Pair<UpdateKind, String>> =
    SPLIT.split(line).map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { part -> kindOf(part)?.let { it to part } }

/** A note's own kind is the strongest of its parts: problem, decision, next step, task, progress. */
fun noteKind(line: String): UpdateKind {
    val found = kindsOf(line).map { it.first }.toSet()
    return STRONGEST.firstOrNull { it in found } ?: UpdateKind.NONE
}

private val STRONGEST = listOf(UpdateKind.PROBLEM, UpdateKind.DECISION, UpdateKind.NEXT_STEP, UpdateKind.TASK, UpdateKind.PROGRESS)

private fun kindOf(part: String): UpdateKind? {
    val p = part.replace('\u2019', '\'')
    val first = WORD.find(p)?.value.orEmpty().lowercase()
    return when {
        DECISION_RULE.containsMatchIn(p) -> UpdateKind.DECISION
        says(p, DID_IT) -> UpdateKind.PROGRESS
        PROBLEM_RULE.containsMatchIn(p) -> UpdateKind.PROBLEM
        NEXT_RULE.containsMatchIn(p) -> UpdateKind.NEXT_STEP
        TASK_RULE.containsMatchIn(p) || (first in DOING_WORDS && WORD.findAll(p).count() <= TASK_MAX_WORDS) -> UpdateKind.TASK
        says(p, PROGRESS_RULE) -> UpdateKind.PROGRESS
        else -> null
    }
}

private val STRIP_DECISION = wholeWord(listOf("decided on", "decided to", "decided", "going with", "went with", "chose", "choosing", "settled on"))
private val BECAUSE = wholeWord(listOf("because"))
private val INSTEAD_OF = wholeWord(listOf("instead of"))

/** The choice, what it was picked over and why, from a line that says a decision. Null when the line has no decision or no choice. */
fun decisionFrom(line: String): FoundDecision? {
    if (!DECISION_RULE.containsMatchIn(line)) return null
    val afterVerb = STRIP_DECISION.find(line)?.let { line.substring(it.range.last + 1) } ?: line
    val because = BECAUSE.find(afterVerb)
    val reason = because?.let { afterVerb.substring(it.range.last + 1).clean().ifEmpty { null } }
    val body = if (because != null) afterVerb.substring(0, because.range.first) else afterVerb
    val insteadOf = INSTEAD_OF.find(body)
    val choice = (if (insteadOf != null) body.substring(0, insteadOf.range.first) else body).clean()
    if (choice.isEmpty()) return null
    val rejected = insteadOf?.let { body.substring(it.range.last + 1).clean().ifEmpty { null } }
    return FoundDecision(choice, listOfNotNull(rejected), reason)
}

private val SAID_BY_ME = Regex("^\\s*(?:(?:I|we)(?:'ve)?\\s+(?:have\\s+)?)?", RegexOption.IGNORE_CASE)

/**
 * A line typed as a decision: it is one whether or not it says so. "because" and "instead of" fill the other two; a leading "chose" or
 * "going with" is dropped. When that leaves no choice, the whole line is the choice.
 */
fun decisionTyped(line: String): FoundDecision {
    val verb = STRIP_DECISION.find(line)?.takeIf { v -> SAID_BY_ME.matchEntire(line.substring(0, v.range.first)) != null }
    val rest = verb?.let { line.substring(it.range.last + 1) } ?: line
    val because = BECAUSE.find(rest)
    val body = if (because != null) rest.substring(0, because.range.first) else rest
    val insteadOf = INSTEAD_OF.find(body)
    val choice = (if (insteadOf != null) body.substring(0, insteadOf.range.first) else body).trim().trimEnd(',', ';', ':', '.').trim()
    if (choice.isEmpty()) return FoundDecision(line.trim(), emptyList(), null)
    return FoundDecision(
        choice, listOfNotNull(insteadOf?.let { body.substring(it.range.last + 1).clean().ifEmpty { null } }),
        because?.let { rest.substring(it.range.last + 1).clean().ifEmpty { null } },
    )
}

/** The open task (open or started) that this progress part says is finished, or null. The best match of at least 0.6 wins; ties keep the first. */
fun looksFinished(part: String, tasks: List<Task>): Task? {
    val words = Words.of(part).filterNot { it in DROP }
    if (words.isEmpty()) return null
    return tasks.filter { it.state == TaskState.OPEN || it.state == TaskState.STARTED }
        .map { it to cosine(words, Words.of(it.text).filterNot { w -> w in DROP }) }
        .filter { it.second >= MATCH }
        .maxByOrNull { it.second }?.first
}

private fun cosine(a: List<String>, b: List<String>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val ca = a.groupingBy { it }.eachCount()
    val cb = b.groupingBy { it }.eachCount()
    val dot = ca.entries.sumOf { (word, n) -> n * (cb[word] ?: 0) }.toDouble()
    return dot / (sqrt(ca.values.sumOf { it * it }.toDouble()) * sqrt(cb.values.sumOf { it * it }.toDouble()))
}

private fun String.clean(): String = trim { it.isWhitespace() || it in ".,;:!?-" }
