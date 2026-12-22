package dev.oneapp.data.action

import androidx.room.withTransaction
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store

/**
 * The assistant's own actions (S1.5): answering what waits for a yes. [run] runs the action a yes stands for, through the one door,
 * so that action keeps its own log line and undo. Other parts (S3, U1, settings) are added later.
 */
class AppActions(private val run: suspend (Action, By, String?) -> Outcome) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.AnswerAsk -> answer(action, ctx)
        else -> null
    }

    private suspend fun answer(a: Action.AnswerAsk, ctx: Ctx): Outcome = ctx.store.db.withTransaction {
        if (a.yes) yes(a, ctx) else no(a, ctx)
    }

    /** Each yes runs its action. A refused one (CantDo) fades its question, and its message is the line. */
    private suspend fun yes(a: Action.AnswerAsk, ctx: Ctx): Outcome {
        val store = ctx.store
        val lines = mutableListOf<String>()
        var logId: String? = null
        for (id in a.askIds) {
            val ask = store.get(Tables.ask, id)
            val link = if (ask == null) store.get(Tables.link, id)?.takeIf { it.role == LinkRole.HELPS } else null
            if (ask == null && link == null) { lines += "That question is gone."; continue }
            val open = if (ask != null) ask.state == AskState.WAITING || ask.state == AskState.HELD else link!!.state == LinkState.SUGGESTED
            if (!open) { lines += "Already answered"; continue }
            val action = if (ask != null) RowJson.decodeFromString(Action.serializer(), ask.action) else Action.LinkFinding(link!!.fromId, listOf(link.toId))
            try {
                val out = run.invoke(action, ctx.by, ctx.why)
                // A link becomes ACTIVE in its own action (LinkFinding), so it is logged there; only an ask is marked here.
                if (ask != null) store.quiet { put(Tables.ask, ask.copy(state = AskState.YES, decidedAt = now)) }
                lines += out.line
                logId = out.logId ?: logId
            } catch (e: CantDo) {
                // Links can't change quietly, so a refused one is faded through the log, with the reason as its line.
                if (ask != null) store.quiet { put(Tables.ask, ask.copy(state = AskState.FADED)) }
                else store.write(ctx.by, action, ctx.why) { did = e.message.orEmpty(); put(Tables.link, link!!.copy(state = LinkState.FADED)) }
                lines += e.message.orEmpty()
            }
        }
        return Outcome(lines.joinToString("\n"), logId)
    }

    /** No to several at once reads as "Let 2 questions fade". */
    private suspend fun no(a: Action.AnswerAsk, ctx: Ctx): Outcome {
        val store = ctx.store
        val asks = a.askIds.mapNotNull { store.get(Tables.ask, it) }.filter { it.state == AskState.WAITING || it.state == AskState.HELD }
        val links = a.askIds.filter { store.get(Tables.ask, it) == null }.mapNotNull { store.get(Tables.link, it) }
            .filter { it.role == LinkRole.HELPS && it.state == LinkState.SUGGESTED }
        val count = asks.size + links.size
        if (count == 0) return Outcome("Already answered")
        val line = when {
            count > 1 -> "Let $count questions fade"
            asks.size == 1 -> "Said no: ${asks.single().title}"
            else -> "Said no to a link"
        }
        val logId = store.write(ctx.by, a, ctx.why) {
            did = line
            asks.singleOrNull()?.let { about = Kind.ASK to it.id }
            for (ask in asks) put(Tables.ask, ask.copy(state = AskState.NO, decidedAt = now))
            for (link in links) put(Tables.link, link.copy(state = LinkState.DECLINED, decidedAt = now))
        }
        return Outcome(line, logId)
    }
}

/**
 * The night's "waiting" step. An open question fades once its time is up (ask.fadeDays after it was asked). A question held by a sleeping
 * project never fades; when that project is awake again it returns to waiting, with a new time. Only ask rows change; links are the projects area's.
 */
suspend fun fadeQuestions(store: Store, settings: SettingsBook) {
    val days = settings.get(Settings.askFadeDays)
    store.quiet {
        val asks = many(Tables.ask, "SELECT * FROM ask WHERE deletedAt IS NULL AND state IN ('WAITING', 'HELD')")
        for (ask in asks) {
            if (ask.state == AskState.WAITING && ask.fadesAt <= now) put(Tables.ask, ask.copy(state = AskState.FADED))
            val heldBy = ask.heldBy
            if (ask.state == AskState.HELD && heldBy != null && get(Tables.project, heldBy)?.state == ProjectState.ACTIVE) {
                put(Tables.ask, ask.copy(state = AskState.WAITING, heldBy = null, fadesAt = now + days * DAY_MS))
            }
        }
    }
}
