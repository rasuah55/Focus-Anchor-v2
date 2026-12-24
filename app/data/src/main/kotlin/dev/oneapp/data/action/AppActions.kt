package dev.oneapp.data.action

import androidx.room.withTransaction
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity

/**
 * The assistant's own actions (S1.5): answering what waits for a yes. [run] runs the action a yes stands for, through the one door,
 * so that action keeps its own log line and undo. Other parts (S3, U1, settings) are added later.
 */
class AppActions(private val run: suspend (Action, By, String?) -> Outcome) : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.AnswerAsk -> answer(action, ctx)
        is Action.SaveAnswer -> saveAnswer(action, ctx)
        else -> null
    }

    /** Keeps an answer as a note of its own. Saving it again gives the same note; the note is sensitive when the answer is. */
    private suspend fun saveAnswer(a: Action.SaveAnswer, ctx: Ctx): Outcome {
        val store = ctx.store
        val turn = store.get(Tables.chatTurn, a.chatTurnId) ?: throw CantDo("That answer is gone.")
        val id = Ids.from("answer|${turn.id}")
        if (store.get(Tables.note, id) != null) return Outcome("Already saved as a note")
        // One in the bin comes back as I left it, not written over.
        val binned = store.any(Tables.note, id)
        val sensitive = Sensitivity(store.db).of(Kind.CHAT_TURN, turn.id)
        val text = listOf(turn.question, turn.answer, turn.sources.joinToString("\n") { "From: ${it.title}" })
            .filter { it.isNotBlank() }.joinToString("\n\n")
        val line = "Saved an answer as a note"
        val logId = store.write(ctx.by, a, ctx.why) {
            did = line
            about = Kind.CHAT_TURN to turn.id
            if (binned != null) unbin(Tables.note, binned)
            else put(Tables.note, Note(id = id, text = text, origin = NoteOrigin.ANSWER, sensitive = sensitive, createdAt = now, updatedAt = now))
            put(Tables.chatTurn, turn.copy(noteId = id))
        }
        return Outcome(line, logId)
    }

    private suspend fun answer(a: Action.AnswerAsk, ctx: Ctx): Outcome = if (a.yes) yes(a, ctx) else no(a, ctx)

    /**
     * Each yes runs its action, one transaction for each, so a second tap finds it answered. A refused one (CantDo) takes what it had
     * started back with it, so the question is faded in a transaction of its own, and the refusal is the line.
     */
    private suspend fun yes(a: Action.AnswerAsk, ctx: Ctx): Outcome {
        val lines = mutableListOf<String>()
        var logId: String? = null
        for (id in a.askIds) {
            try {
                val out = ctx.store.db.withTransaction { yesTo(id, ctx) }
                lines += out.line
                logId = out.logId ?: logId
            } catch (e: CantDo) {
                ctx.store.db.withTransaction { fade(id, a, ctx, e.message.orEmpty()) }
                lines += e.message.orEmpty()
            }
        }
        return Outcome(lines.joinToString("\n"), logId)
    }

    private suspend fun yesTo(id: String, ctx: Ctx): Outcome {
        val store = ctx.store
        val ask = store.get(Tables.ask, id)
        if (ask != null) {
            if (ask.state != AskState.WAITING && ask.state != AskState.HELD) return Outcome("Already answered")
            // What the in-app AI asked to do is done as the AI, so the log says who.
            val by = if (ask.kind == AskKind.AI_CHECK) By.AI else ctx.by
            val out = run(RowJson.decodeFromString(Action.serializer(), ask.action), by, ctx.why)
            store.quiet { put(Tables.ask, ask.copy(state = AskState.YES, decidedAt = now)) }
            return out
        }
        val link = suggestion(store, id) ?: return Outcome("That question is gone.")
        // The link turns ACTIVE in LinkFinding itself, so it is logged and undone there.
        return if (link.state != LinkState.SUGGESTED) Outcome("Already answered") else run(Action.LinkFinding(link.fromId, listOf(link.toId)), ctx.by, ctx.why)
    }

    private suspend fun fade(id: String, a: Action.AnswerAsk, ctx: Ctx, why: String) {
        val store = ctx.store
        store.get(Tables.ask, id)?.let { ask -> store.quiet { put(Tables.ask, ask.copy(state = AskState.FADED)) } }
        // Links can't change quietly, so a refused one fades through the log.
        suggestion(store, id)?.let { link -> store.write(ctx.by, a, ctx.why) { did = why; put(Tables.link, link.copy(state = LinkState.FADED)) } }
    }

    private suspend fun suggestion(store: Store, id: String): Link? = store.get(Tables.link, id)?.takeIf { it.role == LinkRole.HELPS }

    private suspend fun no(a: Action.AnswerAsk, ctx: Ctx): Outcome = ctx.store.db.withTransaction {
        val store = ctx.store
        val asks = a.askIds.mapNotNull { store.get(Tables.ask, it) }.filter { it.state == AskState.WAITING || it.state == AskState.HELD }
        val links = a.askIds.mapNotNull { suggestion(store, it) }.filter { it.state == LinkState.SUGGESTED }
        val count = asks.size + links.size
        if (count == 0) return@withTransaction Outcome("Already answered")
        // A link has no title of its own: it goes by the finding it is about.
        val title = asks.singleOrNull()?.title ?: links.singleOrNull()?.let { store.get(Tables.finding, it.fromId)?.title ?: "a link" }
        val line = if (count == 1) "Said no: $title" else "Said no to $count questions"
        val logId = store.write(ctx.by, a, ctx.why) {
            did = line
            asks.singleOrNull()?.let { about = Kind.ASK to it.id }
            for (ask in asks) put(Tables.ask, ask.copy(state = AskState.NO, decidedAt = now))
            for (link in links) put(Tables.link, link.copy(state = LinkState.DECLINED, decidedAt = now))
        }
        Outcome(line, logId)
    }
}

/**
 * The night's "waiting" step. An open question fades once its time is up (ask.fadeDays after it was asked), in one line of the log that
 * Undo takes back. A question held by a sleeping project never fades; when that project is awake again it returns to waiting, with a new
 * time. Only ask rows change; links are the projects area's.
 */
suspend fun fadeQuestions(store: Store, settings: SettingsBook) = store.db.withTransaction {
    val days = settings.get(Settings.askFadeDays)
    val due = mutableListOf<String>()
    store.quiet {
        for (ask in many(Tables.ask, "SELECT * FROM ask WHERE deletedAt IS NULL AND state IN ('WAITING', 'HELD')")) {
            val again = now + days * DAY_MS
            if (ask.state == AskState.WAITING && ask.fadesAt <= now) {
                due += ask.id
                put(Tables.ask, ask.copy(fadesAt = again))        // so that one brought back by Undo has its time again
            }
            val heldBy = ask.heldBy
            if (ask.state == AskState.HELD && heldBy != null && get(Tables.project, heldBy)?.state == ProjectState.ACTIVE) {
                put(Tables.ask, ask.copy(state = AskState.WAITING, heldBy = null, fadesAt = again))
            }
        }
    }
    if (due.isNotEmpty()) {
        store.write(By.APP, Action.AnswerAsk(due, yes = false)) {
            did = "Let ${due.size} ${if (due.size == 1) "question" else "questions"} fade"
            for (id in due) get(Tables.ask, id)?.let { put(Tables.ask, it.copy(state = AskState.FADED)) }
        }
    }
}
