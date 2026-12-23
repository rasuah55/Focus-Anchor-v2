package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.Ids
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.ai.Reply
import dev.oneapp.core.assistant.Passage
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.KnownHit
import dev.oneapp.core.projects.Known
import dev.oneapp.core.text.Words
import dev.oneapp.data.query.SearchBook
import dev.oneapp.data.query.Sensitivity
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Where an answer stands: AskSensitive = nothing was sent yet, a sensitive thing is in it; Shown = kept as this chat turn. */
sealed interface AnswerState {
    data object AskSensitive : AnswerState
    data class Shown(val turnId: String) : AnswerState
}

/**
 * Answers a question from my own things first, and keeps the answer as a chat turn. Only the most useful things go to AI, and nothing else leaves the phone.
 * allowSensitive: null = not asked yet, true = "Go ahead", false = "Leave it".
 */
class Answers(private val store: Store, private val search: SearchBook, private val desk: AiDesk, private val sensitivity: Sensitivity) {
    private val clock = store.clock

    suspend fun answer(line: String, here: Pair<Kind, String>?, allowSensitive: Boolean?): AnswerState {
        val hits = ordered(line, search.find(line)).take(MAX_HITS)
        val flags = hits.map { sensitivity.of(it.kind, it.refId) }
        val hereSensitive = here?.let { sensitivity.of(it.first, it.second) } == true
        if ((flags.any { it } || hereSensitive) && allowSensitive == null) return AnswerState.AskSensitive

        // Go ahead sends the one best sensitive thing and nothing else; Leave it sends the rest without the sensitive ones.
        val bestSensitive = hits.zip(flags).firstOrNull { it.second }?.first
        val goAhead = allowSensitive == true && (bestSensitive != null || hereSensitive)
        val sendHits: List<SearchEntry>
        val sendHere: Boolean
        if (goAhead) {
            sendHits = listOfNotNull(bestSensitive)
            sendHere = bestSensitive == null
        } else {
            sendHits = hits.zip(flags).filter { !it.second }.map { it.first }
            sendHere = here != null && !hereSensitive
        }

        val reply = if (sendHits.isEmpty()) null else askAi(line, here.takeIf { sendHere }, sendHits, goAhead)
        val used = reply?.used?.mapNotNull { sendHits.getOrNull(it - 1) } ?: sendHits.take(MAX_PASSAGES)
        val answer = when {
            sendHits.isEmpty() -> NOTHING
            reply != null -> reply.say
            else -> passages(line, sendHits)
        }
        val offerWeb = sendHits.isEmpty() || reply?.findMore != null
        val known = if (offerWeb) known(line) else emptyList()
        val sources = (used.map { AnswerSource(title = it.title, kind = it.kind, id = it.refId) } +
            known.map { AnswerSource(title = it.title, kind = it.kind, id = it.id) }).distinctBy { it.id }
        val turn = ChatTurn(id = Ids.new(), askedAt = clock.now(), question = line, answer = answer, sources = sources,
            aboutKind = here?.first, aboutId = here?.second, by = if (reply != null) WroteBy.AI else WroteBy.RULES)
        store.quiet { put(Tables.chatTurn, turn) }
        return AnswerState.Shown(turn.id)
    }

    /** The answer from AI, or null when there is none (no key, no money, no answer): the caller then keeps the passages. */
    private suspend fun askAi(line: String, here: Pair<Kind, String>?, hits: List<SearchEntry>, sensitive: Boolean): Reply? {
        val found = hits.mapIndexed { i, hit -> found(i + 1, hit) }.joinToString("\n\n")
        val input = "LINE\n$line\n\nHERE\n${here?.let { "${it.first} ${it.second}" } ?: "nothing"}\n\nFOUND\n$found"
        return desk.ask(Jobs.answer, input, GROUP, sensitive)
    }

    /** One numbered thing for AI. Text from outside is marked as such, so that it can't pass for an instruction. */
    private suspend fun found(n: Int, hit: SearchEntry): String {
        val text = Passage.first(hit.body.ifBlank { hit.title }, MAX_WORDS)
        return if (outside(hit)) AiRequest.outside(n, hit.title, text) else "$n. ${hit.title}\n$text"
    }

    /** Findings, pages and notes shared or sent from the desktop come from outside. */
    private suspend fun outside(hit: SearchEntry): Boolean = when (hit.kind) {
        Kind.FINDING, Kind.PAGE -> true
        Kind.NOTE -> store.get(Tables.note, hit.refId)?.origin in OUTSIDE_NOTES
        else -> false
    }

    /** Without AI: a passage per thing, the best sentence in bold and its source under it. A decision reads as "You chose …, on …". */
    private suspend fun passages(line: String, hits: List<SearchEntry>): String {
        val words = Words.of(line).toSet()
        val parts = mutableListOf<String>()
        if (asksAboutDecisions(line) && hits.none { it.kind == Kind.DECISION }) parts += NO_DECISIONS
        hits.take(MAX_PASSAGES).forEach { hit ->
            val sentence = if (hit.kind == Kind.DECISION) "You chose ${hit.title}, on ${DAY.format(clock.dayOf(hit.at))}." else Passage.best(hit.body.ifBlank { hit.title }, words)
            parts += "**$sentence**\nFrom: ${hit.title}"
        }
        return parts.joinToString("\n\n")
    }

    /** Decisions first when the question asks about them, the ones still standing before the replaced ones. */
    private suspend fun ordered(line: String, hits: List<SearchEntry>): List<SearchEntry> {
        if (!asksAboutDecisions(line)) return hits
        val replaced = hits.filter { it.kind == Kind.DECISION }.map { it to (store.get(Tables.decision, it.refId)?.state == DecisionState.REPLACED) }
        return replaced.sortedBy { it.second }.map { it.first } + hits.filter { it.kind != Kind.DECISION }
    }

    private fun asksAboutDecisions(line: String) = Words.all(line).any { it in DECISION_WORDS }

    /** What the app already knows about the question, shown before a web look. */
    private suspend fun known(line: String): List<KnownHit> {
        val findings = store.db.daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding WHERE deletedAt IS NULL"))
        val pages = store.db.daoOf(Tables.page).many(RoomRawQuery("SELECT * FROM page WHERE deletedAt IS NULL"))
        return Known.known(line, findings, pages, clock.now())
    }

    private companion object {
        const val MAX_HITS = 12
        const val MAX_PASSAGES = 5
        const val MAX_WORDS = 300
        const val GROUP = "answer"
        const val NOTHING = "Nothing of yours answers this."
        const val NO_DECISIONS = "No decisions written yet."
        val DECISION_WORDS = setOf("decide", "decided", "decision", "choose", "chose", "chosen")
        val OUTSIDE_NOTES = setOf(NoteOrigin.SHARED, NoteOrigin.DESKTOP)
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    }
}
