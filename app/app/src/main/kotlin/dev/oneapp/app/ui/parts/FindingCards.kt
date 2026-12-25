package dev.oneapp.app.ui.parts

import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.opps.OppItem
import dev.oneapp.core.Ids
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.*
import dev.oneapp.core.research.First
import dev.oneapp.core.research.Trust
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A finding's card ready to draw, with what its taps need. urls = a source's address by the number the card gives it. */
data class CardView(
    val card: FindingCardState,
    val urls: Map<Int, String> = emptyMap(),
    val issuePage: String? = null,          // the newsletter it came in, for "Whole issue"
    val projectId: String? = null,          // the project the waiting link suggests
    val original: Pair<String, String>? = null,     // the title and words as they were found, when not in English
    val today: LocalDate,                   // for the days of "Remind me"
    val projects: List<Pair<String, String>> = emptyList(),    // id and name, for "Link to a project"
    val pages: Map<Int, Pair<String, String>> = emptyMap(),    // by number: the id of the source's page, and its site
    val asleep: List<Pair<String, String>> = emptyList(),      // the sleeping ones, folded there
    val opp: OppItem? = null,               // an opportunity is drawn as its own card instead
)

private const val SOON_DAYS = 3L
private const val WRITTEN_AGAIN = "Written again on "
private val LANGUAGES = mapOf("ja" to "Japanese", "hi" to "Hindi", "zh" to "Chinese", "ko" to "Korean", "de" to "German", "fr" to "French", "es" to "Spanish")

/** The one way a finding becomes a card, the same on every screen: it reads what is stored and makes the words. */
suspend fun findingCard(graph: AppGraph, f: Finding, online: Boolean): CardView {
    val now = graph.clock.now()
    val zone = graph.clock.zone()
    fun age(at: Long?) = ageWords(at ?: f.foundAt, now, zone)
    val sources = graph.db.findingQueries().sourcesOf(f.id).first()
    val rows = sources.mapNotNull { it.sourceId }.distinct().mapNotNull { graph.store.get(Tables.source, it) }.associateBy { it.id }
    val best = sources.maxOfOrNull { it.trust } ?: f.trust
    val lessTrusted = Trust.highlighted(best, f.confirms, graph.settings.get(Settings.trustHighlight))
    val main = sources.firstOrNull { it.role == SourceRole.MAIN } ?: sources.firstOrNull()
    val suggested = graph.db.waitingQueries().links().first()
        .filter { it.fromKind == Kind.FINDING && it.fromId == f.id }.maxByOrNull { it.score ?: 0.0 }
    val project = suggested?.let { graph.store.get(Tables.project, it.toId) }
    val issue = graph.db.item().many(RoomRawQuery("SELECT * FROM item WHERE findingId = ? AND transcriptUrl LIKE 'mail:%' LIMIT 1") { it.bindText(1, f.id) })
        .firstOrNull()?.transcriptUrl?.let { Ids.from("page|mail|" + it.removePrefix("mail:")) }
    val foreign = f.language.substringBefore('-').takeIf { it != "en" && it.isNotBlank() }
    val (body, rewritten) = split(f.body)
    val days = f.deadline?.let { runCatching { graph.clock.today().until(LocalDate.parse(it), ChronoUnit.DAYS) }.getOrNull() }
    val lines = sources.map { s ->
        val row = s.sourceId?.let { rows[it] }
        val known = First.known[Trust.bare(s.site)]
        val tags = buildList {
            if (s.role == SourceRole.DISCUSSION) add(CardTag("Discussion"))
            if (lessTrusted) add(CardTag("Less trusted", "Nobody else has reported this yet."))
            if (s.paywall) add(CardTag("Behind a paywall", "I only used what's free to read."))
            if (row?.stateRun == true || known?.stateRun == true) add(CardTag("State-run", "Run or paid for by a government."))
            (row?.paidBy ?: known?.paidBy)?.let { add(CardTag("Paid for by $it")) }
        }
        SourceLine(s.position, s.site, s.trustWhy.ifBlank { "Not judged yet" }, age(s.publishedAt), s.trust, s.publishedAt, tags, lessTrusted)
    }
    val site = main?.site ?: f.url?.let { Urls.site(it) }
    val linked = graph.db.link().many(RoomRawQuery("SELECT * FROM link WHERE fromId = ? AND toKind = 'PROJECT' AND state != 'DECLINED' AND deletedAt IS NULL") { it.bindText(1, f.id) })
    val sensitive = f.topicId?.let { graph.store.get(Tables.topic, it) }?.sensitive == true ||
        linked.any { graph.store.get(Tables.project, it.toId)?.sensitive == true }
    val media = f.kind == FindingKind.VIDEO || f.kind == FindingKind.EPISODE
    // "read" or "none" once a transcript was looked for.
    val transcript = if (media) graph.status.get("long:${f.id}")?.detail else null
    val card = FindingCardState(
        id = f.id, title = f.title, what = f.what, sensitive = sensitive,
        muted = listOfNotNull(site?.takeIf { it.isNotBlank() }, age(f.publishedAt), f.whyMe?.trimEnd('.')).joinToString(" · "),
        sources = lines,
        tags = listOfNotNull(foreign?.takeIf { f.by != WroteBy.AI }?.let { CardTag("In " + (LANGUAGES[it] ?: "another language")) }),
        deadline = f.deadline?.takeIf { days != null && days >= 0 }?.let { "Closes " + Shorten.dayWords(it, graph.clock.today()) },
        deadlineSoon = days != null && days in 0..SOON_DAYS,
        waiting = project?.let { Waiting("Might help ${it.title}", suggested.why) },
        unclear = f.unclear,
        body = pieces(body, f.facts),
        worthTime = f.worthTime,
        minutes = f.seconds?.let { "${maxOf(1, (it + 30) / 60)} min" },
        byAi = f.by == WroteBy.AI,
        checkWhy = main?.takeIf { lessTrusted }?.let { "${it.trustWhy.trimEnd('.')}. Nobody else has reported this yet." },
        url = f.url,
        online = online,
        saved = f.state == FindingState.USED,
        original = foreign?.takeIf { f.by == WroteBy.AI }?.let { "Original (${LANGUAGES[it] ?: "another language"})" },
        rewritten = rewritten,
        channel = issue != null,
        cameBack = f.cameBack > 0,
        lines = graph.db.findingQueries().linesOn(f.id).first(),
        readForMe = media && transcript == null && graph.longReader.canBeHad(f),
        going = when {
            !media || transcript == "read" -> null
            transcript == "none" -> "No transcript for this one. Going by its description."
            else -> "Going by its description."
        },
    )
    return CardView(
        card, sources.associate { it.position to it.url }, issue, project?.id,
        foreign?.let { (main?.title ?: f.title) to main?.excerpt.orEmpty() }, graph.clock.today(),
        // A site only a search brought has no source yet: its page makes the row.
        pages = sources.mapIndexed { i, s -> i + 1 to ((s.sourceId?.takeIf { it in rows } ?: Ids.from("site|${s.site}")) to s.site) }.toMap(),
    )
}

/** The body without the line a second writing left at its end (R3.2), and that line. */
private fun split(body: String): Pair<String, Rewritten?> {
    val at = body.lastIndexOf(WRITTEN_AGAIN)
    if (at < 0) return body to null
    val line = body.substring(at + WRITTEN_AGAIN.length)
    return body.substring(0, at).trim() to Rewritten(line.substringBefore('.'), line.substringAfter("Before: ", ""))
}

/** The body sentence by sentence; the sentence that says a fact carries its source's number. */
private fun pieces(body: String, facts: List<Fact>): List<BodyPiece> {
    val left = facts.toMutableList()
    return body.split("\n\n").map { it.trim().removePrefix(">").trimStart('#', ' ') }.filter { it.isNotBlank() }.flatMapIndexed { n, paragraph ->
        Words.sentences(paragraph).mapIndexed { i, sentence ->
            val fact = left.firstOrNull { sentence.contains(it.text.trimEnd('.')) || sentence.contains(it.quote.trimEnd('.')) }
            fact?.let { left.remove(it) }
            val text = if (n > 0 && i == 0) "\n$sentence" else sentence
            BodyPiece(text, fact?.source, fact?.guess == true, fact?.quote)
        }
    }
}
