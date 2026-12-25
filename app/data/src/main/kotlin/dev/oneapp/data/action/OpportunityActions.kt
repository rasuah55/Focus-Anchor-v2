package dev.oneapp.data.action

import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.dayOf
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.opps.ProfileKeys
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Words
import dev.oneapp.data.Store

/** Interest in an opportunity and what it teaches the app (O2.3), and my profile lines (O2.4). Already listed in AppGraph; NoteActions is the example. */
class OpportunityActions : ActionHandler {
    private val taskActions = TaskActions()

    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.SetOpportunity -> setState(action, ctx)
        is Action.SetProfile -> setProfile(action, ctx)
        else -> null
    }

    private suspend fun setState(a: Action.SetOpportunity, ctx: Ctx): Outcome {
        val opp = ctx.store.get(Tables.opportunity, a.findingId) ?: throw CantDo("That opportunity is gone.")
        val finding = ctx.store.get(Tables.finding, a.findingId) ?: throw CantDo("That opportunity is gone.")
        var line = stateLine(a.state, finding.title)
        // Tapped twice: nothing more to count or to ask.
        if (opp.state == a.state) return Outcome(line, ids = listOf(opp.id))
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.FINDING to opp.id
            put(Tables.opportunity, opp.copy(state = a.state))
            // Taken up again after "Don't show this again": it may show again.
            if (finding.state == FindingState.DISMISSED && a.state != OppState.NOT_FOR_ME && a.state != OppState.CLOSED) {
                put(Tables.finding, finding.copy(state = FindingState.READ))
            }
            when (a.state) {
                OppState.INTERESTED -> interest(opp, finding)
                OppState.NOT_FOR_ME -> notForMe(opp, finding, ctx.why)
                OppState.DONE -> finishTasks(opp.id, ctx.store.clock)
                OppState.CLOSED -> if (dropUntouched(opp.id)) { line += ". Its task is gone."; did = line }
                else -> Unit
            }
        }
        return Outcome(line, log, listOf(opp.id))
    }

    private fun stateLine(state: OppState, title: String): String = when (state) {
        OppState.INTERESTED -> "Interested in $title"
        OppState.IN_PROGRESS -> "You're on $title"
        OppState.DONE -> "Done: $title"
        OppState.NOT_FOR_ME -> "Not for me: $title"
        OppState.CLOSED -> "Closed: $title"
        OppState.NEW -> "Brought back: $title"
    }

    /** Interested: one task, by the setting alone.addTasks. Ask: a question with the task as its yes. Off: nothing. */
    private suspend fun Store.Tx.interest(opp: Opportunity, finding: Finding) {
        val text = taskWords(opp.oppKind, finding.title)
        val due = opp.deadline ?: opp.startsOn
        when (Settings.aloneTasks.parse(get(Tables.setting, Settings.aloneTasks.key)?.value)) {
            "alone" -> addTask(opp, text, due)
            "ask" -> ask(AskKind.ADD_TASK, title = "Add a task: $text?", why = "It's open and you're interested.",
                action = Action.AddTask(text = text, dueOn = due, fromKind = Kind.FINDING, fromId = opp.id), about = Kind.FINDING to opp.id)
        }
    }

    /** The task and its steps. An existing one is left alone, so a task I already moved on is never reset. */
    private suspend fun Store.Tx.addTask(opp: Opportunity, text: String, due: String?) {
        val id = Ids.from("opptask|${opp.id}")
        if (get(Tables.task, id) != null) return
        put(Tables.task, Task(id = id, text = text, dueOn = due, by = By.APP, fromKind = Kind.FINDING, fromId = opp.id, createdAt = now, updatedAt = now))
        opp.needs.forEachIndexed { i, need ->
            put(Tables.task, Task(id = Ids.from("opptask|${opp.id}|$i"), text = need.text, parentId = id, position = i, by = By.APP,
                fromKind = Kind.FINDING, fromId = opp.id, createdAt = now, updatedAt = now))
        }
    }

    /** Done: its task is ticked, then whatever steps of it are still open. */
    private suspend fun Store.Tx.finishTasks(oppId: String, clock: AppClock) {
        val today = clock.dayOf(now)
        val tasks = many(Tables.task, "SELECT * FROM task WHERE fromId = ? AND parentId IS NULL AND deletedAt IS NULL", oppId)
        for (task in tasks) {
            val steps = many(Tables.task, "SELECT * FROM task WHERE parentId = ? AND deletedAt IS NULL", task.id)
            for (row in listOf(task) + steps) {
                val current = get(Tables.task, row.id) ?: continue
                if (current.state != TaskState.DONE && current.state != TaskState.DROPPED) with(taskActions) { tick(current, today, clock) }
            }
        }
    }

    /** Drops the task while it is still open, counts the dismissal, and after the same reason twice for one topic asks to change it. */
    private suspend fun Store.Tx.notForMe(opp: Opportunity, finding: Finding, reason: String?) {
        dropOpenTask(opp.id)
        signal(SignalKind.DISMISSED, Kind.FINDING to opp.id, topicId = finding.topicId)
        if (reason != null) askAboutReason(finding, reason)
    }

    /**
     * Other ones for the same topic that are still declined with the same reason (not taken back since). Only one more is needed:
     * the current one is the second.
     */
    private suspend fun Store.Tx.askAboutReason(finding: Finding, reason: String) {
        val topicId = finding.topicId ?: return
        val topic = get(Tables.topic, topicId) ?: return
        val others = many(Tables.log, "SELECT * FROM log WHERE why = ? AND deletedAt IS NULL", reason)
            .mapNotNull { it.aboutId }.distinct().filter { it != finding.id }
            .filter { get(Tables.opportunity, it)?.state == OppState.NOT_FOR_ME }
            .mapNotNull { get(Tables.finding, it) }.filter { it.topicId == topicId }
        if (others.isEmpty()) return
        val phrase = when (reason) {
            "Wrong subject" -> sharedWord(finding.title, others.map { it.title }, null)?.let { "less about $it" }
            "Can't go" -> "only online"
            "Pays too little" -> "not unpaid"
            "Not my level" -> sharedWord(finding.title, others.map { it.title }, LEVEL_WORDS)?.let { "less about $it" }
            else -> null
        } ?: return
        ask(AskKind.KEEP_TOPIC, title = "Change what I look for?", why = "${topic.sentence.trimEnd('.')}, $phrase",
            // Only the change itself: that is what the rules read without AI.
            action = Action.CorrectTopic(topic.id, phrase), about = Kind.TOPIC to topic.id)
    }

    /** The first word of [title], as written there, that some other title also has. [candidates] = null means any word. */
    private fun sharedWord(title: String, others: List<String>, candidates: List<String>?): String? {
        val theirs = others.flatMap { Words.of(it) }.toSet()
        return title.split(NOT_A_WORD).firstOrNull { written ->
            Words.of(written).any { (candidates == null || it in candidates) && it in theirs }
        }?.lowercase()
    }

    private fun taskWords(kind: OppKind, title: String): String = when (kind) {
        OppKind.WORK, OppKind.FUNDING -> "Apply for $title"
        OppKind.EVENT -> "Register for $title"
        OppKind.GAP -> "Look into $title"
    }

    private suspend fun setProfile(a: Action.SetProfile, ctx: Ctx): Outcome {
        val label = ProfileKeys.label(a.key) ?: throw CantDo("That isn't part of your profile.")
        val typed = a.value.trim()
        checkLine(if (typed.startsWith("+")) typed.drop(1).trim() else typed)
        var id = Ids.from("profile|${a.key}")
        var line = "Saved to your profile: $label"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            // By key: a line brought in from a file has an id of its own, and there is one line per key.
            val old = many(Tables.profileFact, "SELECT * FROM profile_fact WHERE key = ? AND deletedAt IS NULL", a.key).firstOrNull()
            if (old != null) id = old.id
            val next = merged(old?.value, typed)
            if (next.isEmpty()) {
                line = "Removed from $label"
                if (old != null) { did = line; about = Kind.PROFILE_FACT to id; bin(Tables.profileFact, old) }
                return@write
            }
            checkLength(next)
            if (old != null && old.value == next) return@write
            did = line; about = Kind.PROFILE_FACT to id
            // Words given with "+X" are only X's: the line's words are those of the whole list.
            val words = if (typed.startsWith("+") || a.words.isEmpty()) Words.of(next) else a.words
            put(Tables.profileFact, ProfileFact(id = id, key = a.key, label = label, value = next, words = words,
                state = FactState.ACTIVE, noteId = old?.noteId, updatedAt = now))
        }
        return Outcome(line, log, listOf(id))
    }

    /** "" removes the line. "+X" adds X to a comma list, once. Anything else replaces the value. */
    private fun merged(old: String?, typed: String): String {
        if (typed.isEmpty()) return ""
        if (!typed.startsWith("+")) return typed
        val add = typed.drop(1).trim()
        val items = old.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (add.isEmpty() || items.any { it.equals(add, ignoreCase = true) }) return items.joinToString(", ")
        return (items + add).joinToString(", ")
    }

    /** A profile line is short and holds no name, address or number. */
    private fun checkLine(text: String) {
        checkLength(text)
        if (EMAIL.containsMatchIn(text) || LINK.containsMatchIn(text) || text.count { it.isDigit() } >= NUMBER_DIGITS) {
            throw CantDo("Leave that out: no names, addresses or numbers.")
        }
    }

    private fun checkLength(text: String) {
        if (text.length > PROFILE_LINE) throw CantDo("That's more than 200 letters.")
    }

    private companion object {
        const val PROFILE_LINE = 200
        const val NUMBER_DIGITS = 10
        val NOT_A_WORD = Regex("""[^\p{L}\p{N}+#]+""")
        val EMAIL = Regex("""\S+@\S+\.\S+""")
        val LINK = Regex("""https?://|www\.""", RegexOption.IGNORE_CASE)
        val LEVEL_WORDS = listOf("senior", "lead", "manager", "intern", "beginner")
    }
}

/** Not for me: the task the app made goes, with its steps, while it is still open. */
internal suspend fun Store.Tx.dropOpenTask(oppId: String) {
    val id = Ids.from("opptask|$oppId")
    get(Tables.task, id)?.takeIf { it.state == TaskState.OPEN }?.let { task ->
        bin(Tables.task, task)
        many(Tables.task, "SELECT * FROM task WHERE parentId = ? AND deletedAt IS NULL", id).forEach { bin(Tables.task, it) }
    }
}

/**
 * A closing takes its task along only if I never touched it: the app made it, nothing on it or its steps changed since,
 * and no timer or reminder was set on it. True when a task went.
 */
internal suspend fun Store.Tx.dropUntouched(oppId: String): Boolean {
    val tasks = many(Tables.task, "SELECT * FROM task WHERE fromId = ? AND parentId IS NULL AND deletedAt IS NULL", oppId)
    val rows = tasks + tasks.flatMap { many(Tables.task, "SELECT * FROM task WHERE parentId = ? AND deletedAt IS NULL", it.id) }
    if (rows.isEmpty()) return false
    for (row in rows) {
        if (row.state != TaskState.OPEN || row.by != By.APP || row.updatedAt != row.createdAt) return false
        if (many(Tables.timer, "SELECT * FROM timer WHERE targetKind = 'TASK' AND targetId = ? AND deletedAt IS NULL", row.id).isNotEmpty()) return false
    }
    rows.forEach { bin(Tables.task, it) }
    return true
}
