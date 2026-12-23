package dev.oneapp.data

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.feeds.Videos
import dev.oneapp.core.model.Fact
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.WroteBy
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.today
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import dev.oneapp.data.query.Sensitivity
import java.io.IOException
import java.net.URI

/**
 * Reads a long video for one finding (I7.2): its length, and its transcript when relevance + importance is 0.9 or more, or when I asked.
 * With a transcript, AI gives the main points and the worth; without AI, the rules pick the sentences. A block rests its host for a day.
 */
class LongReader(private val store: Store, private val http: Http, private val ai: AiDesk, private val rests: RestBook) {
    private val clock: AppClock get() = store.clock
    private val sensitivity = Sensitivity(store.db)

    /** asked = I tapped **Read it for me**. Does nothing for a finding that is gone or is not a YouTube video. */
    suspend fun read(findingId: String, asked: Boolean) {
        val row = store.get(Tables.finding, findingId) ?: return
        val videoId = videoId(row.url)
        val length = if (row.seconds == null && videoId != null) online { lengthOf(videoId) } else null
        val wanted = asked || row.relevance + row.importance >= WHOLE_FROM
        val text = if (wanted && videoId != null) online { Videos.captions(http, videoId) }?.let(::cut) else null
        val reading = text?.let { reading(row, it) }
        store.quiet {
            val now = get(Tables.finding, findingId) ?: return@quiet
            val next = if (reading == null || text == null) {
                now.copy(seconds = now.seconds ?: length)
            } else {
                now.copy(
                    seconds = now.seconds ?: length,
                    worthTime = reading.worth ?: worthByRules(now, text),
                    body = reading.body,
                    facts = reading.facts,
                    by = if (reading.by == WroteBy.AI) WroteBy.AI else now.by,
                )
            }
            if (next != now) put(Tables.finding, next)
        }
    }

    private class Reading(val body: String, val facts: List<Fact>, val worth: String?, val by: WroteBy)

    /** AI's answer when every check passes; otherwise the rules' version. AI's quotes must be in the text, from source 1. */
    private suspend fun reading(row: Finding, text: String): Reading {
        val answer = ai.ask(Jobs.readLong, AiRequest.outside(1, row.title, text), row.id, sensitivity.of(Kind.FINDING, row.id))
        val points = answer?.points.orEmpty().filter { it.source == 1 && AiRequest.quoted(it.quote, text) }
        if (answer == null || points.isEmpty()) return rulesReading(row, text)
        val today = clock.today()
        val what = answer.what.takeIf { checked(it, text, today) }
        val worth = answer.worthMyTime.takeIf { checked(it, text, today) }
        val body = (listOfNotNull(what) + points.map { "- ${it.text} \u201c${it.quote}\u201d" }).joinToString("\n\n")
        return Reading(body, points.map { Fact(it.text, 1, it.quote, it.guess) }, worth, WroteBy.AI)
    }

    private fun rulesReading(row: Finding, text: String): Reading {
        val sentences = Shorten.keySentences(text, POINTS, title = row.title, today = clock.today())
        return Reading(sentences.joinToString("\n\n") { "- $it" }, sentences.map { Fact(it, 1, it) }, null, WroteBy.RULES)
    }

    /** "Fits <topic>: <words>" when the transcript has one of the topic's must-words; else "From <source>, which you follow." for a source I picked. */
    private suspend fun Store.Tx.worthByRules(row: Finding, text: String): String? {
        val heard = Words.of(text).toSet()
        val topic = row.topicId?.let { get(Tables.topic, it) }
        val hits = topic?.plan?.must?.filter { Words.has(heard, it) }.orEmpty()
        if (topic != null && hits.isNotEmpty()) return "Fits ${topic.title}: ${hits.joinToString(", ")}."
        val source = many(Tables.findingSource, "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position LIMIT 1", row.id)
            .firstOrNull()
        val picked = source?.sourceId?.let { get(Tables.source, it) }?.takeIf { it.picked }
        return picked?.let { "From ${it.title}, which you follow." }
    }

    /** Every number and date AI wrote must be in the text it was given. */
    private fun checked(written: String, text: String, today: java.time.LocalDate): Boolean =
        Facts.numbers(written).all { text.contains(it) } && Facts.dates(written, today).all { it in Facts.dates(text, today) }

    /** The first 24,000 words: the most that is read. */
    private fun cut(text: String): String = text.trim().split(WHITESPACE).take(WORD_LIMIT).joinToString(" ")

    private suspend fun lengthOf(videoId: String): Int? {
        val got = http.get("https://www.youtube.com/watch?v=$videoId")
        return if (got.ok) Videos.seconds(got.text) else null
    }

    /** A block rests its host for a day, unless it already rests. A network that isn't there gives null, and nothing is paid. */
    private suspend fun <T> online(block: suspend () -> T?): T? = try {
        block()
    } catch (e: Blocked) {
        if (rests.until(e.host) == null) rests.rest(e.host, clock.now() + DAY_MS)
        null
    } catch (e: IOException) {
        null
    }

    /** The id of a YouTube video from a watch or youtu.be link. Shorts aren't read, so they give null. */
    private fun videoId(url: String?): String? {
        val uri = runCatching { URI(url ?: return null) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val id = when (host) {
            "youtu.be" -> uri.path.trim('/').substringBefore('/')
            "youtube.com" -> if (uri.path == "/watch") uri.query.orEmpty().split('&').firstOrNull { it.startsWith("v=") }?.removePrefix("v=") else null
            else -> null
        }
        return id?.takeIf { ID.matches(it) }
    }

    private companion object {
        const val WHOLE_FROM = 0.9
        const val POINTS = 5
        const val WORD_LIMIT = 24_000
        val WHITESPACE = Regex("""\s+""")
        val ID = Regex("""[A-Za-z0-9_-]{11}""")
    }
}
