package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.research.Account
import dev.oneapp.core.research.Comment
import dev.oneapp.core.research.KindLines
import dev.oneapp.core.research.Shift
import dev.oneapp.core.research.Talk
import dev.oneapp.core.research.Window
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.io.IOException
import java.net.URLEncoder
import java.time.YearMonth

/**
 * What follows a topic's look, once its items have cards: a resume by itself, the account, a changed number, views and their shift
 * (I3.1, I4.2, I6.1). Safe to run twice: every finding it makes has an id of its own.
 */
class AfterLook(
    private val store: Store,
    private val status: StatusBook,
    private val http: Http,
    private val ai: AiDesk,
    private val act: suspend (Action, By, String?) -> Unit,
) {
    private val clock = store.clock
    private val sensitivity = Sensitivity(store.db)

    suspend fun run(topicId: String) {
        var topic = store.get(Tables.topic, topicId) ?: return
        if (foundAgain(topic)) {
            act(Action.ResumeTopic(topic.id), By.APP, null)
            topic = store.get(Tables.topic, topicId) ?: return
        }
        if (topic.state != TopicState.ACTIVE || topic.kind == TopicKind.QUESTION || topic.kind == TopicKind.OPPORTUNITY) return
        if (!accountAfterPause(topic)) accountAtStart(topic)
        if (topic.everyDays >= WEEKLY) numberShift(topic)
        voices(topic)
        opinionShift(topic)
    }

    /** A pause for want of news ends by itself as soon as a look finds something. */
    private suspend fun foundAgain(t: Topic): Boolean =
        t.state == TopicState.PAUSED && t.stateBy == By.APP && t.stateWhy == NO_NEWS && found(t).any { it.foundAt >= t.stateSince } && !resumeTakenBack(t)

    /** I undid the app's resume of this very pause: the topic stays paused until I resume it. */
    private suspend fun resumeTakenBack(t: Topic): Boolean = many(Tables.log,
        "SELECT * FROM log WHERE aboutId = ? AND by = 'APP' AND undo = 'DONE' AND action LIKE '{\"type\":\"resume_topic\"%' AND at >= ${t.stateSince}", t.id).isNotEmpty()

    /** The topic's findings from its looks, the accounts and shifts left out. */
    private suspend fun found(t: Topic): List<Finding> = findings(t).filter { it.kind != FindingKind.ACCOUNT && it.kind != FindingKind.SHIFT }

    private suspend fun findings(t: Topic): List<Finding> = many(Tables.finding, "SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL", t.id)

    private suspend fun sources(findingId: String): List<FindingSource> =
        many(Tables.findingSource, "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position", findingId)

    private suspend fun <T : KeptRow> many(table: Table<T>, sql: String, vararg args: String): List<T> =
        store.db.daoOf(table).many(RoomRawQuery(sql) { s -> args.forEachIndexed { i, a -> s.bindText(i + 1, a) } })

    /** True when the topic was paused and is on again, whether or not anything happened in between. */
    private suspend fun accountAfterPause(t: Topic): Boolean {
        val resumed = lastLog(t.id, "resume_topic", clock.now()) ?: return false
        val paused = lastLog(t.id, "pause_topic", resumed.at) ?: return false
        val from = clock.dayOf(paused.at)
        val to = clock.dayOf(resumed.at)
        val best = found(t).filter { clock.dayOf(it.publishedAt ?: it.foundAt) in from..to }.sortedByDescending { it.importance }.take(ACCOUNT_LINES)
        if (best.isEmpty()) return true
        // The same order as Account's lines, so source n belongs to line n.
        val inOrder = best.sortedBy { clock.dayOf(it.publishedAt ?: it.foundAt) }
        val account = Account.of(inOrder, from, to, clock) ?: return true
        write(t, Ids.from("account|${t.id}|$to"), account.title, account.body, inOrder)
        return true
    }

    private suspend fun lastLog(topicId: String, type: String, before: Long): LogEntry? = many(
        Tables.log,
        "SELECT * FROM log WHERE aboutId = ? AND action LIKE '%\"$type\"%' AND undo != 'DONE' AND at <= $before ORDER BY at DESC, rev DESC LIMIT 1",
        topicId,
    ).firstOrNull()

    /** "What moves gold: where things stand", from its 8 best findings, once. */
    private suspend fun accountAtStart(t: Topic) {
        if (!t.plan.startAccount) return
        val best = found(t).sortedByDescending { it.importance }.take(START_FINDINGS)
        if (best.isEmpty()) return
        write(t, Ids.from("account|${t.id}|start"), "${t.title}: where things stand", best.joinToString("\n") { it.what }, best)
    }

    /** Writes an account: the rules' lines, or AI's words when it answers. An account that is there, binned too, stays. */
    private suspend fun write(t: Topic, id: String, title: String, lines: String, from: List<Finding>) {
        if (store.any(Tables.finding, id) != null) return
        val used = from.mapNotNull { finding -> sources(finding.id).firstOrNull()?.let { finding to it } }
        val cited = used.map { it.second }
        val finding = Finding(
            id = id, kind = FindingKind.ACCOUNT, title = title, what = lines, body = lines, topicId = t.id, foundAt = clock.now(),
            trust = from.maxOf { it.trust }, confirms = cited.map { it.site }.distinct().size.coerceAtLeast(1), importance = WEIGHT, relevance = 1.0,
        )
        save(worded(t, finding, used) ?: finding, cited)
    }

    private suspend fun worded(t: Topic, f: Finding, used: List<Pair<Finding, FindingSource>>): Finding? {
        if (used.isEmpty()) return null
        // A finding that helps a sensitive project is never sent along with others: then the rules' lines stay.
        val own = sensitivity.of(Kind.TOPIC, t.id)
        if (!own && used.any { sensitivity.of(Kind.FINDING, it.first.id) }) return null
        val input = "SUBJECT\n${t.title}\n\n" + used.mapIndexed { i, (finding, source) -> AiRequest.outside(i + 1, source.title, finding.what) }.joinToString("\n")
        val answer = ai.ask(Jobs.writeAccount, input, group = t.id, sensitive = own) ?: return null
        val money = KindLines.isMoney(t.plan, t.title)
        fun clean(text: String) = if (money) KindLines.noAdvice(text) else text
        val short = clean(answer.short)
        val body = clean(answer.body)
        if (short.isBlank() || body.isBlank()) return null
        val facts = answer.facts.filter { fact -> used.getOrNull(fact.source - 1)?.let { AiRequest.quoted(fact.quote, it.first.what) } == true }
            .map { Fact(clean(it.text), it.source - 1, it.quote, it.guess) }.filter { it.text.isNotBlank() }
        return f.copy(what = short, body = body, facts = facts, unclear = answer.unclear?.let(::clean), by = WroteBy.AI)
    }

    /** The finding with its sources, numbered in the order given. */
    private suspend fun save(f: Finding, cited: List<FindingSource>) = store.quiet {
        if (any(Tables.finding, f.id) != null) return@quiet
        put(Tables.finding, f.copy(url = f.url ?: cited.firstOrNull()?.url))
        cited.forEachIndexed { i, s -> put(Tables.findingSource, s.copy(id = Ids.from("source|${f.id}|$i"), findingId = f.id, position = i)) }
    }

    /** At most one changed number in 28 days, and the same change once. */
    private suspend fun numberShift(t: Topic) {
        val since = clock.now() - SHIFT_EVERY_DAYS * DAY_MS
        if (findings(t).any { it.kind == FindingKind.SHIFT && it.foundAt > since && !it.title.startsWith(ON_HN) }) return
        val found = found(t)
        val line = Shift.find(t.title, found, clock.today(), clock) ?: return
        val holders = line.facts.map { sentence -> found.first { sentence in "${it.what} ${it.body}" } }
        val cited = holders.map { sources(it.id).firstOrNull() }
        val kept = cited.filterNotNull()
        val facts = line.facts.mapIndexedNotNull { i, s -> cited[i]?.let { Fact(s, kept.indexOf(it), s) } }
        val finding = Finding(
            id = Ids.from("shift|${t.id}|${line.title}"), kind = FindingKind.SHIFT, title = line.title, what = line.facts.joinToString(" "),
            facts = facts, topicId = t.id, foundAt = clock.now(), trust = holders.maxOf { it.trust }, importance = WEIGHT, relevance = 1.0,
        )
        save(finding, kept)
    }

    /** The replies of one thread that could be read, and how many it has. */
    private class Replies(val comments: List<Comment>, val count: Int)

    /**
     * New discussion cards get up to two views for and two against, with their links, and the count: from Hacker News, and from the Discourse
     * and Lobsters forums I follow. A card that has its count line is done. A thread that can't be read now is tried again at the next look.
     */
    private suspend fun voices(t: Topic) {
        val open = findings(t).filter { it.kind == FindingKind.DISCUSSION && it.state == FindingState.NEW && !COUNTED.containsMatchIn(it.body) }
        for (f in open) {
            val rows = sources(f.id)
            val urls = (listOfNotNull(f.url) + rows.map { it.url }).distinct()
            val hn = urls.mapNotNull { HN_ITEM.find(it)?.groupValues?.get(1) }.distinct()
            val answers = hn.map { id -> comments(id)?.let { Replies(it, it.size) } } + forumThreads(rows)
            if (answers.isEmpty() || answers.any { it == null }) continue
            val replies = answers.map { it!! }
            val comments = replies.flatMap { it.comments }
            val quotes = Talk.voices(comments).map { quote ->
                // A long sentence is cut: then the whole comment says which side it takes.
                val side = Talk.side(quote.text) ?: comments.firstOrNull { it.url == quote.url }?.let { Talk.side(it.text) }
                "${if (side == true) "For" else "Against"}: [“${quote.text}”](${quote.url})"
            }
            val total = replies.sumOf { it.count }
            // A forum's card whose thread has no answer yet is asked again.
            if (hn.isEmpty() && total == 0) continue
            val count = if (hn.isEmpty()) "Discussed in $total ${if (total == 1) "reply" else "replies"}"
            else "${replies.size} ${if (replies.size == 1) "thread" else "threads"}, $total ${if (total == 1) "comment" else "comments"}"
            val added = listOf(quotes.joinToString("\n"), count).filter { it.isNotEmpty() }
            store.quiet {
                val now = get(Tables.finding, f.id) ?: return@quiet
                put(Tables.finding, now.copy(body = (listOf(now.body) + added).filter { it.isNotBlank() }.joinToString("\n\n")))
            }
        }
    }

    /** The threads on followed Discourse and Lobsters forums among a card's sources. A null is one that couldn't be read. */
    private suspend fun forumThreads(rows: List<FindingSource>): List<Replies?> {
        val found = LinkedHashMap<String, Replies?>()
        for (row in rows) {
            val source = row.sourceId?.let { store.get(Tables.source, it) }?.takeIf { it.kind == SourceKind.FORUM } ?: continue
            val discourse = DISCOURSE.find(row.url)
            if (discourse != null) {
                val (base, slug, id) = discourse.destructured
                found.getOrPut("$base/t/$id") { discourse(if (slug.isEmpty()) "$base/t/$id" else "$base/t/$slug/$id", "$base/t/$id.json") }
            } else if (source.address.startsWith(LOBSTERS)) {
                var id = LOBSTERS_STORY.find(row.url)?.groupValues?.get(1)
                if (id == null) {
                    // A link post's card has the story's own address: the forum's list says which thread it is.
                    val list = if ("/t/" in source.address) source.address.substringBefore('?').removeSuffix(".rss").removeSuffix(".json") + ".json"
                    else "$LOBSTERS/newest.json"
                    val stories = parsed(list) as? JsonArray
                    if (stories == null) {
                        found[list] = null
                        continue
                    }
                    id = stories.filterIsInstance<JsonObject>().firstOrNull { text(it, "url") == row.url }?.let { text(it, "short_id") } ?: continue
                }
                found.getOrPut(id) { lobsters(id) }
            }
        }
        return found.values.toList()
    }

    /** The first answer a Discourse topic's JSON gives: the first post is the topic itself, and what a post quotes is left out. */
    private suspend fun discourse(page: String, address: String): Replies? {
        val topic = json(address) ?: return null
        val posts = ((topic["post_stream"] as? JsonObject)?.get("posts") as? JsonArray)?.filterIsInstance<JsonObject>() ?: return null
        val answers = posts.filter { number(it, "post_number") != 1 && (number(it, "post_type") ?: 1) == 1 }
        val comments = answers.mapNotNull { post ->
            val n = number(post, "post_number") ?: return@mapNotNull null
            val words = text(post, "cooked") ?: return@mapNotNull null
            Comment(plain(words.replace(QUOTED, " ")), "$page/$n")
        }
        return Replies(comments, number(topic, "posts_count")?.let { (it - 1).coerceAtLeast(0) } ?: answers.size)
    }

    private suspend fun lobsters(id: String): Replies? {
        val story = json("$LOBSTERS/s/$id.json") ?: return null
        val all = (story["comments"] as? JsonArray)?.filterIsInstance<JsonObject>() ?: return null
        val comments = all.mapNotNull { c ->
            val link = text(c, "url") ?: text(c, "short_id_url") ?: return@mapNotNull null
            val words = text(c, "comment") ?: return@mapNotNull null
            Comment(plain(words.replace(QUOTED, " ")), link)
        }
        return Replies(comments, number(story, "comment_count") ?: comments.size)
    }

    private fun text(o: JsonObject, key: String): String? = (o[key] as? JsonPrimitive)?.contentOrNull

    private fun number(o: JsonObject, key: String): Int? = (o[key] as? JsonPrimitive)?.intOrNull

    /** Once in 28 days for a topic that looks at forums: the last 4 weeks on Hacker News against the 4 before. A failure is tried again next time. */
    private suspend fun opinionShift(t: Topic) {
        val query = t.plan.queries.firstOrNull { it.place == Place.FORUMS }?.text ?: return
        val last = status.get("talk:${t.id}")
        val now = clock.now()
        if (last != null && now - last.at < SHIFT_EVERY_DAYS * DAY_MS) return
        if (Outgoing.check(query) == null) return
        val span = WINDOW_DAYS * DAY_MS
        val before = window(query, now - 2 * span, now - span) ?: return
        val after = window(query, now - span, now) ?: return
        status.ok("talk:${t.id}")
        val line = Talk.shift(t.title, before, after) ?: return
        val url = "https://hn.algolia.com/?q=" + URLEncoder.encode(query, "UTF-8")
        val finding = Finding(
            id = Ids.from("talk|${t.id}|${YearMonth.from(clock.today())}"), kind = FindingKind.SHIFT, title = line, what = line,
            topicId = t.id, url = url, foundAt = now, importance = WEIGHT, relevance = 1.0,
        )
        save(finding, listOf(FindingSource(id = "", findingId = finding.id, position = 0, url = url, canonicalUrl = url, title = "Hacker News", site = "news.ycombinator.com")))
    }

    /** The threads of one period and the comments of the 3 most talked about. Null when Hacker News could not be asked. */
    private suspend fun window(query: String, from: Long, to: Long): Window? {
        val numbers = URLEncoder.encode("created_at_i>${from / 1000},created_at_i<=${to / 1000}", "UTF-8")
        val answer = json("$HN/search_by_date?tags=story&query=${URLEncoder.encode(query, "UTF-8")}&numericFilters=$numbers&hitsPerPage=100") ?: return null
        val hits = (answer["hits"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        val top = hits.sortedByDescending { (it["num_comments"] as? JsonPrimitive)?.intOrNull ?: 0 }.take(TOP_THREADS)
            .mapNotNull { (it["objectID"] as? JsonPrimitive)?.contentOrNull }
        val answers = top.map { comments(it) }
        if (answers.any { it == null }) return null
        return Window((answer["nbHits"] as? JsonPrimitive)?.intOrNull ?: hits.size, answers.flatMap { it!! })
    }

    private suspend fun comments(thread: String): List<Comment>? {
        val item = json("$HN/items/$thread") ?: return null
        val all = mutableListOf<Comment>()
        fun walk(node: JsonObject) {
            for (child in (node["children"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()) {
                val id = (child["id"] as? JsonPrimitive)?.contentOrNull
                val text = (child["text"] as? JsonPrimitive)?.contentOrNull
                if (id != null && text != null) all += Comment(plain(text), "https://news.ycombinator.com/item?id=$id")
                walk(child)
            }
        }
        walk(item)
        return all
    }

    private suspend fun json(url: String): JsonObject? = parsed(url) as? JsonObject

    private suspend fun parsed(url: String): JsonElement? = try {
        http.get(url).takeIf { it.ok }?.let { runCatching { AiRequest.json.parseToJsonElement(it.text) }.getOrNull() }
    } catch (e: IOException) {
        null
    }

    /** A comment's HTML as words. */
    private fun plain(html: String): String = html.replace(Regex("<p>|<br\\s*/?>"), " ").replace(Regex("<[^>]*>"), "")
        .replace("&#x27;", "'").replace("&#x2F;", "/").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim()

    private companion object {
        const val NO_NEWS = "Paused: nothing new for six weeks"
        const val ACCOUNT_LINES = 5
        const val START_FINDINGS = 8
        const val WEEKLY = 7.0
        const val SHIFT_EVERY_DAYS = 28L
        const val WINDOW_DAYS = 28L
        const val TOP_THREADS = 3
        const val WEIGHT = 0.5
        const val HN = "https://hn.algolia.com/api/v1"
        const val ON_HN = "On Hacker News"
        val HN_ITEM = Regex("""news\.ycombinator\.com/item\?id=(\d+)""")
        val COUNTED = Regex("""(?m)^(\d+ threads?, \d+ comments?|Discussed in \d+ repl(y|ies))$""")
        val DISCOURSE = Regex("""^(https://[^/?#]+)/t/(?:([^/?#]*[^/?#0-9][^/?#]*)/)?(\d+)(?:/\d+)?/?(?:[?#].*)?$""")
        const val LOBSTERS = "https://lobste.rs"
        val LOBSTERS_STORY = Regex("""^https://lobste\.rs/s/([a-z0-9]+)""")
        val QUOTED = Regex("""<(aside|blockquote|pre)\b[\s\S]*?</\1>""")
    }
}

/** The topics with a look since then: the "run" rows of kind ONCE, which may be dated today or yesterday. */
suspend fun lookedAt(db: AppDatabase, since: Long, clock: AppClock): List<String> {
    val today = clock.today()
    return listOf(today.minusDays(1), today).flatMap { db.appQueries().runs(RunKind.ONCE, it.toString()) }
        .filter { it.startedAt >= since }.mapNotNull { it.topicId }.distinct()
}
