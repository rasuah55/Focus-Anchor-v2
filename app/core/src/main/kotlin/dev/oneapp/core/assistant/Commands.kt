package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Corrections
import dev.oneapp.core.search.spotOf
import dev.oneapp.core.text.DateHit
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
private val ASKING = Regex("""^(?:(?:please|can you|could you|would you)\s+)+""", RegexOption.IGNORE_CASE)
private val PLEASE_AFTER = Regex(""",?\s+please$""", RegexOption.IGNORE_CASE)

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

    /** A reminder I set, by any words of it; with none named, the one there is. */
    fun reminder(x: String): Routed {
        val wanted = Words.all(x).filter { it !in SKIPPED }
        val found = ctx.reminders.filter { Words.all(it.title).containsAll(wanted) }
        return when (found.size) {
            0 -> asks("No reminder is waiting.")
            1 -> does(Action.Delete(Kind.TIMER, found.single().id))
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

private val NUMBERS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
    .withIndex().associate { it.value to it.index + 1 } + mapOf("a" to 1, "an" to 1, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "sixty" to 60)
private val SPAN = Regex("""^(\d{1,3}|[a-z]+) (day|week|month)s?$""", RegexOption.IGNORE_CASE)

/** "two weeks", "a month": counted from today. */
private fun spanEnd(words: String, today: LocalDate): LocalDate? {
    val m = SPAN.find(words) ?: return null
    val n = (m.groupValues[1].toIntOrNull() ?: NUMBERS[m.groupValues[1].lowercase()] ?: return null).toLong()
    return when (m.groupValues[2].lowercase()) {
        "day" -> today.plusDays(n)
        "week" -> today.plusWeeks(n)
        else -> today.plusMonths(n)
    }
}

/** "pause X", "… until March", "… for two weeks". "for" followed by anything else is part of the name. */
private fun Reading.pause(m: MatchResult): Routed? {
    var name = m.groupValues[1]
    val till = m.groupValues[2]
    val span = m.groupValues[3]
    var until: LocalDate? = null
    if (till.isNotEmpty()) until = untilDay(till, ctx.now.toLocalDate(), this) ?: return null
    if (span.isNotEmpty()) {
        val end = spanEnd(span, ctx.now.toLocalDate())
        if (end == null) name = "$name for $span" else until = end
    }
    return one(name, Kind.TOPIC) { does(Action.PauseTopic(it.id, until?.toString())) }
}

private val LEAD_JOINS = Regex("""^(?:(?:and|then)\s+|[,:;-]\s*)+""", RegexOption.IGNORE_CASE)
private val MARKER = Regex("""^(?:to|about|of|that)(?:\s+|$)""", RegexOption.IGNORE_CASE)
private val DAY_SAID = Regex("""^(?:on|by|at|in|next|this|today|tonight|tomorrow|day after)\b""", RegexOption.IGNORE_CASE)

/** "Friday's numbers" is about Friday, not for it. */
private fun owned(text: String, hit: DateHit) = text.getOrNull(hit.range.last + 1).let { it == '\'' || it == '\u2019' }

/**
 * "remind me …" always ends in a reminder or in a question back. The day may stand first, last, or in the middle after "on", "at" and the like;
 * only at the ends is it taken out of the words. "remind me of …" with no day is a figure of speech and stays a note.
 */
private fun Reading.remind(m: MatchResult): Routed? {
    var text = m.groupValues[1].trim().replace(LEAD_JOINS, "")
    if (text.startsWith("of ", ignoreCase = true) && DateReader.find(text, ctx.now).isEmpty()) return null
    val hits = mutableListOf<DateHit>()
    while (true) {
        val first = DateReader.find(text, ctx.now).firstOrNull()?.takeIf { it.range.first == 0 && !owned(text, it) } ?: break
        hits += first
        text = text.substring(first.range.last + 1).trim().replace(LEAD_JOINS, "")
    }
    text = text.replace(MARKER, "")
    while (true) {
        val last = DateReader.find(text, ctx.now).lastOrNull()?.takeIf { it.range.last == text.lastIndex } ?: break
        hits += last
        text = text.substring(0, last.range.first).trim().trimEnd(',')
    }
    if (hits.isEmpty()) {
        DateReader.find(text, ctx.now).firstOrNull { DAY_SAID.containsMatchIn(text.substring(it.range)) && !owned(text, it) }?.let { hits += it }
    }
    if (hits.isEmpty()) return asks("When should I remind you?")
    val day = (hits.firstOrNull { it.time == null } ?: hits.first()).day
    val time = hits.firstNotNullOfOrNull { it.time } ?: REMINDER_TIME
    return does(Action.SetReminder(day.atTime(time).atZone(ctx.zone).toInstant().toEpochMilli(), text.trim().ifEmpty { "Reminder" }))
}

private val TIMER_WORDS = setOf("a", "an", "the", "my", "start", "set", "put", "run", "begin", "timer", "countdown", "for", "of", "min", "mins", "minute", "minutes",
    "hour", "hours", "h", "hr", "hrs", "m", "me", "give", "new", "i", "need", "want", "please", "count", "down")
private val TIMER_VERBS = setOf("start", "set", "run", "begin", "put", "give", "need", "count")
private val HOUR_WORDS = setOf("hour", "hours", "h", "hr", "hrs")
private val TIMER_FOR = Regex("""\s(?:on|for) (?!\d)(.+)$""", RegexOption.IGNORE_CASE)
private val GLUED = Regex("""(?<=\d)(?=\p{L})""")

/** A line made of timer words and at most one number: "10 min timer", "timer 10", "set a timer for ten minutes on the book". */
private fun Reading.timerLine(said: String): Routed? {
    val numbered = said.lowercase().split(' ').joinToString(" ") { w -> NUMBERS[w]?.takeIf { w != "a" && w != "an" }?.toString() ?: w }
    val target = TIMER_FOR.find(numbered)
    val rest = if (target == null) numbered else numbered.substring(0, target.range.first)
    val words = rest.replace(GLUED, " ").split(Regex("""[\s-]+""")).filter { it.isNotEmpty() }
    if (("timer" !in words && "countdown" !in words) || words.any { it.toIntOrNull() == null && it !in TIMER_WORDS }) return null
    val numbers = words.mapNotNull { it.toIntOrNull() }
    if (numbers.size > 1 || (numbers.isEmpty() && words.none { it in TIMER_VERBS })) return null
    val minutes = numbers.singleOrNull()?.let { if (words.any { w -> w in HOUR_WORDS }) it * 60 else it }
    return countdown(minutes?.toString().orEmpty(), target?.groupValues?.get(1).orEmpty())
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
    Pattern(rx("""(?:cancel|delete|remove|stop) (?:the |my |this )?reminder(?: (?:to|about|for) (.+))?""")) { m -> reminder(m.groupValues[1]) },
    Pattern(rx("""pause (?:the |my )?timer""")) { timer("No timer is running.") { Action.PauseTimer(it) } },
    Pattern(rx("""resume (?:the |my )?timer""")) { timer("No timer is paused.") { Action.ResumeTimer(it) } },
    Pattern(rx("""(?:stop|end|cancel) (?:the |my )?timer""")) { timer("No timer is running.") { Action.StopTimer(it) } },
    Pattern(rx("""start (\d+) ?min(?:ute)?s?(?: (?:on|for) (.+))?""")) { m -> countdown(m.groupValues[1], m.groupValues[2]) },
    Pattern(rx("""start work on (.+)""")) { m -> one(m.groupValues[1], Kind.PROJECT) { does(Action.StartWork(it.id)) } },
    Pattern(rx("""remind me\b(.*)""")) { m -> remind(m) },
)

private val TOPICS = listOf(
    Pattern(rx("""pause (.+?)(?:(?: (?:until|till|til) (.+))|(?: for (.+)))?""")) { m -> pause(m) },
    Pattern(rx("""resume (.+)""")) { m -> one(m.groupValues[1], Kind.TOPIC) { does(Action.ResumeTopic(it.id)) } },
    Pattern(rx("""(?:stop following|unfollow) (.+)""")) { m -> one(m.groupValues[1], Kind.TOPIC) { does(Action.StopTopic(it.id)) } },
    Pattern(rx("""(?:less|more) about .+""")) { hereIs(Kind.TOPIC)?.let { does(Action.CorrectTopic(it, line)) } },
    Pattern(rx("""(?:give me )?(?:some )?(?:ideas for (?:posts|a post)|post ideas)(?: (?:about|for|on) (.+))?""")) { m -> posts(m.groupValues[1]) },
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

private val TIMES = mapOf("one" to 1, "once" to 1, "two" to 2, "twice" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7)

private val THINGS = listOf(
    Pattern(rx("""new goal:\s*(.+)""")) { m -> does(Action.AddGoal(m.groupValues[1])) },
    Pattern(rx("""new habit:\s*(.+?)(?:,? (\d|one|two|three|four|five|six|seven|once|twice)(?: times?| x|x)? (?:a|per|every) week|,? (every day|daily))?""")) { m ->
        val (what, often, daily) = m.destructured
        val times = if (daily.isNotEmpty()) 7 else TIMES[often.lowercase()] ?: often.toIntOrNull() ?: USUAL_TIMES
        does(Action.AddHabit(what, times))
    },
    // "study for exam tomorrow" is a task, not a subject.
    Pattern(rx("""study (?!for\b)(.+)""")) { m -> m.groupValues[1].takeIf { DateReader.find(it, ctx.now).isEmpty() }?.let { does(Action.AddStudy(it)) } },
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

private val UNDO = Pattern(rx("""undo(?: that| it| this| the last(?: one| thing| change)?| last(?: one| thing)?)?""")) { ctx.lastLogId?.let { does(Action.UndoEntry(it)) } ?: asks("There's nothing to undo.") }

/** On a topic's page every sentence the corrections read is one (R2.2). After all the others, which keep their words. */
private val CORRECTIONS = Pattern(rx(""".+""")) {
    hereIs(Kind.TOPIC)?.takeIf { Corrections.read(line, TopicPlan(), "", ctx.now) != null }?.let { does(Action.CorrectTopic(it, line)) }
}

private fun Reading.addTask(text: String) = Routed(LineKind.TASK, listOf(task(text, ctx)))

/** A line that asks is not a report: "is the soil done?" ticks nothing. */
private val Reading.isAsking: Boolean get() = line.trim().let { it.endsWith("?") || it.endsWith("？") }

private val TASK_AFTER = Regex("""\s+task$""", RegexOption.IGNORE_CASE)

/** Ticking by a report needs my words to be most of the task's title, unless I say "task": "I finished the book" must not tick "Read the book chapter". */
private fun Reading.finished(x: String): Routed? {
    if (isAsking) return null
    if (x.equals("this", ignoreCase = true)) return one(x, Kind.TASK) { does(Action.SetTaskState(it.id, TaskState.DONE)) }
    val bare = x.replace(TASK_AFTER, "")
    fun meant(text: String) = Words.all(text).count { it !in SKIPPED && it != "a" }
    val found = named(bare, Kind.TASK).filter { bare != x || meant(it.title) <= 2 * meant(bare) }
    return when (found.size) {
        0 -> null
        1 -> does(Action.SetTaskState(found.single().id, TaskState.DONE))
        else -> Routed(LineKind.COMMAND, ask = WHICH, choices = found)
    }
}

private fun Reading.snooze(x: String, till: String): Routed? {
    val today = ctx.now.toLocalDate()
    val day = if (till.isEmpty()) today.plusDays(1) else spanEnd(till, today) ?: untilDay(till, today, this) ?: return null
    return one(x.replace(TASK_AFTER, ""), Kind.TASK) { does(Action.EditTask(it.id, doOn = day.toString())) }
}

/** "open X": a screen by its name, else a project, topic or goal of mine. */
private fun Reading.open(x: String): Routed? {
    if (isAsking) return null
    spotOf(x)?.let { return Routed(LineKind.COMMAND, about = About.Open(it, null)) }
    val name = x.replace(Regex("""\s+(?:project|topic|goal)$""", RegexOption.IGNORE_CASE), "")
    return one(name, Kind.PROJECT, Kind.TOPIC, Kind.GOAL) { Routed(LineKind.COMMAND, about = About.Open(null, it)) }
}

private val ASKED = listOf(
    Pattern(rx("""new task\s*:\s*(.+)""")) { m -> addTask(m.groupValues[1]) },
    Pattern(rx("""(?:add|create) (?:(?:a|the|my) )?(?:new )?task(?:\s*:\s*| to | )(.+)""")) { m -> addTask(m.groupValues[1]) },
    Pattern(rx("""add (.+) to (?:my |the )?(?:tasks|task list|to-?do list)""")) { m -> addTask(m.groupValues[1]) },
    Pattern(rx("""new project\s*:\s*(.+)""")) { m -> does(Action.AddProject(m.groupValues[1])) },
    // A few words without a colon are its name; more of them tell something about a new project.
    Pattern(rx("""(?:(?:add|create|start|make) (?:a )?)?new project (?:called |named )?(?!(?:idea|ideas|plan|for|about|is|was|will|starts?|at|on|in|with|from|to|and)\b)(\S+(?: \S+){0,3})""")) { m -> does(Action.AddProject(m.groupValues[1])) },
    Pattern(rx("""(?:add|create|start|make) (?:(?:a|the) )?(?:new )?project(?:\s*:\s*| called | named )(.+)""")) { m -> does(Action.AddProject(m.groupValues[1])) },
    Pattern(rx("""(?:open|go to|take me to) (.+)""")) { m -> open(m.groupValues[1]) },
    Pattern(rx("""i(?:'ve| have)? (?:finished|done|completed) (.+)""")) { m -> finished(m.groupValues[1]) },
    Pattern(rx("""(.+?) is (?:done|finished)""")) { m -> finished(m.groupValues[1]) },
    Pattern(rx("""snooze (.+?)(?: (?:until|till|til|to|for) (.+))?""")) { m -> snooze(m.groupValues[1], m.groupValues[2]) },
    Pattern(rx("""back ?up now|back up (?:everything|my (?:things|data))(?: now)?|make a backup(?: now)?""")) { does(Action.BackUp) },
    Pattern(rx("""send (?:(?:a copy|everything|it|this) )?to (?:my |the )?desktop""")) { does(Action.SendToDesktop) },
)

private val PATTERNS: List<Pattern> = listOf(UNDO) + TIMERS + TOPICS + ASKED + THINGS + CORRECTIONS

/** The first pattern that matches the line and names something there is, or null. "please", "can you" and the like are left out. */
internal fun command(line: String, ctx: RouteContext): Routed? {
    val said = line.replace(Regex("""\s+"""), " ").replace('\u2019', '\'').replace(TAIL, "").replace(ASKING, "").replace(PLEASE_AFTER, "")
    val reading = Reading(line, ctx)
    aboutLine(said)?.let { return Routed(LineKind.QUESTION, query = line, about = it) }
    return PATTERNS.firstNotNullOfOrNull { p -> p.regex.find(said)?.let { p.read(reading, it) } } ?: reading.timerLine(said)
}
