package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.ai.Provider
import dev.oneapp.core.ai.Understood
import dev.oneapp.core.assistant.*
import dev.oneapp.core.model.*
import dev.oneapp.core.money.inrOf
import dev.oneapp.core.search.Spot
import dev.oneapp.core.opps.OppPlan
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.research.Dig
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.search.searchEntryOf
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.ask
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.Outcome
import dev.oneapp.data.query.SearchBook
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** What the box shows after a line. */
sealed interface BoxReply {
    /** A note, a link or a task was kept. */
    data class Saved(val kind: LineKind, val outcome: Outcome) : BoxReply
    /** What a command did, each with its own Undo, and the lines to show with it. recentlyDeleted = the words to open "Recently deleted" with. */
    data class Did(val results: List<Outcome>, val say: List<String> = emptyList(), val recentlyDeleted: String? = null) : BoxReply
    /** Nothing has run yet: only a tap on [yes] runs it, through [Assistant.confirm]. */
    data class Confirm(val id: String, val question: String, val yes: String, val no: String, val say: List<String> = emptyList()) : BoxReply
    data class Choose(val line: String, val here: Pair<Kind, String>?, val question: String, val choices: List<Named>) : BoxReply
    /** A question or a search: the answering part takes the line on. */
    data class Answer(val line: String, val kind: LineKind) : BoxReply
    /** An answer about my day, as rows. */
    data class Listed(val line: String, val answer: DayAnswer) : BoxReply
    /** Examples of what the box takes. */
    data class Help(val groups: List<HelpGroup>) : BoxReply
    /** "Shall I show less?" unread = the topics a pause would take, by name. */
    data class TooMuch(val unread: List<String>) : BoxReply
    /** A screen, or else a thing of mine, to open. */
    data class Go(val spot: Spot?, val thing: Pair<Kind, String>?) : BoxReply
    /** Deleting a project by typing opens the sheet its page has. */
    data class DeleteProject(val projectId: String, val title: String) : BoxReply
    data class Cant(val message: String, val found: List<SearchEntry> = emptyList()) : BoxReply
}

/** The input of the understand job, the ids its answer may name, and whether it goes as something sensitive. */
class Understanding(val text: String, val known: Map<String, Kind>, val sensitive: Boolean)

/**
 * Runs a typed line (S3.1). Rules first; AI only for a line they can't place, and then every action it asks for is read, checked
 * and, when it deletes, changes much, costs much or touches something sensitive, held until my tap.
 */
class Assistant(
    private val store: Store, private val settings: SettingsBook, private val runner: ActionRunner, private val desk: AiDesk,
    private val search: SearchBook, private val sensitivity: Sensitivity,
    /** The free searches left today, over all services. */
    private val freeSearches: suspend () -> Int = { 0 },
) {
    private val clock = store.clock
    private val status = StatusBook(store.db, clock)

    /** What waits for my tap. A reply is taken out once, so a second tap runs nothing. Lost with the app, which is a "no". */
    private val waiting = ConcurrentHashMap<String, Waiting>()

    /** by = whose actions they are: mine when my own words asked, and the question is only there to be sure. */
    private class Waiting(val line: String, val actions: List<Action>, val question: String, val say: List<String>, val by: By)

    suspend fun submit(line: String, here: Pair<Kind, String>?, chosenKind: LineKind? = null, sensitive: Boolean = false): BoxReply {
        val t = line.trim()
        if (t.isEmpty()) return BoxReply.Cant("There's nothing to save yet.")
        if (chosenKind != null) status.ok(BOX + wording(t), chosenKind.name)
        val chosen = status.get(BOX + wording(t))?.detail?.let { d -> LineKind.entries.firstOrNull { it.name == d } }
        return place(t, here, chosen, context(here), sensitive)
    }

    /** What the rules take a line for while I type it. Nothing is written or run. */
    suspend fun preview(line: String, here: Pair<Kind, String>?, chosenKind: LineKind? = null): Routed {
        val t = line.trim()
        val chosen = chosenKind ?: status.get(BOX + wording(t))?.detail?.let { d -> LineKind.entries.firstOrNull { it.name == d } }
        return route(t, context(here), chosen?.let { mapOf(wording(t) to it) }.orEmpty())
    }

    /** I left a check without answering it: each action waits with the other questions, and only a yes there runs it (S1.5). */
    suspend fun leave(id: String) {
        val asked = waiting.remove(id) ?: return
        // My own command that I didn't confirm is simply not done.
        if (asked.by == By.ME) return
        val titles = asked.actions.map { a -> question(listOf(a)) ?: asked.question }
        val whys = asked.actions.map { a ->
            val names = references(a).mapNotNull { (kind, ref) -> if (exists(kind, ref)) store.get(Tables.of(kind), ref)?.let { searchEntryOf(it)?.title } else null }
            (names.map { "“$it”" } + asked.line).joinToString(" · ")
        }
        store.quiet { asked.actions.forEachIndexed { i, a -> ask(AskKind.AI_CHECK, titles[i], whys[i], a, round = id) } }
    }

    /** The answer to "Which one?": the same line, with the other things of that name left out. */
    suspend fun pick(asked: BoxReply.Choose, choice: Named): BoxReply {
        val all = context(asked.here)
        fun kept(things: List<Named>) = things.filter { thing -> thing.id == choice.id || asked.choices.none { it.id == thing.id } }
        val left = all.copy(things = kept(all.things), reminders = kept(all.reminders))
        val chosen = status.get(BOX + wording(asked.line))?.detail?.let { d -> LineKind.entries.firstOrNull { it.name == d } }
        return place(asked.line, asked.here, chosen, left)
    }

    private suspend fun place(line: String, here: Pair<Kind, String>?, chosen: LineKind?, ctx: RouteContext, sensitive: Boolean = false): BoxReply {
        val routed = route(line, ctx, chosen?.let { mapOf(wording(line) to it) }.orEmpty())
        val question = routed.ask
        val query = routed.query
        val about = routed.about
        val delete = routed.actions.singleOrNull() as? Action.Delete
        return when {
            routed.needsAi -> understand(line, here)
            about != null -> answerAbout(about, line)
            routed.choices.isNotEmpty() -> BoxReply.Choose(line, here, question!!, routed.choices)
            question != null -> BoxReply.Cant(question)
            routed.kind == LineKind.SEARCH || routed.kind == LineKind.QUESTION -> BoxReply.Answer(line, routed.kind)
            routed.actions.isEmpty() && query != null -> BoxReply.Did(emptyList(), recentlyDeleted = query)
            delete != null && delete.kind in HAS_SHEET -> askDelete(delete, line)
            routed.actions.any { it is Action.DigDeeper } -> question(routed.actions)?.let { held(line, routed.actions, it, emptyList(), By.ME) } ?: byRules(routed, line)
            else -> byRules(if (sensitive) routed.copy(actions = routed.actions.map { if (it is Action.AddNote) it.copy(sensitive = true) else it }) else routed, line)
        }
    }

    private suspend fun answerAbout(about: About, line: String): BoxReply = when (about) {
        is About.Day -> BoxReply.Listed(line, store.dayAnswer(about.ask, settings.get(Settings.taskListShort)))
        is About.Help -> BoxReply.Help(about.groups)
        About.TooMuch -> BoxReply.TooMuch(unread().map { it.title })
        is About.Open -> BoxReply.Go(about.spot, about.thing?.let { it.kind to it.id })
    }

    /** A project, topic or goal goes only on a yes. */
    private suspend fun askDelete(a: Action.Delete, line: String): BoxReply {
        val title = when (a.kind) {
            Kind.PROJECT -> store.get(Tables.project, a.id)?.title
            Kind.TOPIC -> store.get(Tables.topic, a.id)?.title
            else -> store.get(Tables.goal, a.id)?.title
        } ?: return BoxReply.Cant("That is gone.")
        return if (a.kind == Kind.PROJECT) BoxReply.DeleteProject(a.id, title) else held(line, listOf(a), "Delete $title?", emptyList(), By.ME)
    }

    /** The topics I follow that brought something and of which I opened nothing for a month. */
    private suspend fun unread(): List<Topic> {
        val since = clock.now() - MONTH_MS
        val findings = rows(Tables.finding).groupBy { it.topicId }
        return rows(Tables.topic, "state = 'ACTIVE' AND kind != 'AREA'").filter { topic ->
            val of = findings[topic.id].orEmpty()
            topic.createdAt < since && of.isNotEmpty() && of.none { (it.openedAt ?: 0) >= since }
        }.sortedBy { it.title }
    }

    /** Pauses all of them as one line in the log, with one Undo. */
    suspend fun pauseUnread(): Outcome {
        val topics = unread()
        if (topics.isEmpty()) throw CantDo("Nothing to pause.")
        val names = topics.map { it.title }
        val line = "Paused " + (if (names.size == 1) names.single() else names.dropLast(1).joinToString(", ") + " and " + names.last())
        val log = store.write(By.ME, Action.PauseTopic(topics.first().id)) {
            did = line; about = Kind.TOPIC to topics.first().id
            for (topic in topics) {
                val t = get(Tables.topic, topic.id)?.takeIf { it.state == TopicState.ACTIVE } ?: continue
                put(Tables.topic, t.copy(state = TopicState.PAUSED, stateBy = By.ME, stateWhy = null, stateSince = now, resumeOn = null, updatedAt = now))
            }
        }
        return Outcome(line, log, topics.map { it.id })
    }

    /** My own typed words, by the rules: run as me, at once. */
    private suspend fun byRules(routed: Routed, line: String): BoxReply {
        val (results, faults) = runAll(routed.actions, By.ME, line)
        val saved = routed.kind == LineKind.NOTE || routed.kind == LineKind.LINK || routed.kind == LineKind.TASK
        return when {
            results.isEmpty() -> BoxReply.Cant(faults.joinToString("\n"))
            saved -> BoxReply.Saved(routed.kind, results.first())
            else -> BoxReply.Did(results, faults)
        }
    }

    /** One that can't be done doesn't stop the others. */
    private suspend fun runAll(actions: List<Action>, by: By, line: String): Pair<List<Outcome>, List<String>> {
        val results = mutableListOf<Outcome>()
        val faults = mutableListOf<String>()
        for (action in actions) {
            try {
                results += runner.run(forOpportunity(action), by, line)
            } catch (e: CantDo) {
                faults += e.message.orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                faults += DROPPED
            }
        }
        return results to faults.distinct()
    }

    /** A search for opportunities is about the thing's subject; a sensitive thing gives its field only. */
    private suspend fun forOpportunity(a: Action): Action {
        if (a !is Action.PlanTopic || a.kind != TopicKind.OPPORTUNITY) return a
        val kind = a.forKind ?: return a
        val id = a.forId ?: return a
        val project = if (kind == Kind.PROJECT) store.get(Tables.project, id) else null
        val title = project?.title ?: when (kind) {
            Kind.TOPIC -> store.get(Tables.topic, id)?.title
            Kind.GOAL -> store.get(Tables.goal, id)?.title
            else -> null
        }
        val text = if (kind == Kind.NOTE) store.get(Tables.note, id)?.text else null
        val subject = OppPlan.subject(kind, title.orEmpty(), project?.field, text.orEmpty(), sensitivity.of(kind, id))
        return a.copy(sentence = subject ?: throw CantDo("In a few words, what should I look for?"))
    }

    // ---- what the rules may know

    private suspend fun context(here: Pair<Kind, String>?): RouteContext {
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(clock.now()), clock.zone())
        val timers = rows(Tables.timer, "kind IN ('COUNTDOWN', 'WORK') AND state IN ('RUNNING', 'PAUSED')").map { Named(Kind.TIMER, it.id, it.label) }
        val last = rows(Tables.log, "undo = 'CAN' AND \"by\" IN ('ME', 'AI') ORDER BY at DESC, rev DESC LIMIT 1").firstOrNull()?.id
        val reminders = rows(Tables.timer, "kind = 'REMINDER' AND state = 'WAITING'").map { Named(Kind.TIMER, it.id, it.label) }
        return RouteContext(here, things() + timers, now, clock.zone(), last, settings.get(Settings.countdownMinutes), reminders)
    }

    /** Projects, topics, open tasks and goals, as the box and the AI may name them. */
    private suspend fun things(): List<Named> =
        rows(Tables.project).map { Named(Kind.PROJECT, it.id, it.title, it.names) } +
            rows(Tables.topic, "state != 'STOPPED'").map { Named(Kind.TOPIC, it.id, it.title) } +
            rows(Tables.task, "state IN ('OPEN', 'STARTED')").map { Named(Kind.TASK, it.id, it.text) } +
            rows(Tables.goal, "state = 'ACTIVE'").map { Named(Kind.GOAL, it.id, it.title) }

    private suspend fun <T : KeptRow> rows(table: Table<T>, where: String = "1", vararg args: String): List<T> {
        val tail = where.indexOf(" ORDER BY ").let { if (it < 0) where.length else it }
        val sql = "SELECT * FROM ${table.name} WHERE deletedAt IS NULL AND (${where.substring(0, tail)})${where.substring(tail)}"
        return store.db.daoOf(table).many(RoomRawQuery(sql) { s -> args.forEachIndexed { i, a -> s.bindText(i + 1, a) } })
    }

    // ---- what AI is told

    /**
     * The only input the understand job gets. A thing that came from outside is named by its kind and id alone, a sensitive one isn't
     * listed, and something sensitive on screen goes with no list beside it.
     */
    suspend fun understandInput(line: String, here: Pair<Kind, String>?): Understanding {
        val known = mutableMapOf<String, Kind>()
        val onScreen = here?.takeIf { exists(it.first, it.second) }
        val sensitive = onScreen != null && sensitivity.of(onScreen.first, onScreen.second)
        val shown = onScreen?.let { (kind, id) ->
            known[id] = kind
            named(kind, id, if (sensitive) null else ownTitle(kind, id))
        }
        val things = if (sensitive) emptyList() else offered(line)
        val listed = things.map { thing ->
            known[thing.id] = thing.kind
            "- " + named(thing.kind, thing.id, ownTitle(thing.kind, thing.id))
        }
        val today = clock.today()
        val text = listOf(
            "TODAY", "$today ${today.dayOfWeek.name.lowercase().replaceFirstChar { it.titlecase(Locale.ROOT) }}",
            "LINE", line,
            "HERE", shown ?: "nothing",
            "THINGS", listed.joinToString("\n").ifEmpty { "none" },
            "ACTIONS", actionList(),
        ).joinToString("\n")
        return Understanding(text, known, sensitive)
    }

    private fun named(kind: Kind, id: String, title: String?): String {
        val word = kind.name.lowercase().replace('_', ' ')
        // A title stays on its own line, so it can't pass for another part of the input.
        val flat = title?.replace(Regex("""[\s\p{Cc}\u2028\u2029]+"""), " ")?.replace("\"", "'")?.trim()?.take(TITLE_LETTERS)
        return if (flat.isNullOrEmpty()) "a $word, id $id" else "$word \"$flat\", id $id"
    }

    /** At most 60, the most words in common with the line first, none sensitive. My own notes are offered only when the line speaks of notes. */
    private suspend fun offered(line: String): List<Named> {
        val words = Words.of(line).toSet()
        val noteWords = words - Words.all("note").toSet()
        val notes = if (Words.all("note").none { it in words }) emptyList() else {
            rows(Tables.note, "origin = 'TYPED'").map { Named(Kind.NOTE, it.id, it.text.lineSequence().first()) to it.text }
                .filter { (_, text) -> Words.of(text).any { it in noteWords } }.map { it.first }
        }
        return (things() + notes)
            .sortedByDescending { t -> Words.of((listOf(t.title) + t.names).joinToString(" ")).toSet().count { it in words } }
            .filterNot { sensitivity.of(it.kind, it.id) }
            .take(THINGS_MOST)
    }

    /** The title when it is my own words, else null: from a finding, a shared or desktop text, an import or a page, it is never shown to the AI. */
    private suspend fun ownTitle(kind: Kind, id: String): String? = when (kind) {
        Kind.NOTE -> store.get(Tables.note, id)?.takeIf { it.origin == NoteOrigin.TYPED }?.text?.lineSequence()?.first()
        Kind.TASK -> store.get(Tables.task, id)?.takeIf { ownTask(it) }?.text
        Kind.PROJECT -> store.get(Tables.project, id)?.title?.takeIf { ownMaking(id) }
        Kind.GOAL -> store.get(Tables.goal, id)?.title?.takeIf { ownMaking(id) }
        Kind.TOPIC -> store.get(Tables.topic, id)?.title?.takeIf { ownMaking(id) }
        else -> null
    }

    private suspend fun ownTask(task: Task, steps: Int = 0): Boolean {
        val from = when (task.fromKind) {
            null, Kind.PROJECT, Kind.GOAL, Kind.TASK -> true
            Kind.NOTE -> task.fromId?.let { store.any(Tables.note, it) }?.origin == NoteOrigin.TYPED
            else -> false
        }
        val parent = task.parentId?.let { store.any(Tables.task, it) } ?: return from
        return from && steps < 3 && ownTask(parent, steps + 1)
    }

    /** A project, goal or topic made from, or for, a finding or a text that isn't mine takes its title from there. */
    private suspend fun ownMaking(id: String): Boolean =
        rows(Tables.link, "fromId = ? AND role IN ('MADE_FROM', 'FOR')", id).all { link ->
            when (link.toKind) {
                Kind.PROJECT, Kind.GOAL, Kind.TOPIC -> true
                Kind.NOTE -> store.any(Tables.note, link.toId)?.origin == NoteOrigin.TYPED
                else -> false
            }
        }

    private suspend fun exists(kind: Kind, id: String): Boolean =
        kind != Kind.SETTING && kind != Kind.LOG && store.get(Tables.of(kind), id) != null

    // ---- what AI asks for

    private suspend fun understand(line: String, here: Pair<Kind, String>?): BoxReply {
        val input = understandInput(line, here)
        val answer = desk.ask(Jobs.understand, input.text, group = Jobs.understand.id, sensitive = input.sensitive) ?: return noThought(line)
        return carryOut(answer, input, line)
    }

    private suspend fun noThought(line: String): BoxReply = BoxReply.Cant(NO_THOUGHT, search.find(line))

    private suspend fun carryOut(answer: Understood, input: Understanding, line: String): BoxReply {
        val (actions, dropped) = read(answer.actions, input.known, clock.zone(), line)
        val asked = answer.say?.let { say -> Urls.inText(say).fold(say) { t, link -> t.replace(link, "") }.trim().take(SAY_LETTERS) }?.takeIf { it.isNotEmpty() }
        val say = listOfNotNull(asked, DROPPED.takeIf { dropped > 0 })
        if (actions.isEmpty()) {
            return when {
                say.isNotEmpty() -> BoxReply.Cant(say.joinToString("\n"))
                answer.question -> BoxReply.Answer(line, LineKind.QUESTION)
                else -> noThought(line)
            }
        }
        val question = question(actions) ?: return did(actions, line, say)
        return held(line, actions, question, say, By.AI)
    }

    private fun held(line: String, actions: List<Action>, question: String, say: List<String>, by: By): BoxReply.Confirm {
        val id = dev.oneapp.core.Ids.new()
        waiting[id] = Waiting(line, actions, question, say, by)
        val (yes, no) = if (by == By.ME && question.startsWith("Delete ")) "Delete" to "Keep it" else buttons(question)
        return BoxReply.Confirm(id, question, yes, no, say)
    }

    private suspend fun did(actions: List<Action>, line: String, say: List<String>): BoxReply {
        val (results, faults) = runAll(actions, By.AI, line)
        return if (results.isEmpty()) BoxReply.Cant((say + faults).joinToString("\n")) else BoxReply.Did(results, say + faults)
    }

    /** The tap on a Confirm. What was deleted meanwhile is left alone, and if there is now more to ask about, it is asked again. */
    suspend fun confirm(id: String, yes: Boolean): BoxReply {
        val asked = waiting.remove(id) ?: return BoxReply.Cant("Already answered")
        if (!yes) return BoxReply.Did(emptyList())
        val there = asked.actions.filter { a -> a is Action.BringBack || references(a).all { exists(it.first, it.second) } }
        val say = asked.say + listOfNotNull(DROPPED.takeIf { there.size < asked.actions.size })
        if (there.isEmpty()) return BoxReply.Cant(say.distinct().joinToString("\n"))
        if (asked.by == By.ME) return byRules(Routed(LineKind.COMMAND, there), asked.line)
        val now = question(there)
        // A shorter list asks for less, except that something may have become sensitive meanwhile. That has not had my yes.
        val newlySensitive = now != null && SENSITIVE in now && SENSITIVE !in asked.question
        val more = now != null && now != asked.question && (there.size == asked.actions.size || newlySensitive)
        return if (more) held(asked.line, there, now!!, asked.say, asked.by) else did(there, asked.line, say.distinct())
    }

    /** What to ask before AI's actions run, from how things stand now. */
    private suspend fun question(actions: List<Action>): String? {
        val sensitive = actions.flatMap { references(it) }.filter { exists(it.first, it.second) && sensitivity.of(it.first, it.second) }.map { it.second }.toSet()
        var inr = if (actions.any { it is Action.DigDeeper || (it is Action.LookUpOnce && it.dig) }) digInr() else 0.0
        var askAbove = settings.get(Settings.askAboveInr)
        // Raising a money limit counts as cost, whatever the new amount.
        val raise = actions.filterIsInstance<Action.ChangeSetting>().mapNotNull { raisedTo(it) }.maxOrNull()
        if (raise != null) {
            inr = maxOf(inr, raise.toDouble())
            askAbove = 0
        }
        return needsYes(actions, sensitive, inr, askAbove, settings.get(Settings.aiCheckAbove))
    }

    private suspend fun raisedTo(a: Action.ChangeSetting): Int? {
        val money: Setting<Int> = listOf(Settings.monthLimitInr, Settings.askAboveInr).firstOrNull { it.key == a.key } ?: return null
        val to = a.value.toIntOrNull() ?: return null
        return to.takeIf { it > settings.get(money) }
    }

    /** The dig price of S3.2, on the high side: each round's next queries and one account, at the most a provider may charge, and the searches. */
    private suspend fun digInr(): Double {
        val most = Provider("", "", "", settings.get(Settings.aiMaxInUsd) / 1e6, settings.get(Settings.aiMaxOutUsd) / 1e6, 0)
        val usd = settings.get(Settings.digRounds) * AiRequest.estimate(Jobs.nextQueries, "", most) + AiRequest.estimate(Jobs.writeAccount, "", most)
        val rate = settings.get(Settings.inrPerUsd)
        val fee = settings.get(Settings.feePercent)
        val tax = settings.get(Settings.taxPercent)
        return inrOf(usd, rate, fee, tax) + Dig.roughInr(freeSearches(), settings.get(Settings.digRounds), rate, fee, tax)
    }

    private fun buttons(question: String): Pair<String, String> = when {
        question.startsWith("Delete") && question.indexOf('?') == question.lastIndex -> "Delete" to "Leave them"
        question.startsWith("Change") && question.indexOf('?') == question.lastIndex -> "Change them" to "Leave them"
        question.startsWith("This costs") && question.endsWith("Go ahead?") && "sensitive" !in question -> "Go ahead" to "Not now"
        else -> "Go ahead" to "Leave it"
    }

    private companion object {
        const val BOX = "box:"
        const val MONTH_MS = 30 * 86_400_000L
        val HAS_SHEET = setOf(Kind.PROJECT, Kind.TOPIC, Kind.GOAL)
        const val THINGS_MOST = 60
        const val TITLE_LETTERS = 80
        const val SAY_LETTERS = 200
        const val SENSITIVE = "something you marked as sensitive"
        const val DROPPED = "I couldn't do that part."
        const val NO_THOUGHT = "I can't think that through right now, but here's what I found."
    }
}
