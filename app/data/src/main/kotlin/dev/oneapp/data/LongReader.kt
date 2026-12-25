package dev.oneapp.data

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.feeds.Videos
import dev.oneapp.core.model.Fact
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.WroteBy
import dev.oneapp.core.money.Doing
import dev.oneapp.core.money.allows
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
 * Reads a long video or episode for one finding (I7.2): its length, the line on worth, and its transcript when relevance + importance is 0.9 or more,
 * or when I asked. Every video and episode gets its line, a transcript or not. With a transcript, AI gives the main points; without AI, the rules pick the sentences. A block rests its host for a day.
 * `status` `long:<findingId>` says "read" or "none" once a transcript was looked for, so it is paid for once and the card can say there was none.
 */
class LongReader(
    private val store: Store, private val http: Http, private val ai: AiDesk, private val money: MoneyBook, private val rests: RestBook,
) {
    private val clock: AppClock get() = store.clock
    private val sensitivity = Sensitivity(store.db)
    private val status = StatusBook(store.db, clock)

    /** Whether a transcript can be had at all: a YouTube video, or an episode whose feed names a transcript file. */
    suspend fun canBeHad(row: Finding): Boolean = videoId(row.url) != null || transcriptOf(row.id) != null

    private suspend fun transcriptOf(findingId: String): String? =
        store.db.item().many(RoomRawQuery(TRANSCRIPT_ITEM) { it.bindText(1, findingId) }).firstOrNull()?.transcriptUrl

    /** A second tap while the first is under way waits, and finds what it kept. */
    private val one = Mutex()

    /** asked = I tapped **Read it for me**. Does nothing for a finding that is gone, or has no transcript and is no video or episode. */
    suspend fun read(findingId: String, asked: Boolean): Unit = one.withLock {
        val row = store.get(Tables.finding, findingId) ?: return@withLock
        if (row.deletedAt != null) return@withLock
        val videoId = videoId(row.url)
        val episode = transcriptOf(findingId)
        val media = row.kind == FindingKind.VIDEO || row.kind == FindingKind.EPISODE
        if (videoId == null && episode == null && !media) return@withLock
        val length = if (row.seconds == null && videoId != null) online { lengthOf(videoId) } else null

        val before = status.get("long:$findingId")?.detail
        val wanted = (videoId != null || episode != null) && (asked || row.relevance + row.importance >= WHOLE_FROM) && before != READ && (asked || before == null)
        var tried = false
        // Asked, and blocked: captions can't be had, and the card has to say so. A network that isn't there says nothing about them.
        val text = if (!wanted) null else online({ tried = asked }) {
            val found = if (episode != null) fileAt(episode) else Videos.captions(http, videoId!!)
            tried = true
            found?.takeIf { it.isNotBlank() }
        }?.let(::cut)
        // Once AI is asked the answer is paid for: leaving the card must not lose it, so it is waited for and kept.
        withContext(NonCancellable) {
            val reading = text?.let { reading(row, it, asked) }

            store.quiet {
                val now = get(Tables.finding, findingId) ?: return@quiet
                if (now.deletedAt != null) return@quiet
                var next = now.copy(seconds = now.seconds ?: length)
                if (reading != null) {
                    next = next.copy(body = reading.body, facts = reading.facts, by = if (reading.by == WroteBy.AI) WroteBy.AI else now.by)
                }
                val worth = reading?.worth ?: now.worthTime?.takeIf { reading == null } ?: worthByRules(now, text ?: "${now.title}. ${now.what}", media)
                next = next.copy(worthTime = worth)
                if (next != now) put(Tables.finding, next)
            }
            if (tried) status.ok("long:$findingId", if (text != null) READ else NONE)
        }
    }

    private suspend fun fileAt(url: String): String? {
        if (!url.startsWith("https://")) return null
        val got = http.get(url)
        if (!got.ok) return null
        // The server's type first; many send plain text for a file that says what it is by its name.
        val type = got.headers.entries.firstOrNull { it.key.equals("content-type", ignoreCase = true) }?.value.orEmpty()
        return Videos.transcript(got.bytes, "$type ${url.substringBefore('?').substringAfterLast('.')}")
    }

    private class Reading(val body: String, val facts: List<Fact>, val worth: String?, val by: WroteBy)

    /** AI's answer when every check passes; otherwise the rules' version. AI's quotes must be in the text, from source 1. */
    private suspend fun reading(row: Finding, text: String, asked: Boolean): Reading {
        // When money is tight, a long one is read by AI only if I ask.
        val answer = if (!asked && !allows(money.now().level, Doing.AUTO_EXTRA)) null
        else ai.ask(Jobs.readLong, AiRequest.outside(1, row.title, text), row.id, sensitivity.of(Kind.FINDING, row.id))
        val points = answer?.points.orEmpty().filter { it.source == 1 && AiRequest.quoted(it.quote, text) }
        if (answer == null || points.isEmpty()) return rulesReading(row, text)
        val today = clock.today()
        val what = answer.what.takeIf { checked(it, text, today) }
        val worth = answer.worthMyTime.takeIf { checked(it, text, today) }
        val body = (listOfNotNull(what) + points.map { "- ${it.text} \u201c${it.quote}\u201d" }).joinToString("\n\n")
        return Reading(body, points.map { Fact(it.text, 0, it.quote, it.guess) }, worth, WroteBy.AI)
    }

    private fun rulesReading(row: Finding, text: String): Reading {
        val sentences = Shorten.keySentences(text, POINTS, title = row.title, today = clock.today())
        return Reading(sentences.joinToString("\n\n") { "- $it" }, sentences.map { Fact(it, 0, it) }, null, WroteBy.RULES)
    }

    /** "Fits <topic>: <words>" when the transcript has one of the topic's must-words; else "From <source>, which you follow." for a source I picked. */
    private suspend fun Store.Tx.worthByRules(row: Finding, text: String, media: Boolean): String? {
        val heard = Words.of(text).toSet()
        val topic = row.topicId?.let { get(Tables.topic, it) }
        val hits = topic?.plan?.must?.filter { Words.has(heard, it) }.orEmpty()
        if (topic != null && hits.isNotEmpty()) return "Fits ${topic.title}: ${hits.joinToString(", ")}."
        val source = many(Tables.findingSource, "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position LIMIT 1", row.id)
            .firstOrNull()
        val from = source?.sourceId?.let { get(Tables.source, it) }
        return when {
            from?.picked == true -> "From ${from.title}, which you follow."
            // Every video and episode gets a line, also from a plan's own channel or a search.
            !media || topic == null -> null
            from != null -> "From ${from.title}, which I read for ${topic.title}."
            else -> "Found by looking for ${topic.title}."
        }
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
    private suspend fun <T> online(blocked: () -> Unit = {}, block: suspend () -> T?): T? = try {
        block()
    } catch (e: Blocked) {
        blocked()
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
        const val TRANSCRIPT_ITEM = "SELECT * FROM item WHERE findingId = ? AND transcriptUrl LIKE 'https://%' LIMIT 1"
        const val READ = "read"
        const val NONE = "none"
        const val WHOLE_FROM = 0.9
        const val POINTS = 5
        const val WORD_LIMIT = 24_000
        val WHITESPACE = Regex("""\s+""")
        val ID = Regex("""[A-Za-z0-9_-]{11}""")
    }
}
