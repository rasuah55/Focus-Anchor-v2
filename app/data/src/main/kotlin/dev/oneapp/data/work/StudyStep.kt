package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.Ids
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.ai.StudyDraft
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Level
import dev.oneapp.core.study.Gaps
import dev.oneapp.core.text.Words
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity

/**
 * The night's step "study" (H3.1): a subject that is on and has fewer than 5 new questions gets some from its newest source that has none.
 * AI makes them when it may, else fill-the-gap rules. A sensitive source only ever goes to the rules, on the phone. Cards are added quietly.
 *
 * `status` keeps "study:<source id>": the text AI was asked about, so it is never paid for twice, or [MADE] once questions were saved,
 * so a question that was binned and later erased doesn't come back.
 */
class StudyStep(private val store: Store, private val ai: AiDesk, private val money: MoneyBook, private val sensitivity: Sensitivity) {
    private val db = store.db
    private val status = StatusBook(store.db, store.clock)

    private class Source(val kind: Kind, val id: String, val title: String, val text: String, val at: Long, val sensitive: Boolean) {
        val mark get() = "study:$id"
        val version get() = text.hashCode().toString()
    }

    private class Draft(val question: String, val answer: String, val wrong: List<String>, val explain: String?, val quote: String, val by: WroteBy)

    suspend fun run(context: StepContext) {
        val subjects = rows(Tables.studySubject, "SELECT * FROM study_subject WHERE deletedAt IS NULL AND \"on\" = 1 ORDER BY createdAt, id")
        runAll(subjects.map { subject -> { c: StepContext -> make(subject, c) } }, context)
    }

    private suspend fun make(subject: StudySubject, context: StepContext) {
        if (context.over()) return
        val fresh = rows(Tables.studyCard, "SELECT * FROM study_card WHERE subjectId = ? AND state = 'NEW' AND deletedAt IS NULL", subject.id)
        if (fresh.size >= ENOUGH_NEW) return
        val sources = sources(subject)
        var askAi = mayAsk(context)
        for (source in sources) {
            if (context.over()) return
            // Binned cards count too: what I threw out is not made again.
            if (rows(Tables.studyCard, "SELECT * FROM study_card WHERE fromId = ?", source.id).isNotEmpty()) continue
            val mark = status.get(source.mark)?.detail
            if (mark == MADE) continue
            var drafts = emptyList<Draft>()
            var asked = false
            if (askAi && !source.sensitive && mark != source.version) {
                val answer = ask(source)
                if (answer == null) askAi = false else { drafts = answer; asked = true }
            }
            if (drafts.isEmpty()) drafts = gaps(source, sources)
            if (save(subject, source, drafts)) {
                status.ok(source.mark, MADE)
                return
            }
            // One request a subject a night, whatever came of it.
            if (asked) return
        }
    }

    /** None at TIGHT or NONE. */
    private suspend fun mayAsk(context: StepContext): Boolean {
        val level = money.now().level
        return context.online && level != Level.TIGHT && level != Level.NONE && ai.ready()
    }

    /** Null = nothing was sent or paid for, so this source may be asked about another night. */
    private suspend fun ask(source: Source): List<Draft>? {
        val before = paid()
        // Marked first: a night cut off while waiting has paid already.
        status.ok(source.mark, source.version)
        val label = if (source.kind == Kind.NOTE) "NOTE" else "FINDING"
        val answer = ai.ask(Jobs.studyCards, "$label\n" + AiRequest.outside(1, source.title, source.text), group = "study")
        if (answer == null && paid() == before) {
            status.ok(source.mark)
            return null
        }
        return answer?.cards.orEmpty().mapNotNull { checked(it, source.text) }.take(MOST)
    }

    private suspend fun paid(): Int = rows(Tables.spend, "SELECT * FROM spend WHERE job = ? AND deletedAt IS NULL", Jobs.studyCards.id).size

    /** Kept only when its quote is really there, the four choices differ and nothing is longer than the prompt allows. */
    private fun checked(card: StudyDraft, text: String): Draft? {
        val question = card.question.trim()
        val answer = card.answer.trim()
        val wrong = card.wrong.map { it.trim() }
        val choices = listOf(answer) + wrong
        if (wrong.size != 3 || choices.any { it.isEmpty() } || choices.map { it.lowercase() }.distinct().size != 4) return null
        if (question.isEmpty() || words(question) > QUESTION_WORDS || choices.any { words(it) > ANSWER_WORDS }) return null
        // Links are only ever taken from the input, and none was asked for.
        if ((choices + question + card.explain).any { URL.containsMatchIn(it) }) return null
        if (!AiRequest.quoted(card.quote, text)) return null
        return Draft(question, answer, wrong, shortened(card.explain.trim()), card.quote.trim(), WroteBy.AI)
    }

    /** Whole sentences up to the limit; none when the first is already over it. */
    private fun shortened(explain: String): String? {
        var kept = ""
        for (sentence in Words.sentences(explain)) {
            val next = "$kept $sentence".trim()
            if (words(next) > EXPLAIN_WORDS) break
            kept = next
        }
        return kept.ifEmpty { null }
    }

    /** A sentence at a time, so a long text is left as soon as there are enough. */
    private fun gaps(source: Source, all: List<Source>): List<Draft> {
        // What is sensitive never stands among the choices of a question that isn't.
        val others = (listOf(source) + all.filter { source.sensitive || !it.sensitive }).distinctBy { it.id }.take(OTHERS).map { it.text }
        return Words.sentences(source.text).asSequence().flatMap { Gaps.make(it, others) }.take(MOST)
            .map { Draft(it.question, it.answer, it.wrong, null, it.quote, WroteBy.RULES) }.toList()
    }

    /** True when at least one question went in. The subject and the source are looked at again: either may have changed while AI was asked. */
    private suspend fun save(subject: StudySubject, source: Source, drafts: List<Draft>): Boolean {
        if (drafts.isEmpty()) return false
        var saved = false
        store.quiet {
            if (get(Tables.studySubject, subject.id)?.on != true) return@quiet
            val text = load(source.kind, source.id)?.text ?: return@quiet
            for (draft in drafts.filter { AiRequest.quoted(it.quote, text) }) {
                val id = Ids.from("card|${source.id}|${Words.plain(draft.question)}")
                if (many(Tables.studyCard, "SELECT * FROM study_card WHERE id = ?", id).isNotEmpty()) continue
                put(Tables.studyCard, StudyCard(
                    id = id, subjectId = subject.id, question = draft.question, answer = draft.answer,
                    choices = (draft.wrong + draft.answer).shuffled(), explain = draft.explain, fromKind = source.kind, fromId = source.id,
                    quote = draft.quote, dueAt = now, by = draft.by,
                ))
                saved = true
            }
        }
        return saved
    }

    /** The subject's sources that may be used, newest first. */
    private suspend fun sources(subject: StudySubject): List<Source> {
        val kind = subject.forKind ?: return emptyList()
        val id = subject.forId ?: return emptyList()
        val places = if (kind != Kind.GOAL) listOf(kind to id) else {
            if (store.get(Tables.goal, id) == null) return emptyList()
            rows(Tables.link, "SELECT * FROM link WHERE toId = ? AND role = 'UNDER' AND +state = 'ACTIVE' AND deletedAt IS NULL", id)
                .map { it.fromKind to it.fromId }
        }
        return places.flatMap { (k, i) -> inPlace(k, i) }.distinct().mapNotNull { (k, i) -> load(k, i) }
            .sortedWith(compareByDescending<Source> { it.at }.thenBy { it.id })
    }

    /** What a project or topic holds: the notes in it, and its findings (opened or saved ones of a topic, helping ones of a project). */
    private suspend fun inPlace(kind: Kind, id: String): List<Pair<Kind, String>> {
        val findings = when {
            kind == Kind.TOPIC && store.get(Tables.topic, id) != null -> rows(Tables.finding,
                "SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL AND (openedAt IS NOT NULL OR state IN ('READ', 'USED'))", id).map { it.id }
            kind == Kind.PROJECT && store.get(Tables.project, id) != null -> linked(id, LinkRole.HELPS, Kind.FINDING)
            else -> return emptyList()
        }
        return linked(id, LinkRole.IN, Kind.NOTE).map { Kind.NOTE to it } + findings.map { Kind.FINDING to it }
    }

    private suspend fun linked(to: String, role: LinkRole, from: Kind): List<String> = rows(Tables.link,
        "SELECT * FROM link WHERE toId = ? AND role = ? AND fromKind = ? AND +state = 'ACTIVE' AND deletedAt IS NULL", to, role.name, from.name)
        .map { it.fromId }

    /** Null = binned, dismissed, reported as wrong or without words. */
    private suspend fun load(kind: Kind, id: String): Source? {
        val sensitive = sensitivity.of(kind, id)
        val source = if (kind == Kind.NOTE) {
            store.get(Tables.note, id)?.let { Source(kind, id, "Note", cut(it.text), it.createdAt, sensitive) }
        } else {
            store.get(Tables.finding, id)?.takeIf { it.state != FindingState.DISMISSED && it.reportedAt == null }?.let { f ->
                Source(kind, id, f.title, cut(listOf(f.what, f.body).filter { it.isNotBlank() }.distinct().joinToString("\n")), f.foundAt, sensitive)
            }
        }
        return source?.takeIf { it.text.isNotBlank() }
    }

    /** As little as needed goes out: no addresses, and the start of a long text only. */
    private fun cut(text: String): String {
        val plain = URL.replace(LINK.replace(text.take(CHARS * 2), "$1"), "")
        val end = WORD.findAll(plain).elementAtOrNull(AI_WORDS - 1)?.range?.last?.plus(1) ?: plain.length
        return plain.take(minOf(end, CHARS)).trim()
    }

    private fun words(text: String): Int = WORD.findAll(text).count()

    private suspend fun <T : KeptRow> rows(table: Table<T>, sql: String, vararg args: String): List<T> =
        db.daoOf(table).many(RoomRawQuery(sql) { s -> args.forEachIndexed { i, a -> s.bindText(i + 1, a) } })

    private companion object {
        const val MADE = "made"
        const val ENOUGH_NEW = 5
        const val MOST = 5
        const val OTHERS = 20
        const val AI_WORDS = 1_500
        const val CHARS = 12_000
        const val QUESTION_WORDS = 25
        const val ANSWER_WORDS = 20
        const val EXPLAIN_WORDS = 25
        val WORD = Regex("""\S+""")
        val LINK = Regex("""!?\[([^\]\n]*)]\([^)\n]*\)""")
        val URL = Regex("""(?i)\b(?:https?://|www\.)\S*[^\s.,;:!?)\]]""")
    }
}
