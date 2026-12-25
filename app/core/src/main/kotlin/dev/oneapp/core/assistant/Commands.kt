package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Corrections
import dev.oneapp.core.text.DateReader
import dev.oneapp.core.text.Words
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month

/** The command patterns of the box. A pattern that names nothing of mine gives null, and the line goes on to the next rules. */

private const val WHICH = "Which one?"
private const val USUAL_TIMES = 4
private val REMINDER_TIME: LocalTime = LocalTime.of(9, 0)
private val SKIPPED = setOf("the", "my")
private val TAIL = Regex("""[\s.!?。？！]+$""")

private fun rx(p: String) = Regex("^(?:$p)$", RegexOption.IGNORE_CASE)

private class Pattern(val regex: Regex, val read: Reading.(MatchResult) -> Routed?)

/** One line being read: its words as typed, and what the rules know. */
private class Reading(val line: String, val ctx: RouteContext) {
    val here: Pair<Kind, String>? get() = ctx.here

    fun hereIs(vararg kinds: Kind): String? = here?.takeIf { it.first in kinds }?.second

    fun does(vararg actions: Action) = Routed(LineKind.COMMAND, actions.toList())

    fun asks(question: String) = Routed(LineKind.COMMAND, ask = question)

    /** A title or other name holding each word of [x], bar "the" and "my". */
    fun named(x: String, vararg kinds: Kind): List<Named> {
        val wanted = Words.all(x).filter { it !in SKIPPED }
        if (wanted.isEmpty()) return emptyList()
        return ctx.things.filter { t -> t.kind in kinds && (listOf(t.title) + t.names).any { Words.all(it).containsAll(wanted) } }
    }

    /** The one thing [x] names, "this" being what is on screen. None: no command. Several: I'm asked which. */
    fun one(x: String, vararg kinds: Kind, then: Reading.(Named) -> Routed?): Routed? {
        val found = if (x.equals("this", ignoreCase = true)) {
            listOfNotNull(here?.takeIf { it.first in kinds }?.let { h -> ctx.things.firstOrNull { it.kind == h.first && it.id == h.second } ?: Named(h.first, h.second, "") })
        } else {
            named(x, *kinds)
        }
        return when (found.size) {
            0 -> null
            1 -> then(found.single())
            else -> Routed(LineKind.COMMAND, ask = WHICH, choices = found)
        }
    }

    fun timer(none: String, then: (String) -> Action): Routed {
        val timers = ctx.things.filter { it.kind == Kind.TIMER }
        return when (timers.size) {
            0 -> asks(none)
            1 -> does(then(timers.single().id))
            else -> Routed(LineKind.COMMAND, ask = WHICH, choices = timers)
        }
    }
}

/** "March" is the 1st of the next March; anything else is read as a date. */
private fun untilDay(words: String, today: LocalDate, reading: Reading): LocalDate? {
    Month.values().firstOrNull { it.name.equals(words, ignoreCase = true) }?.let { month ->
        val first = LocalDate.of(today.year, month, 1)
        return if (first.isAfter(today)) first else first.plusYears(1)
    }
    return DateReader.find(words, reading.ctx.now).singleOrNull()?.takeIf { it.range.first == 0 && it.range.last == words.lastIndex }?.day
}

private fun Reading.pause(m: MatchResult): Routed? {
    val words = m.groupValues[2]
    val until = if (words.isEmpty()) null else untilDay(words, ctx.now.toLocalDate(), this) ?: return null
    return one(m.groupValues[1], Kind.TOPIC) { does(Action.PauseTopic(it.id, until?.toString())) }
}

private val JUST_LINKS = Regex("""\b(?:on|at|in|by)\b|[\s,]""", RegexOption.IGNORE_CASE)

/** "remind me [on/at when] to text [when]". The words before "to" are only a time; a date inside the text stays in it. */
private fun Reading.reminder(m: MatchResult): Routed? {
    val parts = Regex("""^(?:(.*?)\s+)??to\s+(.+)$""", RegexOption.IGNORE_CASE).find(m.groupValues[1]) ?: return null
    val before = parts.groupValues[1]
    var text = parts.groupValues[2]
    val hits = DateReader.find(before, ctx.now).toMutableList()
    val rest = hits.asReversed().fold(before) { left, h -> left.removeRange(h.range) }
    if (rest.replace(JUST_LINKS, "").isNotEmpty()) return null
    while (true) {
        val last = DateReader.find(text, ctx.now).lastOrNull()?.takeIf { it.range.last == text.lastIndex && it.range.first > 0 } ?: break
        hits += last
        text = text.substring(0, last.range.first).trim()
    }
    if (hits.isEmpty()) return asks("When should I remind you?")
    val day = (hits.firstOrNull { it.time == null } ?: hits.first()).day
    val time = hits.firstNotNullOfOrNull { it.time } ?: REMINDER_TIME
    return does(Action.SetReminder(day.atTime(time).atZone(ctx.zone).toInstant().toEpochMilli(), text))
}

/** A countdown on a project or task, or on nothing. */
private fun Reading.countdown(minutes: String, x: String): Routed? {
    val length = if (minutes.isEmpty()) ctx.countdownMinutes else minutes.toIntOrNull() ?: return null
    if (x.isEmpty()) return does(Action.StartCountdown(length, "Timer"))
    return one(x, Kind.PROJECT, Kind.TASK) { does(Action.StartCountdown(length, it.title, it.kind, it.id)) }
}

private fun Reading.opportunities(x: String): Routed? {
    val kinds = arrayOf(Kind.PROJECT, Kind.TOPIC, Kind.NOTE, Kind.GOAL)
    if (x.isEmpty() && hereIs(*kinds) == null) return asks("In a few words, what should I look for?")
    return one(x.ifEmpty { "this" }, *kinds) { does(Action.PlanTopic(it.title, TopicKind.OPPORTUNITY, forKind = it.kind, forId = it.id)) }
}

/** About a project, topic or goal by its name; about anything else, by its words. */
private fun Reading.posts(x: String): Routed? {
    if (x.isEmpty()) return does(Action.SuggestPosts())
    return one(x, Kind.PROJECT, Kind.TOPIC, Kind.GOAL) { does(Action.SuggestPosts(it.title.ifEmpty { null })) }
        ?: if (x.equals("this", ignoreCase = true)) null else does(Action.SuggestPosts(x))
}

private fun Reading.state(x: String, state: ProjectState) = one(x, Kind.PROJECT) { does(Action.SetProjectState(it.id, state)) }

private fun Reading.sensitive(on: Boolean): Routed? =
    here?.takeIf { it.first == Kind.NOTE || it.first == Kind.PROJECT || it.first == Kind.TOPIC }?.let { does(Action.TagSensitive(it.first, it.second, on)) }

private val DELETABLE = arrayOf(Kind.NOTE, Kind.PROJECT, Kind.TOPIC, Kind.TASK, Kind.DECISION, Kind.GOAL, Kind.MILESTONE, Kind.HABIT,
    Kind.STUDY_SUBJECT, Kind.STUDY_CARD, Kind.TIMER, Kind.TIME_ENTRY, Kind.POST_PLACE, Kind.PROFILE_FACT, Kind.CHAT_TURN)

private val TIMERS = listOf(
    Pattern(rx("""pause (?:the |my )?timer""")) { timer("No timer is running.") { Action.PauseTimer(it) } },
    Pattern(rx("""resume (?:the |my )?timer""")) { timer("No timer is paused.") { Action.ResumeTimer(it) } },
    Pattern(rx("""stop (?:the |my )?timer""")) { timer("No timer is running.") { Action.StopTimer(it) } },
    Pattern(rx("""start (?:(?:a|an) )?(?:(\d+)[ -]?min(?:ute)?s? )?timer(?: (?:on|for) (.+))?""")) { m -> countdown(m.groupValues[1], m.groupValues[2]) },
    Pattern(rx("""start (\d+) ?min(?:ute)?s?(?: (?:on|for) (.+))?""")) { m -> countdown(m.groupValues[1], m.groupValues[2]) },
    Pattern(rx("""start work on (.+)""")) { m -> one(m.groupValues[1], Kind.PROJECT) { does(Action.StartWork(it.id)) } },
    Pattern(rx("""remind me (.+)""")) { m -> reminder(m) },
)

private val TOPICS = listOf(
    Pattern(rx("""pause (.+?)(?: until (.+))?""")) { m -> pause(m) },
    Pattern(rx("""resume (.+)""")) { m -> one(m.groupValues[1], Kind.TOPIC) { does(Action.ResumeTopic(it.id)) } },
    Pattern(rx("""stop following (.+)""")) { m -> one(m.groupValues[1], Kind.TOPIC) { does(Action.StopTopic(it.id)) } },
    Pattern(rx("""(?:less|more) about .+""")) { hereIs(Kind.TOPIC)?.let { does(Action.CorrectTopic(it, line)) } },
    Pattern(rx("""(?:give me )?(?:ideas for (?:posts|a post)|post ideas)(?: about (.+))?""")) { m -> posts(m.groupValues[1]) },
    Pattern(rx("""what (?:could|can) i post(?: about (.+))?""")) { m -> posts(m.groupValues[1]) },
    Pattern(rx("""find me (?:(?:a|an) )?(?:grants?|jobs?|fellowships?|scholarships?|funding|opportunit(?:y|ies)) for (.+)""")) { m -> opportunities(m.groupValues[1]) },
    Pattern(rx("""look for opportunities(?: for (.+))?""")) { m -> opportunities(m.groupValues[1]) },
    Pattern(rx("""less like this""")) { here?.takeIf { it.first in LIKED }?.let { does(Action.LessLikeThis(it.first, it.second)) } },
    Pattern(rx("""more like this""")) { here?.takeIf { it.first in LIKED }?.let { does(Action.MoreLikeThis(it.first, it.second)) } },
    Pattern(rx("""dig deeper(?: into this(?: one)?)?""")) {
        here?.takeIf { it.first == Kind.FINDING || it.first == Kind.TOPIC || it.first == Kind.CHAT_TURN }?.let { does(Action.DigDeeper(it.first, it.second)) }
    },
    Pattern(rx("""look now""")) { does(Action.CheckNow(hereIs(Kind.TOPIC))) },
    Pattern(rx("""check (.+) now""")) { m -> one(m.groupValues[1], Kind.TOPIC) { does(Action.CheckNow(it.id)) } },
)

private val LIKED = setOf(Kind.FINDING, Kind.TOPIC, Kind.SOURCE)

private val THINGS = listOf(
    Pattern(rx("""new goal:\s*(.+)""")) { m -> does(Action.AddGoal(m.groupValues[1])) },
    Pattern(rx("""new habit:\s*(.+?)(?: (\d+) times? a week)?""")) { m -> does(Action.AddHabit(m.groupValues[1], m.groupValues[2].toIntOrNull() ?: USUAL_TIMES)) },
    Pattern(rx("""study (.+)""")) { m -> does(Action.AddStudy(m.groupValues[1])) },
    Pattern(rx("""put (.+) to sleep""")) { m -> state(m.groupValues[1], ProjectState.ASLEEP) },
    Pattern(rx("""wake (.+)""")) { m -> state(m.groupValues[1], ProjectState.ACTIVE) },
    Pattern(rx("""finish (.+)""")) { m -> state(m.groupValues[1], ProjectState.FINISHED) },
    Pattern(rx("""drop (.+)""")) { m -> state(m.groupValues[1], ProjectState.DROPPED) },
    Pattern(rx("""next step:\s*(.+)""")) { m -> hereIs(Kind.PROJECT)?.let { does(Action.SetNextStep(it, m.groupValues[1])) } },
    Pattern(rx("""(?:done with|tick) (.+)""")) { m -> one(m.groupValues[1], Kind.TASK) { does(Action.SetTaskState(it.id, TaskState.DONE)) } },
    Pattern(rx("""(?:move this to|file this under) (.+)""")) { m ->
        hereIs(Kind.NOTE)?.let { noteId ->
            one(m.groupValues[1], Kind.PROJECT, Kind.TOPIC) {
                does(if (it.kind == Kind.PROJECT) Action.FileNote(noteId, projectIds = listOf(it.id)) else Action.FileNote(noteId, topicIds = listOf(it.id)))
            }
        }
    },
    Pattern(rx("""link this to (.+)""")) { m ->
        hereIs(Kind.FINDING)?.let { findingId -> one(m.groupValues[1], Kind.PROJECT) { does(Action.LinkFinding(findingId, listOf(it.id))) } }
    },
    Pattern(rx("""save this""")) {
        hereIs(Kind.FINDING)?.let { does(Action.SaveFinding(it)) } ?: hereIs(Kind.CHAT_TURN)?.let { does(Action.SaveAnswer(it)) }
    },
    Pattern(rx("""not interested""")) { hereIs(Kind.FINDING)?.let { does(Action.DismissFinding(it)) } },
    Pattern(rx("""delete this""")) { here?.takeIf { it.first in DELETABLE }?.let { does(Action.Delete(it.first, it.second)) } },
    Pattern(rx("""delete (.+)""")) { m -> one(m.groupValues[1], Kind.PROJECT, Kind.TOPIC, Kind.TASK, Kind.GOAL) { does(Action.Delete(it.kind, it.id)) } },
    Pattern(rx("""(?:mark )?this (?:is )?sensitive""")) { sensitive(on = true) },
    Pattern(rx("""(?:(?:mark )?this (?:is )?)?not sensitive""")) { sensitive(on = false) },
    Pattern(rx("""bring back (.+)""")) { m -> Routed(LineKind.COMMAND, query = m.groupValues[1]) },   // opens "Recently deleted"
)

private val UNDO = Pattern(rx("""undo(?: that)?""")) { ctx.lastLogId?.let { does(Action.UndoEntry(it)) } ?: asks("There's nothing to undo.") }

/** On a topic's page every sentence the corrections read is one (R2.2). After all the others, which keep their words. */
private val CORRECTIONS = Pattern(rx(""".+""")) {
    hereIs(Kind.TOPIC)?.takeIf { Corrections.read(line, TopicPlan(), "", ctx.now) != null }?.let { does(Action.CorrectTopic(it, line)) }
}

private val PATTERNS: List<Pattern> = listOf(UNDO) + TIMERS + TOPICS + THINGS + CORRECTIONS

/** The first pattern that matches the line and names something there is, or null. */
internal fun command(line: String, ctx: RouteContext): Routed? {
    val said = line.replace(Regex("""\s+"""), " ").replace(TAIL, "")
    val reading = Reading(line, ctx)
    return PATTERNS.firstNotNullOfOrNull { p -> p.regex.find(said)?.let { p.read(reading, it) } }
}
