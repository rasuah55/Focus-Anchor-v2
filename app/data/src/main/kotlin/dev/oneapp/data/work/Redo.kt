package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.Ids
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.dayOf
import dev.oneapp.core.feeds.PageText
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.research.CardRules
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Writes a reported card again (R3.2): the pages are read again (the stored text when that fails) and another provider writes it, or the quotes alone
 * stand. The old words follow in a last paragraph. After a second report it is the quotes alone, and AI is not asked.
 */
class Redo(private val store: Store, private val ai: AiDesk, private val http: Http) {
    private val clock get() = store.clock
    private val status = StatusBook(store.db, clock)

    /** Once per report: run again for the same one, or for a card that is gone or not reported, it does nothing. */
    suspend fun redo(findingId: String) {
        val f = store.get(Tables.finding, findingId) ?: return
        val report = f.reportedAt?.toString() ?: return
        val before = status.get("redo:$findingId")?.detail
        if (before == report) return
        val sources = store.db.daoOf(Tables.findingSource).many(RoomRawQuery(
            "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position") { it.bindText(1, findingId) })
        val texts = sources.map { listOfNotNull(it.excerpt, textOf(it)).joinToString(" ") }
        val written = if (before == null) byAi(f, sources, texts) else null
        val card = written ?: CardRules.quotesOnly(f, texts).copy(by = WroteBy.RULES)
        val line = "Written again on ${clock.today().format(DAY)}. Before: ${f.what}"
        store.quiet {
            val now = get(Tables.finding, findingId) ?: return@quiet
            put(Tables.finding, now.copy(
                title = card.title, what = card.what, whyMe = card.whyMe, unclear = card.unclear, facts = card.facts, by = card.by,
                body = listOf(card.body.trim(), line).filter { it.isNotEmpty() }.joinToString("\\n\\n"), keep = card.keep,
            ))
        }
        status.ok("redo:$findingId", report)
    }

    /** Another provider's card, when it passes the checks. */
    private suspend fun byAi(f: Finding, sources: List<FindingSource>, texts: List<String>): Finding? {
        if (sources.isEmpty()) return null
        val topic = f.topicId?.let { store.get(Tables.topic, it) }
        val input = buildString {
            appendLine("TOPIC")
            appendLine(topic?.title ?: "Sources I follow")
            appendLine("FINDING 1")
            texts.forEachIndexed { i, text -> appendLine(AiRequest.outside(i + 1, sources[i].title, text.take(8_000))) }
        }
        val answer = ai.ask(Jobs.writeCard, input, group = "redo:${f.id}", sensitive = Sensitivity(store.db).of(Kind.FINDING, f.id),
            notProvider = ai.providerFor(f.topicId ?: "cards", f.foundAt)) ?: return null
        val draft = answer.cards.firstOrNull { it.n == 1 } ?: return null
        return CardRules.checked(draft, f.copy(by = WroteBy.RULES), texts, clock.dayOf(f.foundAt), topic).takeIf { it.by == WroteBy.AI }
    }

    /** The page read again; the stored text when it can't be, and for a page behind a paywall or a newsletter's. */
    private suspend fun textOf(source: FindingSource): String? {
        val stored = store.get(Tables.page, Ids.from("page|" + source.canonicalUrl))?.text
        if (source.paywall || !source.url.startsWith("http")) return stored
        return try {
            val got = http.get(source.url)
            if (got.ok) PageText.of(got.text, got.url, clock).text?.ifBlank { null } ?: stored else stored
        } catch (e: IOException) {
            stored
        } catch (e: IllegalArgumentException) {
            stored
        }
    }

    private companion object {
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    }
}
