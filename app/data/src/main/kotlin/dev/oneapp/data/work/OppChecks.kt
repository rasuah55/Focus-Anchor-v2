package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.FitDraft
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.dayOf
import dev.oneapp.core.feeds.PageRead
import dev.oneapp.core.feeds.PageText
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.core.opps.Conditions
import dev.oneapp.core.opps.Deadlines
import dev.oneapp.core.opps.FitInput
import dev.oneapp.core.opps.OppFit
import dev.oneapp.core.opps.OppPages
import dev.oneapp.core.opps.OppReaders
import dev.oneapp.core.opps.ProfileHints
import dev.oneapp.core.opps.ProfileKeys
import dev.oneapp.core.opps.Rupees
import dev.oneapp.core.opps.StillOpen
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.Store
import dev.oneapp.data.action.ask
import dev.oneapp.data.action.dropUntouched
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val CHECKS_A_NIGHT = 10
private const val UNDATED_DAYS = 45
private const val HINT_DAYS = 30
private const val ASK_GAP_DAYS = 7
private const val MAX_NEEDS = 5
private const val AI_WEIGHT = 0.15
private const val GROUP = "opps"
/** A finding with fewer words than this (a prize, or nothing) is a listing without words: its page is what tells what it is. */
private const val THIN_WORDS = 4
private const val WHY = "Why it's worth it: "

private val OPEN_STATES = setOf(OppState.NEW, OppState.INTERESTED, OppState.IN_PROGRESS)
private val FOREIGN = Regex("""\b(?:USD|EUR|GBP)\b""")
private val MINE_STATES = setOf(OppState.INTERESTED, OppState.IN_PROGRESS)
private val NEED = Regex("""(?i)\b(?:submit|send|attach|upload)\b""")
private val HOURS = Regex("""(?i)\b(\d{1,2})\s*(?:hours?|hrs?)\s*(?:a|per|/)\s*week\b""")
/** Words only the rules may say: they put an opportunity under "Not for me". */
private val RULES_ONLY = Regex("""(?i)\s*can'?t be changed in time\.?""")
/** Lines of my profile that never go along, by kind (O2.1). A gap gets only the few that matter to it. */
private val NEVER_SENT = mapOf(OppKind.WORK to setOf("citizenship", "ageBand"), OppKind.FUNDING to setOf("city"))
private val GAP_SENT = setOf("skills", "hours", "money", "wants")

/** One opportunity with its finding, and the page when it was read in this run. */
private class Case(val opp: Opportunity, val finding: Finding, val page: PageRead?)

/**
 * The night's step "opps", second half (O2.1, O2.2, O2.4): a row for every opportunity found, its conditions and fit against my profile,
 * the check that it is still open, what AI adds, and at most one question about my profile a week. It never applies.
 */
class OppChecks(
    private val store: Store,
    private val http: Http,
    private val ai: AiDesk,
    private val rates: Rates = Rates(http),
) {
    private val db get() = store.db
    private val clock get() = store.clock
    private val sensitivity = Sensitivity(store.db)

    /** Judges the open ones again as soon as a line of my profile changes. No network. */
    fun follow(changed: Flow<Set<String>>, scope: CoroutineScope) {
        scope.launch {
            changed.collect { tables -> if (Tables.profileFact.name in tables) runCatching { judgeAgain() } }
        }
    }

    /** Everything, for the night and after **Look now**. [online] = false still closes what its date closes and judges what is stored. */
    suspend fun run(online: Boolean, over: () -> Boolean = { false }) {
        addMissingRows()
        val cases = open().mapNotNull { (opp, finding) ->
            if (over()) return@mapNotNull null
            check(opp, finding, online)?.let { fill(it) }
        }
        val profile = profile()
        var inr = emptyMap<String, Double>()
        if (online && cases.any { foreign(it.opp.pay) || foreign(it.opp.cost) }) inr = rates.fetchAll().orEmpty()
        for (case in cases) judge(case, profile, inr)
        var asked = 0
        for (case in cases.sortedByDescending { it.opp.fit }) {
            if (!online || over() || asked >= CHECKS_A_NIGHT) break
            if (askAi(case.opp.id, case.page, profile)) asked++
        }
        suggest()
    }

    private suspend fun judgeAgain() = store.saving {
        val profile = profile()
        for ((opp, finding) in open()) judge(Case(opp, finding, null), profile, emptyMap())
    }

    private suspend fun profile(): Map<String, String> =
        all(Tables.profileFact, "SELECT * FROM profile_fact WHERE deletedAt IS NULL AND state = 'ACTIVE'").associate { it.key to it.value }

    private suspend fun open(): List<Pair<Opportunity, Finding>> =
        all(Tables.opportunity, "SELECT * FROM opportunity WHERE deletedAt IS NULL").filter { it.state in OPEN_STATES }
            .mapNotNull { o -> store.get(Tables.finding, o.id)?.let { o to it } }

    /** Opportunities that came in another way, such as from a feed's card, get their row here. */
    private suspend fun addMissingRows() {
        val have = all(Tables.opportunity, "SELECT * FROM opportunity").map { it.id }.toSet()
        val missing = all(Tables.finding, "SELECT * FROM finding WHERE deletedAt IS NULL AND kind = 'OPPORTUNITY'").filter { it.id !in have }
        for (finding in missing) {
            val plan = finding.topicId?.let { store.get(Tables.topic, it) }?.plan
            val kind = plan?.opp ?: plan?.queries?.firstNotNullOfOrNull { kindOf(it.place) } ?: OppKind.WORK
            val text = words(finding)
            val deadline = finding.deadline ?: Deadlines.read(text, null, clock.zone(), clock.now())?.day
            val free = Rupees.free(text)
            val row = Opportunity(
                id = finding.id, oppKind = kind, pay = Rupees.pay(text)?.let { Rupees.show(it) { null } },
                cost = if (free) null else Rupees.fee(text)?.let { Rupees.show(it) { null } }, deadline = deadline,
            )
            store.quiet { if (any(Tables.opportunity, row.id) == null) put(Tables.opportunity, row.copy(unknown = unknown(row, free))) }
        }
    }

    private fun kindOf(place: Place): OppKind? = when (place) {
        Place.JOBS -> OppKind.WORK
        Place.FUNDING -> OppKind.FUNDING
        Place.FORUMS -> OppKind.GAP
        Place.EVENTS -> OppKind.EVENT
        else -> null
    }

    private fun words(finding: Finding): String = listOf(finding.title, finding.what, finding.body).filter { it.isNotBlank() }.joinToString("\n")

    private fun unknown(o: Opportunity, free: Boolean): List<String> =
        if (o.oppKind == OppKind.GAP) emptyList() else StillOpen.unknown(o).filter { !(free && it == "cost") }

    // ---- still open

    private fun due(o: Opportunity): Boolean {
        val last = o.checkedOpenAt ?: return true
        val every = if (o.state in MINE_STATES) 1 else 7
        return clock.now() - last >= every * DAY_MS - DAY_MS / 2
    }

    /** Closes it when its date, its page or its age says so; returns it to be judged when it stays open. */
    private suspend fun check(found: Opportunity, finding: Finding, online: Boolean): Case? {
        if (found.oppKind == OppKind.GAP) return Case(found, finding, null)
        val got = if (online && due(found)) finding.url?.let { fetch(it) } else null
        val read = got?.takeIf { it.ok }?.let { PageText.of(it.text, it.url, clock) }
        val opp = if (read == null) found else redated(found, read)
        val why = StillOpen.check(opp, got, read, clock.now(), clock.zone()) ?: tooOld(opp, finding)
        if (why != null && mayClose(opp.id, got)) {
            close(opp, finding, why)
            return null
        }
        if (got == null || !(got.ok || got.code == 404 || got.code == 410)) return Case(opp, finding, null)
        store.quiet { get(Tables.opportunity, opp.id)?.let { put(Tables.opportunity, it.copy(checkedOpenAt = clock.now())) } }
        return Case(opp.copy(checkedOpenAt = clock.now()), finding, read)
    }

    private suspend fun fetch(url: String): Got? = try {
        http.get(url)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null   // a fault never closes anything
    }

    /** The one deadline the page gives, when there was none or it moved later. The task I didn't date myself moves with it. */
    private suspend fun redated(opp: Opportunity, read: PageRead): Opportunity {
        val new = Deadlines.all(read.text, null, clock.zone(), clock.now()).distinctBy { it.day }.singleOrNull() ?: return opp
        val old = opp.deadline
        if (new.day < clock.today().toString() || (old != null && new.day <= old)) return opp
        store.quiet {
            get(Tables.opportunity, opp.id)?.let { put(Tables.opportunity, it.copy(deadline = new.day, deadlineWords = new.words, unknown = it.unknown - "deadline")) }
            get(Tables.finding, opp.id)?.let { put(Tables.finding, it.copy(deadline = new.day)) }
        }
        moveTask(opp, new.day)
        return opp.copy(deadline = new.day, deadlineWords = new.words)
    }

    /** [before] = the opportunity as it was: a task still on that day is one the app dated. */
    private suspend fun moveTask(before: Opportunity, day: String) {
        val old = before.deadline ?: before.startsOn
        val own = Ids.from("opptask|${before.id}")
        val task = all(Tables.task, "SELECT * FROM task WHERE fromId = ? AND parentId IS NULL AND deletedAt IS NULL", before.id).firstOrNull {
            (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && it.dueOn == old && it.dueOn != day && (old != null || it.id == own)
        } ?: return
        store.write(By.APP, Action.EditTask(task.id, dueOn = day), "The deadline changed.") {
            val current = get(Tables.task, task.id) ?: return@write
            did = "Moved the deadline of “${current.text}” to ${dayWords(LocalDate.parse(day))}"
            about = Kind.TASK to current.id
            // updatedAt stays: the app moving a date is not me touching the task.
            put(Tables.task, current.copy(dueOn = day))
        }
    }

    /** What the page says that the list didn't: an event's time, and for a listing without words what it is, who it's for, pay and cost. */
    private suspend fun fill(case: Case): Case {
        val read = case.page ?: return case
        val opp = store.get(Tables.opportunity, case.opp.id) ?: return case
        val finding = store.get(Tables.finding, case.opp.id) ?: return case
        var next = opp
        var words = finding
        if (opp.oppKind == OppKind.EVENT && opp.startsAt == null) {
            val (day, time) = OppPages.startOn(read.jsonLd, clock.zone())
            if (time != null && (opp.startsOn == null || opp.startsOn == day)) next = next.copy(startsOn = day, startsAt = time)
        }
        val thin = finding.body.split(Regex("\\s+")).count { word -> word.any(Char::isLetter) } < THIN_WORDS
        val sentences = if (thin) Words.sentences(read.text) else emptyList()
        if (sentences.isNotEmpty()) {
            words = finding.copy(
                what = sentences.take(2).joinToString(" ") { it.trim() }.take(300), body = read.text.take(4000),
                whyMe = OppPages.about(sentences).joinToString("\n").ifEmpty { finding.whyMe },
            )
            val cost = if (Rupees.free(read.text)) null else Rupees.fee(read.text)?.let { fee -> Rupees.show(fee) { null } }
            next = next.copy(pay = next.pay ?: OppReaders.payOf(read.text), cost = next.cost ?: cost)
        }
        if (next != opp || words != finding) {
            store.quiet {
                put(Tables.opportunity, next)
                put(Tables.finding, words)
            }
        }
        return Case(next, words, read)
    }

    /** With no date at all, 45 days after it appeared. What I'm on stays. */
    private fun tooOld(opp: Opportunity, finding: Finding): String? {
        if (opp.state == OppState.IN_PROGRESS) return null
        if (opp.deadline != null || opp.endsOn != null || opp.startsOn != null) return null
        val last = clock.dayOf(finding.publishedAt ?: finding.foundAt).plusDays(UNDATED_DAYS.toLong())
        return if (clock.today().isAfter(last)) "Closed on ${dayWords(last)}." else null
    }

    /** Once I took a closing back, only a page that has gone closes it again. */
    private suspend fun mayClose(id: String, got: Got?): Boolean {
        if (got != null && (got.code == 404 || got.code == 410)) return true
        return all(Tables.log, "SELECT * FROM log WHERE aboutId = ? AND undoneAt IS NOT NULL", id).none { it.did.startsWith("Closed: ") }
    }

    private suspend fun close(opp: Opportunity, finding: Finding, why: String) {
        store.write(By.APP, Action.SetOpportunity(opp.id, OppState.CLOSED), why) {
            val current = get(Tables.opportunity, opp.id)?.takeIf { it.state in OPEN_STATES } ?: return@write
            val gone = dropUntouched(opp.id)
            did = "Closed: ${finding.title}" + if (gone) ". Its task is gone." else ""
            about = Kind.FINDING to opp.id
            put(Tables.opportunity, current.copy(state = OppState.CLOSED, checkedOpenAt = now))
        }
    }

    private fun dayWords(day: LocalDate): String =
        day.format(DateTimeFormatter.ofPattern(if (day.year == clock.today().year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))

    // ---- conditions and fit

    private fun foreign(money: String?): Boolean = money != null && FOREIGN.containsMatchIn(money)

    /** null without a rate for its currency, so that a later night can still fill it. */
    private fun inRupees(money: String?, label: String, inr: Map<String, Double>): String? {
        if (money == null || !foreign(money)) return null
        val amount = Rupees.find("$label $money").firstOrNull() ?: return null
        if (amount.currency !in inr) return null
        return Rupees.show(amount) { inr[it] }
    }

    /** A stored condition judged again, by its own words; what the rules can't read stays as it was. */
    private fun again(c: Condition, profile: Map<String, String>, deadline: LocalDate?): Condition =
        Conditions.check(c.text, profile, clock.today(), deadline).singleOrNull()?.copy(text = c.text) ?: c

    private fun conditions(opp: Opportunity, text: String, profile: Map<String, String>): List<Condition> {
        if (opp.oppKind == OppKind.GAP) return emptyList()
        val deadline = opp.deadline?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val fresh = Conditions.check(text, profile, clock.today(), deadline)
        val kept = opp.conditions.filter { old -> fresh.none { same(it.text, old.text) } }.map { again(it, profile, deadline) }
        return fresh + kept
    }

    private fun same(a: String, b: String): Boolean = a.contains(b, ignoreCase = true) || b.contains(a, ignoreCase = true)

    private fun needs(text: String, deadline: String?): List<Need> = text.lineSequence().flatMap { it.split(Regex("(?<=[.!?])\\s+")) }
        .map { it.trim() }.filter { it.length in 8..120 && NEED.containsMatchIn(it) }.distinct().take(MAX_NEEDS)
        .map { line -> Need(line.trimEnd('.'), Facts.dates(line, clock.today()).firstOrNull()?.toString() ?: deadline) }.toList()

    private suspend fun fit(opp: Opportunity, finding: Finding, text: String, profile: Map<String, String>, inr: Map<String, Double>): Double {
        val topic = finding.topicId?.let { store.get(Tables.topic, it) }
        val projects = all(
            Tables.project,
            "SELECT * FROM project WHERE deletedAt IS NULL AND id IN (SELECT toId FROM link WHERE deletedAt IS NULL AND state = 'ACTIVE' " +
                "AND (fromId = ? AND role = 'HELPS' OR fromId = ? AND role = 'FOR'))",
            finding.id, finding.topicId.orEmpty(),
        )
        // A search made for a goal is judged by the goal's words too.
        val goals = all(
            Tables.goal,
            "SELECT * FROM goal WHERE deletedAt IS NULL AND id IN (SELECT toId FROM link WHERE deletedAt IS NULL AND state = 'ACTIVE' AND fromId = ? AND role = 'FOR')",
            finding.topicId.orEmpty(),
        )
        val subject = goals.flatMap { listOfNotNull(it.title, it.why) } + listOfNotNull(topic?.title) + topic?.plan?.let { it.must + it.may }.orEmpty() +
            projects.flatMap { listOfNotNull(it.title, it.purpose) }
        val fee = Rupees.fee(text)?.let { if (it.currency == "INR") it.low else inr[it.currency]?.times(it.low) }
        val declined = all(Tables.log, "SELECT * FROM log WHERE why = 'Wrong subject' AND deletedAt IS NULL")
            .mapNotNull { it.aboutId }.filter { store.get(Tables.opportunity, it)?.state == OppState.NOT_FOR_ME }
            .mapNotNull { store.get(Tables.finding, it)?.title }
        val rules = OppFit.score(
            FitInput(finding.title, text, subject, profile, opp.where, opp.remote == true, HOURS.find(text)?.groupValues?.get(1)?.toDouble(), fee, declined),
        )
        return (rules + finding.aiWeight).coerceIn(0.0, 1.0)
    }

    private suspend fun judge(case: Case, profile: Map<String, String>, inr: Map<String, Double>) {
        val (opp, finding) = case.opp to case.finding
        val text = listOfNotNull(words(finding), case.page?.text).joinToString("\n")
        val conditions = conditions(opp, text, profile)
        val needs = opp.needs.ifEmpty { if (opp.oppKind == OppKind.GAP) emptyList() else needs(text, opp.deadline) }
        val fit = fit(opp, finding, text, profile, inr)
        store.quiet {
            val current = get(Tables.opportunity, opp.id) ?: return@quiet
            val next = current.copy(
                conditions = conditions, needs = needs, fit = fit,
                payInr = current.payInr ?: inRupees(current.pay, "pay", inr), costInr = current.costInr ?: inRupees(current.cost, "fee", inr),
            )
            put(Tables.opportunity, next.copy(unknown = unknown(next, Rupees.free(text))))
            get(Tables.finding, opp.id)?.let { put(Tables.finding, it.copy(importance = fit)) }
        }
    }

    // ---- what AI adds

    /** True when AI was asked: only for one the rules leave in reach, and only once. */
    private suspend fun askAi(id: String, page: PageRead?, profile: Map<String, String>): Boolean {
        val opp = store.get(Tables.opportunity, id) ?: return false
        val finding = store.get(Tables.finding, id) ?: return false
        if (finding.by == WroteBy.AI || Conditions.cantBeDone(opp.conditions) || !ai.ready()) return false
        val text = page?.text?.takeIf { it.isNotBlank() } ?: words(finding)
        val sent = profile.filterKeys { key ->
            if (opp.oppKind == OppKind.GAP) key in GAP_SENT else key !in NEVER_SENT[opp.oppKind].orEmpty()
        }
        val input = "PROFILE\n" + sent.entries.joinToString("\n") { "- ${ProfileKeys.label(it.key)}: ${it.value}" } +
            "\n\n" + AiRequest.outside(1, finding.title, text)
        val sensitive = sensitivity.of(Kind.FINDING, id)
        val answer = ai.ask(Jobs.checkFit, input, group = GROUP, sensitive = sensitive) ?: return true
        take(id, answer, text, profile)
        return true
    }

    /** Takes only what the page bears out; where the rules already know something, theirs stays. */
    private suspend fun take(id: String, a: FitDraft, page: String, profile: Map<String, String>) {
        val numbers = Facts.numbers(page)
        fun onPage(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() && page.contains(it, ignoreCase = true) }
        fun figures(value: String?): String? = value?.trim()?.takeIf { v -> v.isNotEmpty() && Facts.numbers(v).let { it.isNotEmpty() && it.all { n -> n in numbers } } }
        val dates = Facts.dates(page, clock.today()).map { it.toString() }.toSet()
        val opp = store.get(Tables.opportunity, id) ?: return
        val finding = store.get(Tables.finding, id) ?: return
        val extra = a.conditions.filter { c -> onPage(c.text) != null && opp.conditions.none { same(it.text, c.text) } }
            .map { c -> c.copy(why = c.why?.replace(RULES_ONLY, "")?.trim()?.takeIf { it.isNotEmpty() }) }
        val needs = opp.needs + a.needs.filter { n -> n.text.isNotBlank() && opp.needs.none { same(it.text, n.text) } }
            .map { n -> n.copy(by = n.by?.takeIf { it in dates }) }
        val quote = a.deadlineQuote?.takeIf { AiRequest.quoted(it, page) }
        val deadline = opp.deadline ?: a.deadline?.takeIf { quote != null && it in dates }
        val free = Rupees.free(page)
        val next = opp.copy(
            conditions = opp.conditions + extra, needs = needs.take(MAX_NEEDS), deadline = deadline,
            organiser = opp.organiser ?: onPage(a.organiser), where = opp.where ?: onPage(a.where), remote = opp.remote ?: a.remote,
            pay = opp.pay ?: figures(a.pay), cost = if (free) null else opp.cost ?: figures(a.cost),
            startsOn = opp.startsOn ?: a.startsOn?.takeIf { it in dates }, endsOn = opp.endsOn ?: a.endsOn?.takeIf { it in dates },
        )
        val rules = fit(next, finding, listOf(words(finding), page).joinToString("\n"), profile, emptyMap()) - finding.aiWeight
        val weight = ((a.fit.coerceIn(0.0, 1.0) - rules) / 2).coerceIn(-AI_WEIGHT, AI_WEIGHT)
        val fit = (rules + weight).coerceIn(0.0, 1.0)
        val why = a.why.replace(RULES_ONLY, "").trim()
        val whyMe = (finding.whyMe.orEmpty().lines().filter { it.isNotBlank() && !it.startsWith(WHY) } + listOfNotNull(why.takeIf { it.isNotEmpty() }?.let { WHY + it }))
            .joinToString("\n").ifEmpty { null }
        store.quiet {
            put(Tables.opportunity, next.copy(fit = fit, unknown = unknown(next, free)))
            put(Tables.finding, finding.copy(by = WroteBy.AI, aiWeight = weight, importance = fit, deadline = finding.deadline ?: deadline, whyMe = whyMe))
        }
        if (opp.deadline == null && deadline != null) moveTask(opp, deadline)
    }

    // ---- a question about my profile

    private suspend fun suggest() {
        val now = clock.now()
        val recent = all(Tables.ask, "SELECT * FROM ask WHERE kind = 'PROFILE' AND createdAt > ?", now - ASK_GAP_DAYS * DAY_MS)
        if (recent.isNotEmpty()) return
        val have = profile()
        for (hint in hints(now)) {
            val (key, value, why) = hint
            if (have[key].orEmpty().split(",").any { it.trim().equals(value, ignoreCase = true) }) continue
            val label = ProfileKeys.label(key) ?: continue
            val list = key != "city"
            val title = if (list) "Add $value to your ${label.lowercase()}?" else "Set your city to $value?"
            var asked = false
            store.quiet { asked = ask(AskKind.PROFILE, title, why, Action.SetProfile(key, label, if (list) "+$value" else value)) }
            if (asked) return
        }
    }

    private data class Suggestion(val key: String, val value: String, val why: String)

    /** From my notes of the last 30 days, newest first, then from projects I finished in that time. Nothing sensitive is read. */
    private suspend fun hints(now: Long): List<Suggestion> {
        val since = now - HINT_DAYS * DAY_MS
        val notes = all(
            Tables.note,
            "SELECT * FROM note WHERE deletedAt IS NULL AND createdAt >= ? AND origin NOT IN ('KEEP', 'FOCUSANCHOR', 'FILE') ORDER BY createdAt DESC",
            since,
        ).filter { !sensitivity.of(Kind.NOTE, it.id) }
        val fromNotes = notes.flatMap { note ->
            ProfileHints.find(note.text).map { hint ->
                val said = Regex(
                    """(?:I\s+(?:live\s+in|moved\s+to|speak)|started\s+learning|(?:finished|completed)\s+a\s+course\s+in)\s+""" + Regex.escape(hint.value),
                    RegexOption.IGNORE_CASE,
                ).find(note.text)?.value ?: hint.value
                Suggestion(hint.key, hint.value, "You wrote “$said” on ${dayWords(clock.dayOf(note.createdAt))}.")
            }
        }
        val projects = all(Tables.project, "SELECT * FROM project WHERE deletedAt IS NULL AND state = 'FINISHED' AND stateSince >= ?", since)
            .filter { !sensitivity.of(Kind.PROJECT, it.id) }
            .mapNotNull { p -> p.field?.takeIf { it.isNotBlank() }?.let { Suggestion("skills", it, "You finished ${p.title} on ${dayWords(clock.dayOf(p.stateSince))}.") } }
        return fromNotes + projects
    }

    private suspend fun <T : KeptRow> all(table: Table<T>, sql: String, vararg args: Any): List<T> =
        db.daoOf(table).many(RoomRawQuery(sql) { statement ->
            args.forEachIndexed { i, a -> if (a is Long) statement.bindLong(i + 1, a) else statement.bindText(i + 1, a.toString()) }
        })
}
