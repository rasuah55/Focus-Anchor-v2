package dev.oneapp.data.action

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.ai.PlanDraft
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.opps.OppPlan
import dev.oneapp.core.research.Corrections
import dev.oneapp.core.research.First
import dev.oneapp.core.research.PlanByRules
import dev.oneapp.core.research.TopicRules
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/**
 * The actions of areas/topics.md (R2, I5, I6): planning, starting, editing, correcting, pausing, resuming and stopping a topic,
 * and the areas that hold topics. Each state change is one write, so Undo takes back exactly that step.
 */
class TopicActions(private val desk: AiDesk) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.PlanTopic -> plan(action, ctx)
        is Action.StartTopic -> start(action, ctx)
        is Action.EditTopic -> edit(action, ctx)
        is Action.CorrectTopic -> correct(action, ctx)
        is Action.PauseTopic -> pause(action, ctx)
        is Action.ResumeTopic -> resume(action, ctx)
        is Action.StopTopic -> stop(action, ctx)
        else -> null
    }

    /**
     * A plan as it is saved: its title, kind, plan, the ready plan it came from, and how often to look at first. The plan's own
     * everyDays stays empty unless I ask for a rhythm, so that the app can adjust it.
     */
    private class Made(val title: String, val kind: TopicKind, val plan: TopicPlan, val preset: String?, val every: Double = EVERY_DAYS)

    /** Saves the rules' plan at once. AI's plan replaces it when it comes within 8 seconds; otherwise the rules' plan stays. */
    private suspend fun plan(asked: Action.PlanTopic, ctx: Ctx): Outcome {
        val store = ctx.store
        val a = notItsOwnName(asked, store)
        if (a.sentence.isBlank()) throw CantDo("There's nothing to follow yet.")
        val secret = a.kind == TopicKind.OPPORTUNITY && a.forKind != null && a.forId != null && Sensitivity(store.db).of(a.forKind!!, a.forId!!)
        val field = if (secret && a.forKind == Kind.PROJECT) store.get(Tables.project, a.forId!!)?.field else null
        val made = rulesPlan(a, store.clock.today(), secret, field)
        val wanted = Words.plain(made.title)
        var id = Ids.new()
        val given = a.parentId
        val forKind = a.forKind
        val forId = a.forId
        val log = store.write(ctx.by, a, ctx.why) {
            val twin = many(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL").firstOrNull { Words.plain(it.title) == wanted }
            if (twin != null && (twin.state == TopicState.ACTIVE || twin.state == TopicState.PAUSED)) throw CantDo("You already follow ${twin.title}")
            id = twin?.id ?: Ids.new()
            val parentId = if (given == null) twin?.parentId else given.takeIf { it.isNotEmpty() }
            checkParent(made.kind == TopicKind.AREA, parentId)
            did = "Planned ${made.title}"; about = Kind.TOPIC to id
            val row = twin ?: Topic(id = id, kind = made.kind, title = made.title, sentence = a.sentence, stateSince = now, createdAt = now, updatedAt = now)
            put(Tables.topic, row.copy(kind = made.kind, title = made.title, sentence = a.sentence, plan = made.plan, parentId = parentId, state = TopicState.PLANNED,
                stateBy = ctx.by, stateWhy = null, stateSince = now, everyDays = made.every, preset = made.preset, updatedAt = now))
            if (forKind != null && forId != null) link(Kind.TOPIC to id, forKind to forId, LinkRole.FOR, ctx.by)
        }
        // An area is never searched, so it needs no better plan. AI's plan would be made from the private words themselves.
        // A ready plan asked for in its own words is the plan: nothing to pay for.
        val ready = First.topics.any { it.sentence == a.sentence }
        val answer = if (made.kind == TopicKind.AREA || secret || ready) null else withTimeoutOrNull(AI_WAIT_MS) {
            desk.ask(Jobs.planTopic, "LINE\n${a.sentence}", group = id, sensitive = Sensitivity(store.db).of(Kind.TOPIC, id))
        }
        if (answer != null && answer.title.isNotBlank() && answer.lookFor.isNotEmpty()) replace(store, a, id, made, answer)
        return Outcome("Planned ${made.title}", log, listOf(id))
    }

    /** AI's plan in place of the rules', unless the topic was started or changed in the meantime. A ready plan keeps its sources. */
    private suspend fun replace(store: Store, a: Action.PlanTopic, id: String, made: Made, draft: PlanDraft) {
        val title = draft.title.trim().take(TITLE_LETTERS)
        store.write(By.AI, a) {
            val row = get(Tables.topic, id) ?: return@write
            if (row.state != TopicState.PLANNED || row.plan != made.plan) return@write
            val plan = withDraft(made.plan, draft)
            val kind = if (a.kind != TopicKind.INTEREST) made.kind else draft.kind
            did = "Planned $title"; about = Kind.TOPIC to id
            put(Tables.topic, row.copy(kind = kind, title = title, plan = plan, everyDays = plan.everyDays ?: made.every, updatedAt = now))
        }
    }

    /**
     * Opportunities asked for a topic by its own name would be planned under that name, and refused as followed already. They are looked
     * for by the topic's main word, or "<title> opportunities". A sensitive topic's words stay where they are.
     */
    private suspend fun notItsOwnName(a: Action.PlanTopic, store: Store): Action.PlanTopic {
        if (a.kind != TopicKind.OPPORTUNITY || a.forKind != Kind.TOPIC) return a
        val id = a.forId ?: return a
        val t = store.get(Tables.topic, id) ?: return a
        if (Words.plain(a.sentence) != Words.plain(t.title) || Sensitivity(store.db).of(Kind.TOPIC, id)) return a
        val word = t.plan.must.firstOrNull()?.takeIf { Words.plain(it) != Words.plain(t.title) }
        return a.copy(sentence = word ?: "${t.title} opportunities")
    }

    /** The rules' plan, or for an opportunity the plan of OppPlan. */
    private fun rulesPlan(a: Action.PlanTopic, today: LocalDate, secret: Boolean, field: String?): Made {
        if (a.kind == TopicKind.OPPORTUNITY) {
            // Of a sensitive thing only a project's field may go into a search.
            val subject = OppPlan.subject(a.forKind, a.sentence, field, a.sentence, secret)
                ?: throw CantDo(if (secret) "In a few words, what should I look for?" else "There's nothing to follow yet.")
            val plan = OppPlan.make(subject, OppPlan.fitting(a.sentence, a.forKind), country(), null)
            return Made(subject.replaceFirstChar { it.uppercase() }.take(TITLE_LETTERS).trim(), TopicKind.OPPORTUNITY, plan, null)
        }
        // An area is its name and nothing more: named like a ready plan, it would take that plan's title and sources.
        if (a.kind == TopicKind.AREA) {
            return Made(a.sentence.trim().replaceFirstChar { it.uppercase() }.take(TITLE_LETTERS).trim(), TopicKind.AREA, TopicPlan(), null)
        }
        val planned = PlanByRules.plan(a.sentence, First.topics, country(), today)
        val kind = if (a.kind != TopicKind.INTEREST) a.kind else planned.kind
        return Made(planned.title, kind, planned.plan.copy(everyDays = null), planned.preset, planned.plan.everyDays ?: EVERY_DAYS)
    }

    /** Starts following a topic: its plan, its sources, its area when the ready plan has one, and a first look now. */
    private suspend fun start(a: Action.StartTopic, ctx: Ctx): Outcome {
        val store = ctx.store
        var line = ""
        val log = store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.topic, a.topicId) ?: throw CantDo("That topic is gone.")
            val wanted = Words.plain(t.title)
            val taken = many(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL").any {
                Words.plain(it.title) == wanted && (it.state == TopicState.ACTIVE || it.state == TopicState.PAUSED)
            }
            if (taken) throw CantDo("You already follow ${t.title}")
            val ready = First.topics.firstOrNull { it.key == t.preset }
            val parentId = t.parentId ?: ready?.let { areaNamed(it.area, now) }
            val plan = a.plan ?: t.plan
            line = "Following ${t.title}"; did = line; about = Kind.TOPIC to t.id
            put(Tables.topic, t.copy(state = TopicState.ACTIVE, stateBy = ctx.by, stateWhy = null, stateSince = now, plan = plan, parentId = parentId,
                everyDays = plan.everyDays ?: t.everyDays, nextCheckAt = now, updatedAt = now))
            ready?.let { followSources(t.id, it.key, ctx.by) }
        }
        return Outcome(line, log, listOf(a.topicId))
    }

    /** The area with this name, made when there is none. A binned area is not brought back; a new one is made. */
    private suspend fun Store.Tx.areaNamed(name: String, now: Long): String {
        val title = name.replaceFirstChar { it.uppercase() }
        val wanted = Words.plain(title)
        many(Tables.topic, "SELECT * FROM topic WHERE kind = 'AREA' AND deletedAt IS NULL").firstOrNull { Words.plain(it.title) == wanted }?.let { return it.id }
        val id = Ids.new()
        put(Tables.topic, Topic(id = id, kind = TopicKind.AREA, title = title, sentence = title, state = TopicState.ACTIVE, stateSince = now, createdAt = now, updatedAt = now))
        return id
    }

    /** Each source the starter lists for this ready plan: the one at its address, or a new one; linked to the topic. */
    private suspend fun Store.Tx.followSources(topicId: String, key: String, by: By) {
        // The spare ones too: they are read only once another source of this topic is broken.
        for (s in First.sources.filter { key in it.topics }) {
            val found = many(Tables.source, "SELECT * FROM source").firstOrNull { Urls.feed(it.address) == Urls.feed(s.address) }
            val source = found ?: Source(id = Ids.new(), kind = s.kind, title = s.title, address = s.address, home = s.home, language = s.language,
                trust = s.trust, trustWhy = s.trustWhy, stateRun = s.stateRun, paidBy = s.paidBy, createdAt = now).also { put(Tables.source, it) }
            if (found?.deletedAt != null) unbin(Tables.source, found)
            link(Kind.TOPIC to topicId, Kind.SOURCE to source.id, LinkRole.LOOKS_IN, by)
        }
    }

    /** Changes what I set: the title, the plan, the area (an empty one takes it out) and how often. The plan and the topic keep the same rhythm. */
    private suspend fun edit(a: Action.EditTopic, ctx: Ctx): Outcome {
        var line = ""
        val given = a.parentId
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.topic, a.topicId) ?: throw CantDo("That topic is gone.")
            val parentId = if (given == null) t.parentId else given.takeIf { it.isNotEmpty() }
            if (parentId != t.parentId) checkParent(t.kind == TopicKind.AREA, parentId)
            val base = a.plan ?: t.plan
            val plan = if (a.everyDays != null) base.copy(everyDays = a.everyDays) else base
            val title = a.title?.trim()?.takeIf { it.isNotEmpty() } ?: t.title
            val movedTo = parentId?.takeIf { it != t.parentId }?.let { get(Tables.topic, it) }
            line = if (movedTo != null) "Moved $title under ${movedTo.title}" else "Changed $title"; did = line; about = Kind.TOPIC to t.id
            put(Tables.topic, t.copy(title = title, plan = plan, parentId = parentId, everyDays = a.everyDays ?: t.everyDays, updatedAt = now))
        }
        return Outcome(line, log, listOf(a.topicId))
    }

    /** An area goes under nothing, and only one level is kept: a topic goes under an area that is not itself under one. */
    private suspend fun Store.Tx.checkParent(isArea: Boolean, parentId: String?) {
        if (parentId == null) return
        val parent = get(Tables.topic, parentId) ?: throw CantDo("That area is gone.")
        if (parent.kind != TopicKind.AREA) throw CantDo("Topics go under an area.")
        if (isArea || parent.parentId != null) throw CantDo("An area can't go inside another.")
    }

    /** One correction sentence. The rules read it first; AI is asked, with the plan, only when they don't know it. */
    private suspend fun correct(a: Action.CorrectTopic, ctx: Ctx): Outcome {
        val store = ctx.store
        val now = store.clock.now()
        val t = store.get(Tables.topic, a.topicId) ?: throw CantDo("That topic is gone.")
        val rules = Corrections.read(a.sentence, t.plan, t.title, LocalDateTime.ofInstant(Instant.ofEpochMilli(now), store.clock.zone()))
        val plan: TopicPlan
        val line: String
        val by: By
        if (rules != null) {
            plan = rules.plan; line = rules.line; by = ctx.by
        } else {
            val input = "PLAN\n${t.title}\n${t.plan.lookFor.joinToString("\n")}\nmust: ${t.plan.must.joinToString(", ")}\nmay: ${t.plan.may.joinToString(", ")}\n" +
                "not: ${t.plan.not.joinToString(", ")}\n\nCORRECTION\n${a.sentence}"
            val sensitive = Sensitivity(store.db).of(Kind.TOPIC, t.id)
            val draft = desk.ask(Jobs.planTopic, input, group = t.id, sensitive = sensitive)?.takeIf { it.lookFor.isNotEmpty() } ?: throw CantDo(NO_CORRECTION)
            plan = withDraft(t.plan, draft)
            line = "I changed what I look for."; by = By.AI
        }
        val log = store.write(by, a, ctx.why) {
            val cur = get(Tables.topic, t.id) ?: throw CantDo("That topic is gone.")
            did = line; about = Kind.TOPIC to cur.id
            put(Tables.topic, cur.copy(plan = plan, everyDays = plan.everyDays ?: cur.everyDays, updatedAt = now))
        }
        return Outcome(line, log, listOf(t.id))
    }

    /** Pauses a topic I follow, until I say or until a date. The reason is kept as the topic's own; the app's pause stays the app's. */
    private suspend fun pause(a: Action.PauseTopic, ctx: Ctx): Outcome {
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.topic, a.topicId) ?: throw CantDo("That topic is gone.")
            if (t.state != TopicState.ACTIVE) throw CantDo("Only a topic I'm following can be paused.")
            // A pause by the app says why, in the words I'm shown (I6.2).
            line = a.reason?.takeIf { ctx.by == By.APP } ?: "Paused ${t.title}"; did = line; about = Kind.TOPIC to t.id
            // The no-news pause is the app's, also when I said yes to it: it gets a monthly look. Any other pause by the app waits for me.
            val noNews = a.reason == TopicRules.NO_NEWS
            val next = if (noNews) now + 30 * DAY_MS else t.nextCheckAt.takeIf { ctx.by != By.APP }
            put(Tables.topic, t.copy(state = TopicState.PAUSED, stateBy = if (noNews) By.APP else ctx.by, stateWhy = a.reason, stateSince = now,
                resumeOn = a.until, nextCheckAt = next, updatedAt = now))
        }
        return Outcome(line, log, listOf(a.topicId))
    }

    /** Follows a paused or ended topic again, with a look now. An ended topic loses its end. */
    private suspend fun resume(a: Action.ResumeTopic, ctx: Ctx): Outcome {
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.topic, a.topicId) ?: throw CantDo("That topic is gone.")
            if (t.state != TopicState.PAUSED && t.state != TopicState.ENDED) throw CantDo("Only a paused or ended topic can be followed again.")
            val plan = if (t.state == TopicState.ENDED) t.plan.copy(untilDate = null, untilEvent = null) else t.plan
            line = "Following ${t.title} again"; did = line; about = Kind.TOPIC to t.id
            put(Tables.topic, t.copy(state = TopicState.ACTIVE, stateBy = ctx.by, stateWhy = null, stateSince = now, resumeOn = null, nextCheckAt = now, plan = plan, updatedAt = now))
        }
        return Outcome(line, log, listOf(a.topicId))
    }

    /** Stops for good. Questions still waiting about the topic fade. */
    private suspend fun stop(a: Action.StopTopic, ctx: Ctx): Outcome {
        var line = ""
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val t = get(Tables.topic, a.topicId) ?: throw CantDo("That topic is gone.")
            line = "Stopped following ${t.title}"; did = line; about = Kind.TOPIC to t.id
            put(Tables.topic, t.copy(state = TopicState.STOPPED, stateBy = ctx.by, stateWhy = null, stateSince = now, nextCheckAt = null, updatedAt = now))
            many(Tables.ask, "SELECT * FROM ask WHERE aboutId = ? AND state = 'WAITING' AND deletedAt IS NULL", t.id)
                .forEach { put(Tables.ask, it.copy(state = AskState.FADED, decidedAt = now)) }
        }
        return Outcome(line, log, listOf(a.topicId))
    }

    /** What AI writes, laid over the plan there is: my sites, the decision days, and an end or rhythm it doesn't name stay. */
    private fun withDraft(old: TopicPlan, d: PlanDraft): TopicPlan = old.copy(
        lookFor = d.lookFor, queries = d.queries.filter { Outgoing.check(it.text) != null }.take(MAX_QUERIES).ifEmpty { old.queries },
        must = d.must, may = d.may, not = d.not, languages = d.languages.ifEmpty { old.languages }, everyDays = d.everyDays ?: old.everyDays,
        depth = d.depth, untilDate = d.untilDate ?: old.untilDate, untilEvent = d.untilEvent ?: old.untilEvent, opp = d.opp ?: old.opp,
    )

    /** The country the searches for work and funding are made for: the phone's own. */
    private fun country(): String = Locale.getDefault().country

    private companion object {
        const val EVERY_DAYS = 2.0
        const val MAX_QUERIES = 5
        const val TITLE_LETTERS = 40
        const val AI_WAIT_MS = 8_000L
        const val NO_CORRECTION = "I couldn't work out what to change. Try “less about mining” or “weekly”."
    }
}
