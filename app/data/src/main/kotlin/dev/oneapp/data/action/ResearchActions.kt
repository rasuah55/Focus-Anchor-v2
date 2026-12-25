package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.SourceSuggest
import dev.oneapp.core.model.*
import dev.oneapp.core.research.LookWords
import dev.oneapp.data.StatusBook
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.research.PlanByRules
import dev.oneapp.core.research.Trust
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import kotlinx.coroutines.flow.Flow

/** What the research handler asks of the research work: a dig, a look, a one-off question, a rewrite. PK-R18 gives the real one in AppGraph. */
interface ResearchStarter {
    fun dig(kind: Kind, id: String)
    fun check(topicId: String?)
    fun once(topicId: String, dig: Boolean)
    fun redo(findingId: String)
    fun running(): Flow<Set<String>>
}

/**
 * The research actions of areas/research.md: digging, one-off questions, looking now, reporting a card and judging a source (R1.2, R3.2, R4.2).
 * The work itself is started through [starter]; each action writes its line first, so it is in the log whether or not the work ran.
 */
class ResearchActions(private val starter: ResearchStarter) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.DigDeeper -> dig(action, ctx)
        is Action.LookUpOnce -> lookUpOnce(action, ctx)
        is Action.CheckNow -> checkNow(action, ctx)
        is Action.ReportFinding -> report(action, ctx)
        is Action.JudgeSource -> judge(action, ctx)
        else -> null
    }

    private suspend fun dig(a: Action.DigDeeper, ctx: Ctx): Outcome {
        val name = when (a.kind) {
            Kind.TOPIC -> ctx.store.get(Tables.topic, a.id)?.let { if (it.kind == TopicKind.QUESTION) "your question" else it.plan.must.firstOrNull() ?: it.title }
            Kind.CHAT_TURN -> ctx.store.get(Tables.chatTurn, a.id)?.let { "your question" }
            Kind.FINDING -> ctx.store.get(Tables.finding, a.id)?.title
            else -> null
        } ?: throw CantDo("That's gone.")
        val line = "Started digging into $name"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = a.kind to a.id; undo = Undo.NEVER
        }
        starter.dig(a.kind, a.id)
        return Outcome(line, log, listOf(a.id))
    }

    private suspend fun lookUpOnce(a: Action.LookUpOnce, ctx: Ctx): Outcome {
        if (Outgoing.check(a.question) == null) throw CantDo("I can't send that to a search. Try fewer words, without names or numbers.")
        val id = Ids.from("question|" + Words.plain(a.question))
        val now = ctx.store.clock.now()
        val planned = PlanByRules.plan(a.question, emptyList(), country = "", today = ctx.store.clock.today())
        val line = "Looking up: ${a.question.trim().trimEnd('?', '.', '!')}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            // Asked before: the same topic, and nothing more is written.
            if (get(Tables.topic, id) != null) return@write
            did = line; undo = Undo.NEVER
            put(Tables.topic, Topic(
                id = id, kind = TopicKind.QUESTION, title = planned.title, sentence = a.question, plan = planned.plan,
                state = TopicState.ACTIVE, stateBy = ctx.by, stateSince = now, nextCheckAt = now, createdAt = now, updatedAt = now,
            ))
        }
        if (log != null) starter.once(id, a.dig)
        return Outcome(line, log, listOf(id))
    }

    private suspend fun checkNow(a: Action.CheckNow, ctx: Ctx): Outcome {
        val topic = a.topicId?.let { ctx.store.get(Tables.topic, it) ?: throw CantDo("That's gone.") }
        val line = "Looking for news about ${topic?.title ?: "everything I follow"}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = topic?.let { Kind.TOPIC to it.id }; undo = Undo.NEVER
        }
        StatusBook(ctx.store.db, ctx.store.clock).ok(LookWords.ID, LookWords.row(a.topicId, LookWords.RUNNING))
        starter.check(a.topicId)
        return Outcome(line, log, listOfNotNull(a.topicId))
    }

    private suspend fun report(a: Action.ReportFinding, ctx: Ctx): Outcome {
        val f = ctx.store.get(Tables.finding, a.findingId) ?: throw CantDo("That's gone.")
        val line = "You reported a card"
        // My words about what is wrong go only to the log.
        val log = ctx.store.write(ctx.by, a, a.whatIsWrong) {
            did = line; about = Kind.FINDING to f.id; undo = Undo.NEVER
            put(Tables.finding, f.copy(reportedAt = now))
            signal(SignalKind.REPORTED, Kind.FINDING to f.id, topicId = f.topicId)
        }
        starter.redo(f.id)
        return Outcome(line, log, listOf(f.id))
    }

    private suspend fun judge(a: Action.JudgeSource, ctx: Ctx): Outcome {
        val s = ctx.store.get(Tables.source, a.sourceId) ?: throw CantDo("That source is gone.")
        val line = when (a.rule) {
            SourceRule.BLOCK -> "Blocked ${s.title}"
            SourceRule.TRUST -> "Trusting ${s.title}"
            SourceRule.NONE -> "${s.title} is judged as usual again"
        }
        val domain = Trust.bare(s.home ?: s.address)
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.SOURCE to s.id
            put(Tables.source, s.copy(myRule = a.rule, trustBy = By.ME))
            if (a.rule == SourceRule.BLOCK) {
                // What is unread from that site alone is set aside; what I already read, or another site also has, stays.
                fun from(url: String) = Urls.site(url).let { it == domain || it.endsWith(".$domain") }
                // Blocking one channel or author of a house of many sets aside only what that one brought.
                val oneOfMany = s.kind != SourceKind.SITE && SourceSuggest.manyAuthors(domain)
                for (f in many(Tables.finding, "SELECT * FROM finding WHERE deletedAt IS NULL AND state = 'NEW'")) {
                    val rows = many(Tables.findingSource, "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL", f.id)
                    val all = rows.map { it.url }.ifEmpty { listOfNotNull(f.url) }
                    val theirs = if (oneOfMany) rows.isNotEmpty() && rows.all { it.sourceId == s.id } else all.isNotEmpty() && all.all(::from)
                    if (theirs) put(Tables.finding, f.copy(state = FindingState.DISMISSED))
                }
            }
        }
        return Outcome(line, log, listOf(s.id))
    }
}
